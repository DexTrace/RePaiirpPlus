package com.repairipplus.core;

import com.antik.ui.Ansi;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;
import com.repairipplus.nativebridge.NativePatcher;

import static com.antik.ui.Ansi.*;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * C++/JNI-backed native (.so) patcher for PairIP.
 * Replaces legacy Java librarySurgery implementation.
 */
public final class NativeApkPatcher {
    private NativeApkPatcher() {}

    public static int bypassPairip(ApkModule module) {
        return bypassPairip(module, null);
    }

    /**
     * Native patch. For PairIP core libs we prefer installing a safe ABI-matched stub
     * (JNI_OnLoad + executeVM returning NULL) and KEEPING the lib in place to avoid
     * UnsatisfiedLinkError / dlopen crashes. We never blindly remove libpairipcore.
     */
    public static int bypassPairip(ApkModule module, android.content.Context context) {
        if (module == null) return 0;
        System.out.println(c(BMAGENTA,"[NATIVE/C++] ") + c(WHITE,"Starting native patching (libnativepatcher)..."));

        // collect .so entries
        List<String> names = new ArrayList<>();
        for (InputSource s : module.getInputSources()) {
            String n = s.getName();
            if (n != null && n.startsWith("lib/") && n.endsWith(".so")) names.add(n);
        }
        if (names.isEmpty()) {
            System.out.println(c(BYELLOW,"[NATIVE/C++] ") + c(WHITE,"No native libraries found"));
            return 0;
        }

        int modified = 0;
        boolean vmInvokeSitesRemain = moduleHasVmInvokeSites(module);
        if (vmInvokeSitesRemain) {
            System.out.println(c(BYELLOW,"[NATIVE/C++] ") + c(WHITE,"VMRunner.invoke/StartupLauncher sites still present in DEX - libpairipcore deletion will be skipped to avoid runtime crash."));
        }

        for (String name : names) {
            try {
                InputSource src = module.getInputSource(name);
                if (src == null) continue;
                byte[] data = readAll(src);
                if (data == null || data.length < 4) continue;

                boolean isProtName = isProtectionLibName(name);
                boolean hadMarker = containsPairipMarker(data);

                // For PairIP core lib: delete from output only when no VM invoke sites remain.
                if (isProtName || name.toLowerCase(Locale.ROOT).contains("libpairipcore")) {
                    if (vmInvokeSitesRemain) {
                        System.out.println(c(BYELLOW,"[NATIVE/C++] ") + c(WHITE,"Keeping " + c(BCYAN,name) + " because VM invoke sites remain; defanging markers instead of deleting."));
                        byte[] patched = ElfNeuter.defangPairipReferences(data);
                        if (!bytesEqual(data, patched)) {
                            module.add(new ByteInputSource(patched, name));
                            modified++;
                            System.out.println(c(BGREEN,"[NATIVE/C++] ") + c(WHITE,"Defanged protection lib " + c(BCYAN,name)));
                        } else {
                            System.out.println(c(BYELLOW,"[NATIVE/C++] ") + c(WHITE,"No safe defang changes for " + c(BCYAN,name) + "; keeping original."));
                        }
                    } else {
                        removeEntry(module, name);
                        modified++;
                        System.out.println(c(BGREEN,"[NATIVE/C++] ") + c(WHITE,"Deleted protection lib " + c(BCYAN,name)));
                    }
                    continue;
                }

                // Prefer C++ JNI patcher when available (in-app / host native). Otherwise use Java patching.
                byte[] patched = data;
                int changes = -1;
                boolean usedJni = false;
                File tmp = File.createTempFile("np_", ".so");
                try {
                    try (FileOutputStream fos = new FileOutputStream(tmp)) { fos.write(data); }
                    try {
                        changes = NativePatcher.advancedPairipPatchInFile(tmp.getAbsolutePath());
                        byte[] p2 = readFile(tmp);
                        if (p2 != null) patched = p2;
                        usedJni = true;
                    } catch (Throwable t) {
                        // JNI not available on desktop CLI -> real Java-side patch: remove dependency/calls, defang refs
                        if (hadMarker) {
                            patched = ElfNeuter.defangPairipReferences(data);
                        } else {
                            patched = data;
                        }
                        changes = bytesEqual(data, patched) ? 0 : 1;
                        if (hadMarker) {
                            System.out.println(c(BYELLOW,"[NATIVE/C++] ") + c(WHITE,"JNI unavailable, applied Java ELF patch for " + c(BCYAN,name)));
                        }
                    }
                } finally {
                    //noinspection ResultOfMethodCallIgnored
                    tmp.delete();
                }

                if (changes > 0 || !bytesEqual(data, patched)) {
                    module.add(new ByteInputSource(patched, name));
                    modified++;
                    System.out.println(c(BGREEN,"[NATIVE/C++] ") + c(WHITE,"Patched " + c(BCYAN,name) + " (changes=" + changes + (usedJni ? ",jni" : ",java") + ")"));
                } else if (hadMarker) {
                    System.out.println(c(BYELLOW,"[NATIVE/C++] ") + c(WHITE,"PairIP markers found in " + c(BCYAN,name) + " but no changes applied"));
                }
            } catch (Throwable e) {
                System.out.println(c(BRED,"[NATIVE/C++] ") + c(WHITE,"Error patching " + name + ": " + e.getMessage()));
            }
        }

        System.out.println(c(BMAGENTA,"[NATIVE/C++] ") + c(WHITE,"Native patching complete. modified=" + c(BGREEN,String.valueOf(modified))));
        return modified;
    }

