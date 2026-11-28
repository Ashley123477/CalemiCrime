package com.tm.calemicrime.recipe;

import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.init.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;

/** Each craft consumes one item from each required slot; vanilla shift crafting repeats that transaction. */
public final class CannabisProcessingRecipe extends CustomRecipe {
    public enum Kind {
        BAG("calemicrime:kush","calemicrime:bag",1,1,"calemicrime:teenth_of_kush"),
        THIN_BLUNT("crimeadditions:ground_up_kush","crimeadditions:rolling_papers",1,3,"crimeadditions:thin_blunt"),
        BLUNT("crimeadditions:ground_up_kush","crimeadditions:rolling_papers",3,3,"crimeadditions:blunt");
        final ResourceLocation source,other,result;
        final int sources,others;
        Kind(String source,String other,int sources,int others,String result) {
            this.source=ResourceLocation.parse(source);this.other=other.isEmpty()?null:ResourceLocation.parse(other);
            this.sources=sources;this.others=others;this.result=ResourceLocation.parse(result);
        }
    }
    private final Kind kind;
    public CannabisProcessingRecipe(CraftingBookCategory category,Kind kind) { super(category);this.kind=kind; }
    public Kind kind() { return kind; }
    public java.util.List<ItemStack> displayInputs() {
        var inputs=new java.util.ArrayList<ItemStack>();
        for(int i=0;i<kind.sources;i++)inputs.add(new ItemStack(BuiltInRegistries.ITEM.get(kind.source)));
        for(int i=0;i<kind.others;i++)inputs.add(new ItemStack(BuiltInRegistries.ITEM.get(kind.other)));
        return java.util.List.copyOf(inputs);
    }
    public ItemStack displayResult() { return new ItemStack(BuiltInRegistries.ITEM.get(kind.result)); }
    public boolean displayAvailable() { return BuiltInRegistries.ITEM.containsKey(kind.source) && BuiltInRegistries.ITEM.containsKey(kind.result)
            && (kind.other==null || BuiltInRegistries.ITEM.containsKey(kind.other)); }
    @Override public boolean matches(CraftingInput input,Level level) { return identity(input)!=null; }
    private CannabisProductData identity(CraftingInput input) {
        if(!BuiltInRegistries.ITEM.containsKey(kind.result))return null;
        int sources=0,others=0;CannabisProductData identity=null;
        for(ItemStack stack:input.items()) {
            if(stack.isEmpty())continue;
            var id=BuiltInRegistries.ITEM.getKey(stack.getItem());
            if(id.equals(kind.source)) {
                sources++;var candidate=CannabisStacks.commercialData(stack);
                if(identity!=null && !identity.equals(candidate))return null;
                identity=candidate;
            } else if(id.equals(kind.other))others++;
            else return null;
        }
        return sources==kind.sources && others==kind.others?identity:null;
    }
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries) {
        var data=identity(input);if(data==null)return ItemStack.EMPTY;
        return CannabisStacks.product(BuiltInRegistries.ITEM.get(kind.result),data,1);
    }
    @Override public boolean canCraftInDimensions(int width,int height) { return width*height>=kind.sources+kind.others; }
    @Override public RecipeSerializer<?> getSerializer() { return InitRecipes.CANNABIS_PROCESSING.get(kind).get(); }
}
