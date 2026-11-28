package com.tm.calemicrime.guide;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.Map;

public final class GuideBookReloadListener extends SimpleJsonResourceReloadListener {

    public static final String DATA_DIRECTORY = "guide";

    private static final Gson GSON = new Gson();

    public GuideBookReloadListener() {
        super(GSON, DATA_DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> resources, ResourceManager resourceManager, ProfilerFiller profiler) {
        GuideBookLoader.LoadResult result = GuideBookLoader.load(GSON, resources);
        if (result.book().categories().isEmpty() && result.hasErrors()) {
            // No readable guide data at all: keep the previous book (usually empty at boot).
            GuideBookData.reportErrors(result.errors());
            return;
        }
        try {
            GuideBookNetworkCodec.snapshot(result.book());
        } catch (RuntimeException oversized) {
            GuideBookData.reportErrors(java.util.List.of("Guide snapshot rejected: " + oversized.getMessage()));
            return;
        }
        GuideBookData.install(result.book());
        GuideBookData.reportErrors(result.errors());
    }
}
