package com.antik.DexPatcher.Translation;

import com.antik.DexPatcher.Translation.TranslationPatcher;
import com.antik.DexPatcher.Translation.antik.PairipClass;
import com.antik.ui.Ansi;
import com.antik.utils.EmbeddedResources;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jf.dexlib2.AccessFlags;
import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.DexFile;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/* JADX INFO: loaded from: classes3.dex */
public class TranslationPatcher {
    public static boolean NATIVE_PATCH = false;
    public static boolean SIGN_APK = true;

    private static final byte[] DEX_MAGIC = {100, 101, 120, 10};
    private static final byte[] PAIRIP_ASSET_HEADER = {0, 73, 65, 80, 2};

    /** Legacy entry: DEX translation/restore + optional native. */
    public static void patch(ApkModule m, File jsonFile) throws Exception {
        patchDex(m, jsonFile);
        if (NATIVE_PATCH) {
            try {
                com.repairipplus.core.NativeApkPatcher.bypassPairip(m, null);
            } catch (Throwable th3) {
                System.err.println("[WARN] Native patching failed");
                th3.printStackTrace();
            }
        }
    }

    /** DEX patching only (translation, pairip class rewrite/remove, restore/embedded dex injection). */
    public static void patchDex(ApkModule m, File jsonFile) throws Exception {
        System.out.println(Ansi.c(Ansi.BCYAN,"[INFO] ") + Ansi.c(Ansi.WHITE,"[DEX] Loading translation file: " + Ansi.c(Ansi.BCYAN, jsonFile.getName())));
        TranslationData data2 = new TranslationData(jsonFile);
        TranslationRewriter rewriter = new TranslationRewriter(data2);
        java.util.Map<String, java.util.Set<String>> restoreStringTargets = collectRestoreStringTargets(data2);
        List<String> dexNames2 = new ArrayList<>();
        for (InputSource s : m.getInputSources()) {
            if (s.getName().endsWith(".dex")) {
                dexNames2.add(s.getName());
            }
        }
        Set<String> existingDexNames = new HashSet<>(dexNames2);
        Set<String> existingClassTypes = new HashSet<>();
        for (String dnScan : dexNames2) {
            InputSource s2 = m.getInputSource(dnScan);
            if (s2 != null) {
                try (InputStream in = s2.openStream()) {
                    DexFile dexFile = loadDexFile(readAllBytes(in), "trans_scan");
                    for (ClassDef classDef : dexFile.getClasses()) {
                        existingClassTypes.add(classDef.getType());
                    }
                }
            }
        }
        List<PendingDex> extraDexes = new ArrayList<>();
        if (data2.hasMethods) {
            extraDexes.addAll(collectEmbeddedAssetDexes(m, existingClassTypes));
            PendingDex restoreMethodDex = loadRestoreMethodDex(existingClassTypes);
            if (restoreMethodDex != null) {
                extraDexes.add(restoreMethodDex);
            }
        }
        for (String dn : dexNames2) {
            InputSource s3 = m.getInputSource(dn);
            if (s3 == null) continue;
            byte[] d_bs;
            try (InputStream in3 = s3.openStream()) {
                d_bs = readAllBytes(in3);
            }
            DexFile d_f = loadDexFile(d_bs, "trans");
            List<ClassDef> cds = new ArrayList<>();
            boolean mod = false;
            for (ClassDef cd : d_f.getClasses()) {
                String type = cd.getType();
                if (type.startsWith("Lcom/pairip/")) {
                    if (PairipClass.contains(type)) {
                        System.out.println(Ansi.c(Ansi.BCYAN,"[INFO] ") + Ansi.c(Ansi.WHITE,"[DEX] Patching " + Ansi.c(Ansi.BYELLOW,type) + " in " + dn));
                        cds.add(rewriter.rewrite(cd));
                        mod = true;
                    } else if (!type.equals("Lcom/pairip/PairipLog;") && !type.equals("Lcom/pairip/RestoreMethod;")) {
                        System.out.println(Ansi.c(Ansi.BCYAN,"[INFO] ") + Ansi.c(Ansi.WHITE,"[DEX] Removing class: " + Ansi.c(Ansi.DIM,type)));
                        mod = true;
                    } else {
                        cds.add(cd);
                    }
                } else {
                    ClassDef out = cd;
                    java.util.Set<String> fields = restoreStringTargets.get(type);
                    if (fields != null && !fields.isEmpty()) {
                        ClassDef exposed = exposeStaticStringFields(cd, fields);
                        if (exposed != cd) {
                            out = exposed;
                            mod = true;
                        }
                    }
                    cds.add(out);
                }
            }
            if (mod) {
                MemoryDataStore ds = new MemoryDataStore();
                DexPool dp = new DexPool(Opcodes.getDefault());
                for (ClassDef c : cds) {
                    dp.internClass(c);
                }
                dp.writeTo(ds);
                byte[] r_bs = Arrays.copyOf(ds.getData(), ds.getSize());
                m.add(new ByteInputSource(r_bs, dn));
                System.out.println(Ansi.c(Ansi.BGREEN,"[BUILD] ") + Ansi.c(Ansi.WHITE,"[DEX] Patched translation in " + Ansi.c(Ansi.BCYAN,dn)));
            }
        }
        int nextDexNumber2 = nextDexNumber(existingDexNames);
        for (PendingDex pendingDex : extraDexes) {
            if (pendingDex.canAddAgainst(existingClassTypes)) {
                String dexEntryName = nextDexEntryName(existingDexNames, nextDexNumber2);
                nextDexNumber2 = dexNumberOf(dexEntryName) + 1;
                m.add(new ByteInputSource(pendingDex.dexBytes, dexEntryName));
                existingDexNames.add(dexEntryName);
                existingClassTypes.addAll(pendingDex.classTypes);
                System.out.println(Ansi.c(Ansi.BCYAN,"[INFO] ") + Ansi.c(Ansi.WHITE,"[DEX] Added " + Ansi.c(Ansi.BGREEN,dexEntryName) + " from " + pendingDex.sourceName));
            } else if (!pendingDex.isFullyPresentIn(existingClassTypes)) {
                System.err.println("[WARN] [DEX] Skipping " + pendingDex.sourceName + " due to partial class overlap");
            }
        }
        // Keep PairIP native core libs but neuter in-place when possible (removal can break callers -> crash).
        // Full handling is done in native patch stage; avoid deleting here.
        try {
            for (InputSource s : m.getInputSources()) {
                String n = s.getName();
                if (n != null && n.endsWith("libpairipcore.so")) {
                    System.out.println(Ansi.c(Ansi.BCYAN,"[INFO] ") + Ansi.c(Ansi.WHITE,"[DEX] Found " + Ansi.c(Ansi.DIM,n) + " (kept; will be neutered in native stage)"));
                }
            }
        } catch (Throwable ignored) {}
        System.out.println(Ansi.c(Ansi.BGREEN,"[BUILD] ") + Ansi.c(Ansi.WHITE,"[DEX] DEX patching complete"));
    }

