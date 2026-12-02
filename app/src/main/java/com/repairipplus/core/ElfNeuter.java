package com.repairipplus.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Minimal in-Java ELF neuterer for PairIP protection libs (CLI-safe, no JNI).
 * Focus: ELF64/ELF32 little-endian. Zeros .init_array, patches DT_INIT target,
 * and patches matching exported function symbols to RET/stub so lib remains loadable
 * but PairIP entrypoints (JNI_OnLoad, ExecuteProgram, pairip, license, vm) become no-ops.
 */
public final class ElfNeuter {
    private ElfNeuter() {}

    private static final byte[] ELFMAG = {0x7f, 'E', 'L', 'F'};
    private static final int EI_CLASS = 4;
    private static final int ELFCLASS32 = 1;
    private static final int ELFCLASS64 = 2;
    private static final int EI_DATA = 5;
    private static final int ELFDATA2LSB = 1;

    private static final int PT_LOAD = 1;
    private static final int PT_DYNAMIC = 2;

    private static final long DT_NULL = 0;
    private static final long DT_NEEDED = 1;
    private static final long DT_STRTAB = 5;
    private static final long DT_INIT = 12;
    private static final long DT_INIT_ARRAY = 25;
    private static final long DT_INIT_ARRAYSZ = 27;

    private static final int SHT_SYMTAB = 2;
    private static final int SHT_STRTAB = 3;
    private static final int SHT_DYNSYM = 11;

    private static final int STT_FUNC = 2;
    private static final int STT_GNU_IFUNC = 10;

    private static final byte[] AARCH64_RET = new byte[]{(byte)0xC0, 0x03, 0x5F, (byte)0xD6};
    private static final byte[] X86_RET = new byte[]{(byte)0xC3, (byte)0x90, (byte)0x90, (byte)0x90};

    public static byte[] neuterPairipLib(byte[] in) {
        if (in == null || in.length < 16) return in;
        if (in[0] != ELFMAG[0] || in[1] != ELFMAG[1] || in[2] != ELFMAG[2] || in[3] != ELFMAG[3]) return in;
        if (in[EI_DATA] != ELFDATA2LSB) return in; // keep simple
        byte[] buf = Arrays.copyOf(in, in.length);
        try {
            if (in[EI_CLASS] == ELFCLASS64) neuter64(buf);
            else if (in[EI_CLASS] == ELFCLASS32) neuter32(buf);
        } catch (Throwable ignored) {}
        return buf;
    }

    /**
     * Patch caller libs so they do not depend on/call libpairipcore:
     * - retarget DT_NEEDED entries referencing pairipcore to an existing benign lib (e.g. libc.so)
     * - same-length string defang for "libpairipcore.so" and key PairIP markers (dlopen/name checks)
     * - neutralize matching exported/init entrypoints (best-effort)
     */
    public static byte[] defangPairipReferences(byte[] in) {
        if (in == null || in.length < 16) return in;
        if (in[0] != ELFMAG[0] || in[1] != ELFMAG[1] || in[2] != ELFMAG[2] || in[3] != ELFMAG[3]) return in;
        if (in[EI_DATA] != ELFDATA2LSB) return in;
        byte[] buf = Arrays.copyOf(in, in.length);
        try {
            // 1) Retarget DT_NEEDED entries referencing PairIP core -> existing benign lib while names are intact
            if (in[EI_CLASS] == ELFCLASS64) {
                retargetNeeded64(buf, "pairip", new String[]{"libc.so", "libdl.so", "libm.so", "liblog.so"});
            } else if (in[EI_CLASS] == ELFCLASS32) {
                retargetNeeded32(buf, "pairip", new String[]{"libc.so", "libdl.so", "libm.so", "liblog.so"});
            }

            // 2) Same-length string replacements to break dlopen/name checks and embedded refs
            replaceAsciiSameLen(buf, "libpairipcore.so", "libpa1r1pcore.so");
            replaceAsciiSameLen(buf, "libpairip_core.so", "libpa1r1p_core.so");
            replaceAsciiSameLen(buf, "ExecuteProgram", "Execut3Program");
            replaceAsciiSameLen(buf, "executeProgram", "execut3Program");
            replaceAsciiSameLen(buf, "com/pairip/", "com/pa1r1p/");
            replaceAsciiSameLen(buf, "com.pairip.", "com.pa1r1p.");
            replaceAsciiSameLen(buf, "pairipcore", "pa1r1pcore");
            replaceAsciiSameLen(buf, "PairipCore", "Pa1r1pCore");
            replaceAsciiSameLen(buf, "PAIRIPCORE", "PA1R1PCORE");

            // 3) Neutralize init/exports where applicable
            if (in[EI_CLASS] == ELFCLASS64) neuter64(buf);
            else if (in[EI_CLASS] == ELFCLASS32) neuter32(buf);
        } catch (Throwable ignored) {}
        return buf;
    }

