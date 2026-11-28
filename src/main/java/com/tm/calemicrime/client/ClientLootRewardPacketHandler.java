package com.tm.calemicrime.client;

import com.tm.calemicrime.client.screen.ScreenLootBox;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.UUID;

@OnlyIn(Dist.CLIENT)
public final class ClientLootRewardPacketHandler {

    private ClientLootRewardPacketHandler() {
    }

    public static void openLootScreen(UUID sessionId, ItemStack[] stacks, int[] rarities) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.setScreen(new ScreenLootBox(minecraft.player, sessionId, stacks, rarities));
        }
    }
}
