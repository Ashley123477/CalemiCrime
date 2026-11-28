package com.tm.calemicrime.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.tm.calemicrime.file.*;
import com.tm.calemicrime.team.RegionTeam;
import com.tm.calemicrime.team.RegionTeamMember;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;

public class CrimeCommandsBase {

    /**
     * Registers all the commands.
     */
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {

        LiteralArgumentBuilder<CommandSourceStack> plotCommand = Commands.literal("crime");

        plotCommand.requires(commandSource -> true)
                .then(reload())
                .then(UnstuckCommands.unstuck());

        // Use the native FTB team UI/commands when installed. Keep the standalone fallback.
        if (!net.neoforged.fml.ModList.get().isLoaded("ftbteams")) {
            plotCommand.then(TeamCommands.team());
        }

        dispatcher.register(plotCommand);
        dispatcher.register(CannabisCommands.root());
        dispatcher.register(Commands.literal("plots").requires(source->source.getEntity() instanceof net.minecraft.server.level.ServerPlayer)
                .executes(context->{com.tm.calemicrime.plots.PlotsOverview.open(context.getSource().getPlayerOrException());return 1;}));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> reload() {

        return Commands.literal("reload").requires((player) -> player.hasPermission(3)).executes(ctx -> {

            // Evaluate every reload, including after an earlier file was rejected.
            boolean loaded = LootBoxFile.reload() & RegionTeamsFile.reload() & UnstuckLocationsFile.reload();

            for (RegionTeam team : RegionTeamsFile.teams) {

                for (RegionTeamMember member : team.getMembers()) {
                    member.refreshName(ctx.getSource().getLevel());
                }
            }


            if (!loaded) {
                ctx.getSource().sendFailure(Component.literal("Some JSON configs were rejected. Previous values remain active for those files; see the server log. Repair the files and reload before saving."));
                return 0;
            }
            ctx.getSource().sendSuccess(() -> Component.literal("Reload Complete!"), false);

            return Command.SINGLE_SUCCESS;
        });
    }



    public static void sendSuccess(Player player, String msg) {
        player.sendSystemMessage(Component.literal(ChatFormatting.GREEN + msg));
    }

    public static void sendWarning(Player player, String msg) {
        player.sendSystemMessage(Component.literal(ChatFormatting.YELLOW + msg));
    }

    public static void sendError(Player player, String msg) {
        player.sendSystemMessage(Component.literal(ChatFormatting.RED + msg));
    }
}
