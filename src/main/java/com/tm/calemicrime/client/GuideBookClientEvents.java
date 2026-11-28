package com.tm.calemicrime.client;

import com.tm.calemicrime.client.screen.GuideBookScreen;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.neoforged.fml.LogicalSide;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import com.tm.calemicrime.guide.GuideBookData;

/**
 * Client-side handling for the guide book. The item itself stays common-code
 * clean so the dedicated server never resolves client screen classes.
 */
@EventBusSubscriber(modid = CCReference.MOD_ID, value = Dist.CLIENT)
public final class GuideBookClientEvents {

    private GuideBookClientEvents() {
    }

    @SubscribeEvent
    public static void loggingOut(ClientPlayerNetworkEvent.LoggingOut event) { GuideBookData.resetClient(); }

    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getSide() != LogicalSide.CLIENT) return;
        if (!event.getItemStack().is(InitItems.GUIDE_BOOK.get())) return;
        if (!(event.getEntity() instanceof Player player)) return;

        event.setCanceled(true);
        Minecraft.getInstance().setScreen(new GuideBookScreen(player, event.getHand()));
    }
}
