package com.tm.calemicrime.api.helper;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;

public final class SoundHelper {

    private SoundHelper() {
    }

    public static void playSimple(Player player, SoundEvent sound) {
        playAtPlayer(player, sound, 1.0F, 1.0F);
    }

    public static void playAtPlayer(Player player, SoundEvent sound, float volume, float pitch) {
        player.playSound(sound, volume, pitch);
    }
}
