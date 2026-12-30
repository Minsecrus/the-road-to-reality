package com.trtr.environment;

import java.util.Locale;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.trtr.TRTR;
import com.trtr.process.PollutionRules;
import com.trtr.process.PollutionRules.Load;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 调试命令，权限等级 2，作用于执行者所在的区块：
 * {@code /trtr pollution}（读数）、{@code add <acid|dust|water|nutrients|mercury> <量>}、{@code age <天>}、{@code survey}、{@code clear}。
 * 权限要求写在 {@code pollution} 节点上，与 {@code /trtr civ} 共用根。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class PollutionCommand {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("trtr").then(Commands.literal("pollution")
                .requires(source -> source.hasPermission(2))
                .executes(PollutionCommand::report)
                .then(Commands.literal("add")
                        .then(kind("acid")).then(kind("dust")).then(kind("water")).then(kind("nutrients")).then(kind("mercury")))
                .then(Commands.literal("age").then(Commands.argument("days", DoubleArgumentType.doubleArg(0, 1000))
                        .executes(context -> {
                            Pollution.age(context.getSource().getLevel(), chunk(context), DoubleArgumentType.getDouble(context, "days"));
                            return report(context);
                        })))
                .then(Commands.literal("survey").executes(context -> {
                    Pollution.Survey survey = Pollution.survey(context.getSource().getLevel(), chunk(context), 0);
                    if (survey != null) {
                        context.getSource().sendSuccess(() -> Component.translatable("commands.trtr.pollution.survey",
                                survey.solidWaste(), survey.sulfideWaste(), survey.wetAcidRock()), false);
                    }
                    return report(context);
                }))
                .then(Commands.literal("clear").executes(context -> {
                    Pollution.clear(context.getSource().getLevel(), chunk(context));
                    return report(context);
                }))));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> kind(String name) {
        return Commands.literal(name).then(Commands.argument("amount", DoubleArgumentType.doubleArg(0, 1e6))
                .executes(context -> {
                    ServerLevel level = context.getSource().getLevel();
                    BlockPos pos = BlockPos.containing(context.getSource().getPosition());
                    double amount = DoubleArgumentType.getDouble(context, "amount");
                    switch (name) {
                        case "acid" -> Pollution.addAirborne(level, pos, amount, 0, 0, 0);
                        case "dust" -> Pollution.addAirborne(level, pos, 0, amount, 0, 0);
                        case "water" -> Pollution.addWastewater(level, pos, amount);
                        case "mercury" -> Pollution.addMercury(level, pos, amount);
                        default -> Pollution.addNutrients(level, pos, amount);
                    }
                    return report(context);
                }));
    }

    private static ChunkPos chunk(CommandContext<CommandSourceStack> context) {
        return new ChunkPos(BlockPos.containing(context.getSource().getPosition()));
    }

    private static int report(CommandContext<CommandSourceStack> context) {
        ServerLevel level = context.getSource().getLevel();
        ChunkPos chunk = chunk(context);
        Load load = Pollution.stored(level, chunk);
        boolean enabled = Pollution.enabled(level);
        context.getSource().sendSuccess(() -> Component.translatable("commands.trtr.pollution.report", chunk.x, chunk.z,
                number(load.acidGas()), number(load.dust()), number(load.wastewater()), number(load.solidWaste()),
                number(load.lead()), number(load.arsenic()), number(load.nutrients()), String.format(Locale.ROOT, "%.3f", load.mercury()),
                Pollution.wind(level).name().toLowerCase(Locale.ROOT),
                Component.translatable(enabled ? "commands.trtr.pollution.on" : "commands.trtr.pollution.off")), false);
        return (int) Math.round(PollutionRules.acidSeverity(load) * 100);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private PollutionCommand() {}
}
