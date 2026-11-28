package com.tm.calemicrime.integration.jade;

import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.CannabisStage;
import com.tm.calemicrime.main.CCConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;

/** Optional, server-authoritative status for every section of the plant; no hidden genetics. */
@WailaPlugin
public final class CannabisJadePlugin implements IWailaPlugin {
    @Override public void register(IWailaCommonRegistration registration) {
        // Upper sections have no block entity. Jade also supports registration by block class.
        registration.registerBlockDataProvider(Status.INSTANCE,BlockCannabis.class);
    }

    @Override public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Status.INSTANCE,BlockCannabis.class);
    }

    public enum Status implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;
        private static final ResourceLocation UID=ResourceLocation.parse("calemicrime:cannabis_status");
        private static final String DATA="CalemiCrimeCannabisStatus";

        @Override public ResourceLocation getUid(){return UID;}

        @Override public void appendServerData(CompoundTag data,BlockAccessor accessor) {
            if(!(accessor.getLevel() instanceof ServerLevel level)
                    || !(accessor.getBlock() instanceof BlockCannabis))return;
            var root=BlockCannabis.findRoot(level,accessor.getPosition());
            if(root==null || !(level.getBlockEntity(root) instanceof BlockEntityCannabis plant))return;
            var status=new CompoundTag();
            status.putString("Stage",plant.stage().getSerializedName());
            boolean loaded=level.isAreaLoaded(root,4);
            status.putBoolean("Loaded",loaded);
            status.putInt("Problems",plant.growingConditionProblems(level));
            var growth=plant.growthDisplay();
            status.putBoolean("Known",growth!=null);
            if(growth!=null)status.putInt("Progress",growth.percent());
            status.putInt("Penalty",plant.harvestGradePenalty());
            status.putBoolean("StressEnabled",CCConfig.cannabis.poorConditionsQualityLoss.get());
            status.putLong("NextPenalty",plant.ticksUntilNextHarvestPenalty());
            data.put(DATA,status);
        }

        @Override public void appendTooltip(ITooltip tooltip,BlockAccessor accessor,IPluginConfig config) {
            if(!accessor.getServerData().contains(DATA))return;
            var status=accessor.getServerData().getCompound(DATA);
            boolean ready= CannabisStage.READY.getSerializedName().equals(status.getString("Stage"));
            if(ready)tooltip.add(text("ready").withStyle(ChatFormatting.GREEN));
            else if(status.getBoolean("Known"))tooltip.add(text("progress",
                    text("stage."+status.getString("Stage")),Math.clamp(status.getInt("Progress"),0,100)));
            else tooltip.add(text("unknown").withStyle(ChatFormatting.YELLOW));

            int problems=status.getInt("Problems");
            boolean loaded=status.getBoolean("Loaded");
            if(!loaded)tooltip.add(text("unloaded").withStyle(ChatFormatting.GRAY));
            if(problems!=0) {
                tooltip.add(text(ready?"poor_conditions":"paused").withStyle(ChatFormatting.YELLOW));
                if((problems&BlockEntityCannabis.MISSING_FARMLAND)!=0)tooltip.add(text("farmland"));
                if((problems&BlockEntityCannabis.INSUFFICIENT_LIGHT)!=0)tooltip.add(text("light"));
                if((problems&BlockEntityCannabis.BLOCKED_HEADROOM)!=0)tooltip.add(text("headroom"));
            }
            if(!status.getBoolean("StressEnabled")) {
                tooltip.add(text("stress_disabled").withStyle(ChatFormatting.GRAY));
                return;
            }
            int penalty=Math.clamp(status.getInt("Penalty"),0,4);
            tooltip.add(text(penalty==0?"penalty_none":"penalty",penalty)
                    .withStyle(penalty==0?ChatFormatting.GRAY:ChatFormatting.YELLOW));
            long ticks=status.getLong("NextPenalty");
            if(ticks<0)tooltip.add(text("penalty_max").withStyle(ChatFormatting.GRAY));
            else {
                long seconds=(ticks+19)/20;
                tooltip.add(text("next_penalty",seconds/60,seconds%60).withStyle(ChatFormatting.GRAY));
                if(problems==0 || !loaded)tooltip.add(text("stress_paused").withStyle(ChatFormatting.GRAY));
            }
        }

        private static net.minecraft.network.chat.MutableComponent text(String key,Object... args) {
            return Component.translatable("jade.calemicrime.cannabis."+key,args);
        }
    }
}
