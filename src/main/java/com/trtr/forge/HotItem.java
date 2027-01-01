package com.trtr.forge;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 铁坯、铁条、板、工具头这一类铁件：名字随材质变。烫不烫手、怎么凉见 {@link HotItems}。 */
public class HotItem extends Item {
    public HotItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        return Workpieces.name(stack, getDescriptionId(stack));
    }
}
