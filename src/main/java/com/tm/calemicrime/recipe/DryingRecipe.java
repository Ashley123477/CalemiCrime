package com.tm.calemicrime.recipe;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.tm.calemicrime.init.InitDataComponents;
import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** A datapack-defined, single-input drying operation. */
public final class DryingRecipe implements Recipe<SingleRecipeInput> {

    private static final Logger LOGGER = LogUtils.getLogger();

    private final Ingredient ingredient;
    private final ItemStack result;
    private final int duration;
    private final ComponentTransfer componentTransfer;

    public DryingRecipe(Ingredient ingredient, ItemStack result, int duration, ComponentTransfer componentTransfer) {
        if (ingredient == null || ingredient.isEmpty()) {
            throw new IllegalArgumentException("Drying recipe ingredient must not be empty");
        }
        if (result == null || result.isEmpty()) {
            throw new IllegalArgumentException("Drying recipe result must not be empty");
        }
        if (duration <= 0) {
            throw new IllegalArgumentException("Drying recipe duration must be positive");
        }
        this.ingredient = ingredient;
        this.result = result.copy();
        this.duration = duration;
        this.componentTransfer = componentTransfer == null ? ComponentTransfer.FIXED : componentTransfer;
    }

    @Override
    public boolean matches(SingleRecipeInput input, Level level) {
        return ingredient.test(input.item());
    }

    @Override
    public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
        if (!ingredient.test(input.item())) return ItemStack.EMPTY;
        ItemStack assembled = result.copy();
        componentTransfer.apply(input.item(), assembled);
        return assembled;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return result;
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> ingredients = NonNullList.create();
        ingredients.add(ingredient);
        return ingredients;
    }

    @Override
    public ItemStack getToastSymbol() {
        return new ItemStack(InitItems.DRYING_RACK.get());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return InitRecipes.DRYING_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return InitRecipes.DRYING_TYPE.get();
    }

    public Ingredient ingredient() {
        return ingredient;
    }

    public int duration() {
        return duration;
    }

    public ItemStack result() {
        return result.copy();
    }

    public ComponentTransfer componentTransfer() {
        return componentTransfer;
    }

    /**
     * Resolves once when an item is inserted. More than one matching recipe is treated as invalid because
     * RecipeManager iteration order is not a stable gameplay priority mechanism.
     */
    public static Optional<RecipeHolder<DryingRecipe>> findUnique(Level level, ItemStack stack) {
        if (stack.isEmpty()) return Optional.empty();
        List<RecipeHolder<DryingRecipe>> matches = level.getRecipeManager().getRecipesFor(
                InitRecipes.DRYING_TYPE.get(), new SingleRecipeInput(stack), level);
        if (matches.size() == 1) return Optional.of(matches.getFirst());
        if (matches.size() > 1) {
            LOGGER.error("Rejecting ambiguous drying input {} matched by recipes {}",
                    stack.getItem(), matches.stream().map(RecipeHolder::id).toList());
        }
        return Optional.empty();
    }

    public enum ComponentTransfer {
        FIXED("fixed") {
            @Override
            void apply(ItemStack input, ItemStack output) {
            }
        },
        /**
         * Copies the compact commercial identity (cultivar + Quality grade) from a harvested
         * cannabis product to its processed output. The transfer is an exact component copy —
         * it never re-derives or re-rolls anything, and full genetics or exact THC are not
         * restored anywhere in the chain.
         */
        CANNABIS("cannabis") {
            @Override
            void apply(ItemStack input, ItemStack output) {
                var product=com.tm.calemicrime.cannabis.CannabisStacks.commercialData(input);
                if(input.is(com.tm.calemicrime.init.InitItems.CANNABIS_LEAF.get()))
                    product=new com.tm.calemicrime.cannabis.CannabisProductData(product.strainId(),
                            com.tm.calemicrime.cannabis.CannabisQuality.Grade.STANDARD,product.potencyVersion(),true);
                output.set(InitDataComponents.CANNABIS_PRODUCT.get(), product);
            }
        };

        public static final Codec<ComponentTransfer> CODEC = Codec.STRING.comapFlatMap(
                value -> Arrays.stream(values()).filter(policy -> policy.serializedName.equals(value)).findFirst()
                        .map(DataResult::success)
                        .orElseGet(() -> DataResult.error(() -> "Unknown drying component transfer policy: " + value)),
                ComponentTransfer::serializedName);

        private final String serializedName;

        ComponentTransfer(String serializedName) {
            this.serializedName = serializedName;
        }

        public String serializedName() {
            return serializedName;
        }

        abstract void apply(ItemStack input, ItemStack output);
    }

    public static final class Serializer implements RecipeSerializer<DryingRecipe> {

        public static final MapCodec<DryingRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Ingredient.CODEC_NONEMPTY.fieldOf("ingredient").forGetter(DryingRecipe::ingredient),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.result),
                Codec.intRange(1, Integer.MAX_VALUE).fieldOf("duration").forGetter(DryingRecipe::duration),
                ComponentTransfer.CODEC.optionalFieldOf("component_transfer", ComponentTransfer.FIXED)
                        .forGetter(DryingRecipe::componentTransfer)
        ).apply(instance, DryingRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, DryingRecipe> STREAM_CODEC = StreamCodec.of(
                Serializer::toNetwork, Serializer::fromNetwork);

        @Override
        public MapCodec<DryingRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, DryingRecipe> streamCodec() {
            return STREAM_CODEC;
        }

        private static DryingRecipe fromNetwork(RegistryFriendlyByteBuf buffer) {
            Ingredient ingredient = Ingredient.CONTENTS_STREAM_CODEC.decode(buffer);
            ItemStack result = ItemStack.STREAM_CODEC.decode(buffer);
            int duration = buffer.readVarInt();
            ComponentTransfer transfer = buffer.readEnum(ComponentTransfer.class);
            return new DryingRecipe(ingredient, result, duration, transfer);
        }

        private static void toNetwork(RegistryFriendlyByteBuf buffer, DryingRecipe recipe) {
            Ingredient.CONTENTS_STREAM_CODEC.encode(buffer, recipe.ingredient);
            ItemStack.STREAM_CODEC.encode(buffer, recipe.result);
            buffer.writeVarInt(recipe.duration);
            buffer.writeEnum(recipe.componentTransfer);
        }
    }
}
