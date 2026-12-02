package top.niunaijun.blackbox.utils;
import java.io.*;
public class FileUtils {
    public static void copyFile(File src, File dst) throws IOException {
        File p = dst.getParentFile(); if (p != null) p.mkdirs();
        try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192]; int r; while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
        }
    }
}
