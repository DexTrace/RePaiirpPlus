package com.repairipplus.core;

import android.content.Context;
import android.util.Log;

import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import com.repairip.DexCrc32Patch.DexCrc32Patcher;
import com.repairip.DexPatch.DexPatcher;
import com.repairip.DexPatch.Translation.TranslationPatcher;
import com.repairip.ManifestPatch.ManifestPatcher;
import com.repairipplus.nativebridge.NativePatcher;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * End-to-end patch pipeline (UI -> patching):
 * - Input .apk or .apks (split archive)
 * - Merge (if needed) + ManifestPatcher
 * - Mode LOGGING: DexPatcher (inject log.dex, hook startup/checks, find junk classes) + DexCrc32Patcher, emit junk_classes.txt
 * - Mode TRANSLATE: TranslationPatcher with pairip.json -> *_translated.apk
 * - Optional native patching stage (C/C++ JNI) for lib/*.so inside built APK (extra functionality)
 */
public class PatchPipeline {
    private static final String TAG = "PatchPipeline";

    public interface ProgressCallback { void onProgress(int percent, String message); }
    public enum Mode { LOGGING, TRANSLATE }

    public static class Request {
        public File input;           // .apk or .apks
        public File translateJson;   // required for TRANSLATE
        public File outputDir;
        public Mode mode = Mode.LOGGING;
        public boolean signApk = false;   // signing hook point
        public boolean nativePatch = true;
    }

    public File run(Context ctx, Request req, ProgressCallback cb) throws Exception {
        if (req == null || req.input == null || !req.input.exists()) throw new IllegalArgumentException("Input missing");
        if (req.outputDir == null) req.outputDir = req.input.getAbsoluteFile().getParentFile();
        if (!req.outputDir.exists()) req.outputDir.mkdirs();

        report(cb, 2, "Preparing input...");
        File tempDir = new File(ctx.getCacheDir(), "work_" + System.currentTimeMillis());
        if (!tempDir.mkdirs()) throw new IllegalStateException("Cannot create temp dir");

        try {
            ApkModule module;
            File merged;
            boolean fromApks = req.input.getName().toLowerCase().endsWith(".apks") || req.input.getName().toLowerCase().endsWith(".xapk");

            if (!fromApks && req.input.getName().toLowerCase().endsWith(".apk")) {
                report(cb, 10, "Loading APK...");
                module = ApkModule.loadApkFile(req.input);
                merged = req.input;
            } else {
                report(cb, 10, "Extracting splits...");
                File extractDir = new File(tempDir, "extract");
                extractDir.mkdirs();
                extractZip(req.input, extractDir);
                report(cb, 25, "Merging modules...");
                ApkBundle bundle = new ApkBundle();
                bundle.loadApkDirectory(extractDir);
                module = bundle.mergeModules();
                report(cb, 35, "Patching manifest...");
                ManifestPatcher.patch(module);
                String base = baseName(req.input.getName());
                merged = new File(req.outputDir, base + "_merged.apk");
                report(cb, 40, "Writing merged APK...");
                module.writeApk(merged);
            }

            if (req.mode == Mode.TRANSLATE) {
                if (req.translateJson == null || !req.translateJson.exists()) throw new IllegalArgumentException("pairip.json required for TRANSLATE");
                report(cb, 55, "Applying translation patch...");
                TranslationPatcher.patch(module, req.translateJson);
                File translated = new File(req.outputDir, baseName(req.input.getName()) + "_translated.apk");
                report(cb, 80, "Building translated APK...");
                module.writeApk(translated);
                File out = req.nativePatch ? applyNativeOnApk(translated, cb) : translated;
                report(cb, 100, "Done: " + out.getName());
                return out;
            } else {
                report(cb, 50, "Applying logging DEX patch...");
                byte[] logDex = readAsset(ctx, "log.dex");
                List<String> junk = DexPatcher.patch(module, logDex);
                File patched = new File(req.outputDir, baseName(req.input.getName()) + "_patched.apk");
                report(cb, 75, "Building patched APK...");
                module.writeApk(patched);
                try { DexCrc32Patcher.patch(merged.exists() ? merged : req.input, patched); } catch (Exception e) { Log.w(TAG, "CRC patch skipped: " + e.getMessage()); }
                // write junk classes
                try {
                    File junkFile = new File(req.outputDir, "junk_classes.txt");
                    StringBuilder sb = new StringBuilder();
                    if (junk != null) for (String c : junk) { if (sb.length()>0) sb.append('\n'); sb.append(c); }
                    try (OutputStream os = new FileOutputStream(junkFile)) { os.write(sb.toString().getBytes(StandardCharsets.UTF_8)); }
                } catch (Exception ignored) {}
                File out = req.nativePatch ? applyNativeOnApk(patched, cb) : patched;
                report(cb, 100, "Done: " + out.getName());
                return out;
            }
        } finally {
            deleteRec(tempDir);
        }
    }

