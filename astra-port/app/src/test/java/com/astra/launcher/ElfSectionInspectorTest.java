package com.astra.launcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import static org.junit.Assert.*;

public class ElfSectionInspectorTest {
    private byte[] elf64WithDynamicSymbols() {
        byte[] file = new byte[240];
        ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        file[0] = 0x7f; file[1] = 'E'; file[2] = 'L'; file[3] = 'F';
        file[4] = 2; file[5] = 1; file[6] = 1;
        b.putShort(16, (short) 3); // ET_DYN
        b.putShort(18, (short) 183); // AArch64
        b.putInt(20, 1);
        b.putLong(40, 64); // section table offset
        b.putShort(58, (short) 64);
        b.putShort(60, (short) 2);
        b.putShort(62, (short) 0);

        int symbolSection = 128; // section header #1
        b.putInt(symbolSection + 4, 11); // SHT_DYNSYM
        b.putLong(symbolSection + 24, 192); // symbol table offset
        b.putLong(symbolSection + 32, 48); // two ELF64 symbols
        b.putLong(symbolSection + 56, 24); // symbol entry size

        b.putInt(216, 1); // second symbol has a name
        file[220] = 0x10; // STB_GLOBAL
        b.putShort(222, (short) 1); // defined in section #1
        return file;
    }

    @Test public void countsDynamicSymbolsWithoutResolvingAddresses() {
        ElfSectionInspector.Summary summary =
                ElfSectionInspector.inspect(elf64WithDynamicSymbols());
        assertEquals(2, summary.sectionCount);
        assertEquals(0, summary.symbolTableCount);
        assertEquals(1, summary.dynamicSymbolTableCount);
        assertEquals(2L, summary.symbolCount);
        assertEquals(1L, summary.namedSymbolCount);
        assertEquals(1L, summary.definedGlobalSymbolCount);
        assertTrue(summary.hasSymbolMetadata());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSectionTableOutsideFile() {
        byte[] file = elf64WithDynamicSymbols();
        ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).putLong(40, 0x7fffffffL);
        ElfSectionInspector.inspect(file);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsSymbolTableOutsideFile() {
        byte[] file = elf64WithDynamicSymbols();
        ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).putLong(152, 0x7fffffffL);
        ElfSectionInspector.inspect(file);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidSymbolEntrySize() {
        byte[] file = elf64WithDynamicSymbols();
        ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).putLong(184, 8);
        ElfSectionInspector.inspect(file);
    }
}