    private static java.util.Map<String, java.util.Set<String>> collectRestoreStringTargets(TranslationData data2) {
        java.util.Map<String, java.util.Set<String>> targets = new java.util.HashMap<>();
        if (data2 == null || data2.entries == null) return targets;
        for (java.util.Map.Entry<String, TranslationData.Entry> entry : data2.entries.entrySet()) {
            TranslationData.Entry e = entry.getValue();
            if (e == null || !"java.lang.String".equals(e.type) || e.fields == null) continue;
            String targetClass = TranslationData.normalizeClassName(entry.getKey());
            java.util.Set<String> set = targets.get(targetClass);
            if (set == null) {
                set = new java.util.HashSet<>();
                targets.put(targetClass, set);
            }
            set.addAll(e.fields.keySet());
        }
        return targets;
    }

    private static ClassDef exposeStaticStringFields(ClassDef cd, java.util.Set<String> fieldNames) {
        boolean changed = false;
        java.util.List<org.jf.dexlib2.iface.Field> fields = new java.util.ArrayList<>();
        for (org.jf.dexlib2.iface.Field f : cd.getFields()) {
            if (fieldNames.contains(f.getName()) && "Ljava/lang/String;".equals(f.getType())) {
                int af = f.getAccessFlags();
                int newAf = (af | AccessFlags.PUBLIC.getValue()) & ~AccessFlags.PRIVATE.getValue() & ~AccessFlags.PROTECTED.getValue();
                if (newAf != af) {
                    changed = true;
                    fields.add(new org.jf.dexlib2.immutable.ImmutableField(cd.getType(), f.getName(), f.getType(), newAf, f.getInitialValue(), f.getAnnotations(), f.getHiddenApiRestrictions()));
                    continue;
                }
            }
            fields.add(f);
        }
        if (!changed) return cd;
        return new org.jf.dexlib2.immutable.ImmutableClassDef(cd.getType(), cd.getAccessFlags(), cd.getSuperclass(), cd.getInterfaces(), cd.getSourceFile(), cd.getAnnotations(), fields, cd.getMethods());
    }

