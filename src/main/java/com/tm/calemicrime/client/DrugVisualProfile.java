package com.tm.calemicrime.client;

import net.minecraft.client.renderer.PostChain;

/** Legacy names remain valid identifiers for integrations. No vanilla drug shaders are loaded. */
public enum DrugVisualProfile {
    TANIUN("phosphor",        .003f, 0f, 2.3f, 1.25f, 1.10f, .22f, .10f, .94f, 1.06f, 1.10f, .35f, .018f, .85f),
    KUSH("desaturate",        .004f, 2.2f, .6f, .85f, 1.04f, .25f, .02f, 1.06f, 1.04f, .92f, .06f, .004f, .45f),
    LSD("wobble",             .032f, 0f, 5f, 1.65f, 1.04f, .12f, .85f, 1.02f, .98f, 1.06f, 0f, .002f, .75f),
    MUSHROOM("color_convolve", .009f, 0f, 1f, 1.40f, 1.08f, .12f, .20f, 1.07f, 1.03f, .94f, 0f, 0f, .55f),
    METH("ntsc",              .003f, 0f, 3.2f, 1.18f, 1.10f, .40f, .02f, .92f, 1.03f, 1.12f, .12f, .022f, 1.15f),
    BIKER_METH("spider",      .004f, 0f, 3.2f, .70f, 1.10f, .34f, .03f, 1.05f, .99f, .93f, .12f, .045f, 1.10f),
    KETAMINE("invert",        .009f, 3.0f, 2.4f, .55f, 1.04f, .42f, .08f, .93f, .99f, 1.12f, .32f, .006f, .40f),
    COCAINE("blobs2",         0f, 0f, .5f, 1.05f, 1.16f, .22f, 0f, 1.05f, 1.02f, .97f, 0f, .008f, 1.35f),
    HEROIN("flip",            .003f, 3.2f, .8f, .65f, .96f, .54f, .02f, 1.10f, 1f, .88f, .16f, .004f, .30f),
    BLACK_TAR_HEROIN("sobel", .035f, 6f, 6f, .35f, .78f, .80f, .40f, 1.12f, .83f, .85f, .40f, .035f, .9f),
    MUSHROOM_BAD("mushroom_bad", .014f, 0f, 2f, .25f, .64f, .72f, .05f, .90f, .96f, 1.08f, .08f, .012f, .5f);

    private static final String[] UNIFORMS = {"Warp", "Blur", "Fringe", "Saturation", "Exposure",
            "Vignette", "Hue", "TintR", "TintG", "TintB", "Ghost", "Grain", "Speed"};
    private final String legacyName;
    private final float[] values;

    DrugVisualProfile(String legacyName, float... values) {
        this.legacyName = legacyName;
        this.values = values;
    }

    public static DrugVisualProfile forEffect(String name) {
        for (DrugVisualProfile profile : values()) {
            if (profile.legacyName.equals(name)) return profile;
        }
        return KUSH;
    }

    public void apply(PostChain chain) {
        chain.setUniform("Mode", ordinal());
        for (int i = 0; i < UNIFORMS.length; i++) chain.setUniform(UNIFORMS[i], values[i]);
    }

    public boolean isMushroom() { return this == MUSHROOM || this == MUSHROOM_BAD; }
}
