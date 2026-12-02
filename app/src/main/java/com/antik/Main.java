package com.antik;

import com.antik.DexPatcher.DexPatcher;
import com.antik.DexPatcher.Translation.TranslationPatcher;
import com.antik.crc32.crc32;
import com.antik.manifest.manifestP;
import com.antik.ui.Ansi;
import com.antik.ui.banner;
import com.antik.ui.help;
import com.antik.utils.deleteDir;
import com.antik.utils.loading;
import com.antik.utils.output;
import com.exploitdev.sign.ApkSigning;
import com.reandroid.apk.ApkBundle;
import com.reandroid.apk.ApkModule;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.attribute.FileAttribute;

import static com.antik.ui.Ansi.*;

/** CLI entry (Android/JAR friendly). */
public class Main {
    public static void main(String[] args) {
        if (args == null || args.length == 0) {
            help.help();
            return;
        }
        String inputPath = null;
        String jsonPath = null;
        String outDir = null;
        boolean showHelp = false;
        boolean rootCheck = false;
        boolean rootDump = false;
        boolean rootNoLaunch = false;
        int rootDumpWait = 300;
        String rootPullPkg = null;
        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if ("-h".equals(a) || "--help".equals(a)) {
                showHelp = true;
            } else if ("--root-check".equals(a)) {
                rootCheck = true;
            } else if ("--root-dump".equals(a)) {
                rootDump = true;
            } else if ("--root-no-launch".equals(a)) {
                rootNoLaunch = true;
            } else if ("--root-wait".equals(a) && i + 1 < args.length) {
                try { rootDumpWait = Integer.parseInt(args[++i]); } catch (Throwable ignored) {}
            } else if (a.startsWith("--root-wait=")) {
                try { rootDumpWait = Integer.parseInt(a.substring("--root-wait=".length())); } catch (Throwable ignored) {}
            } else if ("--root-pull".equals(a) && i + 1 < args.length) {
                rootPullPkg = args[++i];
            } else if (a.startsWith("--root-pull=")) {
                rootPullPkg = a.substring("--root-pull=".length());
            } else if (("-i".equals(a) || "--input".equals(a)) && i + 1 < args.length) {
                inputPath = args[++i];
            } else if (("--json".equals(a) || "-t".equals(a)) && i + 1 < args.length) {
                jsonPath = args[++i];
            } else if (("-o".equals(a) || "--output".equals(a)) && i + 1 < args.length) {
                outDir = args[++i];
            } else if (a.startsWith("--json=")) {
                jsonPath = a.substring("--json=".length());
            } else if (a.startsWith("--input=")) {
                inputPath = a.substring("--input=".length());
            } else if (inputPath == null && !a.startsWith("-")) {
                inputPath = a; // convenience
            }
        }
        if (rootCheck) {
            banner.banner();
            Ansi.info("Root check (UNTESTED path)");
            boolean root = com.repairipplus.core.RootUtils.isRootAvailable();
            boolean adbRoot = com.repairipplus.core.RootUtils.isAdbRootAvailable();
            System.out.println("  su direct: " + (root ? c(BGREEN, "YES") : c(BRED, "NO")));
            System.out.println("  adb shell su: " + (adbRoot ? c(BGREEN, "YES") : c(BRED, "NO")));
            if (!root && !adbRoot) Ansi.warn("No root detected. Root dump requires rooted device/emulator.");
            if (inputPath == null && rootPullPkg == null) return;
        }
        if (rootPullPkg != null) {
            banner.banner();
            Ansi.info("Root pull (UNTESTED path) pkg=" + c(BCYAN, rootPullPkg));
            try {
                File out = new File(outDir != null ? outDir : ".");
                File pulled = com.repairipplus.core.RootUtils.pullPairipDump(rootPullPkg, out);
                Ansi.ok("Dump pulled: " + c(BGREEN, pulled.getAbsolutePath()) + " (" + pulled.length() + " bytes)");
                if (inputPath == null) return;
                if (jsonPath == null) jsonPath = pulled.getAbsolutePath();
            } catch (Throwable t) {
                Ansi.err("Root pull failed: " + t.getMessage());
                if (inputPath == null) return;
            }
        }
        if (rootDump) {
            banner.banner();
            if (inputPath == null) { Ansi.err("--root-dump requires -i <apk/apks>"); return; }
            try { runRootDump(new File(inputPath), outDir, rootDumpWait, rootNoLaunch); }
            catch (Throwable t) { Ansi.err("Root dump failed: " + t.getMessage()); t.printStackTrace(); }
            return;
        }
        if (showHelp || inputPath == null) {
            help.help();
            return;
        }