    private static byte[] readAllBytes(InputStream input) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        while (true) {
            int len = input.read(buf);
            if (len != -1) {
                baos.write(buf, 0, len);
            } else {
                return baos.toByteArray();
            }
        }
    }

    private static DexFile loadDexFile(byte[] dexBytes, String prefix) throws Exception {
        File tempDex = File.createTempFile(prefix, ".dex");
        try {
            FileOutputStream output = new FileOutputStream(tempDex);
            try {
                output.write(dexBytes);
                output.close();
                return DexFileFactory.loadDexFile(tempDex, Opcodes.getDefault());
            } finally {
            }
        } finally {
            tempDex.delete();
        }
    }

    private static List<PendingDex> collectEmbeddedAssetDexes(ApkModule module, Set<String> existingClassTypes) throws Exception {
        int dexStart;
        List<PendingDex> pendingDexes = new ArrayList<>();
        for (InputSource source : module.getInputSources()) {
            if (isTopLevelAsset(source.getName())) {
                InputStream input = source.openStream();
                try {
                    byte[] assetBytes = readAllBytes(input);
                    if (input != null) {
                        input.close();
                    }
                    if (startsWith(assetBytes, PAIRIP_ASSET_HEADER) && (dexStart = findEmbeddedDexStart(assetBytes)) >= 0) {
                        try {
                            byte[] dexBytes = extractEmbeddedDex(assetBytes, dexStart);
                            PendingDex pendingDex = pendingDexFromBytes(source.getName(), dexBytes, "asset_dex");
                            if (!pendingDex.isFullyPresentIn(existingClassTypes)) {
                                pendingDexes.add(pendingDex);
                            }
                        } catch (Exception e) {
                        }
                    }
                } catch (Throwable th) {
                    if (input != null) {
                        try {
                            input.close();
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                        }
                    }
                    throw th;
                }
            }
        }
        pendingDexes.sort(new Comparator() { // from class: com.antik.DexPatcher.Translation.TranslationPatcher$$ExternalSyntheticLambda0
            @Override // java.util.Comparator
            public final int compare(Object obj, Object obj2) {
                return TranslationPatcher.lambda$collectEmbeddedAssetDexes$0((TranslationPatcher.PendingDex) obj, (TranslationPatcher.PendingDex) obj2);
            }
        });
        return pendingDexes;
    }

    static /* synthetic */ int lambda$collectEmbeddedAssetDexes$0(PendingDex left, PendingDex right) {
        int bySize = Integer.compare(right.classTypes.size(), left.classTypes.size());
        if (bySize != 0) {
            return bySize;
        }
        return left.sourceName.compareTo(right.sourceName);
    }

    private static PendingDex loadRestoreMethodDex(Set<String> existingClassTypes) throws Exception {
        InputStream input = EmbeddedResources.open("restoreMethod.dex");
        try {
            if (input != null) {
                PendingDex pendingDex = pendingDexFromBytes("restoreMethod.dex", readAllBytes(input), "restore_method");
                System.out.println(Ansi.c(Ansi.BCYAN,"[INFO] ") + Ansi.c(Ansi.WHITE,"Loaded classes from restoreMethod.dex"));
                PendingDex pendingDex2 = pendingDex.isFullyPresentIn(existingClassTypes) ? null : pendingDex;
                if (input != null) {
                    input.close();
                }
                return pendingDex2;
            }
            throw new FileNotFoundException("Missing resource: restoreMethod.dex");
        } catch (Throwable th) {
            if (input != null) {
                try {
                    input.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }

    private static PendingDex pendingDexFromBytes(String sourceName, byte[] dexBytes, String prefix) throws Exception {
        DexFile dexFile = loadDexFile(dexBytes, prefix);
        Set<String> classTypes = new HashSet<>();
        for (ClassDef classDef : dexFile.getClasses()) {
            classTypes.add(classDef.getType());
        }
        return new PendingDex(sourceName, dexBytes, classTypes);
    }

    private static boolean isTopLevelAsset(String entryName) {
        return entryName.startsWith("assets/") && entryName.indexOf(47, "assets/".length()) < 0;
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static int findEmbeddedDexStart(byte[] bytes) {
        for (int i = 0; i <= bytes.length - DEX_MAGIC.length; i++) {
            boolean matches = true;
            int j = 0;
            while (true) {
                byte[] bArr = DEX_MAGIC;
                if (j >= bArr.length) {
                    break;
                }
                if (bytes[i + j] == bArr[j]) {
                    j++;
                } else {
                    matches = false;
                    break;
                }
            }
            if (matches) {
                return i;
            }
        }
        return -1;
    }

    private static byte[] extractEmbeddedDex(byte[] assetBytes, int dexStart) {
        int headerOffset = dexStart + 32;
        if (headerOffset + 4 > assetBytes.length) {
            throw new IllegalArgumentException("Embedded dex header truncated");
        }
        int declaredFileSize = readLittleEndianInt(assetBytes, headerOffset);
        if (declaredFileSize <= 0) {
            throw new IllegalArgumentException("Embedded dex declared invalid file size: " + declaredFileSize);
        }
        int dexEnd = dexStart + declaredFileSize;
        if (dexEnd > assetBytes.length) {
            throw new IllegalArgumentException("Embedded dex declared size exceeds asset bounds: " + declaredFileSize);
        }
        return Arrays.copyOfRange(assetBytes, dexStart, dexEnd);
    }

    private static int readLittleEndianInt(byte[] bytes, int offset) {
        return (bytes[offset] & 255) | ((bytes[offset + 1] & 255) << 8) | ((bytes[offset + 2] & 255) << 16) | ((bytes[offset + 3] & 255) << 24);
    }

    private static int nextDexNumber(Set<String> dexEntryNames) {
        int next = 1;
        for (String name : dexEntryNames) {
            next = Math.max(next, dexNumberOf(name) + 1);
        }
        return next;
    }

    private static int dexNumberOf(String dexEntryName) {
        if ("classes.dex".equals(dexEntryName)) {
            return 1;
        }
        if (!dexEntryName.startsWith("classes") || !dexEntryName.endsWith(".dex")) {
            return -1;
        }
        String middle = dexEntryName.substring("classes".length(), dexEntryName.length() - ".dex".length());
        if (middle.isEmpty()) {
            return 1;
        }
        try {
            return Integer.parseInt(middle);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String nextDexEntryName(Set<String> dexEntryNames, int startNumber) {
        int number = Math.max(startNumber, 1);
        while (true) {
            String candidate = number == 1 ? "classes.dex" : "classes" + number + ".dex";
            if (!dexEntryNames.contains(candidate)) {
                return candidate;
            }
            number++;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    static final class PendingDex {
        private final Set<String> classTypes;
        private final byte[] dexBytes;
        private final String sourceName;

        private PendingDex(String sourceName, byte[] dexBytes, Set<String> classTypes) {
            this.sourceName = sourceName;
            this.dexBytes = dexBytes;
            this.classTypes = classTypes;
        }

        /* JADX INFO: Access modifiers changed from: private */
        public boolean isFullyPresentIn(Set<String> existingClassTypes) {
            return existingClassTypes.containsAll(this.classTypes);
        }

        /* JADX INFO: Access modifiers changed from: private */
        public boolean canAddAgainst(Set<String> existingClassTypes) {
            for (String classType : this.classTypes) {
                if (existingClassTypes.contains(classType)) {
                    return false;
                }
            }
            return true;
        }
    }
}
