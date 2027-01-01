package com.trtr.measure;

import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/**
 * 有冷热可量的设备：报一个温度就行，{@link Measures} 认得它。和 {@link Measured}、{@link Filled}、{@link Wired} 可以同时实现，
 * 一台设备的测点是几样合起来的。
 */
public interface Heated {
    /** 此刻的温度，K；空着量不到是 NaN。 */
    double measuredK();

    /** 从这一面量到的温度：有进口有出口的设备两头不一样，仪器装在哪一面就量到哪一头。side 为 null 是不分面。 */
    default double measuredK(@Nullable Direction side) {
        return measuredK();
    }
}
