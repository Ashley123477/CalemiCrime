package com.tm.calemicrime.main;

import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import com.tm.calemicrime.util.FileHelper;
import com.tm.calemicrime.util.ConfigFileMigration;
import net.neoforged.fml.loading.FMLConfig;
import java.nio.file.Files;

public class CCConfig {

    private static final ModConfigSpec.Builder SERVER_BUILDER = new ModConfigSpec.Builder();

    public static final CategoryServer server = new CategoryServer(SERVER_BUILDER);
    public static final CategoryDrugs drugs = new CategoryDrugs(SERVER_BUILDER);
    public static final CategoryCannabis cannabis = new CategoryCannabis(SERVER_BUILDER);

    public static final ModConfigSpec SPEC = SERVER_BUILDER.build();
    private static final ModConfigSpec.Builder CLIENT_BUILDER = new ModConfigSpec.Builder();
    public static final ModConfigSpec.DoubleValue drugVisualIntensity = CLIENT_BUILDER
            .comment("Strength of drug screen effects. 0 disables visuals; 1 is full strength. Does not change gameplay effects.")
            .defineInRange("drugVisualIntensity", 0.75, 0.0, 1.0);
    public static final ModConfigSpec.BooleanValue drugVisualMotion = CLIENT_BUILDER
            .comment("Enable animated distortion, double vision and colour movement. Disable for a still colour grade and vignette.")
            .define("drugVisualMotion", true);
    public static final ModConfigSpec.BooleanValue drugHallucinations = CLIENT_BUILDER
            .comment("Render mushroom hallucinations and play their local ambient sounds. These mobs are visual only.")
            .define("drugHallucinations", true);
    public static final ModConfigSpec.IntValue goodTripApparitions = CLIENT_BUILDER
            .comment("Concurrent floating creatures during a good psilocybin trip. Visual actors only; no server mobs or AI.")
            .defineInRange("goodTripApparitions",15,0,32);
    public static final ModConfigSpec CLIENT_SPEC = CLIENT_BUILDER.build();

