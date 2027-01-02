package com.trtr.forge;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 车好、刨好的钢件（轴、齿轮）：也能进锻炉、渗碳盒，淬火、回火，名字不随材质变。 */
public class TreatedPart extends HotItem {
    public TreatedPart(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack));
    }
}
