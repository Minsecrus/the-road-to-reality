package com.trtr.reactor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.PileRules;
import com.trtr.process.RadiationRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 一根燃料棒经历过什么。没有这个组件就是刚装罐、没查过的。
 *
 * @param inspected 照过相，罐封得严
 * @param burned    烧了多少 MWd
 * @param since     哪一刻出的堆（游戏刻），在堆里和没进过堆是 {@link #NEVER}
 * @param burst     包壳破了
 */
public record Fuel(boolean inspected, double burned, long since, boolean burst) {
    public static final long NEVER = Long.MIN_VALUE;
    public static final Fuel FRESH = new Fuel(false, 0, NEVER, false);
    /** 照过相的新棒。 */
    public static final Fuel INSPECTED = new Fuel(true, 0, NEVER, false);
    public static final Codec<Fuel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("inspected", false).forGetter(Fuel::inspected),
            Codec.DOUBLE.optionalFieldOf("burned", 0.0).forGetter(Fuel::burned),
            Codec.LONG.optionalFieldOf("since", NEVER).forGetter(Fuel::since),
            Codec.BOOL.optionalFieldOf("burst", false).forGetter(Fuel::burst)).apply(instance, Fuel::new));

    /** 没照过相的棒，每一根有这么大的机会封得不严（汉福德头几批退回去的约这个数）。 */
    public static final double LEAKY = 0.04;

    public static Fuel of(ItemStack stack) {
        return stack.getOrDefault(ReactorModule.FUEL.get(), FRESH);
    }

    public static boolean isSlug(ItemStack stack) {
        return stack.is(ReactorModule.METAL_SLUG.get()) || stack.is(ReactorModule.OXIDE_SLUG.get());
    }

    public static boolean isFresh(ItemStack stack) {
        return isSlug(stack) && of(stack).burned <= 0;
    }

    public ItemStack on(ItemStack stack) {
        stack.set(ReactorModule.FUEL.get(), this);
        return stack;
    }

    /** 出堆多少天了（游戏分钟）。 */
    public static double days(ItemStack stack, long now) {
        Fuel fuel = of(stack);
        return fuel.since == NEVER ? 0 : RadiationRules.days(now - fuel.since);
    }

    /** 一米外 mSv/h。 */
    public static double strength(ItemStack stack, long now) {
        return PileRules.spentStrength(of(stack).burned, days(stack, now));
    }

    /** 燃料棒：提示里写它烧了多少、出堆多久。 */
    public static class SlugItem extends Item {
        public SlugItem(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            Fuel fuel = of(stack);
            if (fuel.burned > 0) {
                lines.add(Component.translatable("tooltip.trtr.slug.burned", Math.round(100 * fuel.burned / PileRules.SLUG_LIFE)).withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("tooltip.trtr.slug.hot").withStyle(ChatFormatting.RED));
            } else if (fuel.inspected) {
                lines.add(Component.translatable("tooltip.trtr.slug.inspected").withStyle(ChatFormatting.GRAY));
            }
            if (fuel.burst) lines.add(Component.translatable("tooltip.trtr.slug.burst").withStyle(ChatFormatting.RED));
        }
    }
}
