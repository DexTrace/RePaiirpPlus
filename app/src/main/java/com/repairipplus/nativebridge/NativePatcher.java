package com.repairipplus.nativebridge;

/**
 * JNI bridge to C/C++ native patching engine (libnativepatcher.so).
 * Extra native patching capabilities beyond basic string/pattern replacement.
 */
public final class NativePatcher {
    static { System.loadLibrary("nativepatcher"); }
    private NativePatcher() {}

    /** Replace all occurrences of an ASCII string in a file with same-length string. Returns count or -1. */
    public static native int patchElfStringInFile(String path, String from, String to);

    /** Replace all occurrences of byte pattern in a file with same-length pattern. Returns count or -1. */
    public static native int patchHexPatternInFile(String path, byte[] from, byte[] to);

    /** Neutralize exported FUNC/GNU_IFUNC symbols whose name contains token (e.g. "pairip", "JNI_OnLoad")
     *  by patching entry to RET (AArch64). Extend in C++ for more ABIs/strategies. Returns patched count or -1. */
    public static native int neutralizeExportsByTokenInFile(String path, String token);

    /** Advanced PairIP ELF patching in C++ (DT_NEEDED defang, init neutralization, marker strings,
     *  and export/entry neutralization for pairip/ExecuteProgram/JNI_OnLoad/VM/license tokens). */
    public static native int advancedPairipPatchInFile(String path);
}
