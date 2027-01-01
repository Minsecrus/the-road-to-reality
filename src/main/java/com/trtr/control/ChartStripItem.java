package com.trtr.control;

import java.util.List;

import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Stamps;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** 撕下来的记录纸：右键摊开看。另一只手里也拿着一张，就叠在一起对着亮处看，哪一截走了样一眼看得出。 */
public class ChartStripItem extends Item {
    public ChartStripItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        Chart chart = held.get(Chart.CHART.get());
        if (chart == null) return InteractionResultHolder.pass(held);
        if (level.isClientSide()) {
            ItemStack other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            com.trtr.control.client.ControlClient.read(chart, other.get(Chart.CHART.get()));
        }
        return InteractionResultHolder.sidedSuccess(held, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Chart chart = stack.get(Chart.CHART.get());
        if (chart == null) {
            lines.add(Component.translatable("tooltip.trtr.chart_strip").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable("tooltip.trtr.chart_strip.scale", Channel.label(chart.quantity()), ControlModule.plain(chart.low()),
                ControlModule.plain(chart.high()), chart.quantity().unit).withStyle(ChatFormatting.GRAY));
        double[] range = chart.extremes();
        if (range != null) {
            double step = Gauges.nice((chart.high() - chart.low()) / 130);
            lines.add(Component.translatable("tooltip.trtr.chart_strip.between", Gauge.write(range[0], step), Gauge.write(range[1], step)).withStyle(ChatFormatting.GRAY));
        }
        if (chart.stamp().known()) lines.add(Component.translatable("tooltip.trtr.chart_strip.torn", Stamps.text(chart.stamp())).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(Component.translatable("tooltip.trtr.chart_strip").withStyle(ChatFormatting.DARK_GRAY));
    }
}
