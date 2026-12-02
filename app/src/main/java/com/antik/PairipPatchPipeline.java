package com.antik;

import android.content.Context;
import android.content.SharedPreferences;
import com.antik.DexPatcher.Translation.TranslationPatcher;
import com.antik.manifest.manifestP;
import com.antik.utils.deleteDir;
import com.antik.utils.loading;
import com.exploitdev.sign.ApkSigning;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import com.reandroid.arsc.chunk.TypeBlock;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;

import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.DexFile;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;

/* JADX INFO: loaded from: classes3.dex */
public final class PairipPatchPipeline {

    public interface ProgressCallback {
        void onProgress(int i, String str);
    }

    private PairipPatchPipeline() {
    }

    public static File patchInstalledPackage(Context context, String packageName, String sourceApkPath, String[] splitApkPaths, File dumpJsonFile, File outputDir, final ProgressCallback callback) throws Exception {
        ApkModule module;
        if (sourceApkPath == null || sourceApkPath.trim().isEmpty()) {
            throw new IOException("Original APK path not found for " + packageName);
        }
        if (dumpJsonFile == null || !dumpJsonFile.isFile()) {
            throw new IOException("Dump JSON not found: " + (dumpJsonFile == null ? "null" : dumpJsonFile.getAbsolutePath()));
        }
        validateDumpCompleteness(dumpJsonFile, callback);
        if (outputDir != null && !outputDir.exists() && !outputDir.mkdirs()) {
            throw new IOException("Unable to create output directory: " + outputDir.getAbsolutePath());
        }
        // Save the dump JSON alongside the patched APK for reuse/inspection
        try {
            if (outputDir != null && dumpJsonFile != null && dumpJsonFile.isFile()) {
                copyFileTo(dumpJsonFile, new File(outputDir, "pairip_dump.json"));
                copyFileTo(dumpJsonFile, new File(outputDir, "pairip.json"));
            }
        } catch (Throwable ignored) {
        }
        File tempDir = null;
        try {
            report(callback, 5, "Preparing source APK...");
            try {
                SharedPreferences sharedPreferences = context.getSharedPreferences(TypeBlock.NAME_config, 0);
                boolean z = sharedPreferences.getBoolean("nativePatch", true);
                if (new File("/storage/emulated/0/Pairip/nativePatch.enable").exists()) {
                    z = true;
                }
                if (new File("/storage/emulated/0/Pairip/nativePatch.disable").exists()) {
                    z = false;
                }
                TranslationPatcher.NATIVE_PATCH = z;
                boolean z2 = sharedPreferences.getBoolean("signApk", true);
                if (new File("/storage/emulated/0/Pairip/signApk.disable").exists()) {
                    z2 = false;
                }
                TranslationPatcher.SIGN_APK = z2;
            } catch (Throwable unused) {
                TranslationPatcher.NATIVE_PATCH = true;
                TranslationPatcher.SIGN_APK = true;
            }
            File sourceApk = new File(sourceApkPath);
            if (splitApkPaths == null || splitApkPaths.length <= 0) {
                report(callback, 30, "Loading base APK...");
                module = ApkModule.loadApkFile(sourceApk);
            } else {
                report(callback, 15, "Collecting installed split APKs...");
                tempDir = createTempDir(context, "pairip_merge");
                copyAsModuleEntry(sourceApk, tempDir, "base.apk");
                for (String splitApkPath : splitApkPaths) {
                    if (splitApkPath != null && !splitApkPath.trim().isEmpty()) {
                        copyAsModuleEntry(new File(splitApkPath), tempDir, null);
                    }
                }
                report(callback, 30, "Merging split APKs...");
                ApkBundle bundle = new ApkBundle();
                bundle.loadApkDirectory(tempDir);
                module = bundle.mergeModules();
            }

            // Serial order as requested: 1) DEX patching  2) Native patching  3) XML/manifest patching  4) Signing
            report(callback, 40, "1/4 DEX patching (translation & restore)...");
            TranslationPatcher.patchDex(module, dumpJsonFile);

            report(callback, 52, "1b/4 Injecting VMRunner decrypt-dump instrumentation...");
            try {
                int inj = injectVmRunnerDump(module, context);
                report(callback, 54, inj > 0 ? "1b/4 VMRunner dump instrumentation injected" : "1b/4 VMRunner dump instrumentation skipped");
            } catch (Throwable th) {
                report(callback, 54, "1b/4 VMRunner dump instrumentation warning: " + th.getMessage());
            }

            report(callback, 55, "2/4 Native (.so) patching...");
            if (TranslationPatcher.NATIVE_PATCH) {
                try {
                    int n = com.repairipplus.core.NativeApkPatcher.bypassPairip(module, context);
                    report(callback, 62, "2/4 Native patching done (" + n + " lib(s) modified)");
                } catch (Throwable th) {
                    report(callback, 62, "2/4 Native patching warning: " + th.getMessage());
                }
            } else {
                report(callback, 62, "2/4 Native patching skipped");
            }

            report(callback, 68, "3/4 XML/Manifest patching...");
            manifestP.patch(module);

            File outputFile = new File(outputDir, packageName + "_patched.apk");
            if (outputFile.exists() && !outputFile.delete()) {
                throw new IOException("Unable to replace existing output: " + outputFile.getAbsolutePath());
            }
            report(callback, 75, "Building patched APK...");
            loading.progress(module, outputFile, new loading.ProgressListener() { // from class: com.antik.PairipPatchPipeline$$ExternalSyntheticLambda0
                @Override // com.antik.utils.loading.ProgressListener
                public final void onProgress(int i) {
                    PairipPatchPipeline.lambda$patchInstalledPackage$0(callback, i);
                }
            });

            if (TranslationPatcher.SIGN_APK) {
                report(callback, 92, "4/4 Signing APK...");
                try {
                    File file = new File(context.getCacheDir(), "repairip-signing.p12");
                    InputStream inputStreamOpen = context.getAssets().open("repairip-signing.p12");
                    FileOutputStream fileOutputStream = new FileOutputStream(file);
                    byte[] bArr = new byte[8192];
                    while (true) {
                        int i = inputStreamOpen.read(bArr);
                        if (i == -1) {
                            break;
                        }
                        fileOutputStream.write(bArr, 0, i);
                    }
                    inputStreamOpen.close();
                    fileOutputStream.close();
                    ApkSigning.KEYSTORE = file;
                    ApkSigning.sign(outputFile, outputFile, 21);
                    report(callback, 98, "4/4 APK signed");
                } catch (Throwable th) {
                    report(callback, 98, "4/4 Signing skipped: " + th.getMessage());
                }
            } else {
                report(callback, 98, "4/4 Signing skipped");
            }
            report(callback, 100, "Patched APK ready");
            return outputFile;
        } finally {
            if (tempDir != null) {
                deleteDir.del_dir(tempDir);
            }
        }
    }

