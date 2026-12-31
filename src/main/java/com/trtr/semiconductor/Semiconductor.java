package com.trtr.semiconductor;

import java.util.Locale;

import com.trtr.chem.Substance;

/** 锗和硅的物性，室温（300 K）：Sze, Physics of Semiconductor Devices, 附录 G；Ioffe 数据库。 */
public enum Semiconductor {
    GERMANIUM(1211.4, 0.661, 2.0e13, 3900, 1900, 5.323, 72.630),
    SILICON(1687, 1.12, 1.0e10, 1400, 470, 2.329, 28.085);

    /** 元电荷，C；玻耳兹曼常数，eV/K；室温的热电压，V。 */
    public static final double CHARGE = 1.602e-19;
    public static final double BOLTZMANN_EV = 8.617e-5;
    public static final double THERMAL_VOLTS = 0.0257;
    /** 重金属陷阱的俘获截面 × 热速度，cm³/s：1e-15 cm² × 1e7 cm/s。 */
    private static final double CAPTURE = 1e-8;
    /** 位错也是陷阱：寿命 ≈ 2.5 ÷ 每平方厘米的位错数，s（锗，Kurtz, Kulin, Averbach 1956）。 */
    private static final double DISLOCATION_LIFE = 2.5;
    /** 再干净也到不了更长，s。 */
    private static final double LONGEST_LIFE = 1e-3;

    /** 熔点，K。 */
    public final double meltK;
    /** 禁带宽度，eV。 */
    public final double gapEv;
    /** 本征载流子浓度，cm⁻³。 */
    public final double intrinsic;
    private final double electronMobility;
    private final double holeMobility;
    private final double density;
    private final double molarMass;

    Semiconductor(double meltK, double gapEv, double intrinsic, double electronMobility, double holeMobility, double density, double molarMass) {
        this.meltK = meltK;
        this.gapEv = gapEv;
        this.intrinsic = intrinsic;
        this.electronMobility = electronMobility;
        this.holeMobility = holeMobility;
        this.density = density;
        this.molarMass = molarMass;
    }

    public Substance substance() {
        return this == GERMANIUM ? SemiconductorSubstances.GERMANIUM : SemiconductorSubstances.SILICON;
    }

    /** 1 mol 固体的体积，cm³。 */
    public double volume(double mol) {
        return mol * molarMass / density;
    }

    /** 迁移率，cm²/(V·s)：掺得越多散射越多。Hilsum 1974 的经验式。 */
    public double mobility(boolean electrons, double impurities) {
        double clean = electrons ? electronMobility : holeMobility;
        return clean / (1 + Math.sqrt(Math.max(0, impurities) / 1e17));
    }

    /** 扩散系数，cm²/s（爱因斯坦关系）。 */
    public double diffusion(boolean electrons, double impurities) {
        return mobility(electrons, impurities) * THERMAL_VOLTS;
    }

    /** 电阻率，Ω·cm。掺得比本征浓度还少时，两种载流子都在导电。 */
    public double resistivity(Trace trace) {
        double net = trace.net();
        double half = Math.abs(net) / 2;
        double many = half + Math.sqrt(half * half + intrinsic * intrinsic);
        double few = intrinsic * intrinsic / many;
        double electrons = net >= 0 ? many : few;
        double holes = net >= 0 ? few : many;
        double scatter = trace.donors() + trace.acceptors();
        return 1 / (CHARGE * (electrons * mobility(true, scatter) + holes * mobility(false, scatter)));
    }

    /** 少数载流子活多久，s：碰上重金属原子或位错就复合掉。 */
    public static double lifetime(Trace trace, double dislocations) {
        return 1 / (trace.of(Dopant.METAL) * CAPTURE + dislocations / DISLOCATION_LIFE + 1 / LONGEST_LIFE);
    }

    /** 突变结的反向击穿电压，V：Sze 的经验式，掺得越少顶得越高。 */
    public double breakdownVolts(double bodyDoping) {
        return 60 * Math.pow(gapEv / 1.1, 1.5) * Math.pow(Math.max(1e12, bodyDoping) / 1e16, -0.75);
    }

    /** 存盘用的名字。 */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
