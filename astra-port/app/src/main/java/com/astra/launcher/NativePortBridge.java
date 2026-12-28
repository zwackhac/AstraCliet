package com.astra.launcher;

/**
 * JNI diagnostics bridge. This only reports the ABI/build target; it is not
 * a Minecraft process hook or a ModPE game-event adapter.
 */
public final class NativePortBridge {
    private static final boolean AVAILABLE;

    static {
        boolean loaded;
        try {
            System.loadLibrary("astra_port_probe");
            loaded = true;
        } catch (UnsatisfiedLinkError error) {
            loaded = false;
        }
        AVAILABLE = loaded;
    }

    private NativePortBridge() { }

    private static native String nativeBuildInfo();

    public static String getBuildInfo() {
        if (!AVAILABLE) return "Native bridge: unavailable";
        try {
            return nativeBuildInfo();
        } catch (LinkageError error) {
            return "Native bridge: JNI method unavailable";
        }
    }
}
