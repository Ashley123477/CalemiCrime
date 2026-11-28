package com.tm.calemicrime.integration.jei;

import com.tm.calemicrime.init.InitItems;
import com.tm.calemicrime.recipe.CannabisProcessingRecipe;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Explicit discovery for component-preserving CustomRecipe routes, which JEI crafting skips. */
public final class CannabisProcessingCategory implements IRecipeCategory<CannabisProcessingRecipe> {
    public static final RecipeType<CannabisProcessingRecipe> TYPE=RecipeType.create("calemicrime","cannabis_processing",CannabisProcessingRecipe.class);
    private final IDrawable icon;
    public CannabisProcessingCategory(IGuiHelper helper) { icon=helper.createDrawableItemStack(new ItemStack(InitItems.KUSH.get())); }
    @Override public RecipeType<CannabisProcessingRecipe> getRecipeType(){return TYPE;}
    @Override public Component getTitle(){return Component.literal("Cannabis processing");}
    @Override public int getWidth(){return 176;}
    @Override public int getHeight(){return 90;}
    @Override public IDrawable getIcon(){return icon;}
    @Override public void setRecipe(IRecipeLayoutBuilder builder,CannabisProcessingRecipe recipe,IFocusGroup focuses){
        var inputs=recipe.displayInputs();
        for(int i=0;i<inputs.size();i++)builder.addInputSlot(6+(i%3)*18,4+(i/3)*18).setStandardSlotBackground().addItemStack(inputs.get(i));
        builder.addOutputSlot(125,22).setOutputSlotBackground().addItemStack(recipe.displayResult())
                .addTooltipCallback((slot,tooltip)->tooltip.add(Component.literal("Preview: keeps input strain, grade and provenance.")));
    }
    @Override public void draw(CannabisProcessingRecipe recipe,IRecipeSlotsView slots,GuiGraphics graphics,double x,double y){
        var font=Minecraft.getInstance().font;
        graphics.drawString(font,"→",92,27,0x404040,false);
        graphics.drawString(font,"Crafting grid",65,47,0x404040,false);
        graphics.drawString(font,"Keeps input identity",2,61,0x404040,false);
        if(recipe.kind()!=CannabisProcessingRecipe.Kind.BAG)graphics.drawString(font,"Use matching grounds",2,75,0x404040,false);
    }
}
