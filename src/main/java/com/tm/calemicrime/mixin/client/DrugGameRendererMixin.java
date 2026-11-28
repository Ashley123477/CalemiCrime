package com.tm.calemicrime.mixin.client;

import com.tm.calemicrime.client.DrugClientEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class DrugGameRendererMixin {
    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/RenderTarget;bindWrite(Z)V"))
    private void calemicrime$renderDrugEffect(DeltaTracker deltaTracker, boolean renderLevel, CallbackInfo ci) {
        DrugClientEvents.renderEffect(deltaTracker.getGameTimeDeltaTicks());
    }

    @Inject(method = "close", at = @At("HEAD"))
    private void calemicrime$closeDrugEffect(CallbackInfo ci) {
        DrugClientEvents.clearShader();
    }
}
