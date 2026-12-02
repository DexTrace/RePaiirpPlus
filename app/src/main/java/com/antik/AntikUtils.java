package com.antik;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/* JADX INFO: loaded from: classes3.dex */
public class AntikUtils {
    public static void ex_apks(File zf, File dd) throws Exception {
        ZipFile z = new ZipFile(zf);
        try {
            Enumeration<? extends ZipEntry> es = z.entries();
            while (es.hasMoreElements()) {
                ZipEntry e = es.nextElement();
                if (e.getName().endsWith(".apk")) {
                    File of = new File(dd, new File(e.getName()).getName());
                    InputStream i = z.getInputStream(e);
                    try {
                        FileOutputStream fo = new FileOutputStream(of);
                        try {
                            byte[] b = new byte[8192];
                            while (true) {
                                int l = i.read(b);
                                if (l <= 0) {
                                    break;
                                } else {
                                    fo.write(b, 0, l);
                                }
                            }
                            fo.close();
                            if (i != null) {
                                i.close();
                            }
                        } finally {
                        }
                    } finally {
                    }
                }
            }
            z.close();
        } catch (Throwable th) {
            try {
                z.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }
}
