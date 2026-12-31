package com.astra.launcher;

import org.junit.Test;

import static org.junit.Assert.*;

public final class ResourceCompatibilityReportTest {
    @Test
    public void archiveManagementIsAvailableWithoutMinecraftInstalled() {
        ResourceCompatibilityReport report = ResourceCompatibilityReport.evaluate(
                ResourceCompatibilityReport.GamePresence.NOT_INSTALLED);

        assertEquals(ResourceCompatibilityReport.State.AVAILABLE, report.localArchiveManagement);
        assertEquals(ResourceCompatibilityReport.State.GAME_NOT_INSTALLED, report.minecraftImportHandoff);
        assertEquals(ResourceCompatibilityReport.State.NOT_IMPLEMENTED, report.inGameResourceReplacement);
        assertEquals(ResourceCompatibilityReport.State.NOT_IMPLEMENTED, report.shaderAutofix);
    }

    @Test
    public void installedMinecraftStillRequiresInGameImportConfirmation() {
        ResourceCompatibilityReport report = ResourceCompatibilityReport.evaluate(
                ResourceCompatibilityReport.GamePresence.INSTALLED);

        assertEquals(ResourceCompatibilityReport.State.REQUIRES_IN_GAME_CONFIRMATION,
                report.minecraftImportHandoff);
        assertTrue(report.toDisplayText().contains("import still depends on Minecraft"));
    }

    @Test
    public void unknownInstallStateDoesNotClaimImportAvailability() {
        ResourceCompatibilityReport report = ResourceCompatibilityReport.evaluate(
                ResourceCompatibilityReport.GamePresence.UNKNOWN);

        assertEquals(ResourceCompatibilityReport.State.UNKNOWN, report.minecraftImportHandoff);
        assertTrue(report.toDisplayText().contains("installation state could not be determined"));
    }

    @Test
    public void nullInstallStateFailsClosed() {
        ResourceCompatibilityReport report = ResourceCompatibilityReport.evaluate(null);

        assertEquals(ResourceCompatibilityReport.State.UNKNOWN, report.minecraftImportHandoff);
    }

    @Test
    public void reportNeverClaimsNativeReplacementOrShaderAutofixAreAvailable() {
        for (ResourceCompatibilityReport.GamePresence presence
                : ResourceCompatibilityReport.GamePresence.values()) {
            ResourceCompatibilityReport report = ResourceCompatibilityReport.evaluate(presence);

            assertEquals(ResourceCompatibilityReport.State.NOT_IMPLEMENTED,
                    report.inGameResourceReplacement);
            assertEquals(ResourceCompatibilityReport.State.NOT_IMPLEMENTED,
                    report.shaderAutofix);
            assertTrue(report.toDisplayText().contains("no reviewed resource-loader backend"));
            assertTrue(report.toDisplayText().contains("Shader autofix: NOT IMPLEMENTED"));
        }
    }
}
