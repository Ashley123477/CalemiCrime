package com.tm.calemicrime.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.tm.calemicrime.block.BlockCannabis;
import com.tm.calemicrime.blockentity.BlockEntityCannabis;
import com.tm.calemicrime.cannabis.*;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import javax.annotation.Nullable;
import java.util.Comparator;

public final class CannabisCommands {

    private CannabisCommands() {
    }

    public static LiteralArgumentBuilder<CommandSourceStack> root() {
        return Commands.literal("cannabis")
                .then(CannabisKnowledgeCommands.root())
                .then(Commands.literal("give_guide").requires(s->s.hasPermission(2)).executes(ctx->{ctx.getSource().getPlayerOrException().getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(com.tm.calemicrime.init.InitItems.CANNABIS_FIELD_GUIDE.get()));return 1;}))
                .then(Commands.literal("give_admin_guide").requires(s->s.hasPermission(2)).executes(ctx->{ctx.getSource().getPlayerOrException().getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(com.tm.calemicrime.init.InitItems.ADMIN_CANNABIS_FIELD_GUIDE.get()));return 1;}))
                .then(Commands.literal("assign_grower").requires(s->s.hasPermission(2)).then(Commands.argument("player",net.minecraft.commands.arguments.EntityArgument.player()).executes(ctx->{var plant=targetedPlant(ctx.getSource().getPlayerOrException());if(plant==null){ctx.getSource().sendFailure(Component.literal("Look at the legacy plant to attribute"));return 0;}plant.assignGrower(net.minecraft.commands.arguments.EntityArgument.getPlayer(ctx,"player").getUUID());ctx.getSource().sendSuccess(()->Component.literal("Assigned plant grower; already-credited cycles are not replayed"),true);return 1;})))
                .then(Commands.literal("give_seed").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("strain", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        CannabisCatalog.server().strains().stream().map(CannabisStrain::id), builder))
                                .executes(context -> giveSeed(context.getSource(), StringArgumentType.getString(context, "strain")))))
                .then(Commands.literal("inspect").executes(context -> inspect(context.getSource())))
                .then(Commands.literal("set_stage").requires(source -> source.hasPermission(2))
                        .then(Commands.argument("stage", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        java.util.Arrays.stream(CannabisStage.values()).map(CannabisStage::getSerializedName), builder))
                                .executes(context -> setStage(context.getSource(), StringArgumentType.getString(context, "stage")))))
                .then(Commands.literal("list_strains")
                        .executes(context -> listStrains(context.getSource(), 1))
                        .then(Commands.argument("page", IntegerArgumentType.integer(1))
                                .executes(context -> listStrains(context.getSource(), IntegerArgumentType.getInteger(context, "page")))))
                .then(Commands.literal("validate_genetics").requires(source -> source.hasPermission(2))
                        .executes(context -> validate(context.getSource())));
    }

    private static int giveSeed(CommandSourceStack source, String strainId) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        CannabisCatalog catalog = CannabisCatalog.server();
        CannabisStrain strain = catalog.find(strainId).orElse(null);
        if (strain == null) {
            source.sendFailure(Component.literal("Unknown cannabis strain: " + strainId));
            return 0;
        }
        ServerPlayer player = source.getPlayerOrException();
        player.getInventory().placeItemBackInInventory(CannabisStacks.seed(strain.id()));
        source.sendSuccess(() -> Component.literal("Gave one " + strain.displayName() + " seed"), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int inspect(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        BlockEntityCannabis plant = targetedPlant(source.getPlayerOrException());
        if (plant == null) {
            source.sendFailure(Component.literal("Look directly at a cannabis plant within 8 blocks"));
            return 0;
        }
        ServerPlayer viewer = source.getPlayerOrException();
        // Inspection reveals genetics, so it is limited to plants in your own team's plot or an allied plot.
        boolean staff = source.hasPermission(2);
        if (!staff && !com.tm.calemicrime.plots.PlotAccess.isHomeOrAllied(viewer, plant.getBlockPos())) {
            source.sendFailure(Component.literal("You can only inspect plants inside your team's plot or an allied team's plot"));
            return 0;
        }
        CannabisCatalog catalog = CannabisCatalog.server();
        plant.reconcile(source.getLevel());
        CannabisGenetics genetics = plant.genetics();
        // A named cultivar you have not discovered stays anonymous, so inspection cannot reveal a breed early.
        boolean identityKnown = !genetics.hasRecognizedIdentity() || staff
                || com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge.get(source.getServer()).acquired(viewer.getUUID(), genetics.strainId());

        String identity = !identityKnown ? "Unknown cultivar (not yet discovered)"
                : genetics.hasRecognizedIdentity()
                ? "Named cultivar: " + genetics.displayName(catalog)
                : "Hybrid line: " + genetics.displayName(catalog);
        source.sendSuccess(() -> Component.literal(identity).withStyle(ChatFormatting.GREEN), false);
        source.sendSuccess(()->Component.literal("Conditions: "+(plant.goodGrowingConditions(source.getLevel())?"suitable":"growth paused")
                +" | Poor-condition exposure: "+(plant.poorConditionTicks()/1200)+" loaded min"
                +" | Harvest penalty: up to "+plant.harvestGradePenalty()+" grade(s), minimum Standard")
                .withStyle(ChatFormatting.GRAY),false);

        if (genetics.hasRecognizedIdentity() && identityKnown) {
            catalog.depthOf(genetics.strainId()).ifPresent(depth -> {
                int tier = CannabisCatalog.playerTier(depth);
                source.sendSuccess(() -> Component.literal("Tier " + tier
                        + " (breeding depth " + depth + ")").withStyle(CannabisTierColors.formatting(tier)), false);
            });
        }

        var quality = CannabisQuality.assess(genetics, catalog);
        source.sendSuccess(() -> Component.literal("Breeder score: " + quality.grade().label()
                        + "  (relative score " + String.format("%+.2f%%", quality.relativeScorePercent()) + ")")
                .withStyle(ChatFormatting.GREEN), false);

        CannabisPhenotype phenotype = genetics.phenotype();
        source.sendSuccess(() -> Component.literal("Phenotype: THC " + phenotype.thcMin() + "–" + phenotype.thcMax()
                        + "%  Height " + phenotype.heightMin() + "–" + phenotype.heightMax()
                        + "  Yield " + phenotype.yield()
                        + "  Grow " + CannabisTiming.duration(phenotype.growTime()) + "  Flower " + CannabisTiming.duration(phenotype.flowerTime()))
                .withStyle(ChatFormatting.AQUA), false);
        source.sendSuccess(() -> Component.literal("Consistency: " + genetics.stability() + "% ("
                        + genetics.consistencyLabel() + ")"), false);
        source.sendSuccess(() -> Component.literal("Breeding Attempts: " + genetics.breedingAttempts()), false);
        var knowledge=com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge.get(source.getServer());
        var known=knowledge.view(source.getPlayerOrException().getUUID(),catalog);
        if (!genetics.lineage().isEmpty()) {
            source.sendSuccess(() -> Component.literal("Lineage: " + genetics.lineage().stream().map(step->known.routes().containsKey(com.tm.calemicrime.cannabis.knowledge.CannabisAttempt.routeKey(step.parentA(),step.parentB(),step.result()))?step.display(catalog):"Undiscovered route").collect(java.util.stream.Collectors.joining("; ")))
                    .withStyle(ChatFormatting.AQUA), false);
        }
        CannabisGenome genome = genetics.genome();
        source.sendSuccess(() -> Component.literal("Genome: THC " + genome.thcA() + "/" + genome.thcB()
                        + "  Height " + genome.heightA() + "/" + genome.heightB()
                        + "  Yield " + genome.yieldA() + "/" + genome.yieldB()
                        + "  Growth " + genome.growthA() + "/" + genome.growthB()
                        + "  Flowering " + genome.floweringA() + "/" + genome.floweringB())
                .withStyle(ChatFormatting.AQUA), false);

        if (plant.hasPair()) {
            source.sendSuccess(() -> Component.literal("Pair: locked with " + plant.pairPartner()
                            + (plant.stage()==CannabisStage.READY?"; flowering completed":"; outcome hidden until flowering completes"))
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        else {
            source.sendSuccess(() -> Component.literal(plant.hasCommitment()?"Pair: interrupted cycle, offspring remains locked":"Pair: unpaired"), false);
        }
        source.sendSuccess(()->Component.literal("Pair range: one horizontal block, roots at the same height, both flowering or ready to harvest. Leave at least one empty root space to isolate lines."),false);
        source.sendSuccess(()->Component.literal("Cycle: "+CannabisTiming.duration(CannabisTiming.cycleSteps(phenotype))
                +" loaded/lit; pauses unloaded, no offline catch-up. Farmland plus plant needs "+(plant.selectedHeight()+1)+" blocks height."),false);

        source.sendSuccess(() -> Component.literal("Stage: " + plant.stage().getSerializedName()
                        + "  Progress: " + plant.progress() + "  Height: " + plant.currentHeight() + "/" + plant.selectedHeight()), false);
        source.sendSuccess(() -> Component.literal("Growth obstructed: "
                + (plant.isGrowthObstructed(source.getLevel()) ? "yes" : "no")), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int setStage(CommandSourceStack source, String value) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        CannabisStage stage = java.util.Arrays.stream(CannabisStage.values())
                .filter(candidate -> candidate.getSerializedName().equals(value)).findFirst().orElse(null);
        if (stage == null) {
            source.sendFailure(Component.literal("Unknown stage: " + value));
            return 0;
        }
        BlockEntityCannabis plant = targetedPlant(source.getPlayerOrException());
        if (plant == null) {
            source.sendFailure(Component.literal("Look directly at a cannabis plant within 8 blocks"));
            return 0;
        }
        if (!plant.forceStage(source.getLevel(), stage)) {
            source.sendFailure(Component.literal("Could not force " + stage.getSerializedName()
                    + ": the plant cannot form the required structure at its current location"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Set plant stage to " + stage.getSerializedName()), true);
        return Command.SINGLE_SUCCESS;
    }

    private static int listStrains(CommandSourceStack source, int page) {
        int pageSize = 12;
        var catalog = CannabisCatalog.server();
        var strains = catalog.strains().stream().sorted(Comparator
                .comparingInt((CannabisStrain strain) -> catalog.depthOf(strain.id()).orElse(99))
                .thenComparing(CannabisStrain::displayName)).filter(s->source.hasPermission(2)||source.getPlayer()!=null&&com.tm.calemicrime.cannabis.knowledge.CannabisKnowledge.get(source.getServer()).acquired(source.getPlayer().getUUID(),s.id())).toList();
        int pages = Math.max(1, (strains.size() + pageSize - 1) / pageSize);
        int safePage = Math.min(page, pages);
        source.sendSuccess(() -> Component.literal("Cannabis strains " + safePage + "/" + pages
                + " (" + strains.size() + " total)").withStyle(ChatFormatting.GREEN), false);
        strains.stream().skip((long) (safePage - 1) * pageSize).limit(pageSize).forEach(strain ->
                source.sendSuccess(() -> Component.literal(strain.id() + " — " + strain.displayName()
                        + (strain.foundation() ? " [foundation]" : "")), false));
        return Command.SINGLE_SUCCESS;
    }

    private static int validate(CommandSourceStack source) {
        CannabisCatalog catalogue = CannabisCatalog.server();
        CannabisValidationReport report = catalogue.validation();
        source.sendSuccess(() -> Component.literal("Catalogue schema " + CannabisCatalog.NETWORK_SCHEMA_VERSION
                + "  hash " + catalogue.fingerprint()).withStyle(ChatFormatting.GRAY), false);
        source.sendSuccess(() -> Component.literal(report.summary()).withStyle(report.valid() ? ChatFormatting.GREEN : ChatFormatting.RED), true);
        report.errors().forEach(error -> source.sendFailure(Component.literal(error)));
        report.warnings().forEach(warning -> source.sendSuccess(() -> Component.literal(warning).withStyle(ChatFormatting.YELLOW), false));
        return report.valid() ? Command.SINGLE_SUCCESS : 0;
    }

    @Nullable
    private static BlockEntityCannabis targetedPlant(ServerPlayer player) {
        HitResult hit = player.pick(8, 0, false);
        if (!(hit instanceof BlockHitResult blockHit)) return null;
        var rootPos = BlockCannabis.findRoot(player.level(), blockHit.getBlockPos());
        return rootPos != null && player.level().getBlockEntity(rootPos) instanceof BlockEntityCannabis plant ? plant : null;
    }

    /** The complete ordered named lineage, displayed by cultivar name (raw id as fallback). */
    private static String lineageText(CannabisGenetics genetics, CannabisCatalog catalog) {
        StringBuilder text = new StringBuilder();
        for (CannabisLineageStep step : genetics.lineage()) {
            if (text.length() > 0) text.append("; ");
            text.append(displayName(catalog, step.parentA())).append(" \u00D7 ")
                    .append(displayName(catalog, step.parentB())).append(" \u2192 ")
                    .append(displayName(catalog, step.result()));
        }
        return text.toString();
    }

    private static String displayName(CannabisCatalog catalog, String strainId) {
        return catalog.find(strainId).map(CannabisStrain::displayName).orElse(strainId);
    }
}
