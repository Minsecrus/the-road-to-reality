package com.trtr.dressing;

import java.util.List;
import java.util.Set;
import com.trtr.TRTR;
import com.trtr.process.Dressing;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * 选矿模块的接线：筛子洗矿料的规则和物品提示。粗粒、已解离的碎矿（孔雀石、辉铜矿）正好是筛子的 95% / 15%，
 * 没解离的、更细的和尾矿按粒度规则打折。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class DressingEvents {
    private static final Set<String> HINTS = Set.of("tailings", "flotation_reagent", "gold_pan", "hand_lodestone",
            "ore_sorting_table", "ore_mortar", "edge_runner_mill", "jaw_crusher", "ball_mill", "ore_sluice", "buddle",
            "ore_jig", "shaking_table", "magnetic_separator", "flotation_cell", "roast_heap", "multiple_hearth_roaster",
            "grinding_balls");

    /** 筛子按粒度规则洗一份：返回精矿（可能为空物品）。 */
    public static ItemStack sieved(ItemStack material) {
        Dressing.Feed feed = Grains.feed(material);
        return Grains.concentrate(Dressing.gravity(feed, Dressing.Gravity.SIEVE).concentrate(), feed.grain());
    }

    /** 同一份淘洗剩在筛子外面的尾矿，和溜槽的尾矿是一种东西：碾细了、换一种选法还能再出一点。太细的泥顺水走了。 */
    public static ItemStack washedOut(ItemStack material) {
        Dressing.Feed feed = Grains.feed(material);
        return Grains.tailings(Dressing.gravity(feed, Dressing.Gravity.SIEVE).tailings(), feed.grain());
    }

    @SubscribeEvent
    public static void tooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        int at = Math.min(1, lines.size());
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            lines.add(at++, Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        if (Grains.isMaterial(stack)) {
            lines.add(at++, Component.translatable("tooltip.trtr.grain." + Grains.of(stack).key()).withStyle(ChatFormatting.YELLOW));
        }
        if (Grains.handPicked(stack)) {
            lines.add(at, Component.translatable("tooltip.trtr.hand_picked").withStyle(ChatFormatting.YELLOW));
        }
    }

    private DressingEvents() {}
}
