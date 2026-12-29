package com.trtr.settler;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.trtr.TRTR;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * {@code /trtr settlement trust <玩家>}、{@code /trtr settlement untrust <玩家>}：聚落的建立者站在自己的聚落里，
 * 把别人加进或移出授权名单（docs/021 六：建立者及其授权名单可以指派工人）。不需要管理员权限。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class SettlerCommands {
    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("trtr").then(Commands.literal("settlement")
                .then(Commands.literal("trust").then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> trust(context, true))))
                .then(Commands.literal("untrust").then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> trust(context, false))))));
    }

    private static int trust(CommandContext<CommandSourceStack> context, boolean grant) throws CommandSyntaxException {
        ServerPlayer owner = context.getSource().getPlayerOrException();
        ServerPlayer other = EntityArgument.getPlayer(context, "player");
        Settlement settlement = SettlementData.get(owner.serverLevel()).at(owner.blockPosition());
        if (settlement == null || !settlement.owner().equals(owner.getUUID())) {
            context.getSource().sendFailure(Component.translatable("commands.trtr.settlement.none"));
            return 0;
        }
        if (grant) settlement.authorise(other.getUUID()); else settlement.revoke(other.getUUID());
        context.getSource().sendSuccess(() -> Component.translatable(
                grant ? "commands.trtr.settlement.trust" : "commands.trtr.settlement.untrust", other.getDisplayName()), false);
        return 1;
    }

    private SettlerCommands() {}
}
