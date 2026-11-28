package com.tm.calemicrime.integration.jei;

import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.init.InitRecipes;
import com.tm.calemicrime.recipe.DryingRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.function.Supplier;

public final class DryingRecipeCategory implements IRecipeCategory<RecipeHolder<DryingRecipe>> {

    public static final Supplier<RecipeType<RecipeHolder<DryingRecipe>>> TYPE =
            RecipeType.createFromDeferredVanilla(InitRecipes.DRYING_TYPE);

    private final IDrawable icon;

    public DryingRecipeCategory(IGuiHelper guiHelper) {
        icon = guiHelper.createDrawableItemStack(new ItemStack(InitItems.DRYING_RACK.get()));
    }

    @Override
    public RecipeType<RecipeHolder<DryingRecipe>> getRecipeType() {
        return TYPE.get();
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.calemicrime.drying");
    }

    @Override
    public int getWidth() {
        return 112;
    }

    @Override
    public int getHeight() {
        return 48;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, RecipeHolder<DryingRecipe> holder, IFocusGroup focuses) {
        DryingRecipe recipe = holder.value();
        builder.addInputSlot(12, 14).setStandardSlotBackground().addIngredients(recipe.ingredient());
        builder.addOutputSlot(82, 14).setOutputSlotBackground().addItemStack(recipe.result());
    }

    @Override
    public void draw(RecipeHolder<DryingRecipe> holder, IRecipeSlotsView slots, GuiGraphics graphics,
                     double mouseX, double mouseY) {
        var font = Minecraft.getInstance().font;
        graphics.drawString(font, "→", 52, 18, 0x404040, false);
        float seconds = holder.value().duration() / 20.0F;
        String time = String.format("%.1f s", seconds);
        graphics.drawString(font, time, 56 - font.width(time) / 2, 36, 0x404040, false);
    }
}
