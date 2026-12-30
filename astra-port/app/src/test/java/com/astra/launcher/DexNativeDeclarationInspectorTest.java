package com.astra.launcher;

import org.junit.Test;

import java.util.Arrays;
import static org.junit.Assert.*;

public class DexNativeDeclarationInspectorTest {
    @Test
    public void formatsJniStyleMethodDescriptor() {
        String descriptor = DexNativeDeclarationInspector.descriptor(
                "Lcom/mojang/minecraftpe/NativeBridge;",
                "nativeInit",
                Arrays.asList("Ljava/lang/String;", "I", "[B"),
                "Z");
        assertEquals("Lcom/mojang/minecraftpe/NativeBridge;->nativeInit(Ljava/lang/String;I[B)Z",
                descriptor);
    }

    @Test
    public void acceptsStandardDexEntryNames() {
        assertTrue(DexNativeDeclarationInspector.isDexEntry("classes.dex"));
        assertTrue(DexNativeDeclarationInspector.isDexEntry("classes2.dex"));
        assertTrue(DexNativeDeclarationInspector.isDexEntry("classes10.dex"));
        assertTrue(DexNativeDeclarationInspector.isDexEntry("classes100.dex"));
    }

    @Test
    public void rejectsUnrelatedAndMalformedDexEntryNames() {
        assertFalse(DexNativeDeclarationInspector.isDexEntry("classes1.dex"));
        assertFalse(DexNativeDeclarationInspector.isDexEntry("classes.dex.bak"));
        assertFalse(DexNativeDeclarationInspector.isDexEntry("../classes2.dex"));
        assertFalse(DexNativeDeclarationInspector.isDexEntry("assets/classes.dex"));
    }
}
