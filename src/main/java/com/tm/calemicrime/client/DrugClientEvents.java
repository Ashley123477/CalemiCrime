package com.tm.calemicrime.client;

import com.tm.calemicrime.effect.DrugHighEffect;
import com.tm.calemicrime.main.CCConfig;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = CCReference.MOD_ID, value = Dist.CLIENT)
public final class DrugClientEvents {
    private static final ResourceLocation EFFECT = ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "shaders/post/drug_high.json");
    private static final DrugPostEffect SHADER = new DrugPostEffect(EFFECT);
    private static DrugVisualProfile profile;
    private static float strength;
    private static float clock;
    private static long lastFrame;
    private static Object player;
    private static Object level;
    private static int visualDose;

    private DrugClientEvents() {}

    @SubscribeEvent
    public static void onRenderFrame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            clearShader();
            reset();
            return;
        }
        if (player != mc.player || level != mc.level) {
            clearShader();
            reset();
            player = mc.player;
            level = mc.level;
        }
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0 : Math.min(0.1f, (now - lastFrame) / 1_000_000_000f);
        lastFrame = now;
        if (mc.isPaused()) dt = 0;
        clock += dt;

        MobEffectInstance selected = null;
        DrugVisualProfile desired = null;
        // Lethal black tar takes priority. Otherwise strongest dose wins, with stable ties.
        for (MobEffectInstance effect : mc.player.getActiveEffects()) {
            if (effect.getEffect().value() instanceof DrugHighEffect drug) {
                DrugVisualProfile candidate = DrugVisualProfile.forEffect(drug.shaderName);
                if (candidate == DrugVisualProfile.MUSHROOM && effect.getAmplifier() > 0) candidate = DrugVisualProfile.MUSHROOM_BAD;
                int candidateDose = selectionDose(candidate,effect.getAmplifier());
                int selectedDose = selected == null ? -1 : selectionDose(desired,selected.getAmplifier());
                if (selected == null || candidate == DrugVisualProfile.BLACK_TAR_HEROIN
                        || desired != DrugVisualProfile.BLACK_TAR_HEROIN && (candidateDose > selectedDose
                        || candidateDose == selectedDose && candidate.ordinal() < desired.ordinal())) {
                    selected = effect;
                    desired = candidate;
                }
            }
        }
        float intensity = CCConfig.drugVisualIntensity.get().floatValue();
        if (intensity == 0 || !mc.player.isAlive() || selected == null) {
            clearShader();
            reset();
            return;
        }
        if (profile == null) profile = desired;
        float target = 0;
        if (selected != null && desired == profile) {
            float expiry = selected.isInfiniteDuration() ? 1 : Math.min(1f, selected.getDuration() / 40f);
            int dose = desired.isMushroom() ? 0 : selected.getAmplifier();
            visualDose=dose;
            target = Math.min(1f, intensity * (1f + (desired == DrugVisualProfile.KUSH ? .16f : .12f)
                    * Math.min(desired == DrugVisualProfile.KUSH ? 4 : 3, dose))) * expiry;
        }
        // Fade out before changing profile; no abrupt colour or camera jumps.
        strength += (target - strength) * (1f - (float) Math.exp(-dt * 3.0f));
        if (target == 0 && strength < 0.002f) {
            strength = 0;
            profile = desired;
            if (desired == null) {
                clearShader();
                return;
            }
        }
        if (profile == null) return;
    }

    /** Called after renderer post effects, before the HUD. Never touches the renderer's chain. */
    public static void renderEffect(float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (profile == null || strength == 0 || mc.player == null || mc.level == null
                || !mc.player.isAlive() || CCConfig.drugVisualIntensity.get() == 0) {
            clearShader();
            return;
        }
        PostChain chain = SHADER.prepare(mc, System.nanoTime());
        if (chain != null) {
            profile.apply(chain);
            if(profile==DrugVisualProfile.KUSH) {
                int dose=visualDose;
                float potency=1f+.35f*Math.min(4,Math.max(0,dose));
                chain.setUniform("Warp",.006f*potency);
                chain.setUniform("Blur",2.5f*potency);
                chain.setUniform("Ghost",.08f*potency);
                chain.setUniform("Vignette",.22f+.04f*Math.min(4,Math.max(0,dose)));
            }
            chain.setUniform("Strength", strength);
            chain.setUniform("Clock", clock);
            chain.setUniform("Motion", CCConfig.drugVisualMotion.get() ? 1f : 0f);
            MobEffectInstance selected = mc.player.getActiveEffects().stream()
                    .filter(effect -> effect.getEffect().value() instanceof DrugHighEffect drug
                            && DrugVisualProfile.forEffect(drug.shaderName) == DrugVisualProfile.BLACK_TAR_HEROIN)
                    .findFirst().orElse(null);
            chain.setUniform("Danger", profile == DrugVisualProfile.BLACK_TAR_HEROIN && selected != null
                    && !selected.isInfiniteDuration() ? Math.max(0f, 1f - selected.getDuration() / 400f) : 0f);
            SHADER.process(mc, partialTick);
        }
    }

    public static DrugVisualProfile activeProfile() { return profile; }
    private static int selectionDose(DrugVisualProfile profile,int amplifier) {
        // Extra cannabis visual bands must not change its priority against other drugs.
        return profile.isMushroom()?0:profile==DrugVisualProfile.KUSH?amplifier==0?0:amplifier<=2?1:2:amplifier;
    }
    public static float visualStrength() { return strength; }
    public static float visualClock() { return clock; }

    public static void clearShader() {
        SHADER.close();
    }

    public static void reloadShader() {
        SHADER.invalidate();
    }

    private static void reset() {
        profile = null;
        strength = 0;
        clock = 0;
        lastFrame = 0;
        player = null;
        level = null;
        visualDose = 0;
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        clearShader();
        reset();
    }
}
