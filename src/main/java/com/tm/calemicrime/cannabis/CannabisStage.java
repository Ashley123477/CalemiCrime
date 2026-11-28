package com.tm.calemicrime.cannabis;

import net.minecraft.util.StringRepresentable;

public enum CannabisStage implements StringRepresentable {
    SEEDLING("seedling"),
    GROWING("growing"),
    MATURE("mature"),
    FLOWERING("flowering"),
    READY("ready");

    private final String serializedName;

    CannabisStage(String serializedName) {
        this.serializedName = serializedName;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }
}
