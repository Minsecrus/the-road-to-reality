package com.trtr.measure;

/** 接在线上的设备：端子间的电压、流过的电流、频率和功率。电压表、电流表、瓦特计和频率表接上去各读一样。 */
public interface Wired {
    double measuredVolts();

    double measuredAmperes();

    /** 直流是 0。 */
    double measuredHertz();

    /** 真正做功的那一份，W；交流里比电压乘电流小。 */
    double measuredWatts();

    /** 电度表上走过的电，J；不是电度表是 NaN。 */
    default double measuredJoules() {
        return Double.NaN;
    }

    /** 从这一段往下漏到地里去的，mA；不是漏电继电器量不出来，是 NaN。 */
    default double measuredLeakage() {
        return Double.NaN;
    }
}
