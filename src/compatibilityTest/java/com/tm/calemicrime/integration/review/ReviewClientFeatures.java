package com.tm.calemicrime.integration.review;

import com.tm.calemicrime.client.screen.ScreenLootBox;
import com.tm.calemicrime.init.InitMobEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Real renderer/animation smoke following the two dedicated-server guide connections. */
public final class ReviewClientFeatures {
    private static int phase, ticks;
    private static PostChain expected;

    public static boolean tick(Minecraft mc, Path evidence) throws Exception {
        ticks++;
        var renderer = mc.gameRenderer;
        if (phase == 0) {
            renderer.loadEffect(ResourceLocation.withDefaultNamespace("shaders/post/creeper.json"));
            expected = renderer.currentEffect();
            if (expected == null) throw new AssertionError("External shader did not load");
            phase = 1; ticks = 0;
        } else if (phase == 1 && ticks > 20) {
            if (renderer.currentEffect() != expected) throw new AssertionError("Unrelated shader cleared while sober");
            renderer.shutdownEffect();
            mc.player.addEffect(new MobEffectInstance(InitMobEffects.BIKER_METH_HIGH, 400));
            phase = 2; ticks = 0;
        } else if (phase == 2 && ticks > 20) {
            expected = renderer.currentEffect();
            if (expected == null) throw new AssertionError("Drug shader did not install");
            phase = 3; ticks = 0;
        } else if (phase == 3 && ticks > 20) {
            if (renderer.currentEffect() != expected) throw new AssertionError("Unchanged drug shader recreated");
            mc.player.removeEffect(InitMobEffects.BIKER_METH_HIGH);
            phase = 4; ticks = 0;
        } else if (phase == 4 && ticks > 80) {
            if (renderer.currentEffect() != null) throw new AssertionError("Owned shader not cleaned on expiry");
            mc.player.addEffect(new MobEffectInstance(InitMobEffects.BIKER_METH_HIGH, 400));
            phase = 5; ticks = 0;
        } else if (phase == 5 && ticks > 20) {
            if (renderer.currentEffect() == null) throw new AssertionError("Second drug shader did not install");
            renderer.loadEffect(ResourceLocation.withDefaultNamespace("shaders/post/creeper.json"));
            expected = renderer.currentEffect();
            mc.player.removeEffect(InitMobEffects.BIKER_METH_HIGH);
            phase = 6; ticks = 0;
        } else if (phase == 6 && ticks > 20) {
            if (renderer.currentEffect() != expected) throw new AssertionError("External replacement cleared on drug removal");
            renderer.shutdownEffect();
            Files.writeString(evidence.resolve("client-shaders.txt"), "Actual PostChain: unrelated effect retained; drug installed once, owned cleanup succeeded, external replacement retained.\n");
            ItemStack[] options = new ItemStack[32];
            int[] rarities = new int[32];
            for (int i = 0; i < options.length; i++) { options[i] = new ItemStack(Items.DIAMOND, 2); rarities[i] = i % 5; }
            mc.setScreen(new ScreenLootBox(mc.player, UUID.randomUUID(), options, rarities));
            phase = 7; ticks = 0;
        } else if (phase == 7 && ticks > 160) {
            if (mc.screen instanceof ScreenLootBox) throw new AssertionError("Loot animation did not complete");
            Files.writeString(evidence.resolve("client-loot-animation.txt"), "Real 32-option animation rendered and closed; synthetic token intentionally has no server reward. Inspect log for absence of per-frame item messages.\n");
            return true;
        }
        return false;
    }
}
