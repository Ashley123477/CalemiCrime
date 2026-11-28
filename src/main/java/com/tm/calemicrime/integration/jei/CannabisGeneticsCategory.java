package com.tm.calemicrime.integration.jei;

import com.tm.calemicrime.cannabis.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;

/**
 * JEI presentation for a catalogue breeding recipe (A + B → Z).
 *
 * <p>Visual hierarchy, top to bottom: the result cultivar's display name (dark charcoal), the
 * seed recipe row (result shown as 2 sibling seeds), the gold centered chance line as the focal
 * point, a two-column aligned trait table (THC range in green, the Tier row in its catalogue
 * rarity colour via {@link CannabisTierColors}, other values in dark charcoal, labels in
 * neutral gray), and a secondary catalogue-discovery footer. Thin separators divide the three
 * regions. All text positions are derived from live font metrics so long strain names and
 * trait values never collide; the second column is pulled left whenever needed so its longest
 * value always ends inside the panel's inner right border.</p>
 */
public final class CannabisGeneticsCategory implements IRecipeCategory<CannabisMutation> {

    public static final RecipeType<CannabisMutation> TYPE = RecipeType.create(
            "calemicrime", "cannabis_genetics", CannabisMutation.class);

    private static final int WIDTH = 180;
    private static final int HEIGHT = 148;

    private static final int SLOT_A_X = 28;
    private static final int SLOT_B_X = 74;
    private static final int SLOT_RESULT_X = 130;
    private static final int SLOT_Y = 22;
    private static final int SLOT_SIZE = 18;

    private static final int NAME_Y = 4;
    private static final int CHANCE_Y = 54;
    private static final int SEPARATOR_1_Y = 66;
    private static final int TRAIT_ROW_1_Y = 76;
    private static final int TRAIT_ROW_2_Y = 88;
    private static final int TRAIT_ROW_3_Y = 100;
    private static final int SEPARATOR_2_Y = 112;
    private static final int FOOTER_HEADER_Y = 122;
    private static final int FOOTER_OUTCOME_Y = 134;

    private static final int LABEL_X = 8;
    private static final int LABEL_VALUE_GAP = 4;
    private static final int COLUMN_GAP = 8;
    private static final int EDGE_MARGIN = 8;
    /** Minimum clearance between the longest rendered value and the panel's inner right border. */
    private static final int RIGHT_PADDING = 8;

    // Dark-on-pale palette: charcoal content, neutral-gray labels, gold chance as focal point.
    private static final int COLOR_NAME = 0xFF2B2B2B;
    private static final int COLOR_OPERATOR = 0xFF555555;
    private static final int COLOR_CHANCE = 0xFF765510;
    private static final int COLOR_LABEL = 0xFF6B6B6B;
    private static final int COLOR_VALUE = 0xFF333333;
    private static final int COLOR_THC = 0xFF365F29;
    private static final int COLOR_SEPARATOR = 0x40FFFFFF;
    private static final int COLOR_FOOTER_HEADER = 0xFF555555;
    private static final int COLOR_FOOTER_OUTCOME = 0xFF666666;
    private static final int COLOR_UNAVAILABLE = 0xFF8A3030;

    private final IDrawable background;
    private final IDrawable icon;

    public CannabisGeneticsCategory(IGuiHelper guiHelper) {
        this.background = guiHelper.createBlankDrawable(WIDTH, HEIGHT);
        this.icon = guiHelper.createDrawableItemStack(new ItemStack(com.tm.calemicrime.init.InitItems.CANNABIS_FIELD_GUIDE.get()));
    }

    @Override
    public RecipeType<CannabisMutation> getRecipeType() {
        return TYPE;
    }

    @Override
    public Component getTitle() {
        return Component.translatable("jei.calemicrime.cannabis_genetics");
    }

