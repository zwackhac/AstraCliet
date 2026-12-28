package com.astra.launcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Bounded, read-only ELF section and symbol-table inventory.
 * Reports counts only; it never resolves symbol addresses or modifies a binary.
 */
public final class ElfSectionInspector {
    private static final int SHT_SYMTAB = 2;
    private static final int SHT_DYNSYM = 11;

    private ElfSectionInspector() { }

    public static Summary inspect(byte[] file) {
        ElfIdentityInspector.Identity identity = ElfIdentityInspector.inspect(file);
        ByteBuffer data = ByteBuffer.wrap(file).order(
                identity.dataEncoding == 1 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        boolean is64 = identity.elfClass == 2;

        long sectionOffset = unsigned(data, is64 ? 40 : 32, is64 ? 8 : 4);
        int sectionEntrySize = unsignedShort(data, is64 ? 58 : 46);
        int sectionCount = unsignedShort(data, is64 ? 60 : 48);
        int stringIndex = unsignedShort(data, is64 ? 62 : 50);
        int minimumEntrySize = is64 ? 64 : 40;

        if (sectionCount == 0 || stringIndex == 0xffff) {
            throw new IllegalArgumentException("Extended ELF section numbering is not supported");
        }
        if (sectionEntrySize < minimumEntrySize) {
            throw new IllegalArgumentException("Invalid ELF section-header entry size");
        }
        requireRange(file.length, sectionOffset, multiply(sectionEntrySize, sectionCount),
                "ELF section-header table");
        if (stringIndex >= sectionCount) {
            throw new IllegalArgumentException("Invalid ELF section-name table index");
        }

        int symbolTables = 0;
        int dynamicSymbolTables = 0;
        long totalSymbols = 0;
        long namedSymbols = 0;
        long definedGlobalSymbols = 0;

        for (int i = 0; i < sectionCount; i++) {
            long header = add(sectionOffset, multiply(i, sectionEntrySize));
            int type = (int) unsigned(data, checkedInt(add(header, 4)), 4);
            if (type != SHT_SYMTAB && type != SHT_DYNSYM) continue;

            long tableOffset = unsigned(data, checkedInt(add(header, is64 ? 24 : 16)), is64 ? 8 : 4);
            long tableSize = unsigned(data, checkedInt(add(header, is64 ? 32 : 20)), is64 ? 8 : 4);
            long entrySize = unsigned(data, checkedInt(add(header, is64 ? 56 : 36)), is64 ? 8 : 4);
            long minimumSymbolSize = is64 ? 24 : 16;
            if (entrySize < minimumSymbolSize || tableSize % entrySize != 0) {
                throw new IllegalArgumentException("Invalid ELF symbol-table entry size");
            }
            requireRange(file.length, tableOffset, tableSize, "ELF symbol table");
            long count = tableSize / entrySize;
            totalSymbols = add(totalSymbols, count);
            if (type == SHT_SYMTAB) symbolTables++; else dynamicSymbolTables++;

            for (long symbol = 0; symbol < count; symbol++) {
                long offset = add(tableOffset, multiply(symbol, entrySize));
                int nameOffset = (int) unsigned(data, checkedInt(offset), 4);
                int infoOffset = checkedInt(add(offset, is64 ? 4 : 12));
                int info = file[infoOffset] & 0xff;
                int binding = info >>> 4;
                int sectionIndexOffset = checkedInt(add(offset, is64 ? 6 : 14));
                int sectionIndex = unsignedShort(data, sectionIndexOffset);
                if (nameOffset != 0) namedSymbols++;
                if ((binding == 1 || binding == 2) && sectionIndex != 0) {
                    definedGlobalSymbols++;
                }
            }
        }
        return new Summary(sectionCount, symbolTables, dynamicSymbolTables,
                totalSymbols, namedSymbols, definedGlobalSymbols);
    }

    private static int unsignedShort(ByteBuffer data, int offset) {
        return data.getShort(offset) & 0xffff;
    }

    private static long unsigned(ByteBuffer data, int offset, int width) {
        if (width == 4) return data.getInt(offset) & 0xffffffffL;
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

    private static int checkedInt(long value) {
        if (value < 0 || value > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("ELF offset is out of range");
        }
        return (int) value;
    }

    private static void requireRange(long fileLength, long offset, long size, String label) {
        long end = add(offset, size);
        if (offset > fileLength || end > fileLength) {
            throw new IllegalArgumentException(label + " is outside the file");
        }
    }

    public static final class Summary {
        public final int sectionCount;
        public final int symbolTableCount;
        public final int dynamicSymbolTableCount;
        public final long symbolCount;
        public final long namedSymbolCount;
        public final long definedGlobalSymbolCount;

        Summary(int sections, int symtabs, int dynsyms, long symbols,
                long named, long definedGlobals) {
            sectionCount = sections;
            symbolTableCount = symtabs;
            dynamicSymbolTableCount = dynsyms;
            symbolCount = symbols;
            namedSymbolCount = named;
            definedGlobalSymbolCount = definedGlobals;
        }

        public boolean hasSymbolMetadata() {
            return symbolTableCount > 0 || dynamicSymbolTableCount > 0;
        }
    }
}
