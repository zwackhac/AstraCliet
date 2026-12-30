package com.astra.launcher;

import org.junit.Test;
import static org.junit.Assert.*;

public class ElfIdentityInspectorTest {
    private byte[] header(int elfClass, int encoding, int machine) {
        byte[] bytes = new byte[elfClass == 1 ? 52 : 64];
        bytes[0] = 0x7f; bytes[1] = 'E'; bytes[2] = 'L'; bytes[3] = 'F';
        bytes[4] = (byte) elfClass;
        bytes[5] = (byte) encoding;
        bytes[6] = 1;
        int declaredHeaderSize = elfClass == 1 ? 52 : 64;
        boolean little = encoding == 1;
        int headerSizeOffset = elfClass == 1 ? 40 : 52;
        bytes[headerSizeOffset] = (byte) (little ? declaredHeaderSize : (declaredHeaderSize >>> 8));
        bytes[headerSizeOffset + 1] = (byte) (little ? (declaredHeaderSize >>> 8) : declaredHeaderSize);
        // ET_DYN must follow the ELF file's declared byte order.
        bytes[16] = (byte) (little ? 3 : 0);
        bytes[17] = (byte) (little ? 0 : 3);
        bytes[18] = (byte) (little ? machine : (machine >>> 8));
        bytes[19] = (byte) (little ? (machine >>> 8) : machine);
        if (little) bytes[20] = 1; else bytes[23] = 1;
        return bytes;
    }

    @Test public void recognizesArmV7() {
        ElfIdentityInspector.Identity identity =
                ElfIdentityInspector.inspect(header(1, 1, 40));
        assertEquals("armeabi-v7a", identity.abi);
        assertEquals(40, identity.machine);
    }

    @Test public void recognizesArm64BigEndianHeader() {
        ElfIdentityInspector.Identity identity =
                ElfIdentityInspector.inspect(header(2, 2, 183));
        assertEquals("arm64-v8a", identity.abi);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnsupportedElfClass() {
        byte[] bytes = header(1, 1, 40);
        bytes[4] = 3;
        ElfIdentityInspector.inspect(bytes);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnsupportedByteOrder() {
        byte[] bytes = header(1, 1, 40);
        bytes[5] = 0;
        ElfIdentityInspector.inspect(bytes);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnsupportedElfVersion() {
        byte[] bytes = header(1, 1, 40);
        bytes[20] = 2;
        ElfIdentityInspector.inspect(bytes);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsWrongMachineForArm32() {
        ElfIdentityInspector.inspect(header(1, 1, 183));
    }


    @Test(expected = IllegalArgumentException.class)
    public void rejectsNonSharedObjectElf() {
        byte[] bytes = header(1, 1, 40);
        bytes[16] = 2; // ET_EXEC, not ET_DYN
        ElfIdentityInspector.inspect(bytes);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidDeclaredHeaderSize() {
        byte[] bytes = header(1, 1, 40);
        bytes[40] = 1;
        bytes[41] = 0;
        ElfIdentityInspector.inspect(bytes);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsInvalidMagic() {
        ElfIdentityInspector.inspect(new byte[64]);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsTruncatedHeader() {
        ElfIdentityInspector.inspect(new byte[] {0x7f, 'E', 'L', 'F', 1, 1});
    }
}
