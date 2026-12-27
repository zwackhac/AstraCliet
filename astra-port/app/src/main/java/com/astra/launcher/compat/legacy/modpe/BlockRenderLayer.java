package com.astra.launcher.compat.legacy.modpe;

/** Legacy ModPE render-layer IDs; values are historical API constants only. */
public final class BlockRenderLayer {
    private BlockRenderLayer() {}
    public static final int opaque=0, opaque_seasons=1, doubleside=2,
        alpha=0x1003, alpha_single_side=4, alpha_seasons=5, blend=6,
        water=7, far=9, seasons_far=10, seasons_far_alpha=11;
}
