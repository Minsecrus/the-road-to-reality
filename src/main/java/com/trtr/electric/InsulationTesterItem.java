package com.trtr.electric;

import java.util.List;
import java.util.Locale;

import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * 摇表：手摇一只小磁电机，发五百伏直流加在绕组和铁壳之间，看漏过去多少（Evershed，1905 年前后）。
 * 连着的一片都并在一起量，所以读数不好时要拉开闸刀一段一段地摇，摇到哪一段还是不好，毛病就在那一段。线上有电不能摇。
 * 搭在接地极上量的是接地电阻。
 */
public class InsulationTesterItem extends Item {
    /** 刻度顶头，Ω：再大就指在无穷大上。 */
    private static final double TOP_OHMS = 2e9;

    public InsulationTesterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (!(level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint)) return InteractionResult.PASS;
        Player player = context.getPlayer();
        if (level.isClientSide() || player == null) return InteractionResult.SUCCESS;
        endpoint.ensureElectricJoined();
        level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.25F, 1.8F);
        player.displayClientMessage(read(level, pos, player), true);
        return InteractionResult.CONSUME;
    }

    private static Component read(Level level, BlockPos pos, Player player) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        NetworkGraph.Component<BlockPos> component = graph.component(pos);
        ElectricNode node = graph.node(pos);
        if (component == null || node == null) return Component.translatable("message.trtr.insulation_tester.nothing");
        if (node instanceof EarthElectrodeBlockEntity electrode) {
            String reading = number(electrode.earthOhms()) + " Ω";
            note(player, level, pos, "message.trtr.insulation_tester.earth", reading);
            return Component.translatable("message.trtr.insulation_tester.earth", reading);
        }
        if (Faults.live(graph, component)) return Component.translatable("message.trtr.insulation_tester.live");
        double siemens = 0;
        int machines = 0;
        for (BlockPos key : component.nodes()) {
            double ohms = graph.node(key).leakOhms();
            if (ohms == Double.POSITIVE_INFINITY) continue;
            siemens += 1 / ohms;
            machines++;
        }
        if (machines == 0) return Component.translatable("message.trtr.insulation_tester.nothing");
        String reading = siemens <= 1 / TOP_OHMS ? "∞" : number(1 / siemens / 1e6) + " MΩ";
        note(player, level, pos, "message.trtr.insulation_tester.reads", reading);
        Component text = Component.translatable("message.trtr.insulation_tester.reads", reading);
        return machines == 1 ? text : text.copy().append(" · ").append(Component.translatable("message.trtr.insulation_tester.together", machines));
    }

    private static void note(Player player, Level level, BlockPos pos, String key, String reading) {
        if (player instanceof ServerPlayer server) com.trtr.knowledge.Notebook.reading(server, com.trtr.measure.Stamps.at(level, pos), "insulation_tester", key, reading);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, value < 0.01 ? "%.4f" : value < 1 ? "%.3f" : value < 10 ? "%.1f" : "%.0f", value);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.insulation_tester").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
