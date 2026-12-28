package com.astra.launcher;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * File-backed, read-only ELF section and symbol inventory.
 * Reads only ELF headers and individual symbol records, not the whole library.
 */
public final class ElfFileSectionInspector {
    private static final int SHT_SYMTAB = 2;
    private static final int SHT_DYNSYM = 11;

    private ElfFileSectionInspector() { }

    public static ElfSectionInspector.Summary inspect(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IllegalArgumentException("ELF file does not exist");
        }
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long fileLength = input.length();
            if (fileLength < 64) throw new IllegalArgumentException("ELF file is truncated");
            byte[] header = read(input, 0, 64, fileLength, "ELF header");
            ElfIdentityInspector.Identity identity = ElfIdentityInspector.inspect(header);
            ByteOrder order = identity.dataEncoding == 1
                    ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
            ByteBuffer h = ByteBuffer.wrap(header).order(order);
            boolean is64 = identity.elfClass == 2;

            long sectionOffset = unsigned(h, is64 ? 40 : 32, is64 ? 8 : 4);
            int sectionEntrySize = u16(h, is64 ? 58 : 46);
            int sectionCount = u16(h, is64 ? 60 : 48);
            int stringIndex = u16(h, is64 ? 62 : 50);
            int minimumSectionSize = is64 ? 64 : 40;

            if (sectionCount == 0 || stringIndex == 0xffff) {
                throw new IllegalArgumentException("Extended ELF section numbering is not supported");
            }
            if (sectionEntrySize < minimumSectionSize) {
                throw new IllegalArgumentException("Invalid ELF section-header entry size");
            }
            requireRange(fileLength, sectionOffset,
                    multiply(sectionEntrySize, sectionCount), "ELF section-header table");
            if (stringIndex >= sectionCount) {
                throw new IllegalArgumentException("Invalid ELF section-name table index");
            }

            int symtabs = 0;
            int dynsyms = 0;
            long symbols = 0;
            long named = 0;
            long definedGlobals = 0;
            int symbolSize = is64 ? 24 : 16;

            for (int i = 0; i < sectionCount; i++) {
                long sectionHeaderOffset = add(sectionOffset,
                        multiply(i, sectionEntrySize));
                byte[] sectionHeader = read(input, sectionHeaderOffset,
                        minimumSectionSize, fileLength, "ELF section header");
                ByteBuffer sh = ByteBuffer.wrap(sectionHeader).order(order);
                long type = u32(sh, 4);
                if (type != SHT_SYMTAB && type != SHT_DYNSYM) continue;

                long tableOffset = unsigned(sh, is64 ? 24 : 16, is64 ? 8 : 4);
                long tableSize = unsigned(sh, is64 ? 32 : 20, is64 ? 8 : 4);
                long entrySize = unsigned(sh, is64 ? 56 : 36, is64 ? 8 : 4);
                if (entrySize < symbolSize || tableSize % entrySize != 0) {
                    throw new IllegalArgumentException("Invalid ELF symbol-table entry size");
                }
                requireRange(fileLength, tableOffset, tableSize, "ELF symbol table");
                long count = tableSize / entrySize;
                symbols = add(symbols, count);
                if (type == SHT_SYMTAB) symtabs++; else dynsyms++;

                for (long symbol = 0; symbol < count; symbol++) {
                    long recordOffset = add(tableOffset, multiply(symbol, entrySize));
                    byte[] record = read(input, recordOffset, symbolSize,
                            fileLength, "ELF symbol record");
                    ByteBuffer sym = ByteBuffer.wrap(record).order(order);
                    long nameOffset = u32(sym, 0);
                    int info = record[is64 ? 4 : 12] & 0xff;
                    int binding = info >>> 4;
                    int sectionIndex = u16(sym, is64 ? 6 : 14);
                    if (nameOffset != 0) named++;
                    if ((binding == 1 || binding == 2) && sectionIndex != 0) {
                        definedGlobals++;
                    }
                }
            }
            return new ElfSectionInspector.Summary(sectionCount, symtabs, dynsyms,
                    symbols, named, definedGlobals);
        }
    }

    private static byte[] read(RandomAccessFile input, long offset, int size,
                               long fileLength, String label) throws IOException {
        requireRange(fileLength, offset, size, label);
        byte[] result = new byte[size];
        input.seek(offset);
        input.readFully(result);
        return result;
    }

    private static int u16(ByteBuffer data, int offset) {
        return data.getShort(offset) & 0xffff;
    }

    private static long u32(ByteBuffer data, int offset) {
        return data.getInt(offset) & 0xffffffffL;
    }

    private static long unsigned(ByteBuffer data, int offset, int width) {
        if (width == 4) return u32(data, offset);
        long value = data.getLong(offset);
        if (value < 0) throw new IllegalArgumentException("ELF offset exceeds supported range");
        return value;
    }

    private static long add(long a, long b) {
        if (a < 0 || b < 0 || a > Long.MAX_VALUE - b) {
            throw new IllegalArgumentException("ELF range overflow");
        }
        return a + b;
    }

    private static long multiply(long a, long b) {
        if (a < 0 || b < 0 || (a != 0 && b > Long.MAX_VALUE / a)) {
            throw new IllegalArgumentException("ELF size overflow");
        }
        return a * b;
    }

    private static void requireRange(long length, long offset, long size, String label) {
        long end = add(offset, size);
        if (offset > length || end > length) {
            throw new IllegalArgumentException(label + " is outside the file");
        }
    }
}
