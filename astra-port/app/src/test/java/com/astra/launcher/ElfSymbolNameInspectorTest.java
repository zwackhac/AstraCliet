package com.astra.launcher;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ElfSymbolNameInspectorTest {
    private byte[] elf32WithStringTable() {
        byte[] file = new byte[212];
        ByteBuffer b = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        file[0] = 0x7f; file[1] = 'E'; file[2] = 'L'; file[3] = 'F';
        file[4] = 1; file[5] = 1; file[6] = 1;
        b.putShort(16, (short) 3);
        b.putShort(18, (short) 40);
        b.putInt(20, 1);
        b.putShort(40, (short) 52); // ELF32 header size
        b.putInt(32, 52);
        b.putShort(46, (short) 40);
        b.putShort(48, (short) 3);
        b.putShort(50, (short) 1);

        // Section 1: string table at offset 172.
        b.putInt(96, 3);
        b.putInt(108, 172);
        b.putInt(112, 8);

        // Section 2: symbol table at offset 180, linked to section 1.
        b.putInt(136, 2);
        b.putInt(148, 180);
        b.putInt(152, 32);
        b.putInt(156, 1);
        b.putInt(168, 16);

        file[172] = 0;
        file[173] = 'f'; file[174] = 'o'; file[175] = 'o'; file[176] = 0;
        b.putInt(196, 1);
        file[208] = 0x10;
        b.putShort(210, (short) 1);
        return file;
    }

    @Test public void extractsNameFromLinkedArmv7StringTable() throws Exception {
        File temp = File.createTempFile("astra-symbol-name-", ".so");
        try {
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(elf32WithStringTable());
            }
            List<String> names = ElfSymbolNameInspector.inspect(temp);
            assertEquals(1, names.size());
            assertEquals("foo", names.get(0));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }

    @Test public void rejectsSymbolTableLinkedToNonStringSection() throws Exception {
        byte[] file = elf32WithStringTable();
        ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN).putInt(156, 2);
        File temp = File.createTempFile("astra-symbol-bad-link-", ".so");
        try {
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(file);
            }
            ElfSymbolNameInspector.inspect(temp);
            fail("Expected invalid string-table link");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("string table"));
        } finally {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }
}
