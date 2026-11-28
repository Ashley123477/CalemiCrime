package com.tm.calemicrime.block;

import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.InitItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import javax.annotation.Nullable;

public class BlockCannabis extends Block implements EntityBlock {

    public static final BooleanProperty ROOT = BooleanProperty.create("root");
    public static final EnumProperty<CannabisStage> STAGE = EnumProperty.create("stage", CannabisStage.class);
    public static final IntegerProperty SECTION = IntegerProperty.create("section", 0, 3);
    public static final IntegerProperty SHAPE = IntegerProperty.create("shape", 0, 2);
    private static final VoxelShape PLANT_SHAPE = Block.box(1, 0, 1, 15, 16, 15);

    public BlockCannabis() {
        super(Properties.of().noCollission().randomTicks().instabreak().sound(SoundType.CROP)
                .noLootTable().pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any()
                .setValue(ROOT, true)
                .setValue(STAGE, CannabisStage.SEEDLING)
                .setValue(SECTION, 0)
                .setValue(SHAPE, 0));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return state.getValue(ROOT) ? new BlockEntityCannabis(pos, state) : null;
    }

    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level,BlockState state,net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if(level.isClientSide || type!=com.tm.calemicrime.init.InitBlockEntityTypes.CANNABIS.get())return null;
        return (world,pos,block,entity)->BlockEntityCannabis.tick(world,pos,block,(BlockEntityCannabis)entity);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BlockEntityCannabis plant) {
            plant.initialize(CannabisStacks.genetics(stack), level.getRandom());
            plant.attributePlanter(placer);
            if (level instanceof ServerLevel serverLevel) {
                var recovery=stack.get(com.tm.calemicrime.init.InitDataComponents.CANNABIS_RECOVERY.get());
                if(recovery!=null)plant.restoreRecovery(serverLevel,recovery);
                plant.syncSections(serverLevel);
            }
        }
    }

    @Override
    public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean isMoving) {
        super.onPlace(state, level, pos, oldState, isMoving);
        if (!level.isClientSide) level.scheduleTick(pos, this, 1);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        // Growth now uses a persisted loaded-time clock, independent of randomTickSpeed.
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack heldStack, BlockState state, Level level, BlockPos pos,
                                              Player player, InteractionHand hand, BlockHitResult hit) {
        BlockPos rootPos = findRoot(level, pos);
        if (rootPos == null || !(level.getBlockEntity(rootPos) instanceof BlockEntityCannabis plant)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        if (heldStack.getItem() instanceof ShearsItem && plant.stage() == CannabisStage.READY) {
            if (!level.isClientSide && level instanceof ServerLevel serverLevel) {
                plant.harvest(serverLevel, player, heldStack, hand);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
                                       net.minecraft.world.level.material.FluidState fluid) {
        if (level.isClientSide) return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        BlockPos rootPos = findRoot(level, pos);
        if (rootPos != null && level instanceof ServerLevel serverLevel
                && level.getBlockEntity(rootPos) instanceof BlockEntityCannabis plant
                && plant.destroyByPlayer(serverLevel, player)) {
            return true;
        }
        level.setBlock(pos, fluid.createLegacyBlock(), 11);
        return true;
    }

    @Override
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
        if (level instanceof ServerLevel serverLevel) {
            BlockPos rootPos = findRoot(level, pos);
            if (rootPos != null && level.getBlockEntity(rootPos) instanceof BlockEntityCannabis plant) {
                if (plant.destroyFromExplosion(serverLevel)) return;
            }
        }
        super.onBlockExploded(state, level, pos, explosion);
    }

    @Override
    public boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, Explosion explosion) {
        return false;
    }

    @Nullable
    public static BlockPos findRoot(BlockGetter level, BlockPos pos) {
        BlockState sectionState = level.getBlockState(pos);
        if (!(sectionState.getBlock() instanceof BlockCannabis)) return null;
        if (sectionState.getValue(ROOT)) return pos;

        BlockPos claimedRoot = pos.below(sectionState.getValue(SECTION));
        BlockState claimedState = level.getBlockState(claimedRoot);
        if (claimedState.getBlock() instanceof BlockCannabis && claimedState.getValue(ROOT)) return claimedRoot;

        for (int distance = 1; distance < BlockEntityCannabis.MAX_HEIGHT; distance++) {
            BlockPos check = pos.below(distance);
            BlockState state = level.getBlockState(check);
            if (!(state.getBlock() instanceof BlockCannabis)) return null;
            if (state.getBlock() instanceof BlockCannabis && state.getValue(ROOT)) return check;
        }
        return null;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.equals(newState) && level instanceof ServerLevel serverLevel) {
            BlockPos rootPos = state.getValue(ROOT) ? pos : pos.below(state.getValue(SECTION));
            if (level.getBlockEntity(rootPos) instanceof BlockEntityCannabis plant
                    && !plant.isStructureMutationInProgress()) {
                boolean remainsRoot = newState.getBlock() instanceof BlockCannabis && newState.getValue(ROOT);
                if (state.getValue(ROOT)) {
                    if (remainsRoot) plant.reconcile(serverLevel);
                    else plant.onRootReplaced(serverLevel);
                }
                else plant.onSectionReplaced(serverLevel, state.getValue(SECTION));
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        if (state.getValue(ROOT)) {
            // Farmland is required for placement; light controls growth, not survival.
            return level.getBlockState(pos.below()).is(Blocks.FARMLAND);
        }
        return level.getBlockState(pos.below()).getBlock() instanceof BlockCannabis;
    }

    @Override
    protected BlockState updateShape(BlockState state, net.minecraft.core.Direction direction, BlockState neighborState,
                                     LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (direction.getAxis().isVertical()) {
            level.scheduleTick(pos, this, 1);
        }
        return state;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(ROOT)) {
            if (level.getBlockEntity(pos) instanceof BlockEntityCannabis plant) {
                // Existing plants persist through poor light/support conditions.
                // Growth and harvest stress are evaluated by the root entity tick.
                plant.reconcile(level);
            }
            else {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            }
            return;
        }

        BlockPos rootPos = findRoot(level, pos);
        if (rootPos != null && level.getBlockEntity(rootPos) instanceof BlockEntityCannabis plant) {
            plant.reconcile(level);
        }
        else {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return PLANT_SHAPE;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(ROOT, STAGE, SECTION, SHAPE);
    }
}