    static /* synthetic */ void lambda$patchInstalledPackage$0(ProgressCallback callback, int progress) {
        int mapped = Math.round((progress * 25.0f) / 100.0f) + 75;
        report(callback, Math.min(mapped, 100), "Building patched APK... " + progress + "%");
    }

    private static void report(ProgressCallback callback, int progress, String message) {
        if (callback != null) {
            callback.onProgress(progress, message);
        }
    }


    private static void copyFileTo(File src, File dst) throws IOException {
        if (src == null || !src.isFile() || dst == null) return;
        File parent = dst.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();
        try (FileInputStream input = new FileInputStream(src);
             FileOutputStream output = new FileOutputStream(dst)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        }
    }

    private static File createTempDir(Context context, String prefix) throws IOException {
        File parent = context.getCacheDir();
        File dir = new File(parent, prefix + "_" + System.currentTimeMillis());
        if (!dir.mkdirs()) {
            throw new IOException("Unable to create temp directory: " + dir.getAbsolutePath());
        }
        return dir;
    }

    private static void copyAsModuleEntry(File source, File directory, String forcedName) throws IOException {
        if (!source.isFile()) {
            throw new IOException("Missing split APK: " + source.getAbsolutePath());
        }
        String fileName = forcedName != null ? forcedName : source.getName();
        File target = new File(directory, uniqueName(directory, fileName));
        FileInputStream input = new FileInputStream(source);
        try {
            FileOutputStream output = new FileOutputStream(target);
            try {
                byte[] buffer = new byte[8192];
                while (true) {
                    int read = input.read(buffer);
                    if (read != -1) {
                        output.write(buffer, 0, read);
                    } else {
                        output.close();
                        input.close();
                        return;
                    }
                }
            } finally {
            }
        } catch (Throwable th) {
            try {
                input.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    private static String uniqueName(File directory, String fileName) {
        File target = new File(directory, fileName);
        if (!target.exists()) {
            return fileName;
        }
        int dot = fileName.lastIndexOf(46);
        String base = dot >= 0 ? fileName.substring(0, dot) : fileName;
        String ext = dot >= 0 ? fileName.substring(dot) : "";
        int index = 1;
        while (true) {
            String candidate = base + "_" + index + ext;
            if (!new File(directory, candidate).exists()) {
                return candidate;
            }
            index++;
        }
    }

    /**
     * Inject instrumented VMRunner that dumps decrypted VM bytecode to /sdcard/MT2/<pkg>/vm_dump/<name>.dec
     * and can load pre-decrypted .dec files for offline replay. This helps capture VM programs when
     * KeyImport/keystore key is present.
     */
    private static int injectVmRunnerDump(ApkModule module, Context context) throws Exception {
        byte[] dumpDex = null;
        // try assets first
        try (InputStream is = context != null ? context.getAssets().open("vmrunner_dump.dex") : null) {
            if (is != null) dumpDex = readAllBytes(is);
        } catch (Throwable ignored) {}
        // classpath fallback
        if (dumpDex == null) {
            try (InputStream is = PairipPatchPipeline.class.getResourceAsStream("/vmrunner_dump.dex")) {
                if (is != null) dumpDex = readAllBytes(is);
            } catch (Throwable ignored) {}
        }
        if (dumpDex == null) return 0;

        File tmp = File.createTempFile("vmrunner_dump", ".dex");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) { fos.write(dumpDex); }
            DexFile replDex = DexFileFactory.loadDexFile(tmp, Opcodes.getDefault());
            Map<String, ClassDef> repl = new HashMap<>();
            for (ClassDef c : replDex.getClasses()) repl.put(c.getType(), c);
            if (repl.isEmpty()) return 0;

            List<String> dexNames = new ArrayList<>();
            for (InputSource s : module.getInputSources()) {
                if (s.getName() != null && s.getName().endsWith(".dex")) dexNames.add(s.getName());
            }
            int replaced = 0;
            boolean injected = false;
            for (String dn : dexNames) {
                InputSource s = module.getInputSource(dn);
                if (s == null) continue;
                byte[] db = readAllBytes(s.openStream());
                File td = File.createTempFile("patch", ".dex");
                try {
                    try (FileOutputStream fos = new FileOutputStream(td)) { fos.write(db); }
                    DexFile df = DexFileFactory.loadDexFile(td, Opcodes.getDefault());
                    boolean changed = false;
                    DexPool pool = new DexPool(Opcodes.getDefault());
                    for (ClassDef c : df.getClasses()) {
                        ClassDef r = repl.get(c.getType());
                        if (r != null) { pool.internClass(r); replaced++; changed = true; injected = true; }
                        else { pool.internClass(c); }
                    }
                    if (changed) {
                        MemoryDataStore out = new MemoryDataStore();
                        pool.writeTo(out);
                        module.add(new ByteInputSource(out.getData(), dn));
                    }
                } finally { td.delete(); }
            }
            // If VMRunner wasn't present, add to first dex
            if (!injected && !dexNames.isEmpty()) {
                String dn = dexNames.get(0);
                InputSource s = module.getInputSource(dn);
                if (s != null) {
                    byte[] db = readAllBytes(s.openStream());
                    File td = File.createTempFile("patch", ".dex");
                    try {
                        try (FileOutputStream fos = new FileOutputStream(td)) { fos.write(db); }
                        DexFile df = DexFileFactory.loadDexFile(td, Opcodes.getDefault());
                        DexPool pool = new DexPool(Opcodes.getDefault());
                        for (ClassDef c : df.getClasses()) pool.internClass(c);
                        for (ClassDef c : repl.values()) { pool.internClass(c); replaced++; }
                        MemoryDataStore out = new MemoryDataStore();
                        pool.writeTo(out);
                        module.add(new ByteInputSource(out.getData(), dn));
                    } finally { td.delete(); }
                }
            }
            return replaced;
        } finally { tmp.delete(); }
    }

    private static byte[] readAllBytes(InputStream is) throws IOException {
        if (is == null) return null;
        try (InputStream in = is) {
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) bos.write(buf, 0, r);
            return bos.toByteArray();
        }
    }

