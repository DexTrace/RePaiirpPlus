package com.antik.crc32.hyper;

/* JADX INFO: loaded from: classes3.dex */
public enum ZipSignature {
    CENTRAL_DIRECTORY_HEADER(33639248),
    END_OF_CENTRAL_DIRECTORY(101010256);

    public final int value;

    ZipSignature(int value) {
        this.value = value;
    }
}
