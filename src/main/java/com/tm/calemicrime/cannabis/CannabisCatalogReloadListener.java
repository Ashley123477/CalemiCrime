package com.tm.calemicrime.cannabis;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;

public final class CannabisCatalogReloadListener extends SimpleJsonResourceReloadListener {

    public CannabisCatalogReloadListener() {
        super(new Gson(), CannabisCatalog.DATA_DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager resourceManager, ProfilerFiller profiler) {
        CannabisCatalog.reload(resources);
    }
}
