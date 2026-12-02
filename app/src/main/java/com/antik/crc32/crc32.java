package com.antik.crc32;

import com.antik.crc32.hyper.DHeader;
import com.antik.crc32.hyper.Directory;
import com.antik.crc32.hyper.TFileHeader;
import com.antik.crc32.hyper.ZipSignature;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.LinkedHashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes3.dex */
public class crc32 extends JVMCasting {
    public static Map<String, long[]> readDexCrcInfo(File apkFile) throws IOException {
        long centralDirectoryEnd;
        Map<String, long[]> dexInfoMap = new LinkedHashMap<>();
        RandomAccessFile file = new RandomAccessFile(apkFile, "r");
        try {
            long endOfCentralDirectory = findEndOfCentralDirectory(file);
            if (endOfCentralDirectory < 0) {
                return dexInfoMap;
            }
            file.seek(((long) Directory.CENTRAL_DIRECTORY_SIZE.offset) + endOfCentralDirectory);
            long centralDirectorySize = Casting.unsignedInt(readIntLE(file));
            file.seek(((long) Directory.CENTRAL_DIRECTORY_OFFSET.offset) + endOfCentralDirectory);
            long centralDirectoryOffset = Casting.unsignedInt(readIntLE(file));
            long headerPosition = centralDirectoryOffset;
            for (long centralDirectoryEnd2 = centralDirectoryOffset + centralDirectorySize; headerPosition < centralDirectoryEnd2; centralDirectoryEnd2 = centralDirectoryEnd) {
                file.seek(headerPosition);
                if (readIntLE(file) != ZipSignature.CENTRAL_DIRECTORY_HEADER.value) {
                    break;
                }
                file.seek(((long) DHeader.CRC32_OFFSET.offset) + headerPosition);
                long crc32Value = Casting.unsignedInt(readIntLE(file));
                long endOfCentralDirectory2 = endOfCentralDirectory;
                file.seek(((long) DHeader.FILE_NAME_LENGTH.offset) + headerPosition);
                int fileNameLength = readShortLE(file);
                file.seek(((long) DHeader.EXTRA_FIELD_LENGTH.offset) + headerPosition);
                int extraFieldLength = readShortLE(file);
                file.seek(((long) DHeader.COMMENT_LENGTH.offset) + headerPosition);
                int commentLength = readShortLE(file);
                long centralDirectorySize2 = centralDirectorySize;
                file.seek(((long) DHeader.LOCAL_HEADER_OFFSET.offset) + headerPosition);
                long localHeaderOffset = Casting.unsignedInt(readIntLE(file));
                byte[] fileNameBytes = new byte[fileNameLength];
                long centralDirectoryOffset2 = centralDirectoryOffset;
                file.seek(((long) DHeader.HEADER_SIZE.offset) + headerPosition);
                file.readFully(fileNameBytes);
                String fileName = new String(fileNameBytes, "UTF-8");
                if (fileName.startsWith("classes") && fileName.endsWith(".dex")) {
                    centralDirectoryEnd = centralDirectoryEnd2;
                    long centralDirectoryEnd3 = DHeader.CRC32_OFFSET.offset;
                    long[] info = {centralDirectoryEnd3 + headerPosition, ((long) TFileHeader.CRC32_OFFSET.offset) + localHeaderOffset, crc32Value};
                    dexInfoMap.put(fileName, info);
                } else {
                    centralDirectoryEnd = centralDirectoryEnd2;
                }
                long localHeaderOffset2 = fileNameLength;
                headerPosition = ((long) DHeader.HEADER_SIZE.offset) + headerPosition + localHeaderOffset2 + ((long) extraFieldLength) + ((long) commentLength);
                endOfCentralDirectory = endOfCentralDirectory2;
                centralDirectorySize = centralDirectorySize2;
                centralDirectoryOffset = centralDirectoryOffset2;
            }
            return dexInfoMap;
        } finally {
            file.close();
        }
    }

    public static void patch(File sourceApk, File targetApk) throws IOException {
        Map<String, long[]> sourceDexInfo = readDexCrcInfo(sourceApk);
        Map<String, long[]> targetDexInfo = readDexCrcInfo(targetApk);
        if (sourceDexInfo.isEmpty() || targetDexInfo.isEmpty()) {
            System.out.println("[CRC] No dex files found");
            return;
        }
        RandomAccessFile targetFile = new RandomAccessFile(targetApk, "rw");
        boolean patched = false;
        try {
            for (String dexName : sourceDexInfo.keySet()) {
                long[] sourceInfo = sourceDexInfo.get(dexName);
                long[] targetInfo = targetDexInfo.get(dexName);
                if (targetInfo != null && targetInfo[2] != sourceInfo[2]) {
                    int newCrc32 = (int) sourceInfo[2];
                    targetFile.seek(targetInfo[0]);
                    writeIntLE(targetFile, newCrc32);
                    targetFile.seek(targetInfo[1]);
                    writeIntLE(targetFile, newCrc32);
                    patched = true;
                    System.out.println("[CRC] Patched: " + dexName);
                }
            }
            if (patched) {
                System.out.println("[CRC] Patched dex CRC values from source APK");
            }
        } finally {
            targetFile.close();
        }
    }
}
