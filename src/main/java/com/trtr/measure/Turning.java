package com.trtr.measure;

/** 转着的机器和轴：轴上此刻真正传过去多少功率，转得多快、多大劲。报不出的一项给 NaN，表上就没有这一项。 */
public interface Turning {
    double measuredShaftWatts();

    /** 每分钟多少转。 */
    default double measuredRpm() {
        return Double.NaN;
    }

    /** 扭矩，N·m。 */
    default double measuredTorque() {
        return Double.NaN;
    }

    /** 轴承座振动的速度，mm/s 有效值。 */
    default double measuredVibration() {
        return Double.NaN;
    }
}