    private File applyNativeOnApk(File apk, ProgressCallback cb) {
        report(cb, 90, "Native patch (C/C++) on libraries...");
        File work = new File(apk.getParentFile(), apk.getName() + ".native.tmp");
        File dir = new File(apk.getParentFile(), "native_work_" + System.currentTimeMillis());
        try {
            dir.mkdirs();
            extractLibs(apk, dir);
            int total = 0;
            File libRoot = new File(dir, "lib");
            if (libRoot.exists()) {
                File[] abis = libRoot.listFiles();
                if (abis != null) for (File abi : abis) {
                    File[] sos = abi.listFiles((d,n)->n.endsWith(".so"));
                    if (sos == null) continue;
                    for (File so : sos) {
                        // Pairip-focused rules (parity) + extra token-based neutralization
                        try { total += Math.max(0, NativePatcher.patchElfStringInFile(so.getAbsolutePath(), "libpairipcore.so", "libpairipkore.so")); } catch (Throwable ignored) {}
                        try { total += Math.max(0, NativePatcher.neutralizeExportsByTokenInFile(so.getAbsolutePath(), "pairip")); } catch (Throwable ignored) {}
                    }
                }
            }
            if (total <= 0) { deleteRec(dir); return apk; }
            // rebuild apk with patched libs
            repackWithLibs(apk, dir, work);
            if (work.exists() && work.length() > 0) {
                //noinspection ResultOfMethodCallIgnored
                apk.delete();
                if (!work.renameTo(apk)) { copyFile(work, apk); work.delete(); }
            }
            Log.i(TAG, "Native patches applied: " + total);
            return apk;
        } catch (Exception e) {
            Log.w(TAG, "Native patch stage skipped: " + e.getMessage());
            return apk;
        } finally {
            deleteRec(dir);
            if (work.exists()) work.delete();
        }
    }

    private static void extractZip(File zip, File outDir) throws Exception {
        try (ZipFile zf = new ZipFile(zip)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            byte[] buf = new byte[8192];
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                File f = new File(outDir, e.getName());
                if (!f.getCanonicalPath().startsWith(outDir.getCanonicalPath())) continue;
                if (e.isDirectory()) { f.mkdirs(); continue; }
                File p = f.getParentFile(); if (p != null) p.mkdirs();
                try (InputStream is = zf.getInputStream(e); OutputStream os = new FileOutputStream(f)) {
                    int r; while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                }
            }
        }
    }
    private static void extractLibs(File apk, File outDir) throws Exception {
        try (ZipFile zf = new ZipFile(apk)) {
            Enumeration<? extends ZipEntry> en = zf.entries();
            byte[] buf = new byte[8192];
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory() || !e.getName().startsWith("lib/")) continue;
                File f = new File(outDir, e.getName());
                File p = f.getParentFile(); if (p != null) p.mkdirs();
                try (InputStream is = zf.getInputStream(e); OutputStream os = new FileOutputStream(f)) {
                    int r; while ((r = is.read(buf)) != -1) os.write(buf, 0, r);
                }
            }
        }
    }
    private static void repackWithLibs(File srcApk, File libDir, File outApk) throws Exception {
        // Repack: copy all entries, replace lib/** from libDir
        java.util.Map<String, File> repl = new java.util.HashMap<>();
        collectFiles(libDir, libDir, repl);
        byte[] buf = new byte[8192];
        try (ZipFile zf = new ZipFile(srcApk); ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outApk))) {
            java.util.Set<String> written = new java.util.HashSet<>();
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                File rep = repl.get(name);
                ZipEntry ne = new ZipEntry(name);
                if (rep != null) {
                    ne.setMethod(ZipEntry.STORED);
                    ne.setSize(rep.length()); ne.setCompressedSize(rep.length());
                    ne.setCrc(crcOf(rep));
                    zos.putNextEntry(ne);
                    try (InputStream is = new FileInputStream(rep)) { int r; while((r=is.read(buf))!=-1) zos.write(buf,0,r); }
                } else {
                    zos.putNextEntry(ne);
                    try (InputStream is = zf.getInputStream(e)) { int r; while((r=is.read(buf))!=-1) zos.write(buf,0,r); }
                }
                zos.closeEntry();
                written.add(name);
            }
            for (java.util.Map.Entry<String, File> me : repl.entrySet()) {
                if (written.contains(me.getKey())) continue;
                ZipEntry ne = new ZipEntry(me.getKey()); ne.setMethod(ZipEntry.STORED);
                ne.setSize(me.getValue().length()); ne.setCompressedSize(me.getValue().length()); ne.setCrc(crcOf(me.getValue()));
                zos.putNextEntry(ne);
                try (InputStream is = new FileInputStream(me.getValue())) { int r; while((r=is.read(buf))!=-1) zos.write(buf,0,r); }
                zos.closeEntry();
            }
        }
    }
    private static void collectFiles(File root, File cur, java.util.Map<String, File> out) {
        File[] fs = cur.listFiles(); if (fs==null) return;
        for (File f: fs){ if (f.isDirectory()) collectFiles(root,f,out); else { String rel = root.toPath().relativize(f.toPath()).toString().replace(File.separatorChar,'/'); out.put(rel,f);} }
    }
    private static long crcOf(File f) throws Exception {
        java.util.zip.CRC32 crc = new java.util.zip.CRC32(); byte[] b=new byte[8192];
        try(InputStream is=new FileInputStream(f)){int r; while((r=is.read(b))!=-1) crc.update(b,0,r);} return crc.getValue();
    }
    private static void copyFile(File a, File b) throws Exception { try(InputStream is=new FileInputStream(a); OutputStream os=new FileOutputStream(b)){ byte[] buf=new byte[8192]; int r; while((r=is.read(buf))!=-1) os.write(buf,0,r);} }
    private static byte[] readAsset(Context ctx, String name) { try(InputStream is=ctx.getAssets().open(name)){ ByteArrayOutputStream bos=new ByteArrayOutputStream(); byte[] b=new byte[8192]; int r; while((r=is.read(b))!=-1) bos.write(b,0,r); return bos.toByteArray(); }catch(Exception e){ return null; } }
    private static String baseName(String n){ int d=n.lastIndexOf('.'); return d>0?n.substring(0,d):n; }
    private static void deleteRec(File f){ if(f==null||!f.exists()) return; if(f.isDirectory()){ File[] c=f.listFiles(); if(c!=null) for(File x:c) deleteRec(x);} f.delete(); }
    private static void report(ProgressCallback cb, int p, String m){ if(cb!=null) cb.onProgress(p,m); }
}
