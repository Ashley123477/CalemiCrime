package com.tm.calemicrime.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.tm.calemicrime.team.RegionTeam;
import com.tm.calemicrime.util.RegionTeamHelper;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;

public final class RegionTeamArgument {

    private static final DynamicCommandExceptionType ERROR_TEAM_NOT_FOUND = new DynamicCommandExceptionType((p_112095_) -> {
        return Component.translatable("team.notFound", p_112095_);
    });

    private RegionTeamArgument() {
    }

    public static ArgumentType<String> team() {
        return StringArgumentType.word();
    }

    public static RegionTeam getTeam(CommandContext<CommandSourceStack> pContext, String pName) throws CommandSyntaxException {

        String teamName = pContext.getArgument(pName, String.class);

        RegionTeam team = RegionTeamHelper.getTeam(teamName);

        if (team != null) {
            return team;
        }

        throw ERROR_TEAM_NOT_FOUND.create(teamName);
    }
}
