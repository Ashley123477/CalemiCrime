package com.tm.calemicrime.blockentity;

import com.tm.calemicrime.api.blockentity.BlockEntityBase;
import com.tm.calemicrime.init.InitBlockEntityTypes;
import com.tm.calemicrime.recipe.DryingRecipe;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

public class BlockEntityDryingRack extends BlockEntityBase {

    private static final String DRYING_STACK_TAG = "DryingStack";
    private static final String LEGACY_DRYING_TICKS_TAG = "DryingTicks";
    private static final String DRYING_STATE_VERSION_TAG = "DryingStateVersion";
    private static final String DRYING_PROCESS_TAG = "DryingProcess";
    private static final String RESULT_TAG = "Result";
    private static final String PROGRESS_TAG = "Progress";
    private static final String REQUIRED_TICKS_TAG = "RequiredTicks";
    private static final String RECIPE_TAG = "Recipe";
    private static final int CURRENT_DRYING_STATE_VERSION = 1;

    private ItemStack dryingStack = ItemStack.EMPTY;
    private ItemStack pendingResult = ItemStack.EMPTY;
    private int dryingTicks;
    private int requiredDryingTicks;
    @Nullable private ResourceLocation activeRecipeId;
    private int pendingLegacyProgress = -1;

    public BlockEntityDryingRack(BlockPos pos, BlockState state) {
        super(InitBlockEntityTypes.DRYING_RACK.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        tryMigrateLegacyProcess();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, BlockEntityDryingRack rack) {

        if (level.isClientSide()) {
            return;
        }

        if (!rack.isDrying()) {
            return;
        }

        rack.dryingTicks++;

        if (rack.dryingTicks >= rack.requiredDryingTicks) {
            rack.dryingStack = rack.pendingResult;
            rack.clearProcess();
            rack.markUpdated();
        }
        else {
            // Progress must dirty the chunk for saving, but clients only need updates
            // when the visible stack changes.
            rack.markProgressChanged();
        }
    }

    public boolean insert(ItemStack stack) {
        if (!dryingStack.isEmpty() || stack.isEmpty() || level == null || level.isClientSide) {
            return false;
        }

        ItemStack input = stack.copyWithCount(1);
        ProcessSnapshot process = resolveProcess(input);
        if (process == null) return false;

        dryingStack = input;
        pendingResult = process.result;
        requiredDryingTicks = process.duration;
        activeRecipeId = process.recipeId;
        dryingTicks = 0;
        pendingLegacyProgress = -1;
        markUpdated();
        return true;
    }

    public ItemStack extract() {
        if (dryingStack.isEmpty()) {
            return ItemStack.EMPTY;
        }

        ItemStack extracted = dryingStack;
        dryingStack = ItemStack.EMPTY;
        clearProcess();
        markUpdated();
        return extracted;
    }

    public ItemStack getDryingStack() {
        return dryingStack;
    }

    public int getDryingTicks() {
        return dryingTicks;
    }

    public int getRequiredDryingTicks() {
        return requiredDryingTicks;
    }

    @Nullable
    public ResourceLocation getActiveRecipeId() {
        return activeRecipeId;
    }

    public boolean isEmpty() {
        return dryingStack.isEmpty();
    }

    public boolean isDrying() {
        return !dryingStack.isEmpty()
                && !pendingResult.isEmpty()
                && requiredDryingTicks > 0
                && dryingTicks >= 0
                && dryingTicks < requiredDryingTicks;
    }

    @Nullable
    private ProcessSnapshot resolveProcess(ItemStack input) {
        if (level == null) return null;
        RecipeHolder<DryingRecipe> holder = DryingRecipe.findUnique(level, input).orElse(null);
        if (holder == null) return null;
        DryingRecipe recipe = holder.value();
        ItemStack result = recipe.assemble(new SingleRecipeInput(input), level.registryAccess());
        if (result.isEmpty() || recipe.duration() <= 0) return null;
        return new ProcessSnapshot(holder.id(), result.copy(), recipe.duration());
    }

    private void clearProcess() {
        pendingResult = ItemStack.EMPTY;
        dryingTicks = 0;
        requiredDryingTicks = 0;
        activeRecipeId = null;
        pendingLegacyProgress = -1;
    }

    private void markProgressChanged() {
        if (level != null) {
            level.blockEntityChanged(worldPosition);
        }
    }

    @Override
    protected void loadWithRegistries(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadWithRegistries(tag, registries);

        dryingStack = ItemStack.EMPTY;
        clearProcess();

        if (tag.contains(DRYING_STACK_TAG, Tag.TAG_COMPOUND)) {
            ItemStack loadedStack = ItemStack.parseOptional(registries, tag.getCompound(DRYING_STACK_TAG));
            if (!loadedStack.isEmpty()) {
                dryingStack = loadedStack.copy();
            }
        }

        if (dryingStack.isEmpty()) {
            return;
        }

        if (tag.getInt(DRYING_STATE_VERSION_TAG) == CURRENT_DRYING_STATE_VERSION) {
            loadCurrentProcess(tag, registries);
        }
        else if (!tag.contains(DRYING_STATE_VERSION_TAG)) {
            pendingLegacyProgress = Math.max(0, tag.getInt(LEGACY_DRYING_TICKS_TAG));
            tryMigrateLegacyProcess();
        }
    }

    @Override
    protected void saveWithRegistries(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveWithRegistries(tag, registries);
        tag.put(DRYING_STACK_TAG, dryingStack.saveOptional(registries));

        // An old save can be decoded before its Level/RecipeManager is attached. Preserve it verbatim until onLoad
        // gets one opportunity to migrate it to a native snapshotted process.
        if (pendingLegacyProgress >= 0) {
            tag.putInt(LEGACY_DRYING_TICKS_TAG, pendingLegacyProgress);
            return;
        }

        tag.putInt(DRYING_STATE_VERSION_TAG, CURRENT_DRYING_STATE_VERSION);

        if (isDrying()) {
            CompoundTag processTag = new CompoundTag();
            processTag.put(RESULT_TAG, pendingResult.saveOptional(registries));
            processTag.putInt(PROGRESS_TAG, dryingTicks);
            processTag.putInt(REQUIRED_TICKS_TAG, requiredDryingTicks);
            if (activeRecipeId != null) processTag.putString(RECIPE_TAG, activeRecipeId.toString());
            tag.put(DRYING_PROCESS_TAG, processTag);
        }
    }

    private void loadCurrentProcess(CompoundTag tag, HolderLookup.Provider registries) {
        if (!tag.contains(DRYING_PROCESS_TAG, Tag.TAG_COMPOUND)) {
            return;
        }

        CompoundTag processTag = tag.getCompound(DRYING_PROCESS_TAG);
        int loadedRequiredTicks = processTag.getInt(REQUIRED_TICKS_TAG);
        ItemStack loadedResult = ItemStack.parseOptional(registries, processTag.getCompound(RESULT_TAG));

        if (loadedRequiredTicks <= 0 || loadedResult.isEmpty()) {
            return;
        }

        pendingResult = loadedResult.copy();
        requiredDryingTicks = loadedRequiredTicks;
        dryingTicks = Math.max(0, Math.min(processTag.getInt(PROGRESS_TAG), requiredDryingTicks - 1));
        if (processTag.contains(RECIPE_TAG, Tag.TAG_STRING)) {
            activeRecipeId = ResourceLocation.tryParse(processTag.getString(RECIPE_TAG));
        }
    }

    private void tryMigrateLegacyProcess() {
        if (pendingLegacyProgress < 0 || dryingStack.isEmpty() || level == null || level.isClientSide) return;

        int legacyProgress = pendingLegacyProgress;
        ProcessSnapshot process = resolveProcess(dryingStack);
        pendingLegacyProgress = -1;
        if (process == null) return;

        pendingResult = process.result;
        requiredDryingTicks = process.duration;
        activeRecipeId = process.recipeId;
        dryingTicks = Math.max(0, Math.min(legacyProgress, requiredDryingTicks - 1));
        markUpdated();
    }

    private record ProcessSnapshot(ResourceLocation recipeId, ItemStack result, int duration) {
    }
}
