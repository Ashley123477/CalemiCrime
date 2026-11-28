package com.tm.calemicrime.command;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import com.tm.calemicrime.cannabis.*;
import com.tm.calemicrime.cannabis.knowledge.*;

/** Explicit operator tools. Ordinary notebook packets cannot grant, reset or target another UUID. */
public final class CannabisKnowledgeCommands {
    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack,String> strain(String name){return Commands.argument(name,StringArgumentType.word()).suggests((ctx,b)->SharedSuggestionProvider.suggest(CannabisCatalog.server().strains().stream().map(CannabisStrain::id),b));}
    public static LiteralArgumentBuilder<CommandSourceStack> root(){
        return Commands.literal("knowledge").requires(s->s.hasPermission(2)).then(Commands.argument("player",EntityArgument.player())
            .then(Commands.literal("inspect").executes(ctx->{var p=EntityArgument.getPlayer(ctx,"player");var v=CannabisKnowledge.get(p.server).view(p.getUUID(),CannabisCatalog.server());ctx.getSource().sendSuccess(()->Component.literal(p.getScoreboardName()+": "+v.acquired().size()+" acquired, "+v.cultivated().size()+" cultivated, "+v.routes().size()+" learned routes; UUID "+p.getUUID()),false);return 1;}))
            .then(Commands.literal("reset").executes(ctx->{var p=EntityArgument.getPlayer(ctx,"player");var k=CannabisKnowledge.get(p.server);k.reset(p.getUUID());k.sync(p,false);ctx.getSource().sendSuccess(()->Component.literal("Reset "+p.getScoreboardName()+"'s discovery record. Seeds still held can be rediscovered."),true);return 1;}))
            .then(Commands.literal("grant_seed").then(strain("strain").executes(ctx->grant(ctx,false))))
            .then(Commands.literal("grant_cultivation").then(strain("strain").executes(ctx->grant(ctx,true))))
            .then(Commands.literal("grant_route").then(strain("parent_a").then(strain("parent_b").then(strain("result").executes(ctx->{
                var p=EntityArgument.getPlayer(ctx,"player");String a=StringArgumentType.getString(ctx,"parent_a"),b=StringArgumentType.getString(ctx,"parent_b"),result=StringArgumentType.getString(ctx,"result");
                var route=CannabisCatalog.server().mutations().stream().filter(m->CannabisMutation.pairKey(m.parentA(),m.parentB()).equals(CannabisMutation.pairKey(a,b))&&m.result().equals(result)).findFirst();
                if(route.isEmpty()){ctx.getSource().sendFailure(Component.literal("That exact route is not in the active catalogue"));return 0;}var k=CannabisKnowledge.get(p.server);k.grantRoute(p.getUUID(),route.get());k.sync(p,false);ctx.getSource().sendSuccess(()->Component.literal("Granted exact breeding route to "+p.getScoreboardName()),true);return 1;
            }))))));
    }
    private static int grant(com.mojang.brigadier.context.CommandContext<CommandSourceStack> ctx,boolean cultivated)throws com.mojang.brigadier.exceptions.CommandSyntaxException{
        var p=EntityArgument.getPlayer(ctx,"player");String id=StringArgumentType.getString(ctx,"strain");if(CannabisCatalog.server().find(id).isEmpty()){ctx.getSource().sendFailure(Component.literal("Unknown cultivar"));return 0;}
        var k=CannabisKnowledge.get(p.server);if(cultivated)k.cultivate(p.getUUID(),id);else k.acquire(p.getUUID(),id);k.sync(p,false);ctx.getSource().sendSuccess(()->Component.literal("Granted "+(cultivated?"cultivation":"seed discovery")+" for "+id+" to "+p.getScoreboardName()),true);return 1;
    }
}
