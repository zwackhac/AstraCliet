package com.astra.launcher;

/**
 * Read-only capability summary for ASTRA's Bedrock resource workflow.
 *
 * This describes app features only. It does not inspect, attach to, or modify
 * the Minecraft process and never authorizes native runtime replacement.
 */
public final class ResourceCompatibilityReport {
    public enum GamePresence {
        INSTALLED,
        NOT_INSTALLED,
        UNKNOWN
    }

    public enum State {
        AVAILABLE,
        REQUIRES_IN_GAME_CONFIRMATION,
        GAME_NOT_INSTALLED,
        UNKNOWN,
        NOT_IMPLEMENTED
    }

    public final State localArchiveManagement;
    public final State minecraftImportHandoff;
    public final State inGameResourceReplacement;
    public final State shaderAutofix;

    private ResourceCompatibilityReport(State localArchiveManagement,
                                        State minecraftImportHandoff,
                                        State inGameResourceReplacement,
                                        State shaderAutofix) {
        this.localArchiveManagement = localArchiveManagement;
        this.minecraftImportHandoff = minecraftImportHandoff;
        this.inGameResourceReplacement = inGameResourceReplacement;
        this.shaderAutofix = shaderAutofix;
    }

    public static ResourceCompatibilityReport evaluate(GamePresence gamePresence) {
        State handoff;
        if (gamePresence == GamePresence.INSTALLED) {
            // Starting an import handoff is not proof that Minecraft accepted the archive.
            handoff = State.REQUIRES_IN_GAME_CONFIRMATION;
        } else if (gamePresence == GamePresence.NOT_INSTALLED) {
            handoff = State.GAME_NOT_INSTALLED;
        } else {
            handoff = State.UNKNOWN;
        }

        return new ResourceCompatibilityReport(
                State.AVAILABLE,
                handoff,
                State.NOT_IMPLEMENTED,
                State.NOT_IMPLEMENTED);
    }

    public String toDisplayText() {
        return "Resource compatibility (read-only)"
                + "\nLocal pack archive management: " + label(localArchiveManagement)
                + "\nMinecraft import handoff: " + label(minecraftImportHandoff)
                + handoffDetail()
                + "\nIn-game resource replacement: " + label(inGameResourceReplacement)
                + " — no reviewed resource-loader backend is bundled."
                + "\nShader autofix: " + label(shaderAutofix)
                + " — not implemented in this ASTRA build.";
    }

    private String handoffDetail() {
        switch (minecraftImportHandoff) {
            case REQUIRES_IN_GAME_CONFIRMATION:
                return " — import still depends on Minecraft handling the file and user confirmation.";
            case GAME_NOT_INSTALLED:
                return " — Minecraft package was not detected.";
            case UNKNOWN:
                return " — installation state could not be determined.";
            default:
                return "";
        }
    }

    private static String label(State state) {
        if (state == null) return "UNKNOWN";
        switch (state) {
            case AVAILABLE:
                return "AVAILABLE";
            case REQUIRES_IN_GAME_CONFIRMATION:
                return "REQUIRES IN-GAME CONFIRMATION";
            case GAME_NOT_INSTALLED:
                return "UNAVAILABLE (GAME NOT INSTALLED)";
            case NOT_IMPLEMENTED:
                return "NOT IMPLEMENTED";
            case UNKNOWN:
            default:
                return "UNKNOWN";
        }
    }
}
