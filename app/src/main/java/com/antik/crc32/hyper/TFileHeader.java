package com.antik.crc32.hyper;

/* JADX INFO: loaded from: classes3.dex */
public enum TFileHeader {
    CRC32_OFFSET(14);

    public final int offset;

    TFileHeader(int offset) {
        this.offset = offset;
    }
}
