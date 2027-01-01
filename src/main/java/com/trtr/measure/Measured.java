package com.trtr.measure;

import java.util.Set;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * 有东西可量的设备，由方块实体实现。给出的是真值，只有仪器能问；要给玩家看，先经过一件仪器。
 * 设备不为某一种表、某一种控制器写代码：报出测点，什么仪器都能来接。
 */
public interface Measured {
    /** 从这一面量得到哪些量。side 为 null 是不分面。 */
    Set<Quantity> quantities(@Nullable Direction side);

    /** 此刻的真值；这一面量不到返回 NaN。 */
    double measure(Quantity quantity, @Nullable Direction side);
}
