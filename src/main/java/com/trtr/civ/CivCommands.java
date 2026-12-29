package com.trtr.civ;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.trtr.TRTR;
import com.trtr.process.CivLedger;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.TeamArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /trtr civ get [队伍]}、{@code /trtr civ set <0-8> [队伍]}，权限等级 2。
 * 权限要求写在 {@code civ} 节点上而不是 {@code trtr} 根上，别的模块可以往同一个根下加自己的子命令。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class CivCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("trtr").then(Commands.literal("civ")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("get")
                        .executes(context -> get(context, CivLedger.SERVER))
                        .then(Commands.argument("team", TeamArgument.team())
                                .executes(context -> get(context, TeamArgument.getTeam(context, "team").getName()))))
                .then(Commands.literal("set")
                        .then(Commands.argument("level", IntegerArgumentType.integer(CivLedger.MIN_LEVEL, CivLedger.MAX_LEVEL))
                                .executes(context -> set(context, CivLedger.SERVER))
                                .then(Commands.argument("team", TeamArgument.team())
                                        .executes(context -> set(context, TeamArgument.getTeam(context, "team").getName())))))));
    }

    private static int get(CommandContext<CommandSourceStack> context, String scope) {
        var server = context.getSource().getServer();
        int level = scope.isEmpty() ? Civilization.level(server) : Civilization.level(server, scope);
        context.getSource().sendSuccess(() -> describe("commands.trtr.civ.get", scope, level), false);
        return level;
    }

    private static int set(CommandContext<CommandSourceStack> context, String scope) throws CommandSyntaxException {
        var server = context.getSource().getServer();
        Civilization.set(server, scope, IntegerArgumentType.getInteger(context, "level"));
        int level = scope.isEmpty() || !CivModule.teamScoped(server) ? Civilization.level(server)
                : Civilization.level(server, scope);
        context.getSource().sendSuccess(() -> describe("commands.trtr.civ.set", scope, level), true);
        return level;
    }

    private static Component describe(String key, String scope, int level) {
        return scope.isEmpty() ? Component.translatable(key, level, Civilization.levelName(level))
                : Component.translatable(key + ".team", scope, level, Civilization.levelName(level));
    }

    private CivCommands() {}
}
