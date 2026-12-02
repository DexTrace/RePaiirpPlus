package com.repairipplus.core;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Root-assisted helpers (UNTESTED - requires rooted device/emulator).
 * Intended for pulling PairIP dumps from original app private storage.
 */
public final class RootUtils {
    private RootUtils() {}

    public static class CmdResult {
        public final int exit;
        public final String out;
        public final String err;
        public CmdResult(int exit, String out, String err) { this.exit = exit; this.out = out; this.err = err; }
        public boolean ok() { return exit == 0; }
    }

    public static boolean isRootAvailable() {
        try {
            CmdResult r = exec(new String[]{"su", "-c", "id"}, 8000);
            String all = (r.out + "\n" + r.err).toLowerCase();
            return r.ok() && all.contains("uid=0");
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean isAdbRootAvailable() {
        try {
            CmdResult r = exec(new String[]{"adb", "shell", "su -c id"}, 10000);
            String all = (r.out + "\n" + r.err).toLowerCase();
            if (r.ok() && all.contains("uid=0")) return true;
            // adb root case: shell already uid 0
            CmdResult id = exec(new String[]{"adb", "shell", "id"}, 10000);
            String idAll = (id.out + "\n" + id.err).toLowerCase();
            return id.ok() && idAll.contains("uid=0");
        } catch (Throwable t) {
            return false;
        }
    }

    public static CmdResult su(String command, long timeoutMs) {
        // If adb shell is already root, run directly (fast, avoids Android su syntax issues).
        try {
            CmdResult id = exec(new String[]{"adb", "shell", "id"}, 8000);
            String idAll = (id.out + "\n" + id.err).toLowerCase();
            if (id.ok() && idAll.contains("uid=0")) {
                return exec(new String[]{"adb", "shell", command}, timeoutMs);
            }
        } catch (Throwable ignored) {}
        CmdResult r = exec(new String[]{"su", "-c", command}, Math.min(timeoutMs, 8000));
        if (r.ok()) return r;
        CmdResult r2 = exec(new String[]{"adb", "shell", "su 0 " + command}, timeoutMs);
        if (r2.ok()) return r2;
        return exec(new String[]{"adb", "shell", "su -c " + shellQuote(command)}, timeoutMs);
    }

    public static File pullPairipDump(String pkg, File outDir) throws Exception {
        if (pkg == null || pkg.trim().isEmpty()) throw new IllegalArgumentException("package name required");
        if (outDir == null) outDir = new File(".");
        if (!outDir.exists() && !outDir.mkdirs()) throw new IllegalStateException("Cannot create output dir: " + outDir);

        String[] candidates = new String[]{
                "/data/data/" + pkg + "/files/pairip_dump.json",
                "/data/data/" + pkg + "/files/pairip.json",
                "/data/data/" + pkg + "/shared_prefs/pairip_dump.json",
                "/sdcard/MT2/" + pkg + "/pairip_dump.json",
                "/sdcard/MT2/" + pkg + "/pairip.json",
                "/sdcard/Android/data/" + pkg + "/files/pairip_dump.json"
        };

        File out = new File(outDir, pkg + "_pairip_dump.json");
        for (String remote : candidates) {
            // copy to /sdcard/tmp then adb pull / direct cp
            String tmp = "/sdcard/Download/.rpp_" + pkg + "_dump.json";
            CmdResult cp = su("cp '" + remote + "' '" + tmp + "' && chmod 644 '" + tmp + "'", 15000);
            if (!cp.ok()) {
                // maybe readable directly via su cat
                CmdResult cat = su("cat '" + remote + "'", 20000);
                if (cat.ok() && cat.out != null && cat.out.trim().startsWith("{")) {
                    try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(cat.out.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
                    if (out.isFile() && out.length() > 16) return out;
                }
                continue;
            }
            // try adb pull
            CmdResult pull = exec(new String[]{"adb", "pull", tmp, out.getAbsolutePath()}, 30000);
            su("rm -f '" + tmp + "'", 8000);
            if (out.isFile() && out.length() > 16) return out;
            // direct read fallback
            CmdResult cat = su("cat '" + remote + "'", 20000);
            if (cat.ok() && cat.out != null && cat.out.trim().startsWith("{")) {
                try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(cat.out.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
                if (out.isFile() && out.length() > 16) return out;
            }
        }
        throw new IllegalStateException("No PairIP dump found for " + pkg + ". Checked private data + MT2 sdcard paths. Ensure app ran and dump was written.");
    }

    public static CmdResult exec(String[] cmd, long timeoutMs) {
        Process p = null;
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(false);
            p = pb.start();
            StreamGobbler outG = new StreamGobbler(p.getInputStream());
            StreamGobbler errG = new StreamGobbler(p.getErrorStream());
            Thread t1 = new Thread(outG); t1.setDaemon(true); t1.start();
            Thread t2 = new Thread(errG); t2.setDaemon(true); t2.start();
            boolean finished = p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (!finished) { p.destroyForcibly(); return new CmdResult(-1, outG.toString(), "timeout"); }
            t1.join(1000); t2.join(1000);
            return new CmdResult(p.exitValue(), outG.toString(), errG.toString());
        } catch (Throwable t) {
            return new CmdResult(-1, "", String.valueOf(t));
        } finally {
            if (p != null) try { p.getInputStream().close(); } catch (Throwable ignored) {}
        }
    }

    private static String shellQuote(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    private static final class StreamGobbler implements Runnable {
        private final InputStream is;
        private final StringBuilder sb = new StringBuilder();
        StreamGobbler(InputStream is) { this.is = is; }
        @Override public void run() {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
                String line; while ((line = br.readLine()) != null) { if (sb.length() < 256000) sb.append(line).append('\n'); }
            } catch (Throwable ignored) {}
        }
        @Override public String toString() { return sb.toString(); }
    }
}
