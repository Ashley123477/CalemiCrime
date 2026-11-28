package com.tm.calemicrime.init;

import com.tm.calemicrime.block.*;
import com.tm.calemicrime.block.base.BlockItemBase;
import com.tm.calemicrime.cannabis.CannabisCatalog;
import com.tm.calemicrime.cannabis.CannabisGenetics;
import com.tm.calemicrime.cannabis.CannabisStacks;
import com.tm.calemicrime.item.*;
import com.tm.calemicrime.item.drug.*;
import com.tm.calemicrime.main.CCReference;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.function.Supplier;

/**
 * Handles setting up the Items for the mod.
 */
public class InitItems {

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.createBlocks(CCReference.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.createItems(CCReference.MOD_ID);

    /**
     * Called to initialize the Items.
     */
    public static void init(IEventBus eventBus) {
        InitArmorMaterials.init(eventBus);
        BLOCKS.register(eventBus);
        ITEMS.register(eventBus);
        CREATIVE_TABS.register(eventBus);

    }

    //----- BLOCKS ------\\

    public static final DeferredHolder<Block, Block> RADIATION_PROJECTOR = regBlock("radiation_projector", BlockRadiationProjector::new);
    public static final DeferredHolder<Block, Block> DRYING_RACK = regBlock("drying_rack", BlockDryingRack::new);

    public static final DeferredHolder<Block, Block> SHEET_OF_METH = regBlock("sheet_of_meth", BlockSheetOfMeth::new);
    public static final DeferredHolder<Block, Block> SHEET_OF_P2P_METH = regBlock("sheet_of_p2p_meth", BlockSheetOfMeth::new);

    //PLANTS
    public static final DeferredHolder<Block, Block> CANNABIS = regBlockOnly("cannabis", BlockCannabis::new);
    public static final DeferredHolder<Item, Item> CANNABIS_SEEDS = regItem("cannabis_seeds", () -> new ItemCannabisSeed(CANNABIS.get()));

    public static final DeferredHolder<Block, Block> COCA = regBlockOnly("coca", BlockCoca::new);
    public static final DeferredHolder<Item, Item> COCA_SEEDS = regItem("coca_seeds", () -> new BlockItemBase(COCA.get()));

    public static final DeferredHolder<Block, Block> PSILOCYBIN_MUSHROOM = regBlockOnly("psilocybin_mushroom", BlockPsilocybinMushroom::new);
    public static final DeferredHolder<Item, Item> PSILOCYBIN_MUSHROOM_ITEM = regItem("psilocybin_mushroom", ItemMushroom::new);

    //ROADS
    public static final DeferredHolder<Block, Block> ROAD_LINE_1 = regBlock("road_line_1", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_1_SLOPE = regBlock("road_line_1_slope", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_1_SLOPE_MIRROR = regBlock("road_line_1_slope_mirror", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_2_SLOPE = regBlock("road_line_2_slope", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_2_SLOPE_MIRROR = regBlock("road_line_2_slope_mirror", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_2 = regBlock("road_line_2", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_3 = regBlock("road_line_3", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_4 = regBlock("road_line_4", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_5 = regBlock("road_line_5", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_6 = regBlock("road_line_6", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_7 = regBlock("road_line_7", BlockRoadLine::new);
    public static final DeferredHolder<Block, Block> ROAD_LINE_8 = regBlock("road_line_8", BlockRoadLine::new);

    public static final DeferredHolder<Block, Block> BULLET_HOLE = regBlock("bullet_hole", BlockBulletHole::new);

    //----- ITEMS ------\\

    public static final DeferredHolder<Item, Item> REGION_WAND = regItem("region_wand", ItemRegionWand::new);

    public static final DeferredHolder<Item, Item> BAG = regItem("bag", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> ROAD_KIT = regItem("road_kit", () -> new Item(new Item.Properties()));

    public static final DeferredHolder<Item, Item> TEENTH_OF_TANIUN = regItem("teenth_of_taniun", ItemTaniun::new);
    public static final DeferredHolder<Item, Item> TEENTH_OF_KUSH = regItem("teenth_of_kush", ItemKush::new);
    public static final DeferredHolder<Item, Item> TEENTH_OF_METH = regItem("teenth_of_meth", ItemMeth::new);
    public static final DeferredHolder<Item, Item> TEENTH_OF_BIKER_METH = regItem("teenth_of_biker_meth", ItemBikerMeth::new);
    public static final DeferredHolder<Item, Item> TEENTH_OF_COCAINE = regItem("teenth_of_cocaine", ItemCocaine::new);
    public static final DeferredHolder<Item, Item> TEENTH_OF_HEROIN = regItem("teenth_of_heroin", ItemHeroin::new);
    public static final DeferredHolder<Item, Item> TEENTH_OF_BLACK_TAR_HEROIN = regItem("teenth_of_black_tar_heroin", ItemBlackTarHeroin::new);

    //GUIDE
    public static final DeferredHolder<Item, Item> GUIDE_BOOK = regItem("guide_book", () -> new GuideBookItem());
    public static final DeferredHolder<Item, Item> CANNABIS_FIELD_GUIDE = regItem("cannabis_field_guide", com.tm.calemicrime.item.CannabisFieldGuideItem::new);
    public static final DeferredHolder<Item, Item> ADMIN_CANNABIS_FIELD_GUIDE = regItem("admin_cannabis_field_guide", com.tm.calemicrime.item.AdminCannabisFieldGuideItem::new);

    //TANIUN
    public static final DeferredHolder<Item, Item> DRIED_SEEDS = regItem("dried_seeds", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> TANIUN_SOAKED_SEEDS = regItem("taniun_soaked_seeds", ItemTaniunSoakedSeeds::new);
    public static final DeferredHolder<Item, Item> CRACKED_TANIUN = regItem("cracked_taniun", ItemTaniun::new);

    //KUSH
    public static final DeferredHolder<Item, Item> FRESH_CANNABIS_BUD = regItem("fresh_cannabis_bud", () -> new ItemCannabisProduct(ItemCannabisProduct.Kind.FRESH_BUD));
    public static final DeferredHolder<Item, Item> CANNABIS_LEAF = regItem("cannabis_leaf", () -> new ItemCannabisProduct(ItemCannabisProduct.Kind.FRESH_LEAF));
    public static final DeferredHolder<Item, Item> DRIED_CANNABIS_LEAF = regItem("dried_cannabis_leaf", () -> new ItemCannabisProduct(ItemCannabisProduct.Kind.DRIED_LEAF));
    public static final DeferredHolder<Item, Item> KUSH = regItem("kush", ItemKush::new);

    //LSD
    public static final DeferredHolder<Item, Item> ERGOT = regItem("ergot", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> LSD = regItem("lsd", ItemLSD::new);

    //METH
    public static final DeferredHolder<Item, Item> PSEUDOEPHEDRINE = regItem("pseudoephedrine", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> UNPROCESSED_METH = regItem("unprocessed_meth", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> METH = regItem("meth", ItemMeth::new);

    //P2P METH
    public static final DeferredHolder<Item, Item> UNPROCESSED_P2P_METH = regItem("unprocessed_p2p_meth", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> P2P_METH = regItem("p2p_meth", ItemBikerMeth::new);

    //KETAMINE
    public static final DeferredHolder<Item, Item> SILICA_DUST = regItem("silica_dust", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> SILICA_GEL = regItem("silica_gel", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> KETAMINE = regItem("ketamine", ItemKetamine::new);

    //COCAINE
    public static final DeferredHolder<Item, Item> COCA_LEAF = regItem("coca_leaf", () -> new Item(new Item.Properties()));
    public static final DeferredHolder<Item, Item> COCAINE = regItem("cocaine", ItemCocaine::new);

    //HEROIN
    public static final DeferredHolder<Item, Item> HEROIN = regItem("heroin", ItemHeroin::new);

    //BLACK TAR HEROIN
    public static final DeferredHolder<Item, Item> BLACK_TAR_HEROIN = regItem("black_tar_heroin", ItemBlackTarHeroin::new);

    //COSMETICS
    public static final DeferredHolder<Item, Item> LOOT_BOX = regItem("loot_box", ItemLootBox::new);
    public static final DeferredHolder<Item, Item> CAPE = regItem("cape", ItemCape::new);

    //HAZMAT SUIT
    public static final DeferredHolder<Item, Item> HAZMAT_HOOD = regItem("hazmat_hood", () -> hazmatArmor(ArmorItem.Type.HELMET));
    public static final DeferredHolder<Item, Item> HAZMAT_SUIT = regItem("hazmat_suit", () -> hazmatArmor(ArmorItem.Type.CHESTPLATE));
    public static final DeferredHolder<Item, Item> HAZMAT_LEGGINGS = regItem("hazmat_leggings", () -> hazmatArmor(ArmorItem.Type.LEGGINGS));
    public static final DeferredHolder<Item, Item> HAZMAT_BOOTS = regItem("hazmat_boots", () -> hazmatArmor(ArmorItem.Type.BOOTS));

    //public static final DeferredHolder<Item, Item> TEST = regItem("test", ItemTest::new);

    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CCReference.MOD_ID);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN_TAB = CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.calemicrime.tabMain"))
            .icon(() -> new ItemStack(CANNABIS_LEAF.get()))
            .displayItems((parameters, output) -> {
                ITEMS.getEntries().stream().filter(entry -> entry != CANNABIS_SEEDS && entry != ADMIN_CANNABIS_FIELD_GUIDE).forEach(entry -> output.accept(entry.get()));
                CannabisCatalog.presentation().foundations().forEach(strain ->
                        output.accept(CannabisStacks.seed(CannabisGenetics.pure(strain.id()))));
                output.accept(InitFluids.TANIUN_SOLUTION.getBucket());
                output.accept(InitFluids.METHYLSULFONYLMETHANE.getBucket());
                output.accept(InitFluids.METHYLAMINE.getBucket());
                output.accept(InitFluids.ERGOTAMINE.getBucket());
                output.accept(InitFluids.ACACIA_EXTRACT.getBucket());
                output.accept(InitFluids.SWEETENED_ACACIA_EXTRACT.getBucket());
                output.accept(InitFluids.MORPHINE.getBucket());
                output.accept(InitFluids.AMMONIUM_SULFATE_SOLUTION.getBucket());
                output.accept(InitFluids.CRYSTAL_BLUE_DYE.getBucket());
            })
            .build());


    public static DeferredHolder<Block, Block> regBlock(String name, final Supplier<? extends Block> sup) {
        DeferredHolder<Block, Block> registryBlock = BLOCKS.register(name, sup);
        DeferredHolder<Item, Item> registryItem = ITEMS.register(name, () -> new BlockItemBase(registryBlock.get()));
        return registryBlock;
    }

    public static DeferredHolder<Block, Block> regBlockOnly(String name, final Supplier<? extends Block> sup) {
        return BLOCKS.register(name, sup);
    }

    public static DeferredHolder<Item, Item> regItem(String name, final Supplier<? extends Item> sup) {
        return ITEMS.register(name, sup);
    }

    private static Item hazmatArmor(ArmorItem.Type type) {
        return new ItemHazmatArmor(InitArmorMaterials.HAZMAT, type, new Item.Properties()
                .durability(type.getDurability(15)));
    }
}

