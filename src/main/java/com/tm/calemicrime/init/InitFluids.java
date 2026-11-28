package com.tm.calemicrime.init;

import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Consumer;

/** Registers the mod's fluids without the old Mantle fluid-registration wrapper. */
public final class InitFluids {

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, CCReference.MOD_ID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, CCReference.MOD_ID);
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.createBlocks(CCReference.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.createItems(CCReference.MOD_ID);

    public static final RegisteredFluid TANIUN_SOLUTION = register("taniun_solution");
    public static final RegisteredFluid METHYLSULFONYLMETHANE = register("methylsulfonylmethane");
    public static final RegisteredFluid METHYLAMINE = register("methylamine");
    public static final RegisteredFluid ERGOTAMINE = register("ergotamine");
    public static final RegisteredFluid ACACIA_EXTRACT = register("acacia_extract");
    public static final RegisteredFluid SWEETENED_ACACIA_EXTRACT = register("sweetened_acacia_extract");
    public static final RegisteredFluid MORPHINE = register("morphine");
    public static final RegisteredFluid AMMONIUM_SULFATE_SOLUTION = register("ammonium_sulfate_solution");
    public static final RegisteredFluid CRYSTAL_BLUE_DYE = register("crystal_blue_dye");

    private InitFluids() {}

    public static void register(IEventBus eventBus) {
        FLUID_TYPES.register(eventBus);
        FLUIDS.register(eventBus);
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
    }

    private static RegisteredFluid register(String name) {
        return new RegisteredFluid(name);
    }

    public static final class RegisteredFluid {
        private final DeferredHolder<FluidType, FluidType> type;
        private DeferredHolder<Fluid, BaseFlowingFluid.Source> source;
        private DeferredHolder<Fluid, BaseFlowingFluid.Flowing> flowing;
        private DeferredHolder<Block, LiquidBlock> block;
        private DeferredHolder<Item, BucketItem> bucket;

        private RegisteredFluid(String name) {
            ResourceLocation still = ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "block/" + name + "_still");
            ResourceLocation flow = ResourceLocation.fromNamespaceAndPath(CCReference.MOD_ID, "block/" + name + "_flowing");

            type = FLUID_TYPES.register(name, () -> new FluidType(FluidType.Properties.create()
                    .descriptionId("fluid." + CCReference.MOD_ID + "." + name)
                    .sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY)
                    .density(1200)
                    .viscosity(1200)
                    .temperature(336)) {
                @Override
                public void initializeClient(Consumer<IClientFluidTypeExtensions> consumer) {
                    consumer.accept(new IClientFluidTypeExtensions() {
                        @Override
                        public ResourceLocation getStillTexture() {
                            return still;
                        }

                        @Override
                        public ResourceLocation getFlowingTexture() {
                            return flow;
                        }
                    });
                }
            });

            BaseFlowingFluid.Properties properties = new BaseFlowingFluid.Properties(type, () -> source.get(), () -> flowing.get())
                    .block(() -> block.get())
                    .bucket(() -> bucket.get())
                    .slopeFindDistance(4)
                    .levelDecreasePerBlock(1)
                    .tickRate(5);

            source = FLUIDS.register(name, () -> new BaseFlowingFluid.Source(properties));
            flowing = FLUIDS.register("flowing_" + name, () -> new BaseFlowingFluid.Flowing(properties));
            block = BLOCKS.register(name + "_fluid", () -> new LiquidBlock(source.get(),
                    BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).noLootTable()));
            bucket = ITEMS.register(name + "_bucket", () -> new BucketItem(source.get(),
                    new Item.Properties().craftRemainder(Items.BUCKET).stacksTo(1)));
        }

        public BaseFlowingFluid.Source get() {
            return source.get();
        }

        public BaseFlowingFluid.Flowing getFlowing() {
            return flowing.get();
        }

        public LiquidBlock getBlock() {
            return block.get();
        }

        public BucketItem getBucket() {
            return bucket.get();
        }
    }
}
