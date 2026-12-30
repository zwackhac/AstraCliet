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
        b.putShort(16, (short) 3);
        b.putShort(18, (short) 183);
        b.putInt(20, 1);
        b.putShort(52, (short) 64); // ELF64 header size
        b.putLong(40, 64);
        b.putShort(58, (short) 64);
        b.putShort(60, (short) 2);
        b.putShort(62, (short) 0);

        int symbolSection = 128;
        b.putInt(symbolSection + 4, 11);
        b.putLong(symbolSection + 24, 192);
        b.putLong(symbolSection + 32, 48);
        b.putLong(symbolSection + 56, 24);

        b.putInt(216, 1);
        file[220] = 0x10;
        b.putShort(222, (short) 1);
        return file;
    }

    private byte[] elf32ArmWithStaticSymbols() {
        byte[] file = new byte[204];
        ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        file[0] = 0x7f; file[1] = 'E'; file[2] = 'L'; file[3] = 'F';
        file[4] = 1; file[5] = 1; file[6] = 1;
        b.putShort(16, (short) 3);
        b.putShort(18, (short) 40); // EM_ARM
        b.putInt(20, 1);
        b.putShort(40, (short) 52); // ELF32 header size
        b.putInt(32, 52); // section-header table
        b.putShort(46, (short) 40);
        b.putShort(48, (short) 2);
        b.putShort(50, (short) 0);

        int symbolSection = 92;
        b.putInt(symbolSection + 4, 2); // SHT_SYMTAB
        b.putInt(symbolSection + 16, 172);
        b.putInt(symbolSection + 20, 32); // two ELF32 symbols
        b.putInt(symbolSection + 36, 16);

        b.putInt(188, 1); // second symbol has a name
        file[200] = 0x10; // STB_GLOBAL
        b.putShort(202, (short) 1); // defined in section #1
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

    @Test public void countsArmv7Elf32StaticSymbols() {
        ElfSectionInspector.Summary summary =
                ElfSectionInspector.inspect(elf32ArmWithStaticSymbols());
        assertEquals(2, summary.sectionCount);
        assertEquals(1, summary.symbolTableCount);
        assertEquals(0, summary.dynamicSymbolTableCount);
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
