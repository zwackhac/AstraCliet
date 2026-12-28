package com.astra.launcher;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Extracts a bounded list of symbol names from ELF symbol/string tables.
 * Does not expose symbol addresses or modify the input binary.
 */
public final class ElfSymbolNameInspector {
    private static final int SHT_STRTAB = 3;
    private static final int SHT_SYMTAB = 2;
    private static final int SHT_DYNSYM = 11;
    private static final int MAX_NAMES = 64;
    private static final int MAX_NAME_BYTES = 256;

    private ElfSymbolNameInspector() { }

    public static List<String> inspect(File file) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IllegalArgumentException("ELF file does not exist");
        }
        try (RandomAccessFile input = new RandomAccessFile(file, "r")) {
            long length = input.length();
            byte[] header = read(input, 0, 64, length, "ELF header");
            ElfIdentityInspector.Identity identity = ElfIdentityInspector.inspect(header);
            ByteOrder order = identity.dataEncoding == 1
                    ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN;
            boolean is64 = identity.elfClass == 2;
            ByteBuffer h = ByteBuffer.wrap(header).order(order);
            long sectionOffset = unsigned(h, is64 ? 40 : 32, is64 ? 8 : 4);
            int sectionEntrySize = u16(h, is64 ? 58 : 46);
            int sectionCount = u16(h, is64 ? 60 : 48);
            int minimumSectionSize = is64 ? 64 : 40;
            if (sectionCount == 0 || sectionEntrySize < minimumSectionSize) {
                throw new IllegalArgumentException("Unsupported or invalid ELF section table");
            }
            range(length, sectionOffset, multiply(sectionEntrySize, sectionCount),
                    "ELF section table");

            List<String> names = new ArrayList<>();
            int symbolSize = is64 ? 24 : 16;
            for (int i = 0; i < sectionCount && names.size() < MAX_NAMES; i++) {
                long sectionAt = add(sectionOffset, multiply(i, sectionEntrySize));
                ByteBuffer section = ByteBuffer.wrap(read(input, sectionAt,
                        minimumSectionSize, length, "ELF section header")).order(order);
                long type = u32(section, 4);
                if (type != SHT_SYMTAB && type != SHT_DYNSYM) continue;

                long symbolsAt = unsigned(section, is64 ? 24 : 16, is64 ? 8 : 4);
                long symbolsSize = unsigned(section, is64 ? 32 : 20, is64 ? 8 : 4);
                long link = u32(section, is64 ? 40 : 24);
                long entrySize = unsigned(section, is64 ? 56 : 36, is64 ? 8 : 4);
                if (entrySize < symbolSize || symbolsSize % entrySize != 0) {
                    throw new IllegalArgumentException("Invalid ELF symbol-table entry size");
                }
                if (link >= sectionCount) {
                    throw new IllegalArgumentException("Symbol table links to an invalid string table");
                }
                range(length, symbolsAt, symbolsSize, "ELF symbol table");

                long stringHeaderAt = add(sectionOffset, multiply(link, sectionEntrySize));
                ByteBuffer stringHeader = ByteBuffer.wrap(read(input, stringHeaderAt,
                        minimumSectionSize, length, "ELF string-table section header")).order(order);
                if (u32(stringHeader, 4) != SHT_STRTAB) {
                    throw new IllegalArgumentException("Symbol table link is not a string table");
                }
                long stringsAt = unsigned(stringHeader, is64 ? 24 : 16, is64 ? 8 : 4);
                long stringsSize = unsigned(stringHeader, is64 ? 32 : 20, is64 ? 8 : 4);
                range(length, stringsAt, stringsSize, "ELF symbol string table");

                long count = symbolsSize / entrySize;
                for (long symbol = 0; symbol < count && names.size() < MAX_NAMES; symbol++) {
                    long symbolAt = add(symbolsAt, multiply(symbol, entrySize));
                    byte[] record = read(input, symbolAt, symbolSize, length, "ELF symbol");
                    long nameOffset = u32(ByteBuffer.wrap(record).order(order), 0);
                    if (nameOffset == 0) continue;
                    if (nameOffset >= stringsSize) {
                        throw new IllegalArgumentException("Symbol name offset exceeds string table");
                    }
                    String name = readName(input, stringsAt, stringsSize, nameOffset, length);
                    if (!name.isEmpty() && !names.contains(name)) names.add(name);
                }
            }
            return Collections.unmodifiableList(names);
        }
    }

    private static String readName(RandomAccessFile input, long stringsAt, long stringsSize,
                                   long nameOffset, long fileLength) throws IOException {
        long start = add(stringsAt, nameOffset);
        StringBuilder value = new StringBuilder();
        int limit = (int) Math.min(MAX_NAME_BYTES, stringsSize - nameOffset);
        for (int i = 0; i < limit; i++) {
            byte[] one = read(input, add(start, i), 1, fileLength, "ELF symbol name");
            int ch = one[0] & 0xff;
            if (ch == 0) return value.toString();
            if (ch < 0x20 || ch > 0x7e) value.append('?');
            else value.append((char) ch);
        }
        throw new IllegalArgumentException("Unterminated or overlong ELF symbol name");
    }

    private static byte[] read(RandomAccessFile input, long offset, int size,
                               long length, String label) throws IOException {
        range(length, offset, size, label);
        byte[] bytes = new byte[size];
        input.seek(offset);
        input.readFully(bytes);
        return bytes;
    }

    private static int u16(ByteBuffer b, int at) { return b.getShort(at) & 0xffff; }
    private static long u32(ByteBuffer b, int at) { return b.getInt(at) & 0xffffffffL; }

    private static long unsigned(ByteBuffer b, int at, int width) {
        if (width == 4) return u32(b, at);
        long value = b.getLong(at);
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

    private static void range(long length, long offset, long size, String label) {
        long end = add(offset, size);
        if (offset > length || end > length) {
            throw new IllegalArgumentException(label + " is outside the file");
        }
    }
}
