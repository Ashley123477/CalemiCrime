package com.tm.calemicrime.util;

import com.tm.calemicrime.api.helper.SoundHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

public class NotifyHelper {

    public static void notifyHotbar(Player player, ChatFormatting format, String text) {

        if (player instanceof ServerPlayer serverPlayer) {

            ClientboundSetActionBarTextPacket packet = new ClientboundSetActionBarTextPacket(Component.literal(format + text));
            serverPlayer.connection.send(packet);
        }
    }

    public static void errorHotbar(Player player, String text) {
        notifyHotbar(player, ChatFormatting.RED, text);
    }

    public static void warnHotbar(Player player, String text) {
        notifyHotbar(player, ChatFormatting.GOLD, text);
        SoundHelper.playAtPlayer(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.5F);
    }

    public static void warnChat(Player player, String text) {
        if (!player.level().isClientSide()) player.sendSystemMessage(Component.literal(ChatFormatting.GOLD + text));
        SoundHelper.playAtPlayer(player, SoundEvents.EXPERIENCE_ORB_PICKUP, 1, 0.5F);
    }


    public static void successHotbar(Player player, String text) {
        notifyHotbar(player, ChatFormatting.GREEN, text);
        SoundHelper.playSimple(player, SoundEvents.EXPERIENCE_ORB_PICKUP);
    }
}
