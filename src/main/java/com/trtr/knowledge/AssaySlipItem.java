package com.trtr.knowledge;

import java.util.List;

import com.trtr.process.InfoLevel;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 化验单（docs/022 化验）：写有被化验物品的完整成分。 */
public class AssaySlipItem extends Item {
    public AssaySlipItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(AssayReport report) {
        ItemStack slip = new ItemStack(KnowledgeModule.ASSAY_SLIP.get());
        slip.set(KnowledgeModule.ASSAY_REPORT.get(), report);
        return slip;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        AssayReport report = stack.get(KnowledgeModule.ASSAY_REPORT.get());
        if (report == null) {
            lines.add(Component.translatable("tooltip.trtr.knowledge.assay_slip_blank").withStyle(ChatFormatting.GRAY));
            return;
        }
        lines.add(Component.translatable("tooltip.trtr.knowledge.assay_slip", Component.translatable(report.sample()))
                .withStyle(ChatFormatting.GRAY));
        lines.addAll(Descriptor.composition(report.composition(), InfoLevel.ANALYSIS));
        if (!report.stamp().known()) return;
        boolean traced = !report.stamp().subject().isEmpty(); // 没标来历的只盖了化验的时间地点，要说清楚，免得当成产地
        lines.add(Component.translatable(traced ? "tooltip.trtr.knowledge.assay_slip.from" : "tooltip.trtr.knowledge.assay_slip.untraced",
                com.trtr.measure.Stamps.text(report.stamp())).withStyle(ChatFormatting.DARK_GRAY));
    }
}
