package com.astra.launcher;

/**
 * Lifecycle bridge for the isolated native engine core.
 *
 * This initializes ASTRA's own native runtime only. It deliberately does not
 * attach to or modify the Minecraft process.
 */
public final class NativeEngineBridge {
    private static final boolean AVAILABLE;

    static {
        boolean loaded;
        try {
            System.loadLibrary("astra_engine");
            loaded = true;
        } catch (UnsatisfiedLinkError error) {
            loaded = false;
        }
        AVAILABLE = loaded;
    }

    private NativeEngineBridge() { }

    private static native boolean nativeInitialize();
    private static native String nativeGetStatus();
    private static native void nativeShutdown();

    public static boolean initialize() {
        return AVAILABLE && nativeInitialize();
    }

    public static String getStatus() {
        if (!AVAILABLE) return "Astra native engine core: unavailable";
        try {
            return nativeGetStatus();
        } catch (LinkageError error) {
            return "Astra native engine core: JNI interface unavailable";
        }
    }

    public static void shutdown() {
        if (!AVAILABLE) return;
        try {
            nativeShutdown();
        } catch (LinkageError ignored) {
            // A missing native method must not crash the launcher.
        }
    }
}