    @Override
    public IDrawable getBackground() {
        return background;
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, CannabisMutation recipe, IFocusGroup focuses) {
        if(!com.tm.calemicrime.client.ClientCannabisKnowledge.view().knows(recipe))return;
        builder.addInputSlot(SLOT_A_X, SLOT_Y).setStandardSlotBackground()
                .setSlotName("parent_a").addItemStack(CannabisStacks.seed(recipe.parentA()));
        builder.addInputSlot(SLOT_B_X, SLOT_Y).setStandardSlotBackground()
                .setSlotName("parent_b").addItemStack(CannabisStacks.seed(recipe.parentB()));
        // A successful discovery yields two sibling seeds, so the result is presented as count 2.
        ItemStack result = CannabisStacks.seed(recipe.result());
        result.setCount(2);
        builder.addOutputSlot(SLOT_RESULT_X, SLOT_Y).setOutputSlotBackground()
                .setSlotName("result").addItemStack(result);
    }

    @Override
    public void draw(CannabisMutation recipe, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        Font font = Minecraft.getInstance().font;
        CannabisStrain strain = CannabisCatalog.client().find(recipe.result()).orElse(null);
        if (strain == null) {
            drawCentered(graphics, font, "Unavailable in current server catalogue", CHANCE_Y, COLOR_UNAVAILABLE);
            return;
        }
        if(!com.tm.calemicrime.client.ClientCannabisKnowledge.view().knows(recipe)){
            drawCentered(graphics,font,"Breeding route not yet discovered",CHANCE_Y,COLOR_LABEL);return;
        }
        drawCentered(graphics, font, strain.displayName(), NAME_Y, COLOR_NAME);
        drawOperator(graphics, font, "×", SLOT_A_X + SLOT_SIZE, SLOT_B_X);
        drawOperator(graphics, font, "→", SLOT_B_X + SLOT_SIZE, SLOT_RESULT_X);
        // JEI reuses registered recipe objects across reloads. Resolve the live row
        // rather than showing the notebook's historical first-discovery chance.
        var current=liveRecipe(recipe);
        if(current==null){drawCentered(graphics,font,"Unavailable in current server catalogue",CHANCE_Y,COLOR_UNAVAILABLE);return;}
        drawCentered(graphics, font, String.format(java.util.Locale.ROOT,"Chance: %.0f%%",current.chance()*100), CHANCE_Y, COLOR_CHANCE);
        drawSeparator(graphics, SEPARATOR_1_Y);
        if(com.tm.calemicrime.client.ClientCannabisKnowledge.view().cultivated().contains(strain.id()))drawTraits(graphics, font, strain);
        else drawCentered(graphics,font,"Not yet cultivated — reference locked",TRAIT_ROW_2_Y,COLOR_LABEL);
        drawSeparator(graphics, SEPARATOR_2_Y);
        drawCentered(graphics, font, CannabisDiscoveryText.header(), FOOTER_HEADER_Y, COLOR_FOOTER_HEADER);
        drawCentered(graphics, font, CannabisDiscoveryText.success(), FOOTER_OUTCOME_Y, COLOR_FOOTER_OUTCOME);
    }

    private static CannabisMutation liveRecipe(CannabisMutation recipe) {
        return CannabisCatalog.client().mutations().stream()
                .filter(row->row.pairKey().equals(recipe.pairKey()) && row.result().equals(recipe.result())).findFirst().orElse(null);
    }

    private static void drawCentered(GuiGraphics graphics, Font font, String text, int y, int color) {
        var lines=font.split(Component.literal(text),WIDTH-EDGE_MARGIN*2);
        for(var line:lines){graphics.drawString(font,line,WIDTH/2-font.width(line)/2,y,color,false);y+=font.lineHeight+1;}
    }

    private static void drawOperator(GuiGraphics graphics, Font font, String symbol, int fromX, int toX) {
        int width = font.width(symbol);
        int x = (fromX + toX) / 2 - width / 2;
        graphics.drawString(font, symbol, x, SLOT_Y + (SLOT_SIZE - font.lineHeight) / 2, COLOR_OPERATOR, false);
    }

    private static void drawSeparator(GuiGraphics graphics, int y) {
        graphics.fill(EDGE_MARGIN, y, WIDTH - EDGE_MARGIN, y + 1, COLOR_SEPARATOR);
    }

