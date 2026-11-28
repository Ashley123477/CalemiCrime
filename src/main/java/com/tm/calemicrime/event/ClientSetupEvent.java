package com.tm.calemicrime.event;

import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.client.render.RenderDryingRack;
import com.tm.calemicrime.client.render.RenderRadiationProjector;
import com.tm.calemicrime.effect.IrradiatedEffect;
import com.tm.calemicrime.init.InitBlockEntityTypes;
import com.tm.calemicrime.init.InitBlockRenderTypes;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

@EventBusSubscriber(modid = CCReference.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetupEvent {

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public static void onClientSetup(final FMLClientSetupEvent event) {

        InitBlockRenderTypes.init();

        BlockEntityRenderers.register(InitBlockEntityTypes.RADIATION_PROJECTOR.get(), RenderRadiationProjector::new);
        BlockEntityRenderers.register(InitBlockEntityTypes.DRYING_RACK.get(), RenderDryingRack::new);

        ItemProperties.register(InitItems.CAPE.get(), ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "pattern"),
                (stack, level, player, damage) -> ItemStackData.get(stack).getInt("Pattern"));
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public static void registerBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tintIndex) -> {
            if (level == null || pos == null) return 0xFFFFFFFF;;
            net.minecraft.core.BlockPos rootPos = BlockCannabis.findRoot(level, pos);
            if (rootPos != null && level.getBlockEntity(rootPos) instanceof BlockEntityCannabis plant) {
                var strain = CannabisCatalog.client().resolve(plant.genetics()).strain();
                return strain.map(value -> tintIndex == 1 ? value.budColor() : value.foliageColor())
                        .orElse(0xFF77A85A);
            }
            return 0xFFFFFF;
        }, InitItems.CANNABIS.get());
    }

    @OnlyIn(Dist.CLIENT)
    @SubscribeEvent
    public static void registerItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> CannabisStacks.clientResolveGenetics(stack).strain()
                        .map(strain -> strain.foliageColor()).orElse(0xFF77A85A),
                InitItems.CANNABIS_SEEDS.get());
        event.register((stack, tintIndex) -> CannabisStacks.productColor(stack, CannabisCatalog.client(), false),
                InitItems.CANNABIS_LEAF.get(), InitItems.DRIED_CANNABIS_LEAF.get());
        event.register((stack, tintIndex) -> CannabisStacks.productColor(stack, CannabisCatalog.client(), true),
                InitItems.FRESH_CANNABIS_BUD.get(), InitItems.KUSH.get());
    }
}
