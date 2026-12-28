package com.astra.launcher;

import org.junit.Test;

import static org.junit.Assert.*;

public final class NativePatchProfileRegistryTest {
    @Test
    public void shipsNoUnverifiedMinecraftBuildProfiles() {
        assertEquals(0, NativePatchProfileRegistry.profileCount());
        assertNull(NativePatchProfileRegistry.find(
                "com.mojang.minecraftpe", "2671", "armeabi-v7a",
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"));
    }
}
