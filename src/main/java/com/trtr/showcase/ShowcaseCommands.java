package com.trtr.showcase;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.trtr.TRTR;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * {@code /trtr showcase build | update | reset <hall> | goto <hall> | claim | clock running|fixed | list} (permission level 2).
 * build: lays the exhibition out from where the caller stands (or again at the place the world remembers);
 * update: rebuilds only the halls whose registered content changed; reset: rebuilds and re-charges one hall.
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ShowcaseCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var halls = Commands.argument("hall", StringArgumentType.word()).suggests((context, builder) ->
                SharedSuggestionProvider.suggest(java.util.Arrays.stream(Hall.values()).map(Hall::key), builder));
        event.getDispatcher().register(Commands.literal("trtr").then(Commands.literal("showcase")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("build").executes(context -> run(context, Showcase.Mode.BUILD, null)))
                .then(Commands.literal("update").executes(context -> run(context, Showcase.Mode.UPDATE, null)))
                .then(Commands.literal("reset").then(halls.executes(context -> run(context, Showcase.Mode.RESET, hall(context)))))
                .then(Commands.literal("goto").then(Commands.argument("hall", StringArgumentType.word()).suggests((context, builder) ->
                        SharedSuggestionProvider.suggest(java.util.Arrays.stream(Hall.values()).map(Hall::key), builder))
                        .executes(ShowcaseCommands::goTo)))
                .then(Commands.literal("claim").executes(ShowcaseCommands::claim))
                .then(Commands.literal("clock")
                        .then(Commands.literal("running").executes(context -> clock(context, true)))
                        .then(Commands.literal("fixed").executes(context -> clock(context, false))))
                .then(Commands.literal("list").executes(ShowcaseCommands::list))));
    }

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post event) {
        Showcase.keepAwake();
        Showcase.tick();
    }

    private static Hall hall(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Hall hall = Hall.byKey(StringArgumentType.getString(context, "hall"));
        if (hall == null) {
            throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.translatable("commands.trtr.showcase.no_hall")).create();
        }
        return hall;
    }

    private static int run(CommandContext<CommandSourceStack> context, Showcase.Mode mode, Hall only) {
        CommandSourceStack source = context.getSource();
        ServerLevel level = source.getLevel();
        ShowcaseData data = ShowcaseData.get(level);
        BlockPos origin = data.origin();
        if (origin == null) {
            if (mode != Showcase.Mode.BUILD) {
                source.sendFailure(Component.translatable("commands.trtr.showcase.none"));
                return 0;
            }
            origin = BlockPos.containing(source.getPosition());
        }
        BlockPos at = origin;
        boolean started = Showcase.start(level, at, mode, only, false, report -> source.sendSuccess(() -> Component.translatable(
                "commands.trtr.showcase.done", report.rebuilt.size(), report.blocks, report.samples, report.items, report.rigs,
                report.problems.size()), true));
        if (!started) {
            source.sendFailure(Component.translatable("commands.trtr.showcase.busy"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("commands.trtr.showcase.started", at.toShortString()), true);
        return 1;
    }

    private static int goTo(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Hall hall = hall(context);
        BlockPos origin = ShowcaseData.get(player.serverLevel()).origin();
        if (origin == null) {
            context.getSource().sendFailure(Component.translatable("commands.trtr.showcase.none"));
            return 0;
        }
        BlockPos door = Showcase.entrance(origin, hall);
        player.teleportTo(player.serverLevel(), door.getX() + 0.5, door.getY(), door.getZ() + 0.5, Showcase.side(hall) > 0 ? 0 : 180, 0);
        return 1;
    }

    /**
     * The exhibition is built at fixed noon and fair weather so that it can be looked at. Everything counted by the day
     * (meals, wages, arrivals, the trader, spoilage, fallow) and everything that needs rain only happens with the clock
     * running: this switches the day cycle and the weather of the whole world on or off. Time cannot differ per area.
     */
    static void clock(net.minecraft.server.MinecraftServer server, boolean running) {
        var rules = server.getGameRules();
        rules.getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(running, server);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(running, server);
        if (!running) {
            ServerLevel level = server.overworld();
            level.setDayTime(level.getDayTime() - level.getDayTime() % 24000L + 6000L);
            level.setWeatherParameters(1_000_000, 0, false, false);
        }
    }

    private static int clock(CommandContext<CommandSourceStack> context, boolean running) {
        clock(context.getSource().getServer(), running);
        context.getSource().sendSuccess(() -> Component.translatable(running ? "commands.trtr.showcase.clock.running"
                : "commands.trtr.showcase.clock.fixed"), true);
        return 1;
    }

    /** The exhibition's settlement was founded by the builder: this puts the caller on its trusted list, to assign workers. */
    private static int claim(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        int claimed = 0;
        for (com.trtr.settler.Settlement settlement : com.trtr.settler.SettlementData.get(player.serverLevel()).all()) {
            if (settlement.owner().equals(LateRigs.FOUNDER)) {
                settlement.authorise(player.getUUID());
                claimed++;
            }
        }
        int count = claimed;
        context.getSource().sendSuccess(() -> Component.translatable("commands.trtr.showcase.claimed", count), false);
        return claimed;
    }

    private static int list(CommandContext<CommandSourceStack> context) {
        var catalog = Showcase.catalog();
        for (Hall hall : Hall.values()) {
            var contents = catalog.get(hall);
            context.getSource().sendSuccess(() -> Component.literal((hall.ordinal() + 1) + " " + hall.key() + " - ")
                    .append(Component.translatable("showcase.trtr.hall." + hall.key())).append(" ")
                    .append(Component.translatable("showcase.trtr.hall.counts", contents.blocks().size(), contents.items().size(),
                            Rigs.of(hall).size())), false);
        }
        return Hall.values().length;
    }

    private ShowcaseCommands() {}
}
