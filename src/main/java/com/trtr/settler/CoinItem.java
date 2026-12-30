package com.trtr.settler;

import java.util.List;

import com.trtr.component.Compositions;
import com.trtr.process.Coinage;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** 币（docs/021 货币）：币值按金属含量，见 {@link Coins}。 */
public class CoinItem extends Item {
    public CoinItem(Properties properties) {
        super(properties);
    }

    /** 0 铜，1 银，2 金：模型属性 trtr:coin_metal 和名字都用它。 */
    public static int metal(ItemStack stack) {
        var nominal = Coinage.nominal(Compositions.of(stack));
        return nominal == null ? 0 : switch (nominal.id()) {
            case "silver" -> 1;
            case "gold" -> 2;
            default -> 0;
        };
    }

    @Override
    public Component getName(ItemStack stack) {
        return switch (metal(stack)) {
            case 1 -> Component.translatable("item.trtr.coin.silver");
            case 2 -> Component.translatable("item.trtr.coin.gold");
            default -> super.getName(stack);
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.coin",
                Math.round(Coinage.fineness(Compositions.of(stack)) * 100)).withStyle(ChatFormatting.GRAY));
    }
}
