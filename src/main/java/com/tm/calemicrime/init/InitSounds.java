package com.tm.calemicrime.init;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public class InitSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, CCReference.MOD_ID);

    public static final DeferredHolder<SoundEvent, SoundEvent> GEIGER_LOW = SOUNDS.register("player.geiger_low", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "player.geiger_low")));
    public static final DeferredHolder<SoundEvent, SoundEvent> GEIGER_MEDIUM = SOUNDS.register("player.geiger_medium", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "player.geiger_medium")));
    public static final DeferredHolder<SoundEvent, SoundEvent> GEIGER_HIGH = SOUNDS.register("player.geiger_high", () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "player.geiger_high")));
}
