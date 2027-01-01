package com.trtr.measure;

/**
 * 有冷热可量的设备：报一个温度就行，{@link Measures} 认得它。和 {@link Measured}、{@link Filled}、{@link Wired} 可以同时实现，
 * 一台设备的测点是几样合起来的。
 */
public interface Heated {
    /** 此刻的温度，K；空着量不到是 NaN。 */
    double measuredK();
}
