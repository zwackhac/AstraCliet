package com.astra.launcher;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Read-only ELF identity parser for APK native libraries.
 * It deliberately does not resolve addresses or modify executable bytes.
 */
public final class ElfIdentityInspector {
    private static final int ELF_HEADER_MIN_32 = 52;
    private static final int ELF_HEADER_MIN_64 = 64;
    private static final int EM_ARM = 40;
    private static final int EM_AARCH64 = 183;

    private ElfIdentityInspector() {}

    public static Identity inspect(byte[] bytes) {
        if (bytes == null || bytes.length < 16) {
            throw new IllegalArgumentException("ELF file is missing or truncated");
        }
        if ((bytes[0] & 0xff) != 0x7f || bytes[1] != 'E'
                || bytes[2] != 'L' || bytes[3] != 'F') {
            throw new IllegalArgumentException("Invalid ELF magic");
        }
        int elfClass = bytes[4] & 0xff;
        int dataEncoding = bytes[5] & 0xff;
        if (elfClass != 1 && elfClass != 2) {
            throw new IllegalArgumentException("Unsupported ELF class");
        }
        if (dataEncoding != 1 && dataEncoding != 2) {
            throw new IllegalArgumentException("Unsupported ELF byte order");
        }
        int headerSize = elfClass == 1 ? ELF_HEADER_MIN_32 : ELF_HEADER_MIN_64;
        if (bytes.length < headerSize) {
            throw new IllegalArgumentException("Truncated ELF header");
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(
                dataEncoding == 1 ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
        int type = buffer.getShort(16) & 0xffff;
        int machine = buffer.getShort(18) & 0xffff;
        long version = buffer.getInt(20) & 0xffffffffL;
        int declaredHeaderSize = buffer.getShort(elfClass == 1 ? 40 : 52) & 0xffff;
        if (version != 1L) {
            throw new IllegalArgumentException("Unsupported ELF version");
        }
        if (declaredHeaderSize < headerSize || declaredHeaderSize > bytes.length) {
            throw new IllegalArgumentException("Invalid or truncated ELF header size");
        }
        // ASTRA inspects native shared libraries (.so), which must be ET_DYN.
        if (type != 3) {
            throw new IllegalArgumentException("ELF file is not a shared object (ET_DYN)");
        }
        if (elfClass == 1 && machine != EM_ARM) {
            throw new IllegalArgumentException("ELF32 library is not ARM");
        }
        if (elfClass == 2 && machine != EM_AARCH64) {
            throw new IllegalArgumentException("ELF64 library is not AArch64");
        }
        return new Identity(elfClass, dataEncoding, type, machine,
                elfClass == 1 ? "armeabi-v7a" : "arm64-v8a");
    }

    public static final class Identity {
        public final int elfClass;
        public final int dataEncoding;
        public final int type;
        public final int machine;
        public final String abi;

        Identity(int elfClass, int dataEncoding, int type, int machine, String abi) {
            this.elfClass = elfClass;
            this.dataEncoding = dataEncoding;
            this.type = type;
            this.machine = machine;
            this.abi = abi;
        }
    }
}