    private static void drawTraits(GuiGraphics graphics, Font font, CannabisStrain strain) {
        String thcRange = String.format("%.1f–%.1f%%", strain.minThc(), strain.maxThc());
        String growthLabel = com.tm.calemicrime.cannabis.CannabisTiming.duration(strain.growTime());
        String floweringLabel = com.tm.calemicrime.cannabis.CannabisTiming.duration(strain.flowerTime());
        String yieldLabel = strain.yieldLabel();

        int col1ValX = LABEL_X
                + max(font.width("THC"), font.width("Height"), font.width("Yield"))
                + LABEL_VALUE_GAP;
        int col1ValueWidth = max(font.width(thcRange), font.width(yieldLabel));
        int col2LabelWidth = max(font.width("Growth"), font.width("Flowering"), font.width("Tier"));
        int col2ValueWidth = max(font.width(growthLabel), font.width(floweringLabel));

        // The second column flows in from the first, but is pulled left whenever needed so its
        // longest label + value row (e.g. "Flowering Medium") always ends at least RIGHT_PADDING
        // inside the panel's inner right border.
        int col2RowWidth = col2LabelWidth + LABEL_VALUE_GAP + col2ValueWidth;
        int col2LabelX = Math.min(col1ValX + col1ValueWidth + COLUMN_GAP,
                WIDTH - RIGHT_PADDING - col2RowWidth);
        int col2ValX = col2LabelX + col2LabelWidth + LABEL_VALUE_GAP;

        graphics.drawString(font, "THC", LABEL_X, TRAIT_ROW_1_Y, COLOR_LABEL, false);
        graphics.drawString(font, thcRange, col1ValX, TRAIT_ROW_1_Y, COLOR_THC, false);
        graphics.drawString(font, "Height", LABEL_X, TRAIT_ROW_2_Y, COLOR_LABEL, false);
        graphics.drawString(font, strain.heightLabel(), col1ValX, TRAIT_ROW_2_Y, COLOR_VALUE, false);
        graphics.drawString(font, "Yield", LABEL_X, TRAIT_ROW_3_Y, COLOR_LABEL, false);
        graphics.drawString(font, yieldLabel, col1ValX, TRAIT_ROW_3_Y, COLOR_VALUE, false);

        graphics.drawString(font, "Growth", col2LabelX, TRAIT_ROW_1_Y, COLOR_LABEL, false);
        graphics.drawString(font, growthLabel, col2ValX, TRAIT_ROW_1_Y, COLOR_VALUE, false);
        graphics.drawString(font, "Flowering", col2LabelX, TRAIT_ROW_2_Y, COLOR_LABEL, false);
        graphics.drawString(font, floweringLabel, col2ValX, TRAIT_ROW_2_Y, COLOR_VALUE, false);

        // Every catalogue strain has a tier, but keep the lookup defensive for pack overrides.
        // The complete "Tier N" presentation carries the centralized catalogue rarity colour.
        CannabisCatalog.client().depthOf(strain.id()).ifPresent(depth -> {
            int tierColor = switch(CannabisCatalog.playerTier(depth)){case 1->0xFF555555;case 2->0xFF30562A;case 3->0xFF303C81;case 4->0xFF663270;default->0xFF765510;};
            graphics.drawString(font, "Tier", col2LabelX, TRAIT_ROW_3_Y, tierColor, false);
            graphics.drawString(font, String.valueOf(CannabisCatalog.playerTier(depth)), col2ValX, TRAIT_ROW_3_Y, tierColor, false);
        });
    }

    private static int max(int... values) {
        int max = values[0];
        for (int value : values) {
            if (value > max) max = value;
        }
        return max;
    }

    @Override
    public ResourceLocation getRegistryName(CannabisMutation recipe) {
        return ResourceLocation.fromNamespaceAndPath("calemicrime", "cannabis_genetics/" + java.util.UUID.nameUUIDFromBytes(com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.routeKey(recipe.parentA(),recipe.parentB(),recipe.result()).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}
