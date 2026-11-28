package com.tm.calemicrime.command;

import com.mojang.brigadier.builder.ArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;

public final class UnstuckCommands {
    private UnstuckCommands() {}

    public static ArgumentBuilder<CommandSourceStack, ?> unstuck() {
        return Commands.literal("unstuck")
                .executes(ctx -> UnstuckTeleport.begin(ctx.getSource().getPlayerOrException()) ? 1 : 0)
                .then(Commands.literal("cancel").executes(ctx ->
                        UnstuckTeleport.cancel(ctx.getSource().getPlayerOrException(), "Unstuck cancelled.") ? 1 : 0));
    }
}
