package com.tm.calemicrime.init;

import com.tm.calemicrime.blockentity.*;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Handles setting up the Block Entities for the mod.
 */
public class InitBlockEntityTypes {

    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CCReference.MOD_ID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityRadiationProjector>> RADIATION_PROJECTOR = BLOCK_ENTITY_TYPES.register(
            "radiation_projector", () -> BlockEntityType.Builder.of(BlockEntityRadiationProjector::new, InitItems.RADIATION_PROJECTOR.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityDryingRack>> DRYING_RACK = BLOCK_ENTITY_TYPES.register(
            "drying_rack", () -> BlockEntityType.Builder.of(BlockEntityDryingRack::new, InitItems.DRYING_RACK.get()).build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityCannabis>> CANNABIS = BLOCK_ENTITY_TYPES.register(
            "cannabis", () -> BlockEntityType.Builder.of(BlockEntityCannabis::new, InitItems.CANNABIS.get()).build(null));
}