    private static void replaceAsciiSameLen(byte[] buf, String from, String to) {
        if (from == null || to == null || from.length() == 0 || from.length() != to.length()) return;
        byte[] f = from.getBytes(StandardCharsets.US_ASCII);
        byte[] t = to.getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= buf.length - f.length; i++) {
            for (int j = 0; j < f.length; j++) if (buf[i + j] != f[j]) continue outer;
            System.arraycopy(t, 0, buf, i, t.length);
            i += f.length - 1;
        }
    }

    private static boolean isTargetSymbol(String name) {
        if (name == null) return false;
        String n = name.toLowerCase();
        return n.contains("pairip") || n.contains("executeprogram") || n.contains("executep")
                || n.equals("jni_onload") || n.contains("license") || n.contains("vmencrypt")
                || n.contains("keyimport") || n.contains("antitamper");
    }

    // --- ELF64 ---
    private static void neuter64(byte[] buf) {
        ByteBuffer b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.length < 64) return;
        long e_phoff = b.getLong(32);
        int e_phentsize = b.getShort(54) & 0xffff;
        int e_phnum = b.getShort(56) & 0xffff;
        long e_shoff = b.getLong(40);
        int e_shentsize = b.getShort(58) & 0xffff;
        int e_shnum = b.getShort(60) & 0xffff;
        int e_machine = b.getShort(18) & 0xffff;

        // dynamic: init/init_array
        long dynOff = 0, dynSz = 0;
        for (int i = 0; i < e_phnum; i++) {
            long po = e_phoff + (long) i * e_phentsize;
            if (po + 56 > buf.length) break;
            int p_type = b.getInt((int) po);
            if (p_type == PT_DYNAMIC) { dynOff = b.getLong((int) po + 8); dynSz = b.getLong((int) po + 32); break; }
        }
        long init = 0, initArr = 0, initArrSz = 0;
        if (dynOff > 0 && dynOff + dynSz <= buf.length) {
            for (long o = dynOff; o + 16 <= dynOff + dynSz; o += 16) {
                long tag = b.getLong((int) o);
                long val = b.getLong((int) o + 8);
                if (tag == DT_NULL) break;
                if (tag == DT_INIT) init = val;
                else if (tag == DT_INIT_ARRAY) initArr = val;
                else if (tag == DT_INIT_ARRAYSZ) initArrSz = val;
            }
        }
        if (initArr != 0 && initArrSz > 0) {
            int off = vaToOff64(b, e_phoff, e_phentsize, e_phnum, initArr);
            if (off >= 0) {
                int len = (int) Math.min(initArrSz, (long) buf.length - off);
                if (len > 0) Arrays.fill(buf, off, off + len, (byte) 0);
            }
        }
        if (init != 0) {
            int off = vaToOff64(b, e_phoff, e_phentsize, e_phnum, init);
            patchRet(buf, off, e_machine, true);
        }

        // symbols (dynsym + symtab)
        if (e_shoff <= 0 || e_shentsize <= 0) return;
        for (int i = 0; i < e_shnum; i++) {
            long sh = e_shoff + (long) i * e_shentsize;
            if (sh + 64 > buf.length) break;
            int sh_type = b.getInt((int) sh + 4);
            if (sh_type != SHT_DYNSYM && sh_type != SHT_SYMTAB) continue;
            long sh_offset = b.getLong((int) sh + 24);
            long sh_size = b.getLong((int) sh + 32);
            int sh_link = b.getInt((int) sh + 40);
            long sh_entsize = b.getLong((int) sh + 56);
            if (sh_entsize <= 0 || sh_link < 0 || sh_link >= e_shnum) continue;
            long strh = e_shoff + (long) sh_link * e_shentsize;
            if (strh + 64 > buf.length) continue;
            long strOff = b.getLong((int) strh + 24);
            long strSz = b.getLong((int) strh + 32);
            long n = sh_size / sh_entsize;
            for (long k = 0; k < n; k++) {
                long so = sh_offset + k * sh_entsize;
                if (so + 24 > buf.length) break;
                int st_name = b.getInt((int) so);
                int st_info = buf[(int) so + 4] & 0xff;
                int stt = st_info & 0xf;
                long st_value = b.getLong((int) so + 8);
                if (st_name == 0 || st_value == 0) continue;
                if (stt != STT_FUNC && stt != STT_GNU_IFUNC) continue;
                String name = readStr(buf, (int) (strOff + st_name), (int) strSz);
                if (!isTargetSymbol(name)) continue;
                int off = vaToOff64(b, e_phoff, e_phentsize, e_phnum, st_value);
                patchRet(buf, off, e_machine, true);
            }
        }
    }

    private static int vaToOff64(ByteBuffer b, long e_phoff, int entsz, int num, long va) {
        byte[] buf = b.array();
        for (int i = 0; i < num; i++) {
            long po = e_phoff + (long) i * entsz;
            if (po + 56 > buf.length) break;
            int p_type = b.getInt((int) po);
            if (p_type != PT_LOAD) continue;
            long p_offset = b.getLong((int) po + 8);
            long p_vaddr = b.getLong((int) po + 16);
            long p_filesz = b.getLong((int) po + 32);
            long p_memsz = b.getLong((int) po + 40);
            long span = Math.min(p_filesz, p_memsz);
            if (va >= p_vaddr && va < p_vaddr + span) {
                long off = p_offset + (va - p_vaddr);
                if (off >= 0 && off < buf.length) return (int) off;
            }
        }
        return -1;
    }

    // --- ELF32 (basic) ---
    private static void neuter32(byte[] buf) {
        ByteBuffer b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.length < 52) return;
        int e_phoff = b.getInt(28);
        int e_phentsize = b.getShort(42) & 0xffff;
        int e_phnum = b.getShort(44) & 0xffff;
        int e_shoff = b.getInt(32);
        int e_shentsize = b.getShort(46) & 0xffff;
        int e_shnum = b.getShort(48) & 0xffff;
        int e_machine = b.getShort(18) & 0xffff;

        int dynOff = 0, dynSz = 0;
        for (int i = 0; i < e_phnum; i++) {
            int po = e_phoff + i * e_phentsize;
            if (po + 32 > buf.length) break;
            int p_type = b.getInt(po);
            if (p_type == PT_DYNAMIC) { dynOff = b.getInt(po + 4); dynSz = b.getInt(po + 16); break; }
        }
        int init = 0, initArr = 0, initArrSz = 0;
        if (dynOff > 0 && dynOff + dynSz <= buf.length) {
            for (int o = dynOff; o + 8 <= dynOff + dynSz; o += 8) {
                int tag = b.getInt(o);
                int val = b.getInt(o + 4);
                if (tag == DT_NULL) break;
                if (tag == DT_INIT) init = val;
                else if (tag == DT_INIT_ARRAY) initArr = val;
                else if (tag == DT_INIT_ARRAYSZ) initArrSz = val;
            }
        }
        if (initArr != 0 && initArrSz > 0) {
            int off = vaToOff32(b, e_phoff, e_phentsize, e_phnum, initArr & 0xffffffffL);
            if (off >= 0) {
                int len = Math.min(initArrSz, buf.length - off);
                if (len > 0) Arrays.fill(buf, off, off + len, (byte) 0);
            }
        }
        if (init != 0) {
            int off = vaToOff32(b, e_phoff, e_phentsize, e_phnum, init & 0xffffffffL);
            patchRet(buf, off, e_machine, false);
        }
        if (e_shoff <= 0 || e_shentsize <= 0) return;
        for (int i = 0; i < e_shnum; i++) {
            int sh = e_shoff + i * e_shentsize;
            if (sh + 40 > buf.length) break;
            int sh_type = b.getInt(sh + 4);
            if (sh_type != SHT_DYNSYM && sh_type != SHT_SYMTAB) continue;
            int sh_offset = b.getInt(sh + 16);
            int sh_size = b.getInt(sh + 20);
            int sh_link = b.getInt(sh + 24);
            int sh_entsize = b.getInt(sh + 36);
            if (sh_entsize <= 0 || sh_link < 0 || sh_link >= e_shnum) continue;
            int strh = e_shoff + sh_link * e_shentsize;
            if (strh + 40 > buf.length) continue;
            int strOff = b.getInt(strh + 16);
            int strSz = b.getInt(strh + 20);
            int n = sh_size / sh_entsize;
            for (int k = 0; k < n; k++) {
                int so = sh_offset + k * sh_entsize;
                if (so + 16 > buf.length) break;
                int st_name = b.getInt(so);
                int st_info = buf[so + 12] & 0xff;
                int stt = st_info & 0xf;
                int st_value = b.getInt(so + 4);
                if (st_name == 0 || st_value == 0) continue;
                if (stt != STT_FUNC && stt != STT_GNU_IFUNC) continue;
                String name = readStr(buf, strOff + st_name, strSz);
                if (!isTargetSymbol(name)) continue;
                int off = vaToOff32(b, e_phoff, e_phentsize, e_phnum, st_value & 0xffffffffL);
                patchRet(buf, off, e_machine, false);
            }
        }
    }

    private static int vaToOff32(ByteBuffer b, int e_phoff, int entsz, int num, long va) {
        byte[] buf = b.array();
        for (int i = 0; i < num; i++) {
            int po = e_phoff + i * entsz;
            if (po + 32 > buf.length) break;
            int p_type = b.getInt(po);
            if (p_type != PT_LOAD) continue;
            long p_offset = b.getInt(po + 4) & 0xffffffffL;
            long p_vaddr = b.getInt(po + 8) & 0xffffffffL;
            long p_filesz = b.getInt(po + 16) & 0xffffffffL;
            long p_memsz = b.getInt(po + 20) & 0xffffffffL;
            long span = Math.min(p_filesz, p_memsz);
            if (va >= p_vaddr && va < p_vaddr + span) {
                long off = p_offset + (va - p_vaddr);
                if (off >= 0 && off < buf.length) return (int) off;
            }
        }
        return -1;
    }

    private static void patchRet(byte[] buf, int off, int machine, boolean is64) {
        if (off < 0 || off + 4 > buf.length) return;
        // 183 = EM_AARCH64, 40 = EM_ARM, 62 = EM_X86_64, 3 = EM_386
        if (machine == 183 || (is64 && machine == 0)) {
            System.arraycopy(AARCH64_RET, 0, buf, off, 4);
        } else if (machine == 62 || machine == 3) {
            System.arraycopy(X86_RET, 0, buf, off, 4);
        } else if (is64) {
            // default to aarch64 ret for 64-bit unknown in Android context
            System.arraycopy(AARCH64_RET, 0, buf, off, 4);
        } else {
            // ARM32: BX LR = 1E FF 2F E1
            buf[off] = 0x1E; buf[off+1] = (byte)0xFF; buf[off+2] = 0x2F; buf[off+3] = (byte)0xE1;
        }
    }

    private static String readStr(byte[] buf, int off, int maxSz) {
        if (off < 0 || off >= buf.length) return null;
        int end = off;
        int lim = Math.min(buf.length, maxSz > 0 ? Math.min(buf.length, off + maxSz) : buf.length);
        while (end < lim && buf[end] != 0) end++;
        return new String(buf, off, end - off, StandardCharsets.US_ASCII);
    }

    // ---- DT_NEEDED retargeting ----
    private static int findStrInDynStr64(ByteBuffer b, byte[] buf, long e_phoff, int e_phentsize, int e_phnum, String needle) {
        long dynOff = 0, dynSz = 0;
        for (int i = 0; i < e_phnum; i++) {
            long po = e_phoff + (long) i * e_phentsize;
            if (po + 56 > buf.length) break;
            if (b.getInt((int) po) == PT_DYNAMIC) { dynOff = b.getLong((int) po + 8); dynSz = b.getLong((int) po + 32); break; }
        }
        if (dynOff <= 0 || dynOff + dynSz > buf.length) return -1;
        long strtabVa = 0;
        for (long o = dynOff; o + 16 <= dynOff + dynSz; o += 16) {
            long tag = b.getLong((int) o); long val = b.getLong((int) o + 8);
            if (tag == DT_NULL) break;
            if (tag == DT_STRTAB) { strtabVa = val; break; }
        }
        if (strtabVa == 0) return -1;
        int strtabOff = vaToOff64(b, e_phoff, e_phentsize, e_phnum, strtabVa);
        if (strtabOff < 0) return -1;
        byte[] nb = needle.getBytes(StandardCharsets.US_ASCII);
        // scan a reasonable window in dynstr area (up to end of file chunk)
        int limit = Math.min(buf.length - nb.length, strtabOff + 0x4000);
        for (int i = strtabOff; i <= limit; i++) {
            boolean ok = true;
            for (int j = 0; j < nb.length; j++) { if (buf[i + j] != nb[j]) { ok = false; break; } }
            if (ok && (i + nb.length >= buf.length || buf[i + nb.length] == 0)) return i - strtabOff; // offset relative to strtab
        }
        return -1;
    }

    private static void retargetNeeded64(byte[] buf, String badContains, String[] replacements) {
        ByteBuffer b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.length < 64) return;
        long e_phoff = b.getLong(32); int e_phentsize = b.getShort(54) & 0xffff; int e_phnum = b.getShort(56) & 0xffff;
        long dynOff = 0, dynSz = 0;
        for (int i = 0; i < e_phnum; i++) {
            long po = e_phoff + (long) i * e_phentsize;
            if (po + 56 > buf.length) break;
            if (b.getInt((int) po) == PT_DYNAMIC) { dynOff = b.getLong((int) po + 8); dynSz = b.getLong((int) po + 32); break; }
        }
        if (dynOff <= 0 || dynOff + dynSz > buf.length) return;
        long strtabVa = 0;
        for (long o = dynOff; o + 16 <= dynOff + dynSz; o += 16) {
            long tag = b.getLong((int) o); long val = b.getLong((int) o + 8);
            if (tag == DT_NULL) break; if (tag == DT_STRTAB) { strtabVa = val; break; }
        }
        if (strtabVa == 0) return;
        int strtabOff = vaToOff64(b, e_phoff, e_phentsize, e_phnum, strtabVa);
        if (strtabOff < 0) return;
        // find replacement offset
        int replOff = -1;
        for (String r : replacements) { replOff = findStrInDynStr64(b, buf, e_phoff, e_phentsize, e_phnum, r); if (replOff >= 0) break; }
        if (replOff < 0) return;
        for (long o = dynOff; o + 16 <= dynOff + dynSz; o += 16) {
            long tag = b.getLong((int) o); long val = b.getLong((int) o + 8);
            if (tag == DT_NULL) break;
            if (tag != DT_NEEDED) continue;
            int nameOff = strtabOff + (int) val;
            String name = readStr(buf, nameOff, buf.length - nameOff);
            if (name != null && name.toLowerCase().contains(badContains)) {
                b.putLong((int) o + 8, (long) replOff);
            }
        }
    }

    private static int findStrInDynStr32(ByteBuffer b, byte[] buf, int e_phoff, int e_phentsize, int e_phnum, String needle) {
        int dynOff = 0, dynSz = 0;
        for (int i = 0; i < e_phnum; i++) {
            int po = e_phoff + i * e_phentsize;
            if (po + 32 > buf.length) break;
            if (b.getInt(po) == PT_DYNAMIC) { dynOff = b.getInt(po + 4); dynSz = b.getInt(po + 16); break; }
        }
        if (dynOff <= 0 || dynOff + dynSz > buf.length) return -1;
        int strtabVa = 0;
        for (int o = dynOff; o + 8 <= dynOff + dynSz; o += 8) {
            int tag = b.getInt(o); int val = b.getInt(o + 4);
            if (tag == DT_NULL) break; if (tag == DT_STRTAB) { strtabVa = val; break; }
        }
        if (strtabVa == 0) return -1;
        int strtabOff = vaToOff32(b, e_phoff, e_phentsize, e_phnum, strtabVa & 0xffffffffL);
        if (strtabOff < 0) return -1;
        byte[] nb = needle.getBytes(StandardCharsets.US_ASCII);
        int limit = Math.min(buf.length - nb.length, strtabOff + 0x4000);
        for (int i = strtabOff; i <= limit; i++) {
            boolean ok = true;
            for (int j = 0; j < nb.length; j++) { if (buf[i + j] != nb[j]) { ok = false; break; } }
            if (ok && (i + nb.length >= buf.length || buf[i + nb.length] == 0)) return i - strtabOff;
        }
        return -1;
    }

    private static void retargetNeeded32(byte[] buf, String badContains, String[] replacements) {
        ByteBuffer b = ByteBuffer.wrap(buf).order(ByteOrder.LITTLE_ENDIAN);
        if (buf.length < 52) return;
        int e_phoff = b.getInt(28); int e_phentsize = b.getShort(42) & 0xffff; int e_phnum = b.getShort(44) & 0xffff;
        int dynOff = 0, dynSz = 0;
        for (int i = 0; i < e_phnum; i++) {
            int po = e_phoff + i * e_phentsize;
            if (po + 32 > buf.length) break;
            if (b.getInt(po) == PT_DYNAMIC) { dynOff = b.getInt(po + 4); dynSz = b.getInt(po + 16); break; }
        }
        if (dynOff <= 0 || dynOff + dynSz > buf.length) return;
        int strtabVa = 0;
        for (int o = dynOff; o + 8 <= dynOff + dynSz; o += 8) {
            int tag = b.getInt(o); int val = b.getInt(o + 4);
            if (tag == DT_NULL) break; if (tag == DT_STRTAB) { strtabVa = val; break; }
        }
        if (strtabVa == 0) return;
        int strtabOff = vaToOff32(b, e_phoff, e_phentsize, e_phnum, strtabVa & 0xffffffffL);
        if (strtabOff < 0) return;
        int replOff = -1;
        for (String r : replacements) { replOff = findStrInDynStr32(b, buf, e_phoff, e_phentsize, e_phnum, r); if (replOff >= 0) break; }
        if (replOff < 0) return;
        for (int o = dynOff; o + 8 <= dynOff + dynSz; o += 8) {
            int tag = b.getInt(o); int val = b.getInt(o + 4);
            if (tag == DT_NULL) break;
            if (tag != DT_NEEDED) continue;
            int nameOff = strtabOff + val;
            String name = readStr(buf, nameOff, buf.length - nameOff);
            if (name != null && name.toLowerCase().contains(badContains)) {
                b.putInt(o + 4, replOff);
            }
        }
    }
}