    /**
     * Guard against partial/bad dumps causing "patched" but broken APKs.
     * Heuristic: parseable JSON object, minimum entry count, and PairIP markers.
     * Throws IOException when dump is clearly incomplete.
     */
    private static void validateDumpCompleteness(File dumpJsonFile, ProgressCallback callback) throws IOException {
        long len = dumpJsonFile.length();
        if (len < 64) {
            throw new IOException("Dump JSON too small (" + len + " bytes). Scan incomplete - refusing to patch: " + dumpJsonFile.getAbsolutePath());
        }
        String text;
        try (FileInputStream in = new FileInputStream(dumpJsonFile)) {
            byte[] buf = new byte[(int) Math.min(len, 8L * 1024 * 1024)];
            int off = 0;
            while (off < buf.length) {
                int r = in.read(buf, off, buf.length - off);
                if (r == -1) break;
                off += r;
            }
            text = new String(buf, 0, off, java.nio.charset.StandardCharsets.UTF_8);
        }
        org.json.JSONObject json;
        try {
            json = new org.json.JSONObject(text);
        } catch (Throwable t) {
            throw new IOException("Dump JSON is not valid JSON/object. Scan may be incomplete: " + t.getMessage(), t instanceof Exception ? (Exception) t : new Exception(t));
        }
        int entries = json.length();
        boolean hasPairipMarker = json.has("com.pairip.VMRunner") || json.has("com.pairip.StartupLauncher")
                || json.has("com.pairip.SignatureCheck") || json.has("com.pairip.application.Application");
        report(callback, 3, "Dump check: " + entries + " classes, " + len + " bytes" + (hasPairipMarker ? ", PairIP markers OK" : ", no PairIP marker"));

        // Hard fail for obviously partial dumps (Dashreels 53KB/170 entries case caused broken patch)
        if (entries < 50) {
            throw new IOException("Dump has only " + entries + " entries - looks partial/incomplete. Refusing to patch. Re-run dump until scan completes.");
        }
        if (!hasPairipMarker) {
            report(callback, 3, "WARNING: Dump missing common PairIP markers; patch may be incomplete.");
        }
        // Soft warning for small dumps; still allow but be explicit
        if (entries < 200 || len < 50 * 1024) {
            report(callback, 3, "WARNING: Dump looks small (" + entries + " entries, " + len + " bytes). Verify scan completed before trusting patch.");
        }
    }
}
