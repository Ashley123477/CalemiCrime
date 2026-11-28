package com.tm.calemicrime.integration.jade;

import com.tm.calemicrime.block.BlockDryingRack;
import com.tm.calemicrime.blockentity.BlockEntityDryingRack;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisStacks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;
import snownee.jade.api.ui.IElementHelper;

/** Jade requests authoritative contents and progress; no per-tick block update packets. */
@WailaPlugin
public final class DryingRackJadePlugin implements IWailaPlugin {
    @Override public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(Contents.INSTANCE,BlockEntityDryingRack.class);
    }
    @Override public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Contents.INSTANCE,BlockDryingRack.class);
    }
    public enum Contents implements IBlockComponentProvider,IServerDataProvider<BlockAccessor> {
        INSTANCE;
        private static final ResourceLocation UID=ResourceLocation.parse("calemicrime:drying_rack");
        @Override public ResourceLocation getUid(){return UID;}
        @Override public void appendServerData(CompoundTag data,BlockAccessor accessor) {
            if(!(accessor.getBlockEntity() instanceof BlockEntityDryingRack rack))return;
            data.put("RackItem",rack.getDryingStack().saveOptional(accessor.getLevel().registryAccess()));
            data.putBoolean("RackDrying",rack.isDrying());
            data.putInt("RackProgress",rack.getDryingTicks());
            data.putInt("RackDuration",rack.getRequiredDryingTicks());
        }
        @Override public void appendTooltip(ITooltip tooltip,BlockAccessor accessor,IPluginConfig config) {
            var data=accessor.getServerData();
            if(!data.contains("RackItem"))return;
            var stack=ItemStack.parseOptional(accessor.getLevel().registryAccess(),data.getCompound("RackItem"));
            if(stack.isEmpty()) {
                tooltip.add(Component.translatable("jade.calemicrime.rack.empty"));return;
            }
            tooltip.add(java.util.List.of(IElementHelper.get().smallItem(stack),IElementHelper.get().text(
                    Component.translatable("jade.calemicrime.rack.contents",stack.getCount(),stack.getHoverName()))));
            var product=CannabisStacks.product(stack);
            if(product!=null) {
                tooltip.add(Component.literal(product.grade().label()+" · "+product.potencyLabel()));
            }
            if(data.getBoolean("RackDrying")) {
                int total=Math.max(1,data.getInt("RackDuration"));
                int progress=Math.clamp(data.getInt("RackProgress"),0,total);
                tooltip.add(Component.translatable("jade.calemicrime.rack.drying",progress*100/total,(total-progress+19)/20));
            }else tooltip.add(Component.translatable("jade.calemicrime.rack.ready"));
        }
    }
}
