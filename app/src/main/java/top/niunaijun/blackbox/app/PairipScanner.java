package top.niunaijun.blackbox.app;

import android.app.Application;
import android.os.Environment;
import android.util.Log;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import dalvik.system.BaseDexClassLoader;
import dalvik.system.DexFile;

/**
 * PairIP in-process runtime dumper (PairipJNI-style approach).
 * Runs inside the target app's virtual process (BlackBox), waits for PairIP/libpairipcore
 * to initialize and decrypt runtime values, then continuously captures static String/Method
 * fields and writes pairip_dump.json to host-visible locations.
 */
public class PairipScanner {
    private static final String TAG = "PairipScanner";
    private static final AtomicBoolean sStarted = new AtomicBoolean(false);
    private static final long RESCAN_WINDOW_MS = 420_000L; // 7 min window for late/lazy values
    private static final long RESCAN_INTERVAL_MS = 1200L;

    public static void scan(final Application app) {
        if (app == null) return;
        final String pkg = app.getPackageName();
        if (pkg == null) return;
        if (!sStarted.compareAndSet(false, true)) {
            Log.i(TAG, "scan already started for " + pkg);
            return;
        }
        Thread t = new Thread(() -> runScan(app, pkg), "PairipScanner-" + pkg);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    private static void runScan(Application app, String pkg) {
        Log.i(TAG, "scan start (in-process): " + pkg);
        List<File> outDirs = getOutputDirs(app, pkg);
        ensureDirs(outDirs);
        JSONObject main = new JSONObject();
        final int[] counts = new int[]{0,0,0,0}; // foundClasses, foundFields, processed, total
        writeStatus(outDirs, pkg, "running", 1, 0, 0, 0, 0, "Initializing in-process dumper...", "");

        // Initial wait: let Application/PairIP/libpairipcore initialize and decrypt values.
        waitForPairipReadiness(app, pkg, outDirs);

        try {
            long start = System.currentTimeMillis();
            int pass = 0;
            int lastFieldCount = -1;
            int stableRounds = 0;
            List<String> list = new ArrayList<>();
            int total = 1;

            while (true) {
                pass++;
                // Re-collect class names periodically (late-loaded dex/classes)
                if (pass == 1 || pass % 5 == 0) {
                    try {
                        Set<String> names = collectClassNames(app);
                        if (names != null && !names.isEmpty()) {
                            list = new ArrayList<>(names);
                        }
                    } catch (Throwable ignored) {}
                    total = list.size();
                    if (total <= 0) total = 1;
                    counts[3] = total;
                }

                int processed = 0;
                for (String name : list) {
                    processed++;
                    if (name == null) continue;
                    // heartbeat/progress even when nothing found, so host sees liveness
                    if (pass == 1 && (processed == 1 || processed % 200 == 0 || processed == total)) {
                        int p = calcProgress(processed, total);
                        writeStatus(outDirs, pkg, "running", p, processed, total, counts[0], counts[1],
                                "Scanning classes... " + p + "%", name);
                        // debug snapshot during long scans
                        if (processed == 1 || processed % 1000 == 0) {
                            try { debugDumpInteresting(app, pkg, main, outDirs); } catch (Throwable ignored) {}
                        }
                    }

                    Class<?> cls = null;
                    try { cls = loadClassNoInit(app, name); } catch (Throwable ignored) {}
                    if (cls == null) continue;
                    if (processed % 2000 == 0) { try { debugDumpInteresting(app, pkg, main, outDirs); } catch (Throwable ignored) {} }

                    try {
                        Field[] fields = null;
                        try { fields = cls.getDeclaredFields(); } catch (Throwable t) { fields = null; }
                        if (fields == null || fields.length == 0) continue;

                        JSONObject fieldsObj = null;
                        String firstType = null;
                        for (Field f : fields) {
                            if (!isCandidateField(f)) continue;
                            try {
                                f.setAccessible(true);
                                Object v = null;
                                try { v = f.get(null); } catch (Throwable tv) { continue; }
                                if (v == null) continue;
                                String sv = toValueString(v);
                                if (sv == null || sv.length() == 0) continue;
                                if (fieldsObj == null) fieldsObj = new JSONObject();
                                if (firstType == null) firstType = safeTypeName(f);
                                fieldsObj.put(f.getName(), sv);
                            } catch (Throwable ignoredField) { /* per-field */ }
                        }

                        if (fieldsObj != null && fieldsObj.length() > 0) {
                            JSONObject clsObj = new JSONObject();
                            clsObj.put("type", firstType != null ? firstType : "java.lang.String");
                            clsObj.put("fields", fieldsObj);
                            boolean changed;
                            synchronized (main) {
                                JSONObject prev = main.optJSONObject(cls.getName());
                                changed = !jsonEquals(prev, clsObj);
                                if (changed || !main.has(cls.getName())) {
                                    main.put(cls.getName(), clsObj);
                                    saveJson(outDirs, "pairip_dump.json", main);
                                }
                            }
                            if (changed) {
                                recomputeCounts(main, counts);
                                int p = (pass == 1) ? calcProgress(processed, total) : Math.max(90, counts[0] > 0 ? 95 : 1);
                                writeStatus(outDirs, pkg, "running", Math.min(99, p), (pass==1?processed:total), total, counts[0], counts[1],
                                        "Captured " + counts[0] + " classes (" + counts[1] + " fields) [pass " + pass + "]", cls.getName());
                            }
                        }
                    } catch (Throwable ignoredClass) { /* continue */ }
                }

                synchronized (main) { saveJson(outDirs, "pairip_dump.json", main); }
                recomputeCounts(main, counts);

                if (counts[1] == lastFieldCount) stableRounds++; else stableRounds = 0;
                lastFieldCount = counts[1];
                long elapsed = System.currentTimeMillis() - start;

                // If we have data and stable for a while, finish; but keep window for late init.
                if (counts[0] > 0 && stableRounds >= 6 && elapsed > 20_000) break;
                if (elapsed >= RESCAN_WINDOW_MS) break;
                // If nothing found yet, keep waiting longer (app may still be initializing)
                if (counts[0] == 0 && elapsed >= RESCAN_WINDOW_MS * 2) break;

                int p = (counts[0] > 0) ? 95 : Math.min(90, (int)Math.min(90, (elapsed * 90L / RESCAN_WINDOW_MS)));
                writeStatus(outDirs, pkg, "running", Math.max(1, p), total, total, counts[0], counts[1],
                        counts[0] > 0 ? ("Monitoring runtime... " + counts[0] + " classes (" + counts[1] + " fields)")
                                      : "Waiting for PairIP runtime values...", "");

                // periodic debug snapshot
                if ((System.currentTimeMillis() - start) % (RESCAN_INTERVAL_MS * 3L) < RESCAN_INTERVAL_MS) {
                    debugDumpInteresting(app, pkg, main, outDirs);
                }

                try { Thread.sleep(RESCAN_INTERVAL_MS); } catch (InterruptedException ie) { break; }
            }

            synchronized (main) { saveJson(outDirs, "pairip_dump.json", main); }
            recomputeCounts(main, counts);
            debugDumpInteresting(app, pkg, main, outDirs);
            if (counts[0] > 0) {
                writeStatus(outDirs, pkg, "done", 100, total, total, counts[0], counts[1],
                        "Dump complete: " + counts[0] + " classes, " + counts[1] + " fields", "");
                Log.i(TAG, "scan done: " + counts[0] + " classes, " + counts[1] + " fields");
            } else {
                // Save whatever we have (possibly empty) but report clearly as error so host can decide
                saveJson(outDirs, "pairip_dump.json", main);
                writeStatus(outDirs, pkg, "error", 100, total, total, 0, 0,
                        "No PairIP translation fields found (runtime values not available).", "");
                Log.w(TAG, "scan finished but found nothing");
            }
        } catch (Throwable e) {
            Log.e(TAG, "scan error", e);
            try {
                synchronized (main) { saveJson(outDirs, "pairip_dump.json", main); }
                recomputeCounts(main, counts);
                String msg = e.getClass().getSimpleName() + (e.getMessage() != null ? (": " + e.getMessage()) : "");
                if (counts[0] > 0) {
                    // keep captured data usable
                    writeStatus(outDirs, pkg, "done", 100, counts[3], counts[3], counts[0], counts[1],
                            "Dump captured (partial): " + counts[0] + " classes, " + counts[1] + " fields", "");
                } else {
                    writeStatus(outDirs, pkg, "error", 100, counts[3], counts[3], 0, 0, msg, "");
                }
            } catch (Throwable ignored) {}
        }
    }

    private static boolean jsonEquals(JSONObject a, JSONObject b) {
        try {
            if (a == b) return true;
            if (a == null || b == null) return false;
            return a.toString().equals(b.toString());
        } catch (Throwable t) { return false; }
    }

    private static void recomputeCounts(JSONObject main, int[] counts) {
        try {
            int classes = 0, fields = 0;
            java.util.Iterator<String> it = main.keys();
            while (it.hasNext()) {
                String k = it.next();
                Object v = main.opt(k);
                if (v instanceof JSONObject) {
                    classes++;
                    JSONObject fo = ((JSONObject) v).optJSONObject("fields");
                    if (fo != null) fields += fo.length();
                }
            }
            counts[0] = classes; counts[1] = fields;
        } catch (Throwable ignored) {}
    }

    private static String safeTypeName(Field f) {
        try { return f.getType().getName(); } catch (Throwable t) { return "java.lang.String"; }
    }

    private static String toValueString(Object v) {
        try {
            if (v == null) return null;
            if (v instanceof String) return (String) v;
            if (v instanceof Method) return ((Method) v).toGenericString();
            if (v instanceof CharSequence) return v.toString();
            // fallback for unexpected types
            return String.valueOf(v);
        } catch (Throwable t) { return null; }
    }

    private static Class<?> loadClassNoInit(Application app, String name) {
        if (name == null) return null;
        // Avoid initializing classes arbitrarily (can crash app); prefer no-init loads.
        try { return Class.forName(name, false, app.getClassLoader()); } catch (Throwable ignored) {}
        try { return Class.forName(name, false, Thread.currentThread().getContextClassLoader()); } catch (Throwable ignored) {}
        try { return app.getClassLoader().loadClass(name); } catch (Throwable ignored) {}
        try { return Class.forName(name, false, ClassLoader.getSystemClassLoader()); } catch (Throwable ignored) {}
        return null;
    }

    private static boolean isCandidateField(Field f) {
        try {
            int m = f.getModifiers();
            if (!Modifier.isStatic(m)) return false;
            Class<?> t = f.getType();
            // PairIP translation: static String and static Method (and CharSequence variants)
            if (t == String.class) return true;
            if (t == java.lang.reflect.Method.class) return true;
            if (CharSequence.class.isAssignableFrom(t)) return true;
            return false;
        } catch (Throwable e) { return false; }
    }

    private static void debugDumpInteresting(Application app, String pkg, JSONObject main, List<File> outDirs) {
        try {
            String[] interesting = new String[]{
                "io.bidmachine.media3.exoplayer.audio.jyt.cxQwKP",
            };
            JSONObject dbg = new JSONObject();
            for (String n : interesting) {
                JSONObject o = new JSONObject();
                Class<?> c = loadClassNoInit(app, n);
                if (c == null) {
                    o.put("state", "not_found");
                    Log.w(TAG, "dbg: class not found " + n);
                } else {
                    int total=0, nonNull=0;
                    try {
                        for (Field f : c.getDeclaredFields()) {
                            if (!isCandidateField(f)) continue;
                            total++;
                            try { f.setAccessible(true); Object v = f.get(null); if (v!=null) nonNull++; } catch (Throwable ignored) {}
                        }
                    } catch (Throwable ignored) {}
                    boolean inDump = main.has(n);
                    o.put("state", "found");
                    o.put("total", total);
                    o.put("nonNull", nonNull);
                    o.put("inDump", inDump);
                    Log.w(TAG, "dbg: " + n + " fields=" + total + " nonNull=" + nonNull + " inDump=" + inDump);
                }
                dbg.put(n, o);
            }
            dbg.put("ts", System.currentTimeMillis());
            // write to file for reliable retrieval
            try {
                byte[] data = dbg.toString(2).getBytes(StandardCharsets.UTF_8);
                if (outDirs != null) {
                    for (File d : outDirs) {
                        if (d == null) continue;
                        try {
                            if (!d.exists()) d.mkdirs();
                            File f = new File(d, "pairip_debug.json");
                            File tmp = new File(d, "pairip_debug.json.tmp");
                            FileOutputStream fos = new FileOutputStream(tmp);
                            fos.write(data); fos.flush(); fos.getFD().sync(); fos.close();
                            if (!tmp.renameTo(f)) { try { tmp.delete(); } catch (Throwable ignored) {} }
                        } catch (Throwable ignored) {}
                    }
                }
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private static Set<String> collectClassNames(Application app) {
        Set<String> out = new HashSet<>();
        try { collectFromClassLoader(app.getClassLoader(), out); } catch (Throwable ignored) {}
        try { collectFromClassLoader(app.getClass().getClassLoader(), out); } catch (Throwable ignored) {}
        try { collectFromClassLoader(Thread.currentThread().getContextClassLoader(), out); } catch (Throwable ignored) {}
        try { collectFromClassLoader(ClassLoader.getSystemClassLoader(), out); } catch (Throwable ignored) {}
        // Directly scan installed/base APK dex files (helps when VM classloader hides pathList details)
        try {
            android.content.pm.ApplicationInfo ai = app.getApplicationInfo();
            if (ai != null) {
                collectDexFromApkPath(ai.sourceDir, out);
                if (ai.splitSourceDirs != null) {
                    for (String sp : ai.splitSourceDirs) collectDexFromApkPath(sp, out);
                }
                try {
                    // publicSourceDir may differ
                    if (ai.publicSourceDir != null && !ai.publicSourceDir.equals(ai.sourceDir)) {
                        collectDexFromApkPath(ai.publicSourceDir, out);
                    }
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        Log.i(TAG, "collected class names: " + out.size());
        return out;
    }

    private static void collectDexFromApkPath(String path, Set<String> out) {
        if (path == null) return;
        try {
            File f = new File(path);
            if (!f.isFile()) return;
            if (path.endsWith(".dex")) {
                try { DexFile df = DexFile.loadDex(path, null, 0); if (df != null) addDexEntries(df, out); } catch (Throwable ignored) {}
                try { DexFile df = new DexFile(path); if (df != null) addDexEntries(df, out); } catch (Throwable ignored) {}
                return;
            }
            // apk/jar/zip: enumerate ALL classes*.dex entries by extracting to temp files
            try (java.util.zip.ZipFile zf = new java.util.zip.ZipFile(f)) {
                java.util.Enumeration<? extends java.util.zip.ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    java.util.zip.ZipEntry ze = en.nextElement();
                    if (ze == null) continue;
                    String zn = ze.getName();
                    if (zn == null || !zn.startsWith("classes") || !zn.endsWith(".dex")) continue;
                    File tmp = null;
                    try {
                        try { tmp = File.createTempFile("pscan_", "_" + zn.replace('/', '_')); }
                        catch (Throwable t1) { try { tmp = File.createTempFile("pscan_", "_" + zn.replace('/', '_'), new File("/data/local/tmp")); } catch (Throwable t2) { tmp = File.createTempFile("pscan_", "_" + zn.replace('/', '_'), f.getParentFile()); } }
                        try (java.io.InputStream is = zf.getInputStream(ze); FileOutputStream fos = new FileOutputStream(tmp)) {
                            byte[] buf = new byte[8192]; int r;
                            while ((r = is.read(buf)) != -1) fos.write(buf, 0, r);
                        }
                        try { DexFile df = DexFile.loadDex(tmp.getAbsolutePath(), null, 0); if (df != null) addDexEntries(df, out); } catch (Throwable ignored) {}
                        try { DexFile df = new DexFile(tmp.getAbsolutePath()); if (df != null) addDexEntries(df, out); } catch (Throwable ignored) {}
                    } catch (Throwable ignored) {
                    } finally {
                        try { if (tmp != null) tmp.delete(); } catch (Throwable ignored) {}
                    }
                }
            } catch (Throwable ignored) {}
            // fallback: PathClassLoader on the apk (multi-dex aware)
            try {
                dalvik.system.PathClassLoader pcl = new dalvik.system.PathClassLoader(path, ClassLoader.getSystemClassLoader());
                collectFromClassLoader(pcl, out);
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private static void collectFromClassLoader(ClassLoader cl, Set<String> out) {
        if (cl == null) return;
        try {
            // Walk BaseDexClassLoader chain
            ClassLoader cur = cl;
            while (cur != null) {
                if (cur instanceof BaseDexClassLoader) {
                    try {
                        Object pathList = getField(cur, "pathList");
                        if (pathList != null) {
                            Object dexElements = getField(pathList, "dexElements");
                            if (dexElements != null) {
                                int len = Array.getLength(dexElements);
                                for (int i = 0; i < len; i++) {
                                    Object el = Array.get(dexElements, i);
                                    if (el == null) continue;
                                    DexFile df = null;
                                    try {
                                        Object dfo = getField(el, "dexFile");
                                        if (dfo instanceof DexFile) df = (DexFile) dfo;
                                    } catch (Throwable ignored) {}
                                    if (df == null) {
                                        try {
                                            Object path = getField(el, "path");
                                            if (path instanceof File) {
                                                File f = (File) path;
                                                if (f.isFile() && f.getName().endsWith(".dex")) {
                                                    try { df = DexFile.loadDex(f.getAbsolutePath(), null, 0); } catch (Throwable ignored) {}
                                                }
                                            }
                                        } catch (Throwable ignored) {}
                                    }
                                    if (df != null) addDexEntries(df, out);
                                }
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                try { cur = cur.getParent(); } catch (Throwable t) { break; }
            }
        } catch (Throwable t) {
            Log.w(TAG, "collectFromClassLoader err: " + t.getMessage());
        }
    }

    private static void addDexEntries(DexFile df, Set<String> out) {
        try {
            Enumeration<String> e = df.entries();
            while (e.hasMoreElements()) {
                String n = e.nextElement();
                if (n != null) out.add(n);
            }
        } catch (Throwable ignored) {}
    }

    private static Object getField(Object obj, String name) {
        Class<?> c = obj.getClass();
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static List<File> getOutputDirs(Application app, String pkg) {
        List<File> dirs = new ArrayList<>();
        // Host-visible shared locations (MainActivity checks these)
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "localhost/Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "MT2/Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "MT2/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "Download/Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "Documents/Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(Environment.getExternalStorageDirectory(), "Download")); } catch (Throwable ignored) {}
        // VM app dirs
        try { File ext = app.getExternalFilesDir(null); if (ext != null) dirs.add(new File(ext, "Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { File ext = app.getExternalFilesDir(null); if (ext != null) dirs.add(new File(ext, "Pairip")); } catch (Throwable ignored) {}
        try { dirs.add(new File(app.getFilesDir(), "Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(new File(app.getFilesDir(), "Pairip")); } catch (Throwable ignored) {}
        try { dirs.add(new File(app.getCacheDir(), "Pairip/" + pkg)); } catch (Throwable ignored) {}
        try { dirs.add(app.getExternalCacheDir() != null ? new File(app.getExternalCacheDir(), "Pairip/" + pkg) : null); } catch (Throwable ignored) {}
        // Try common BlackBox virtual external paths
        try {
            File ext = app.getExternalFilesDir(null);
            if (ext != null) {
                // .../Android/data/<virtualpkg>/files -> try to reach /sdcard-like via parents
                File p = ext;
                for (int i=0;i<5 && p!=null;i++) {
                    dirs.add(new File(p, "Pairip/" + pkg));
                    p = p.getParentFile();
                }
            }
        } catch (Throwable ignored) {}

        List<File> r = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (File d : dirs) {
            if (d == null) continue;
            try {
                String p = d.getAbsolutePath();
                if (seen.add(p)) r.add(d);
            } catch (Throwable ignored) {}
        }
        if (r.isEmpty()) r.add(new File("/sdcard/localhost/Pairip/" + pkg));
        return r;
    }

    private static void ensureDirs(List<File> dirs) {
        for (File d : dirs) {
            try { if (!d.exists()) d.mkdirs(); } catch (Throwable ignored) {}
        }
    }

    private static void writeStatus(List<File> dirs, String pkg, String state, int progress, int processed, int total, int foundClasses, int foundFields, String message, String currentClass) {
        try {
            JSONObject s = new JSONObject();
            s.put("package", pkg);
            s.put("state", state);
            s.put("progress", progress);
            s.put("processedEntries", processed);
            s.put("totalEntries", total);
            s.put("foundClasses", foundClasses);
            s.put("foundFields", foundFields);
            s.put("message", message == null ? "" : message);
            s.put("currentClass", currentClass == null ? "" : currentClass);
            saveJson(dirs, "pairip_status.json", s);
        } catch (Throwable t) {
            Log.e(TAG, "status write err", t);
        }
    }

    private static synchronized void saveJson(List<File> dirs, String name, JSONObject json) {
        byte[] data;
        try { data = json.toString(2).getBytes(StandardCharsets.UTF_8); }
        catch (Throwable e) { try { data = json.toString().getBytes(StandardCharsets.UTF_8); } catch (Throwable e2){ return; } }
        // also save as pairip.json for compatibility when writing dump
        boolean isDump = "pairip_dump.json".equals(name);
        for (File d : dirs) {
            try {
                if (d == null) continue;
                // skip writing dump into plain /sdcard/Download root with same name as status? keep dump there too is fine
                if (!d.exists()) d.mkdirs();
                writeOne(d, name, data);
                if (isDump) writeOne(d, "pairip.json", data);
            } catch (Throwable ignored) {}
        }
    }

    private static void writeOne(File d, String name, byte[] data) {
        try {
            File f = new File(d, name);
            File tmp = new File(d, name + ".tmp");
            try (FileOutputStream fos = new FileOutputStream(tmp, false)) {
                fos.write(data);
                fos.flush();
            }
            if (!tmp.renameTo(f)) {
                try (FileOutputStream fos = new FileOutputStream(f, false)) { fos.write(data); }
                try { tmp.delete(); } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
    }

    private static int calcProgress(int processed, int total) {
        if (total <= 0) return 1;
        if (processed >= total) return 99;
        return Math.max(1, Math.min(99, (int) ((processed * 98L) / total) + 1));
    }

    private static boolean shouldWriteProgress(int processed, int total, boolean foundMatch) {
        return foundMatch || processed == 1 || processed == total || processed % 10 == 0;
    }

    private static void waitForPairipReadiness(Application app, String pkg, List<File> outDirs) {
        // Wait for PairIP/libpairipcore to load and decrypt runtime metadata.
        long start = System.currentTimeMillis();
        long maxWait = 90000L; // up to 90s initial readiness wait (some apps init slowly in VM)
        boolean seenCore = false;
        int tick = 0;
        while (System.currentTimeMillis() - start < maxWait) {
            tick++;
            boolean hasPairipClass = false;
            boolean hasCoreLib = false;
            try {
                ClassLoader cl = app.getClassLoader();
                String[] markers = new String[]{
                        "com.pairip.VM", "com.pairip.application.Application",
                        "com.pairip.licensecheck.LicenseActivity",
                        "com.pairip.SignatureCheck", "com.pairip.VMRunner",
                        "com.pairip.InitContextProvider"
                };
                for (String m : markers) {
                    try { if (Class.forName(m, false, cl) != null) { hasPairipClass = true; break; } } catch (Throwable ignored) {}
                }
            } catch (Throwable ignored) {}
            try { hasCoreLib = isLibPairipCoreLoaded(); } catch (Throwable ignored) {}
            if (hasCoreLib) seenCore = true;

            // Gentle nudge: try to touch PairIP marker classes (no-init) and trigger classloader resolution
            if (tick % 3 == 0) {
                try {
                    ClassLoader cl = app.getClassLoader();
                    String[] touch = new String[]{"com.pairip.VM", "com.pairip.VMRunner", "com.pairip.application.Application"};
                    for (String m : touch) { try { Class.forName(m, false, cl); } catch (Throwable ignored) {} }
                } catch (Throwable ignored) {}
            }

            String msg = "Waiting for PairIP runtime init...";
            if (hasPairipClass && (hasCoreLib || seenCore)) msg = "PairIP runtime active, waiting for decrypted values...";
            else if (hasPairipClass) msg = "PairIP detected, waiting for libpairipcore...";
            else if (hasCoreLib) msg = "libpairipcore loaded, waiting for PairIP init...";
            else msg = "Waiting for app/PairIP to initialize in VM...";

            try {
                int p = 1 + (int)Math.min(15, ((System.currentTimeMillis() - start) * 15L / maxWait));
                writeStatus(outDirs, pkg, "running", p, 0, 0, 0, 0, msg, "");
            } catch (Throwable ignored) {}

            // Once we see strong signs, give extra settle time for decrypted fields then proceed
            if (hasPairipClass && (hasCoreLib || seenCore)) {
                try { Thread.sleep(5000L); } catch (InterruptedException ignored) {}
                return;
            }
            if (hasCoreLib && System.currentTimeMillis() - start > 10000) {
                try { Thread.sleep(4000L); } catch (InterruptedException ignored) {}
                return;
            }
            try { Thread.sleep(1500L); } catch (InterruptedException ignored) { return; }
        }
        // proceed anyway; continuous rescans will catch late values
        try { writeStatus(outDirs, pkg, "running", 8, 0, 0, 0, 0, "Starting runtime scan (no PairIP markers yet)...", ""); } catch (Throwable ignored) {}
    }

    private static boolean isLibPairipCoreLoaded() {
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader("/proc/self/maps"));
            String line;
            while ((line = br.readLine()) != null) {
                if (line.contains("libpairipcore")) return true;
                if (line.contains("pairip") && line.contains(".so")) return true;
            }
        } catch (Throwable ignored) {
        } finally {
            try { if (br != null) br.close(); } catch (Throwable ignored) {}
        }
        return false;
    }
}
