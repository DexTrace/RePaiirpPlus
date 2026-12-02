package com.antik.utils;

import com.reandroid.apk.ApkModule;
import java.io.File;
import java.io.IOException;

/* JADX INFO: loaded from: classes3.dex */
public class loading {
    private static final int BAR_SIZE = 36;

    public interface ProgressListener {
        void onProgress(int i);
    }

    public static void progress(ApkModule apk, File out) throws IOException {
        progress(apk, out, null);
    }

    public static void progress(final ApkModule apk, final File out, final ProgressListener listener) throws IOException {
        if (apk == null) throw new IOException("ApkModule is null");
        if (out == null) throw new IOException("Output file is null");
        File parent = out.getParentFile();
        if (parent != null && !parent.exists()) parent.mkdirs();

        final java.util.concurrent.atomic.AtomicInteger last = new java.util.concurrent.atomic.AtomicInteger(-1);
        final java.util.concurrent.atomic.AtomicLong written = new java.util.concurrent.atomic.AtomicLong(0);
        try {
            // Prefer ARSCLib write with progress if available; fall back to simple write.
            apk.writeApk(out, new com.reandroid.archive.WriteProgress() {
                @Override
                public void onCompressFile(String path, int method, long length) {
                    if (listener == null) return;
                    long w = written.addAndGet(length > 0 ? length : 0);
                    // no total known; report activity in coarse steps
                    int p = last.get();
                    if (p < 0) p = 0;
                    p = Math.min(99, p + 1);
                    if (p != last.getAndSet(p)) {
                        try { listener.onProgress(p); } catch (Throwable ignored) {}
                    }
                }
            });
        } catch (Throwable t) {
            // Fallback: simple write
            try {
                apk.writeApk(out);
            } catch (Throwable t2) {
                IOException io = new IOException("Failed to write APK: " + t2.getMessage());
                io.initCause(t2);
                throw io;
            }
        }
        if (listener != null) {
            try { listener.onProgress(100); } catch (Throwable ignored) {}
        }
    }
}
