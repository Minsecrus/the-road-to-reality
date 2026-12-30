package com.trtr.ironworks;

import com.trtr.process.CastIron.Casting;
import net.minecraft.world.item.ItemStack;

/** 木模和砂型按铸件换贴图：客户端物品属性 trtr:casting 的取值。不依赖客户端，好测试。 */
public final class CastLooks {
    /** 铸件在 {@link Casting} 里的序号除以 100（客户端把属性夹在 0～1 里）；没记样子的砂型 0，没记样子的木模算炉篦。 */
    public static float casting(ItemStack stack) {
        Casting kind = stack.getItem() instanceof PatternItem ? PatternItem.kind(stack) : IronworksModule.moldKind(stack);
        return kind == null ? 0 : kind.ordinal() / 100F;
    }

    private CastLooks() {}
}
