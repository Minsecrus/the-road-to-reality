package com.trtr.steel;

import net.minecraft.world.item.ItemStack;

/** 趁热吃钢条的机器：连铸机的坯推到它跟前就直接进去，省一次加热。 */
public interface HotStock {
    /** 收下几根，从 stack 里扣掉。 */
    int insert(ItemStack stack);
}
