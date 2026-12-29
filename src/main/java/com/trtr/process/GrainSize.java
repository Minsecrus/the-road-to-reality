package com.trtr.process;

import java.util.Locale;

/**
 * 矿料粒度（docs/019 破碎）：粗（碎矿）、中（矿砂）、细（矿粉）。
 * 没有粒度标记的碎矿按粗粒算（石锤敲出来的）。
 */
public enum GrainSize {
    COARSE(1.0), MEDIUM(1.5), FINE(2.0);

    /** 细粒每次湿法作业随水流走的比例。 */
    public static final double FINES_WET_LOSS = 0.08;

    private final double reactionRate;

    GrainSize(double reactionRate) {
        this.reactionRate = reactionRate;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** 本粒度是否与 other 一样细或更细。 */
    public boolean atOrFinerThan(GrainSize other) {
        return ordinal() >= other.ordinal();
    }

    /** 两者中较细的一个：破碎不会把料变粗。 */
    public GrainSize finest(GrainSize other) {
        return atOrFinerThan(other) ? this : other;
    }

    /** 焙烧、浸出的相对速度：粗 1，中 1.5，细 2。 */
    public double reactionRate() {
        return reactionRate;
    }

    /** 一次湿法作业的流失比例：只有细粒流失。 */
    public double wetLoss() {
        return this == FINE ? FINES_WET_LOSS : 0;
    }
}
