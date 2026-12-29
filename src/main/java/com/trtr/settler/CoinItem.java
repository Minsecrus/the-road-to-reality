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

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.coin",
                Math.round(Coinage.fineness(Compositions.of(stack)) * 100)).withStyle(ChatFormatting.GRAY));
    }
}