    public static void init(ModContainer modContainer) {
        String serverFile = CCReference.MOD_ID + "-server.toml";
        String clientFile = CCReference.MOD_ID + "-client.toml";
        var templates = FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath());
        if (Files.isDirectory(templates)) {
            ConfigFileMigration.migrateLayout(templates, serverFile);
            ConfigFileMigration.migrateLayout(templates, clientFile);
        }
        FileHelper.migrateLegacyConfig(serverFile, FMLPaths.CONFIGDIR.get().resolve(serverFile));
        FileHelper.migrateLegacyConfig(clientFile, FMLPaths.CONFIGDIR.get().resolve(clientFile));
        modContainer.registerConfig(ModConfig.Type.SERVER, SPEC, CCReference.CONFIG_FOLDER + "/" + serverFile);
        modContainer.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC, CCReference.CONFIG_FOLDER + "/" + clientFile);
    }

    public static class CategoryCannabis {
        public final ModConfigSpec.IntValue growthStepSeconds;
        public final ModConfigSpec.BooleanValue poorConditionsQualityLoss;
        public final ModConfigSpec.IntValue poorConditionsGracePercent;
        public final ModConfigSpec.IntValue poorConditionsPercentPerGrade;
        public CategoryCannabis(ModConfigSpec.Builder builder) {
            builder.push("Cannabis");
            growthStepSeconds=builder.comment("Loaded, lit seconds per genetic growth/flowering step. Pauses when unloaded; no offline harvest catch-up. Candidate timing for later economy balancing.")
                    .defineInRange("growthStepSeconds",60,1,3600);
            poorConditionsQualityLoss=builder.comment("Poor light (<9), missing farmland or blocked required headroom pause growth without breaking plants. Accumulated loaded exposure lowers harvest grade only; inherited seed traits never change.")
                    .define("poorConditionsQualityLoss",true);
            poorConditionsGracePercent=builder.comment("Grace exposure as a percentage of this plant's full inherited seed-to-harvest time (including flowering and growthStepSeconds). Healthy conditions pause exposure without erasing it. Replaces poorConditionsGraceSeconds.")
                    .defineInRange("poorConditionsGracePercent",10,0,100);
            poorConditionsPercentPerGrade=builder.comment("Additional poor-condition exposure per lost harvest grade, as a percentage of this plant's full inherited seed-to-harvest time, after grace. Floor is Standard; plants never die from this. Replaces poorConditionsSecondsPerGrade.")
                    .defineInRange("poorConditionsPercentPerGrade",25,1,100);
            builder.pop();
        }
    }

    public static class CategoryServer {

        public final ModConfigSpec.ConfigValue<Integer> hazmatSuitRadiationDamageChance;
        public final ModConfigSpec.BooleanValue individualQuestProgression;

        public CategoryServer (ModConfigSpec.Builder builder) {

            builder.push("Server");

            individualQuestProgression = builder.comment("Keep FTB Quests progress and rewards on personal player teams while party membership remains available to other mods. Restart the server after changing. Existing party progress is retained but never copied into personal progress.").worldRestart().define("individualQuestProgression", true);

            hazmatSuitRadiationDamageChance = builder
                    .comment("Hazmat Suit Radiation Damage Chance")
                    .defineInRange("hazmatSuitRadiationDamageChance", 100, 0, Integer.MAX_VALUE);

            builder.pop();
        }
    }

    public static class CategoryDrugs {

        public final ModConfigSpec.ConfigValue<Integer> timeToConsumeDrug;
        public final ModConfigSpec.ConfigValue<Integer> drugWithdrawEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> taniunSoakedSeedsCrackTimeTicks;
        public final ModConfigSpec.ConfigValue<Integer> taniunEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> kushEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> lsdEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> mushroomGrowTime;
        public final ModConfigSpec.ConfigValue<Integer> mushroomEffectDuration;
        public final ModConfigSpec.DoubleValue mushroomBadTripChance;

        public final ModConfigSpec.ConfigValue<Integer> methEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> bikerMethEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> ketamineEffectDuration;

        public final ModConfigSpec.ConfigValue<Boolean> cocaPlantRequireBonemeal;
        public final ModConfigSpec.ConfigValue<Integer> cocaPlantGrowTime;
        public final ModConfigSpec.ConfigValue<Integer> cocaineEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> heroinEffectDuration;

        public final ModConfigSpec.ConfigValue<Integer> blackTarHeroinEffectDuration;

        public CategoryDrugs (ModConfigSpec.Builder builder) {

            builder.push("Drugs");

            timeToConsumeDrug = builder
                    .comment("Time to Consume Drug")
                    .defineInRange("timeToConsumeDrug", 2, 0, Integer.MAX_VALUE);
            drugWithdrawEffectDuration = builder
                    .comment("Drug Withdraw Effect Duration")
                    .defineInRange("drugWithdrawEffectDuration", 30, 0, Integer.MAX_VALUE);

            builder.push("Taniun");

            taniunSoakedSeedsCrackTimeTicks = builder
                    .comment("Taniun Soaked Seeds Crack Time (Ticks)")
                    .defineInRange("taniunSoakedSeedsCrackTimeTicks", 50, 0, Integer.MAX_VALUE);
            taniunEffectDuration = builder
                    .comment("Taniun Effect Duration")
                    .defineInRange("taniunEffectDuration", 60, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Kush");

            kushEffectDuration = builder
                    .comment("Kush Effect Duration")
                    .defineInRange("kushEffectDuration", 60, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("LSD");

            lsdEffectDuration = builder
                    .comment("LSD Effect Duration")
                    .defineInRange("lsdEffectDuration", 60, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Mushroom");

            mushroomGrowTime = builder
                    .comment("Mushroom Grow Time")
                    .defineInRange("mushroomGrowTime", 150, 1, Integer.MAX_VALUE);
            mushroomEffectDuration = builder
                    .comment("Mushroom Effect Duration")
                    .defineInRange("mushroomEffectDuration", 90, 0, Integer.MAX_VALUE);
            mushroomBadTripChance = builder.comment("Chance of a bad mushroom trip, rolled independently on the server for every use. 0 is always good; 1 is always bad.")
                    .defineInRange("mushroomBadTripChance", 0.30, 0.0, 1.0);

            builder.pop();


            builder.push("Meth");

            methEffectDuration = builder
                    .comment("Meth Effect Duration")
                    .defineInRange("methEffectDuration", 120, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Biker Meth");

            bikerMethEffectDuration = builder
                    .comment("Biker Meth Effect Duration")
                    .defineInRange("bikerMethEffectDuration", 120, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Ketamine");

            ketamineEffectDuration = builder
                    .comment("Ketamine Effect Duration")
                    .defineInRange("ketamineEffectDuration", 120, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Cocaine");

            cocaPlantRequireBonemeal = builder
                    .comment("Coca Plant Require Bonemeal")
                    .define("cocaPlantRequireBonemeal", false);
            cocaPlantGrowTime = builder
                    .comment("Coca Plant Grow Time")
                    .defineInRange("cocaPlantGrowTime", 50, 1, Integer.MAX_VALUE);
            cocaineEffectDuration = builder
                    .comment("Cocaine Effect Duration")
                    .defineInRange("cocaineEffectDuration", 180, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Heroin");

            heroinEffectDuration = builder
                    .comment("Heroin Effect Duration")
                    .defineInRange("heroinEffectDuration", 200, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.push("Black Tar Heroin");

            blackTarHeroinEffectDuration = builder
                    .comment("Black Tar Heroin Effect Duration")
                    .defineInRange("blackTarHeroinEffectDuration", 300, 0, Integer.MAX_VALUE);

            builder.pop();


            builder.pop();
        }
    }
}
