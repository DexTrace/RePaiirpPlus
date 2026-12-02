package com.antik.crc32;

import com.antik.crc32.hyper.ZipSignature;
import java.io.IOException;
import java.io.RandomAccessFile;

/* JADX INFO: loaded from: classes3.dex */
public class JVMCasting {
    public static int readIntLE(RandomAccessFile file) throws IOException {
        int b1 = readByte(file);
        int b2 = readByte(file);
        int b3 = readByte(file);
        int b4 = readByte(file);
        return (b2 << 8) | b1 | (b3 << 16) | (b4 << 24);
    }

    public static int readShortLE(RandomAccessFile file) throws IOException {
        int b1 = readByte(file);
        int b2 = readByte(file);
        return (b2 << 8) | b1;
    }

    public static void writeIntLE(RandomAccessFile file, int value) throws IOException {
        file.write(value & 255);
        file.write((value >> 8) & 255);
        file.write((value >> 16) & 255);
        file.write((value >> 24) & 255);
    }

    public static long findEndOfCentralDirectory(RandomAccessFile file) throws IOException {
        long fileSize = file.length();
        long searchStart = fileSize - Casting.ZIP_EOCD_SEARCH_RANGE;
        if (searchStart < 0) {
            searchStart = 0;
        }
        for (long position = fileSize - 4; position >= searchStart; position--) {
            file.seek(position);
            if (readIntLE(file) == ZipSignature.END_OF_CENTRAL_DIRECTORY.value) {
                return position;
            }
        }
        return -1L;
    }

    private static int readByte(RandomAccessFile file) throws IOException {
        int value = file.read();
        if (value < 0) {
            throw new IOException("Unexpected end of file");
        }
        return value & 255;
    }
}