    private static boolean isProtectionLibName(String entryName) {
        if (entryName == null) return false;
        String lower = entryName.toLowerCase(Locale.ROOT);
        String base = lower;
        int slash = base.lastIndexOf('/');
        if (slash >= 0) base = base.substring(slash + 1);
        return base.contains("pairipcore") || base.contains("pairip_core") || base.equals("libpairip.so")
                || (base.startsWith("libpairip") && base.endsWith(".so"));
    }

    private static boolean containsPairipMarker(byte[] data) {
        if (data == null) return false;
        String[] toks = {
                "pairipcore", "libpairipcore.so", "libpairip",
                "com/pairip", "Lcom/pairip/",
                "ExecuteProgram", "executeProgram",
                "licensecheck", "LicenseCheck",
                "Pairip", "PAIRIP"
        };
        for (String t : toks) {
            if (indexOf(data, t.getBytes(java.nio.charset.StandardCharsets.US_ASCII)) >= 0) return true;
        }
        return false;
    }

    private static int indexOf(byte[] data, byte[] pat) {
        if (pat.length == 0 || data.length < pat.length) return -1;
        outer: for (int i = 0; i <= data.length - pat.length; i++) {
            for (int j = 0; j < pat.length; j++) if (data[i+j] != pat[j]) continue outer;
            return i;
        }
        return -1;
    }

    private static byte[] readAll(InputSource src) {
        try (InputStream in = src.openStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            return out.toByteArray();
        } catch (Exception e) { return null; }
    }

    private static byte[] readFile(File f) {
        try (InputStream in = new java.io.FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384]; int len;
            while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            return out.toByteArray();
        } catch (Exception e) { return null; }
    }

    private static boolean bytesEqual(byte[] a, byte[] b) {
        if (a == b) return true; if (a == null || b == null || a.length != b.length) return false;
        for (int i = 0; i < a.length; i++) if (a[i] != b[i]) return false; return true;
    }

    private static void removeEntry(ApkModule module, String name) {
        if (module == null || name == null) return;
        try {
            // ARSCLib V1.3.x
            java.lang.reflect.Method m = module.getClass().getMethod("removeInputSource", String.class);
            m.invoke(module, name);
            return;
        } catch (Throwable ignored) {}
        try {
            com.reandroid.archive.ZipEntryMap map = module.getZipEntryMap();
            if (map != null) map.remove(name);
            return;
        } catch (Throwable ignored) {}
        try {
            InputSource src = module.getInputSource(name);
            if (src != null) {
                com.reandroid.archive.ZipEntryMap map = module.getZipEntryMap();
                if (map != null) map.remove(src);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Detect whether DEX still contains VMRunner/StartupLauncher invoke sites.
     * If true, deleting libpairipcore.so will crash at runtime.
     */
    private static boolean moduleHasVmInvokeSites(ApkModule module) {
        if (module == null) return false;
        byte[] vmRunner = "Lcom/pairip/VMRunner;".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] invoke = "invoke".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] execVm = "executeVM".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] startup = "Lcom/pairip/StartupLauncher;".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        try {
            for (InputSource s : module.getInputSources()) {
                String n = s.getName();
                if (n == null || !n.endsWith(".dex")) continue;
                byte[] dex = readAll(s);
                if (dex == null || dex.length < 0x70) continue;
                boolean hasRunner = indexOf(dex, vmRunner) >= 0;
                boolean hasStartup = indexOf(dex, startup) >= 0;
                if (hasRunner && (indexOf(dex, invoke) >= 0 || indexOf(dex, execVm) >= 0)) return true;
                if (hasStartup) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static byte[] loadPairipStub(android.content.Context context, String libEntryName) {
        try {
            String abi = "arm64-v8a";
            if (libEntryName != null) {
                String n = libEntryName.toLowerCase(Locale.ROOT);
                if (n.contains("arm64-v8a")) abi = "arm64-v8a";
                else if (n.contains("armeabi-v7a")) abi = "armeabi-v7a";
                else if (n.contains("/x86_64/")) abi = "x86_64";
                else if (n.contains("/x86/")) abi = "x86";
            }
            String[] candidates = new String[]{
                    "pairip_stubs/" + abi + "/libpairipcore.so",
                    "libpairipcore_stub_" + abi + ".so"
            };
            android.content.Context ctx = context;
            if (ctx == null) {
                try {
                    Class<?> bb = Class.forName("top.niunaijun.blackbox.BlackBoxCore");
                    Object inst = bb.getMethod("get").invoke(null);
                    if (inst instanceof android.content.Context) ctx = (android.content.Context) inst;
                } catch (Throwable ignored) {}
            }
            if (ctx != null) {
                for (String c : candidates) {
                    try (InputStream is = ctx.getAssets().open(c)) {
                        return readAllStream(is);
                    } catch (Throwable ignored) {}
                }
            }
            // classpath fallback (CLI)
            for (String c : candidates) {
                try (InputStream is = NativeApkPatcher.class.getClassLoader().getResourceAsStream(c)) {
                    if (is != null) return readAllStream(is);
                } catch (Throwable ignored) {}
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static byte[] readAllStream(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16384]; int len;
        while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
        return out.toByteArray();
    }

    private static void removeAllProtectionLibs(ApkModule module) {
        try {
            List<String> names = new ArrayList<>();
            for (InputSource s : module.getInputSources()) {
                String n = s.getName();
                if (n != null && n.endsWith(".so")) {
                    String ln = n.toLowerCase(Locale.ROOT);
                    if (ln.contains("pairipcore") || isProtectionLibName(n)) names.add(n);
                }
            }
            for (String n : names) removeEntry(module, n);
        } catch (Throwable ignored) {}
    }
}