        File input = new File(inputPath);
        if (!input.exists()) {
            banner.banner();
            Ansi.err("Input file not found: " + inputPath);
            return;
        }
        File jsonFile = jsonPath != null ? new File(jsonPath) : null;
        if (jsonPath != null && (jsonFile == null || !jsonFile.exists())) {
            banner.banner();
            Ansi.err("JSON file not found: " + jsonPath);
            return;
        }
        if (jsonFile != null) {
            try { validateDumpCompleteness(jsonFile); }
            catch (Exception e) { banner.banner(); Ansi.err(e.getMessage()); return; }
        }

        banner.banner();
        Ansi.info("Input : " + c(BCYAN, input.getAbsolutePath()));
        if (jsonFile != null) Ansi.info("JSON  : " + c(BCYAN, jsonFile.getAbsolutePath()));
        System.out.println();

        File tempDir = null;
        try {
            ApkModule module;
            File baseApk = input;

            boolean isBundle = inputPath.endsWith(".apks") || inputPath.endsWith(".xapk") || inputPath.endsWith(".apkm") || input.isDirectory();
            if (!isBundle) {
                Ansi.step("LOAD", "Loading APK...");
                module = ApkModule.loadApkFile(input);
                Ansi.ok("APK loaded");
            } else {
                tempDir = Files.createTempDirectory("rpp_merge", new FileAttribute[0]).toFile();
                Ansi.step("MERGE", "Extracting split bundle...");
                AntikUtils.ex_apks(input, tempDir);
                Ansi.step("MERGE", "Merging modules...");
                ApkBundle bundle = new ApkBundle();
                bundle.loadApkDirectory(tempDir);
                module = bundle.mergeModules();
                String name = input.getName();
                int dot = name.lastIndexOf('.');
                String mergedName = (dot > 0 ? name.substring(0, dot) : name) + "_merged.apk";
                File merged = resolveOut(input, outDir, mergedName);
                Ansi.step("BUILD", "Writing merged APK...");
                loading.progress(module, merged);
                baseApk = merged;
                Ansi.ok("Merged APK: " + c(BGREEN, merged.getAbsolutePath()));
                // reload as module for consistent patching
                module = ApkModule.loadApkFile(merged);
            }

            boolean didDex = false, didNative = false, didManifest = false, didSign = false;
            File currentOut = baseApk;

            if (jsonFile != null) {
                // Serial pipeline: DEX -> Native -> XML/Manifest -> Sign
                Ansi.step("1/4", c(BYELLOW, "DEX") + "  patching (translation & restore)... ");
                try {
                    TranslationPatcher.patchDex(module, jsonFile);
                    didDex = true;
                    Ansi.ok("DEX patching complete");
                } catch (Throwable t) {
                    Ansi.err("DEX patching failed: " + t.getMessage());
                    t.printStackTrace();
                }

                Ansi.step("1b", c(BYELLOW, "VMRunner") + " decrypt-dump instrumentation...");
                try {
                    int inj = injectVmRunnerDump(module);
                    if (inj > 0) Ansi.ok("VMRunner dump instrumentation injected");
                    else Ansi.warn("VMRunner dump instrumentation skipped");
                } catch (Throwable t) { Ansi.warn("VMRunner instrumentation: " + t.getMessage()); }

                Ansi.step("2/4", c(BYELLOW, "Native") + " (.so) patching...");
                try {
                    TranslationPatcher.NATIVE_PATCH = true; // ensure enabled for CLI
                    int n = 0;
                    try {
                        n = com.repairipplus.core.NativeApkPatcher.bypassPairip(module);
                    } catch (Throwable jni) {
                        Ansi.warn("C++/JNI native patcher unavailable (" + jni.getMessage() + "), continuing without native patch");
                    }
                    didNative = n > 0;
                    if (n > 0) Ansi.ok("Native patching done: " + c(BGREEN, String.valueOf(n)) + " lib(s) modified");
                    else Ansi.warn("Native patching: no changes (or no native libs)");
                } catch (Throwable t) {
                    Ansi.warn("Native patching issue: " + t.getMessage());
                }

                Ansi.step("3/4", c(BYELLOW, "XML/Manifest") + " patching...");
                try {
                    manifestP.patch(module);
                    didManifest = true;
                    Ansi.ok("Manifest/XML patching complete");
                } catch (Throwable t) {
                    Ansi.warn("Manifest patching issue: " + t.getMessage());
                }

                String bn = baseApk.getName();
                int bd = bn.lastIndexOf('.');
                String outName = (bd > 0 ? bn.substring(0, bd) : bn) + "_patched.apk";
                File patched = resolveOut(input, outDir, outName);
                Ansi.step("BUILD", "Writing patched APK...");
                loading.progress(module, patched);
                currentOut = patched;
                Ansi.ok("Patched APK written: " + c(BGREEN, patched.getAbsolutePath()));

                Ansi.step("4/4", c(BYELLOW, "Sign") + " APK...");
                try {
                    // try to ensure keystore is available (context-less CLI): use bundled resource or /assets path if present
                    try {
                        File ks = new File(System.getProperty("java.io.tmpdir"), "repairip-signing.p12");
                        if (!ks.isFile()) {
                            try (InputStream in = ApkSigning.class.getResourceAsStream("/repairip-signing.p12")) {
                                if (in == null) {
                                    // try common asset path in jar
                                }
                                if (in != null) {
                                    try (FileOutputStream fos = new FileOutputStream(ks)) {
                                        byte[] buf = new byte[8192]; int r; while ((r = in.read(buf)) != -1) fos.write(buf,0,r);
                                    }
                                }
                            } catch (Throwable ignored) {}
                        }
                        if (ks.isFile()) ApkSigning.KEYSTORE = ks;
                    } catch (Throwable ignored) {}
                    ApkSigning.sign(patched, patched, 21);
                    didSign = true;
                    Ansi.ok("APK signed: " + c(BGREEN, patched.getName()));
                } catch (Throwable t) {
                    Ansi.warn("Signing skipped/failed: " + t.getMessage());
                }

            } else if (!inputPath.endsWith(".apk") && isBundle) {
                // legacy: merged bundle without json -> logging patch
                Ansi.step("DEX", "Patching classes.dex for logging...");
                try { DexPatcher.patch(module); Ansi.ok("Logging patch applied"); } catch (Exception e2) { Ansi.err("Patching failed: " + e2.getMessage()); }
                Ansi.step("MANIFEST", "Patching manifest...");
                try { manifestP.patch(module); Ansi.ok("Manifest patched"); } catch (Exception e) { Ansi.warn("Manifest patch: " + e.getMessage()); }
                String pn = baseApk.getName(); int pd = pn.lastIndexOf('.');
                File paiFile = resolveOut(input, outDir, (pd > 0 ? pn.substring(0, pd) : pn) + "_pairip.apk");
                Ansi.step("BUILD", "Building logging APK...");
                output.write(module, paiFile);
                crc32.patch(baseApk, paiFile);
                Ansi.ok("Logging APK: " + c(BGREEN, paiFile.getAbsolutePath()));
                currentOut = paiFile;
            } else {
                Ansi.warn("No --json provided. Nothing to patch for a single APK input.");
                Ansi.info("Use: -i <apk/apks> --json <pairip.json>");
                help.help();
                return;
            }

            System.out.println();
            System.out.println(c(BCYAN, "  ─────────────── SUMMARY ───────────────"));
            System.out.println("   " + (didDex ? c(BGREEN,"✔") : c(DIM,"–")) + c(WHITE, " DEX translation/restore"));
            System.out.println("   " + (didNative ? c(BGREEN,"✔") : c(DIM,"–")) + c(WHITE, " Native (.so) patching"));
            System.out.println("   " + (didManifest ? c(BGREEN,"✔") : c(DIM,"–")) + c(WHITE, " XML/Manifest patching"));
            System.out.println("   " + (didSign ? c(BGREEN,"✔") : c(DIM,"–")) + c(WHITE, " APK signing"));
            System.out.println(c(BCYAN, "  ────────────────────────────────────────"));
            Ansi.ok("Output: " + c(BGREEN, currentOut.getAbsolutePath()));
            System.out.println(c(DIM, "  Dev: Exploitdev"));
            System.out.println();

        } catch (Exception e) {
            Ansi.err("Process failed: " + e.getMessage());
            e.printStackTrace();
        } finally {
            if (tempDir != null) {
                try { deleteDir.del_dir(tempDir); } catch (Throwable ignored) {}
            }
        }
    }

    private static void validateDumpCompleteness(File dumpJsonFile) throws Exception {
        long len = dumpJsonFile.length();
        if (len < 64) throw new Exception("Dump JSON too small (" + len + " bytes). Refusing to patch.");
        byte[] buf = new byte[(int) Math.min(len, 8L * 1024 * 1024)];
        int off = 0;
        try (java.io.FileInputStream in = new java.io.FileInputStream(dumpJsonFile)) {
            while (off < buf.length) { int r = in.read(buf, off, buf.length - off); if (r == -1) break; off += r; }
        }
        String text = new String(buf, 0, off, java.nio.charset.StandardCharsets.UTF_8).trim();
        if (!text.startsWith("{") || !text.endsWith("}")) throw new Exception("Dump JSON invalid/incomplete (not a JSON object). Refusing to patch.");
        // rough entry count: count top-level keys by `"className":` or quoted key at start of line
        int entries = 0;
        int idx = 0;
        while ((idx = text.indexOf("\n  \"", idx)) != -1) { entries++; idx += 4; }
        if (entries == 0) { // compact json fallback
            idx = 0; while ((idx = text.indexOf("\":", idx)) != -1) { entries++; idx += 2; }
            entries = Math.max(0, entries / 2); // rough
        }
        boolean hasPairip = text.contains("com.pairip.VMRunner") || text.contains("com.pairip.StartupLauncher") || text.contains("com.pairip.SignatureCheck") || text.contains("com.pairip.application.Application");
        Ansi.info("Dump check: ~" + entries + " entries, " + len + " bytes" + (hasPairip ? ", PairIP markers OK" : ", no PairIP marker"));
        if (entries < 50) throw new Exception("Dump has only ~" + entries + " entries - looks partial. Refusing to patch.");
        if (!hasPairip) Ansi.warn("Dump missing common PairIP markers; patch may be incomplete.");
        if (entries < 200 || len < 50 * 1024) Ansi.warn("Dump looks small (~" + entries + " entries, " + len + " bytes). Verify scan completed.");
    }

    private static int injectScannerDump(com.reandroid.apk.ApkModule module) throws Exception {
        byte[] dex = readResource("/scanner_dump.dex");
        if (dex == null || dex.length == 0) return 0;
        // add as additional dex to avoid conflicts
        int max = 1;
        for (com.reandroid.archive.InputSource src : module.getInputSources()) {
            String n = src.getName();
            if (n != null && n.startsWith("classes") && n.endsWith(".dex")) {
                String num = n.substring("classes".length(), n.length()-4);
                if (num.isEmpty()) max = Math.max(max, 1);
                else try { max = Math.max(max, Integer.parseInt(num)); } catch (Throwable ignored) {}
            }
        }
        String name = "classes" + (max + 1) + ".dex";
        module.add(new com.reandroid.archive.ByteInputSource(dex, name));
        // count classes for info
        int count = 0;
        File tmp = File.createTempFile("scan", ".dex");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) { fos.write(dex); }
            org.jf.dexlib2.iface.DexFile df = org.jf.dexlib2.DexFileFactory.loadDexFile(tmp, org.jf.dexlib2.Opcodes.getDefault());
            for (org.jf.dexlib2.iface.ClassDef c : df.getClasses()) count++;
        } catch (Throwable ignored) {} finally { tmp.delete(); }
        Ansi.info("Injected " + name + " (" + count + " classes)");
        return count;
    }

    private static void injectDumpProvider(com.reandroid.apk.ApkModule module, String pkg) {
        try {
            com.reandroid.arsc.chunk.xml.AndroidManifestBlock mf = module.getAndroidManifest();
            if (mf == null) return;
            com.reandroid.arsc.chunk.xml.ResXmlElement app = mf.getApplicationElement();
            if (app == null) return;
            // avoid duplicate
            java.util.Iterator<com.reandroid.arsc.chunk.xml.ResXmlElement> it = app.getElements("provider");
            while (it.hasNext()) {
                String n = com.reandroid.arsc.chunk.xml.AndroidManifestBlock.getAndroidNameValue(it.next());
                if ("com.repairipplus.dump.DumpProvider".equals(n)) return;
            }
            com.reandroid.arsc.chunk.xml.ResXmlElement prov = app.newElement("provider");
            prov.getOrCreateAndroidAttribute("name", com.reandroid.arsc.chunk.xml.AndroidManifestBlock.ID_name).setValueAsString("com.repairipplus.dump.DumpProvider");
            prov.getOrCreateAndroidAttribute("authorities", 0x01010018).setValueAsString(pkg + ".rpp.dump");
            prov.getOrCreateAndroidAttribute("exported", 0x01010010).setValueAsBoolean(false);
            prov.getOrCreateAndroidAttribute("initOrder", 0x0101001a).setValueAsString("9999");
            try { mf.addUsesPermission("android.permission.WRITE_EXTERNAL_STORAGE"); } catch (Throwable ignored) {}
            try { mf.addUsesPermission("android.permission.READ_EXTERNAL_STORAGE"); } catch (Throwable ignored) {}
            try { mf.addUsesPermission("android.permission.MANAGE_EXTERNAL_STORAGE"); } catch (Throwable ignored) {}
            Ansi.info("Injected DumpProvider");
        } catch (Throwable t) { Ansi.warn("DumpProvider inject: " + t.getMessage()); }
    }

    private static byte[] readResource(String name) {
        try (java.io.InputStream is = Main.class.getResourceAsStream(name)) {
            if (is == null) return null;
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192]; int r; while ((r=is.read(b))!=-1) bos.write(b,0,r);
            return bos.toByteArray();
        } catch (Throwable t) { return null; }
    }

    private static int injectVmRunnerDump(com.reandroid.apk.ApkModule module) throws Exception {
        byte[] dumpDex = null;
        try (java.io.InputStream is = Main.class.getResourceAsStream("/vmrunner_dump.dex")) {
            if (is != null) { java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(); byte[] b = new byte[8192]; int r; while ((r=is.read(b))!=-1) bos.write(b,0,r); dumpDex = bos.toByteArray(); }
        } catch (Throwable ignored) {}
        if (dumpDex == null) return 0;
        java.io.File tmp = java.io.File.createTempFile("vmrunner_dump", ".dex");
        try {
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp)) { fos.write(dumpDex); }
            org.jf.dexlib2.iface.DexFile replDex = org.jf.dexlib2.DexFileFactory.loadDexFile(tmp, org.jf.dexlib2.Opcodes.getDefault());
            java.util.Map<String, org.jf.dexlib2.iface.ClassDef> repl = new java.util.HashMap<>();
            for (org.jf.dexlib2.iface.ClassDef c : replDex.getClasses()) repl.put(c.getType(), c);
            if (repl.isEmpty()) return 0;
            java.util.List<String> dexNames = new java.util.ArrayList<>();
            for (com.reandroid.archive.InputSource src : module.getInputSources()) { if (src.getName()!=null && src.getName().endsWith(".dex")) dexNames.add(src.getName()); }
            int replaced = 0; boolean injected = false;
            for (String dn : dexNames) {
                com.reandroid.archive.InputSource src = module.getInputSource(dn);
                if (src == null) continue;
                java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                try (java.io.InputStream in = src.openStream()) { byte[] b=new byte[8192]; int r; while((r=in.read(b))!=-1) bos.write(b,0,r); }
                byte[] db = bos.toByteArray();
                java.io.File td = java.io.File.createTempFile("patch",".dex");
                try {
                    try (java.io.FileOutputStream fos = new java.io.FileOutputStream(td)) { fos.write(db); }
                    org.jf.dexlib2.iface.DexFile df = org.jf.dexlib2.DexFileFactory.loadDexFile(td, org.jf.dexlib2.Opcodes.getDefault());
                    boolean changed = false;
                    org.jf.dexlib2.writer.pool.DexPool pool = new org.jf.dexlib2.writer.pool.DexPool(org.jf.dexlib2.Opcodes.getDefault());
                    for (org.jf.dexlib2.iface.ClassDef c : df.getClasses()) {
                        org.jf.dexlib2.iface.ClassDef r = repl.get(c.getType());
                        if (r != null) { pool.internClass(r); replaced++; changed = true; injected = true; }
                        else pool.internClass(c);
                    }
                    if (changed) { org.jf.dexlib2.writer.io.MemoryDataStore out = new org.jf.dexlib2.writer.io.MemoryDataStore(); pool.writeTo(out); module.add(new com.reandroid.archive.ByteInputSource(out.getData(), dn)); }
                } finally { td.delete(); }
            }
            if (!injected && !dexNames.isEmpty()) {
                String dn = dexNames.get(0); com.reandroid.archive.InputSource src = module.getInputSource(dn);
                if (src != null) {
                    java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
                    try (java.io.InputStream in = src.openStream()) { byte[] b=new byte[8192]; int r; while((r=in.read(b))!=-1) bos.write(b,0,r); }
                    java.io.File td = java.io.File.createTempFile("patch",".dex");
                    try {
                        try (java.io.FileOutputStream fos = new java.io.FileOutputStream(td)) { fos.write(bos.toByteArray()); }
                        org.jf.dexlib2.iface.DexFile df = org.jf.dexlib2.DexFileFactory.loadDexFile(td, org.jf.dexlib2.Opcodes.getDefault());
                        org.jf.dexlib2.writer.pool.DexPool pool = new org.jf.dexlib2.writer.pool.DexPool(org.jf.dexlib2.Opcodes.getDefault());
                        for (org.jf.dexlib2.iface.ClassDef c : df.getClasses()) pool.internClass(c);
                        for (org.jf.dexlib2.iface.ClassDef c : repl.values()) { pool.internClass(c); replaced++; }
                        org.jf.dexlib2.writer.io.MemoryDataStore out = new org.jf.dexlib2.writer.io.MemoryDataStore(); pool.writeTo(out); module.add(new com.reandroid.archive.ByteInputSource(out.getData(), dn));
                    } finally { td.delete(); }
                }
            }
            return replaced;
        } finally { tmp.delete(); }
    }

    private static void runRootDump(File input, String outDir, int waitSec, boolean noLaunch) throws Exception {
        if (!input.exists()) throw new Exception("Input not found: " + input);
        File out = new File(outDir != null ? outDir : ".");
        if (!out.exists()) out.mkdirs();
        boolean isBundle = input.getName().endsWith(".apks") || input.getName().endsWith(".xapk") || input.getName().endsWith(".apkm") || input.isDirectory();
        File tempDir = Files.createTempDirectory("rpp_rootdump", new FileAttribute[0]).toFile();
        try {
            ApkModule module;
            File baseApk = input;
            if (isBundle) {
                Ansi.step("MERGE", "Merging split bundle for instrumented dump...");
                AntikUtils.ex_apks(input, tempDir);
                ApkBundle bundle = new ApkBundle();
                bundle.loadApkDirectory(tempDir);
                module = bundle.mergeModules();
                String name = input.getName();
                int dot = name.lastIndexOf('.');
                File merged = new File(tempDir, (dot > 0 ? name.substring(0, dot) : name) + "_merged.apk");
                loading.progress(module, merged);
                baseApk = merged;
                module = ApkModule.loadApkFile(merged);
            } else {
                module = ApkModule.loadApkFile(input);
            }

            String pkg = null;
            String launchAct = null;
            try { pkg = module.getAndroidManifest().getPackageName(); } catch (Throwable ignored) {}
            try {
                // best effort: find launcher activity
                com.reandroid.arsc.chunk.xml.AndroidManifestBlock am = module.getAndroidManifest();
                if (am != null) {
                    com.reandroid.arsc.chunk.xml.ResXmlElement app = am.getApplicationElement();
                    if (app != null) {
                        java.util.Iterator<com.reandroid.arsc.chunk.xml.ResXmlElement> acts = app.getElements("activity");
                        while (acts.hasNext() && launchAct == null) {
                            com.reandroid.arsc.chunk.xml.ResXmlElement act = acts.next();
                            String an = null;
                            try { com.reandroid.arsc.chunk.xml.ResXmlAttribute a = act.searchAttributeByResourceId(com.reandroid.arsc.chunk.xml.AndroidManifestBlock.ID_name); if (a != null) an = a.getValueAsString(); } catch (Throwable ignored2) {}
                            if (an == null) try { com.reandroid.arsc.chunk.xml.ResXmlAttribute a = act.searchAttributeByResourceId(0x01010003); if (a != null) an = a.getValueAsString(); } catch (Throwable ignored2) {}
                            boolean hasMain = false, hasLauncher = false;
                            java.util.Iterator<com.reandroid.arsc.chunk.xml.ResXmlElement> filters = act.getElements("intent-filter");
                            while (filters.hasNext()) {
                                com.reandroid.arsc.chunk.xml.ResXmlElement f = filters.next();
                                java.util.Iterator<com.reandroid.arsc.chunk.xml.ResXmlElement> actions = f.getElements("action");
                                while (actions.hasNext()) { String n = com.reandroid.arsc.chunk.xml.AndroidManifestBlock.getAndroidNameValue(actions.next()); if ("android.intent.action.MAIN".equals(n)) hasMain = true; }
                                java.util.Iterator<com.reandroid.arsc.chunk.xml.ResXmlElement> cats = f.getElements("category");
                                while (cats.hasNext()) { String n = com.reandroid.arsc.chunk.xml.AndroidManifestBlock.getAndroidNameValue(cats.next()); if ("android.intent.category.LAUNCHER".equals(n)) hasLauncher = true; }
                            }
                            if (hasMain && hasLauncher && an != null) launchAct = an;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            if (pkg == null || pkg.trim().isEmpty()) throw new Exception("Could not detect package name from APK");
            if (launchAct != null && launchAct.startsWith(".")) launchAct = pkg + launchAct;
            Ansi.info("Package : " + c(BCYAN, pkg));
            if (launchAct != null) Ansi.info("Launcher: " + c(BCYAN, launchAct));

            Ansi.step("PATCH", "Injecting dump instrumentation (VMRunner + Scanner)...");
            try { int n = injectVmRunnerDump(module); Ansi.info("VMRunner inject: " + n); } catch (Throwable t) { Ansi.warn("VMRunner inject: " + t.getMessage()); }
            try { int n = injectScannerDump(module); Ansi.info("Scanner inject: " + n); } catch (Throwable t) { Ansi.warn("Scanner inject: " + t.getMessage()); }
            try { injectDumpProvider(module, pkg); } catch (Throwable t) { Ansi.warn("Provider inject: " + t.getMessage()); }
            try { manifestP.patch(module); } catch (Throwable ignored) {}

            String bn = baseApk.getName(); int bd = bn.lastIndexOf('.');
            File inst = new File(tempDir, (bd > 0 ? bn.substring(0, bd) : bn) + "_rootdump.apk");
            loading.progress(module, inst);
            try {
                File ks = new File(System.getProperty("java.io.tmpdir"), "repairip-signing.p12");
                if (!ks.isFile()) {
                    try (InputStream in = ApkSigning.class.getResourceAsStream("/repairip-signing.p12")) {
                        if (in != null) try (FileOutputStream fos = new FileOutputStream(ks)) { byte[] buf = new byte[8192]; int r; while ((r=in.read(buf))!=-1) fos.write(buf,0,r); }
                    } catch (Throwable ignored) {}
                }
                if (ks.isFile()) ApkSigning.KEYSTORE = ks;
                ApkSigning.sign(inst, inst, 21);
            } catch (Throwable t) { Ansi.warn("Sign: " + t.getMessage()); }
            Ansi.ok("Instrumented APK: " + c(BGREEN, inst.getAbsolutePath()));

            boolean adbRoot = com.repairipplus.core.RootUtils.isAdbRootAvailable();
            boolean su = com.repairipplus.core.RootUtils.isRootAvailable();
            Ansi.info("adb root: " + (adbRoot ? c(BGREEN, "YES") : c(BRED, "NO")) + " | su: " + (su ? c(BGREEN, "YES") : c(BRED, "NO")));
            if (!adbRoot && !su) Ansi.warn("No root detected. Continuing with adb install/launch; dump pull may fail for private dirs.");

            Ansi.step("INSTALL", "Installing instrumented APK via adb...");
            runCmd(new String[]{"adb", "uninstall", pkg}, 60000);
            CmdRes ins = runCmd(new String[]{"adb", "install", "-r", inst.getAbsolutePath()}, 180000);
            if (ins.code != 0) Ansi.warn("Install failed: " + ins.out + "\n" + ins.err);
            else Ansi.ok("Installed");

            runCmd(new String[]{"adb", "logcat", "-c"}, 15000);
            if (noLaunch) {
                Ansi.info("App installed. Launch it manually now; I will watch for dump output...");
                System.out.println(c(DIM, "  Waiting for /sdcard/MT2/" + pkg + "/pairip_dump.json or vm_dump/"));
            } else {
                Ansi.step("LAUNCH", "Launching app...");
                runCmd(new String[]{"adb", "shell", "am", "force-stop", pkg}, 15000);
                if (launchAct != null) runCmd(new String[]{"adb", "shell", "am", "start", "-n", pkg + "/" + launchAct}, 20000);
                else runCmd(new String[]{"adb", "shell", "monkey", "-p", pkg, "-c", "android.intent.category.LAUNCHER", "1"}, 20000);
            }

            Ansi.step("WAIT", "Watching for dump (" + waitSec + "s)... save -> " + c(BCYAN, out.getAbsolutePath()));
            long deadline = System.currentTimeMillis() + waitSec * 1000L;
            File pulled = null;
            long lastSize = -1; int stable = 0;
            while (System.currentTimeMillis() < deadline) {
                Thread.sleep(5000);
                File cand = tryPullDump(pkg, out);
                if (cand != null && cand.length() > 64) {
                    if (cand.length() == lastSize) stable++; else { stable = 0; lastSize = cand.length(); }
                    Ansi.info("Dump seen: " + cand.length() + " bytes (stable=" + stable + ")");
                    if (stable >= 2) { pulled = cand; Ansi.ok("Dump complete: " + c(BGREEN, pulled.getAbsolutePath()) + " (" + pulled.length() + " bytes)"); break; }
                    pulled = cand; // keep latest
                }
                // also check vm_dump files
                CmdRes vm = runCmd(new String[]{"adb", "shell", "ls /sdcard/MT2/" + pkg + "/vm_dump 2>/dev/null | wc -l"}, 15000);
                String n = vm.out.trim();
                if (!n.isEmpty() && !"0".equals(n)) Ansi.info("vm_dump files: " + n);
            }
            if (pulled == null || pulled.length() <= 64) {
                Ansi.warn("No stable pairip_dump.json found. Checking vm_dump...");
                CmdRes ls = runCmd(new String[]{"adb", "shell", "ls /sdcard/MT2/" + pkg + "/vm_dump 2>/dev/null | tail -20"}, 20000);
                if (ls.out.trim().isEmpty()) Ansi.warn("No vm_dump files found. App may not have executed PairIP VM paths on this device.");
                else {
                    Ansi.info("vm_dump files:\n" + ls.out);
                    File vmOut = new File(out, pkg + "_vm_dump");
                    runCmd(new String[]{"adb", "pull", "/sdcard/MT2/" + pkg + "/vm_dump", vmOut.getAbsolutePath()}, 120000);
                    Ansi.ok("Pulled vm_dump to " + vmOut.getAbsolutePath());
                }
            } else {
                // final pull to be sure
                tryPullDump(pkg, out);
            }

            CmdRes log = runCmd(new String[]{"sh", "-c", "adb logcat -d | grep -iE 'pairip|VMRunner|KeyImport|DiskWala|revdex|FATAL|UnsatisfiedLink' | tail -80"}, 30000);
            File logFile = new File(out, pkg + "_rootdump.log");
            try (FileOutputStream fos = new FileOutputStream(logFile)) { fos.write((log.out + "\n" + log.err).getBytes(java.nio.charset.StandardCharsets.UTF_8)); } catch (Throwable ignored) {}
            Ansi.info("Log saved: " + logFile.getAbsolutePath());
            System.out.println(c(DIM, "  Root dump mode is MVP: VMRunner instrumentation + adb/root pull. No ptrace injection yet."));
        } finally {
            try { deleteDir.del_dir(tempDir); } catch (Throwable ignored) {}
        }
    }

    private static File tryPullDump(String pkg, File outDir) {
        String[] candidates = new String[]{
                "/sdcard/MT2/" + pkg + "/pairip_dump.json",
                "/sdcard/MT2/" + pkg + "/pairip.json",
                "/sdcard/Android/data/" + pkg + "/files/pairip_dump.json",
                "/sdcard/Download/pairip_dump.json"
        };
        for (String remote : candidates) {
            CmdRes ls = runCmd(new String[]{"adb", "shell", "ls -l " + remote + " 2>/dev/null"}, 15000);
            if (ls.code == 0 && ls.out.contains("pairip")) {
                File local = new File(outDir, pkg + "_pairip_dump.json");
                CmdRes p = runCmd(new String[]{"adb", "pull", remote, local.getAbsolutePath()}, 120000);
                if (p.code == 0 && local.isFile() && local.length() > 64) return local;
            }
        }
        // root pull fallback
        try {
            File pulled = com.repairipplus.core.RootUtils.pullPairipDump(pkg, outDir);
            if (pulled != null && pulled.isFile() && pulled.length() > 64) return pulled;
        } catch (Throwable ignored) {}
        return null;
    }

    private static class CmdRes { int code; String out; String err; CmdRes(int c, String o, String e){code=c;out=o;err=e;} }
    private static CmdRes runCmd(String[] cmd, long timeoutMs) {
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(false);
            Process p = pb.start();
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            java.io.ByteArrayOutputStream bes = new java.io.ByteArrayOutputStream();
            Thread t1 = new Thread(() -> { try (InputStream in = p.getInputStream()) { byte[] b=new byte[8192]; int r; while((r=in.read(b))!=-1) bos.write(b,0,r);} catch(Throwable ignored){} });
            Thread t2 = new Thread(() -> { try (InputStream in = p.getErrorStream()) { byte[] b=new byte[8192]; int r; while((r=in.read(b))!=-1) bes.write(b,0,r);} catch(Throwable ignored){} });
            t1.start(); t2.start();
            boolean ok = p.waitFor(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS);
            if (!ok) { p.destroyForcibly(); }
            t1.join(2000); t2.join(2000);
            return new CmdRes(ok ? p.exitValue() : -1, bos.toString("UTF-8"), bes.toString("UTF-8"));
        } catch (Throwable t) {
            return new CmdRes(-1, "", String.valueOf(t));
        }
    }

    private static File resolveOut(File input, String outDir, String name) {
        File dir;
        if (outDir != null && !outDir.trim().isEmpty()) {
            dir = new File(outDir);
            if (!dir.exists()) dir.mkdirs();
        } else {
            dir = input.getParentFile();
            if (dir == null) dir = new File(".");
        }
        return new File(dir, name);
    }
}
