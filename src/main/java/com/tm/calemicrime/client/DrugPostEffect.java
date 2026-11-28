package com.tm.calemicrime.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/** Exclusively owned GPU resources, never installed in GameRenderer or a compositor. */
final class DrugPostEffect implements AutoCloseable {
    private static final Logger LOGGER = LogUtils.getLogger();
    private final ResourceLocation resource;
    private PostChain chain;
    private RenderTarget target;
    private int width;
    private int height;
    private long retryAfter;

    DrugPostEffect(ResourceLocation resource) {
        this.resource = resource;
    }

    PostChain prepare(Minecraft mc, long now) {
        RenderTarget currentTarget = mc.getMainRenderTarget();
        if (target != currentTarget) close();
        if (chain == null && now >= retryAfter) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), currentTarget, resource);
                target = currentTarget;
                width = currentTarget.viewWidth;
                height = currentTarget.viewHeight;
                chain.resize(width, height);
            } catch (Exception exception) {
                close();
                retryAfter = now + 5_000_000_000L;
                LOGGER.warn("Failed to load drug visual effect {}", resource, exception);
            }
        }
        if (chain != null && (width != currentTarget.viewWidth || height != currentTarget.viewHeight)) {
            width = currentTarget.viewWidth;
            height = currentTarget.viewHeight;
            chain.resize(width, height);
        }
        return chain;
    }

    void process(Minecraft mc, float partialTick) {
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        try {
            chain.process(partialTick);
        } finally {
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    void invalidate() {
        close();
        retryAfter = 0;
    }

    @Override
    public void close() {
        if (chain != null) chain.close();
        chain = null;
        target = null;
        width = height = 0;
    }
}
