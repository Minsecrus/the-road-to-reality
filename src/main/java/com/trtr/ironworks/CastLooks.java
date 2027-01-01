package com.trtr.ironworks;

import com.trtr.process.CastForm;
import net.minecraft.world.item.ItemStack;

/** 木模和砂型按铸件换贴图：客户端物品属性 trtr:casting 的取值。不依赖客户端，好测试。 */
public final class CastLooks {
    public static final int TOOLS = 20;

    /**
     * 第几张图，除以 100（客户端把属性夹在 0～1 里）：砂型铸件从 1 排起，照样品刻的工具从 {@link #TOOLS} 排起，都按 {@link CastForm} 的次序。
     * 没记样子的砂型 0，没记样子的木模算炉篦。
     */
    public static float casting(ItemStack stack) {
        CastForm kind = stack.getItem() instanceof PatternItem ? PatternItem.kind(stack) : IronworksModule.moldKind(stack);
        if (kind == null) return 0;
        int place = 0;
        for (CastForm form : CastForm.values()) if (form.mould() == kind.mould() && form.ordinal() <= kind.ordinal()) place++;
        return (kind.sand() ? place : TOOLS + place - 1) / 100F;
    }

    private CastLooks() {}
}
