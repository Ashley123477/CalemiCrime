package com.tm.calemicrime.item;

import com.tm.calemicrime.api.Location;
import com.tm.calemicrime.api.helper.ItemStackData;
import com.tm.calemicrime.blockentity.BlockEntityRadiationProjector;
import com.tm.calemicrime.blockentity.RadiationProjectorAccess;
import com.tm.calemicrime.util.NotifyHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import java.util.List;

public class ItemRegionWand extends Item {

    public ItemRegionWand() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipList, TooltipFlag flag) {

        Location position_1 = getPosition(context.level(), stack, 1);
        Location position_2 = getPosition(context.level(), stack, 2);

        tooltipList.add(Component.literal("Position 1").withStyle(ChatFormatting.GRAY).append(" ")
                .append(position_1 != null ? Component.literal(position_1.toString()) : Component.literal("Not set")).withStyle(ChatFormatting.AQUA));
        tooltipList.add(Component.literal("Position 2").withStyle(ChatFormatting.GRAY).append(" ")
                .append(position_2 != null ? Component.literal(position_2.toString()) : Component.literal("Not set")).withStyle(ChatFormatting.AQUA));
    }

    public static Location getPosition(Level level, ItemStack stack, int index) {
        CompoundTag tag = ItemStackData.get(stack);
        return Location.readFromNBT(level, tag.getCompound("pos" + index));
    }

    public static void setPosition(ItemStack stack, int index, Location location) {
        ItemStackData.update(stack, tag -> {
            CompoundTag pos = new CompoundTag();
            location.writeToNBT(pos);
            tag.put("pos" + index, pos);
        });
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {

        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (!RadiationProjectorAccess.canConfigure(player)) return InteractionResult.FAIL;
        BlockPos clickedPos = context.getClickedPos();
        Location location = new Location(level, clickedPos);

        Location position_1 = getPosition(level, context.getItemInHand(), 1);
        Location position_2 = getPosition(level, context.getItemInHand(), 2);

        if (position_1 != null && position_2 != null && location.getBlockEntity() instanceof BlockEntityRadiationProjector radiationProjector) {
            if (!RadiationProjectorAccess.canInteract(player, radiationProjector)) return InteractionResult.FAIL;
            if (!level.isClientSide()) {
                if (!radiationProjector.applyWandRegion(position_1.getBlockPos(), position_2.getBlockPos())) return InteractionResult.FAIL;
                NotifyHelper.successHotbar(player, "Transferred positions to Radiation Projector");
            }
        }

        else if (player.isCrouching()) {
            setPosition(context.getItemInHand(), 2, location);
            if (level.isClientSide()) player.sendSystemMessage(Component.literal(ChatFormatting.GREEN + "Set Position 2 to " + location));
        }

        else {
            setPosition(context.getItemInHand(), 1, location);
            if (level.isClientSide()) player.sendSystemMessage(Component.literal(ChatFormatting.GREEN + "Set Position 1 to " + location));
        }

        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
