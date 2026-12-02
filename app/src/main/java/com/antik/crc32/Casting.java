package com.antik.crc32;

import com.antik.logCat;

/* JADX INFO: loaded from: classes3.dex */
public final class Casting implements logCat {
    public static final int BYTE_MASK = 255;
    public static final int BYTE_SHIFT_1 = 8;
    public static final int BYTE_SHIFT_2 = 16;
    public static final int BYTE_SHIFT_3 = 24;
    public static final int INT_BYTE_COUNT = 4;
    public static final long UNSIGNED_INT_MASK = 4294967295L;
    public static final long ZIP_EOCD_MIN_SIZE = 22;
    public static final long ZIP_EOCD_SEARCH_RANGE = 65557;
    public static final long ZIP_MAX_COMMENT_SIZE = 65535;

    private Casting() {
    }

    public static long unsignedInt(int value) {
        return ((long) value) & 4294967295L;
    }
}
