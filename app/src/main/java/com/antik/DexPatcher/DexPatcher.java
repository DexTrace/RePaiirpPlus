package com.antik.DexPatcher;

import com.antik.DexPatcher.MethodT.patchLauncher;
import com.antik.DexPatcher.MethodT.patchM;
import com.antik.utils.EmbeddedResources;
import com.reandroid.apk.ApkModule;
import com.reandroid.archive.ByteInputSource;
import com.reandroid.archive.InputSource;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import org.jf.dexlib2.DexFileFactory;
import org.jf.dexlib2.Opcodes;
import org.jf.dexlib2.iface.ClassDef;
import org.jf.dexlib2.iface.DexFile;
import org.jf.dexlib2.iface.Field;
import org.jf.dexlib2.iface.Method;
import org.jf.dexlib2.immutable.ImmutableClassDef;
import org.jf.dexlib2.immutable.ImmutableField;
import org.jf.dexlib2.immutable.value.ImmutableStringEncodedValue;
import org.jf.dexlib2.writer.io.MemoryDataStore;
import org.jf.dexlib2.writer.pool.DexPool;

/* JADX INFO: loaded from: classes3.dex */
public class DexPatcher {
    public static void patch(ApkModule m) throws Exception {
        ByteArrayOutputStream baos;
        ClassDef c;
        ByteArrayOutputStream baos2;
        Throwable th;
        List<String> dx_ns;
        Throwable th2;
        Iterator<String> it;
        byte[] d_bs;
        String pkg;
        ApkModule apkModule = m;
        List<String> dx_ns2 = new ArrayList<>();
        for (InputSource s : m.getInputSources()) {
            if (s.getName().endsWith(".dex")) {
                dx_ns2.add(s.getName());
            }
        }
        ArrayList arrayList = new ArrayList();
        Set<String> a_ts = new HashSet<>();
        String pkg2 = "nill";
        try {
            pkg2 = m.getPackageName();
        } catch (Exception e) {
        }
        InputStream i = EmbeddedResources.open("log.dex");
        if (i != null) {
            try {
                ByteArrayOutputStream baos3 = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                while (true) {
                    int len = i.read(buf);
                    if (len == -1) {
                        break;
                    } else {
                        baos3.write(buf, 0, len);
                    }
                }
                byte[] l_bs = baos3.toByteArray();
                File t_l_dx = File.createTempFile("log", ".dex");
                writeBytes(t_l_dx, l_bs);
                DexFile l_df = DexFileFactory.loadDexFile(t_l_dx, Opcodes.getDefault());
                t_l_dx.delete();
                for (ClassDef c2 : l_df.getClasses()) {
                    if ("Lcom/pairip/PairipLog;".equals(c2.getType())) {
                        List<Field> s_fs = new ArrayList<>();
                        Iterator<? extends Field> it2 = c2.getStaticFields().iterator();
                        while (it2.hasNext()) {
                            Field f = it2.next();
                            Iterator<? extends Field> it3 = it2;
                            if ("DIR_PATH".equals(f.getName())) {
                                String n_v = "/data/data/" + pkg2 + "/dictionary";
                                baos2 = baos3;
                                s_fs.add(new ImmutableField(f.getDefiningClass(), f.getName(), f.getType(), f.getAccessFlags(), new ImmutableStringEncodedValue(n_v), f.getAnnotations(), f.getHiddenApiRestrictions()));
                            } else {
                                baos2 = baos3;
                                s_fs.add(f);
                            }
                            it2 = it3;
                            baos3 = baos2;
                        }
                        baos = baos3;
                        arrayList.add(new ImmutableClassDef(c2.getType(), c2.getAccessFlags(), c2.getSuperclass(), c2.getInterfaces(), c2.getSourceFile(), c2.getAnnotations(), s_fs, c2.getInstanceFields(), c2.getDirectMethods(), c2.getVirtualMethods()));
                        c = c2;
                    } else {
                        baos = baos3;
                        c = c2;
                        arrayList.add(c);
                    }
                    a_ts.add(c.getType());
                    baos3 = baos;
                }
                System.out.println("[INFO] Added classes from log.dex " + pkg2);
            } finally {
            }
        }
        if (i != null) {
            i.close();
        }
        List<String> j_ts = new ArrayList<>();
        Iterator<String> it4 = dx_ns2.iterator();
        while (it4.hasNext()) {
            InputSource s2 = apkModule.getInputSource(it4.next());
            if (s2 != null) {
                InputStream i2 = s2.openStream();
                try {
                    ByteArrayOutputStream baos4 = new ByteArrayOutputStream();
                    byte[] buf2 = new byte[8192];
                    while (true) {
                        int len2 = i2.read(buf2);
                        it = it4;
                        if (len2 == -1) {
                            break;
                        }
                        try {
                            baos4.write(buf2, 0, len2);
                            it4 = it;
                        } catch (Throwable th3) {
                            th2 = th3;
                            if (i2 == null) {
                                throw th2;
                            }
                            try {
                                i2.close();
                                throw th2;
                            } catch (Throwable th4) {
                                th2.addSuppressed(th4);
                                throw th2;
                            }
                        }
                    }
                    byte[] d_bs2 = baos4.toByteArray();
                    if (i2 != null) {
                        i2.close();
                    }
                    File t_dx = File.createTempFile("temp", ".dex");
                    writeBytes(t_dx, d_bs2);
                    DexFile d_f = DexFileFactory.loadDexFile(t_dx, Opcodes.getDefault());
                    t_dx.delete();
                    for (ClassDef cd : d_f.getClasses()) {
                        if (!cd.getMethods().iterator().hasNext() && cd.getFields().iterator().hasNext() && "Ljava/lang/Object;".equals(cd.getSuperclass()) && cd.getAccessFlags() == 1) {
                            boolean o_t = true;
                            Iterator<? extends Field> it5 = cd.getFields().iterator();
                            while (true) {
                                if (!it5.hasNext()) {
                                    d_bs = d_bs2;
                                    pkg = pkg2;
                                    break;
                                }
                                Field f2 = it5.next();
                                d_bs = d_bs2;
                                pkg = pkg2;
                                if (f2.getAccessFlags() != 9) {
                                    o_t = false;
                                    break;
                                }
                                String t = f2.getType();
                                if (!t.equals("Ljava/lang/String;") && !t.equals("Ljava/lang/reflect/Method;")) {
                                    o_t = false;
                                    break;
                                } else if (f2.getInitialValue() != null) {
                                    o_t = false;
                                    break;
                                } else {
                                    d_bs2 = d_bs;
                                    pkg2 = pkg;
                                }
                            }
                            if (o_t) {
                                j_ts.add(cd.getType());
                            }
                            d_bs2 = d_bs;
                            pkg2 = pkg;
                        }
                    }
                    it4 = it;
                } catch (Throwable th5) {
                    th2 = th5;
                }
            }
        }
        System.out.println("[INFO] Found " + j_ts.size() + " junk classes");
        Iterator<String> it6 = dx_ns2.iterator();
        while (it6.hasNext()) {
            String dn = it6.next();
            InputSource s3 = apkModule.getInputSource(dn);
            if (s3 != null) {
                InputStream i3 = s3.openStream();
                try {
                    ByteArrayOutputStream baos5 = new ByteArrayOutputStream();
                    byte[] buf3 = new byte[8192];
                    while (true) {
                        int len3 = i3.read(buf3);
                        if (len3 == -1) {
                            break;
                        }
                        try {
                            baos5.write(buf3, 0, len3);
                        } catch (Throwable th6) {
                            th = th6;
                            if (i3 == null) {
                                throw th;
                            }
                            try {
                                i3.close();
                                throw th;
                            } catch (Throwable th7) {
                                th.addSuppressed(th7);
                                throw th;
                            }
                        }
                    }
                    byte[] d_bs3 = baos5.toByteArray();
                    if (i3 != null) {
                        i3.close();
                    }
                    File t_dx2 = File.createTempFile("temp", ".dex");
                    writeBytes(t_dx2, d_bs3);
                    DexFile d_f2 = DexFileFactory.loadDexFile(t_dx2, Opcodes.getDefault());
                    t_dx2.delete();
                    List<ClassDef> cds = new ArrayList<>();
                    boolean mod = false;
                    for (ClassDef cd2 : d_f2.getClasses()) {
                        if (!a_ts.contains(cd2.getType())) {
                            Iterator<String> it7 = it6;
                            if ("Lcom/pairip/StartupLauncher;".equals(cd2.getType())) {
                                cds.add(patchLauncher.patchStartupLauncher(cd2, j_ts));
                                mod = true;
                                dx_ns = dx_ns2;
                            } else if ("Lcom/pairip/SignatureCheck;".equals(cd2.getType()) || "Lcom/pairip/licensecheck/LicenseClient;".equals(cd2.getType()) || "Lcom/pairip/licensecheck3/LicenseClientV3;".equals(cd2.getType())) {
                                boolean mod2 = true;
                                List<Method> d_ms = new ArrayList<>();
                                for (Method method : cd2.getDirectMethods()) {
                                    d_ms.add(patchM.patchMethodIfTarget(method));
                                    mod2 = mod2;
                                }
                                boolean mod3 = mod2;
                                List<Method> v_ms = new ArrayList<>();
                                for (Method method2 : cd2.getVirtualMethods()) {
                                    v_ms.add(patchM.patchMethodIfTarget(method2));
                                    dx_ns2 = dx_ns2;
                                }
                                dx_ns = dx_ns2;
                                cds.add(new ImmutableClassDef(cd2.getType(), cd2.getAccessFlags(), cd2.getSuperclass(), cd2.getInterfaces(), cd2.getSourceFile(), cd2.getAnnotations(), cd2.getStaticFields(), cd2.getInstanceFields(), d_ms, v_ms));
                                mod = mod3;
                            } else {
                                cds.add(cd2);
                                dx_ns = dx_ns2;
                            }
                            it6 = it7;
                            dx_ns2 = dx_ns;
                        }
                    }
                    Iterator<String> it8 = it6;
                    List<String> dx_ns3 = dx_ns2;
                    if (dn.equals("classes.dex") && !arrayList.isEmpty()) {
                        cds.addAll(arrayList);
                        mod = true;
                    }
                    if (mod) {
                        MemoryDataStore ds = new MemoryDataStore();
                        DexPool dp = new DexPool(Opcodes.getDefault());
                        Iterator<ClassDef> it9 = cds.iterator();
                        while (it9.hasNext()) {
                            dp.internClass(it9.next());
                        }
                        dp.writeTo(ds);
                        byte[] r_bs = Arrays.copyOf(ds.getData(), ds.getSize());
                        apkModule.add(new ByteInputSource(r_bs, dn));
                        System.out.println("[BUILD] Patched " + dn);
                    }
                    apkModule = m;
                    it6 = it8;
                    dx_ns2 = dx_ns3;
                } catch (Throwable th8) {
                    th = th8;
                }
            }
        }
    }

    private static void writeBytes(File file, byte[] data) throws Exception {
        FileOutputStream outputStream = new FileOutputStream(file);
        try {
            outputStream.write(data);
        } finally {
            outputStream.close();
        }
    }
}
