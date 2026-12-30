package com.astra.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.junit.Test;
import static org.junit.Assert.*;

public class ElfFileSectionInspectorTest {
    private byte[] armv7Elf32() {
        byte[] file = new byte[204];
        ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        file[0] = 0x7f; file[1] = 'E'; file[2] = 'L'; file[3] = 'F';
        file[4] = 1; file[5] = 1; file[6] = 1;
        b.putShort(16, (short) 3);
        b.putShort(18, (short) 40);
        b.putInt(20, 1);
        b.putShort(40, (short) 52); // ELF32 header size
        b.putInt(32, 52);
        b.putShort(46, (short) 40);
        b.putShort(48, (short) 2);
        b.putShort(50, (short) 0);
        int section = 92;
        b.putInt(section + 4, 2);
        b.putInt(section + 16, 172);
        b.putInt(section + 20, 32);
        b.putInt(section + 36, 16);
        b.putInt(188, 1);
        file[200] = 0x10;
        b.putShort(202, (short) 1);
        return file;
    }

    @Test public void inspectsArmv7Elf32FromDisk() throws Exception {
        File temp = File.createTempFile("astra-elf32-", ".so");
        try {
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(armv7Elf32());
            }
            ElfSectionInspector.Summary summary = ElfFileSectionInspector.inspect(temp);
            assertEquals(2, summary.sectionCount);
            assertEquals(1, summary.symbolTableCount);
            assertEquals(0, summary.dynamicSymbolTableCount);
            assertEquals(2L, summary.symbolCount);
            assertEquals(1L, summary.namedSymbolCount);
            assertEquals(1L, summary.definedGlobalSymbolCount);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsMissingFile() throws Exception {
        ElfFileSectionInspector.inspect(new File("missing-astra-elf-file.so"));
    }
}
