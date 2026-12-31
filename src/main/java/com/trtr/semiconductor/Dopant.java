package com.trtr.semiconductor;

import java.util.Locale;

import com.trtr.chem.Substance;

/**
 * 晶体里管事的外来原子。五价的多出一个电子（施主，n 型），三价的少一个（受主，p 型）；
 * METAL 合指铜、铁、镍这些重金属：不改导电类型，只在禁带中间当陷阱，把少数载流子的命缩短。
 *
 * <p>分凝系数 k = 凝固的晶体里的浓度 ÷ 熔体里的浓度，熔点附近的平衡值：Trumbore, Bell Syst. Tech. J. 39 (1960) 205。
 * k 小于 1 的留在熔体里，区熔把它们赶到尾端；硼在锗里 k = 17，反过来往头上跑，在硅里 0.8，几乎赶不动。
 * 硅里的扩散系数 D = d0·exp(−e/kT)：Plummer, Deal, Griffin, Silicon VLSI Technology，本征值。
 * limit 是扩散温度下能电离的固溶极限，cm⁻³（同上）。
 */
public enum Dopant {
    BORON(true, 17, 0.80, 0.76, 3.46, 1.5e20),
    GALLIUM(true, 0.087, 0.0080, 0.374, 3.39, 4e19),
    INDIUM(true, 0.001, 0.0004, 0.785, 3.63, 5e17),
    PHOSPHORUS(false, 0.080, 0.35, 3.85, 3.66, 3.5e20),
    ARSENIC(false, 0.020, 0.30, 24, 4.08, 2e20),
    METAL(false, 1.5e-5, 8e-6, 1e-3, 0.6, 1e16);


    private final boolean acceptor;
    private final double inGermanium;
    private final double inSilicon;
    private final double d0;
    private final double activation;
    private final double limit;

    Dopant(boolean acceptor, double inGermanium, double inSilicon, double d0, double activation, double limit) {
        this.acceptor = acceptor;
        this.inGermanium = inGermanium;
        this.inSilicon = inSilicon;
        this.d0 = d0;
        this.activation = activation;
        this.limit = limit;
    }

    /** 每个原子给出多少电子：施主 +1，受主 −1，重金属 0。 */
    public int charge() {
        return this == METAL ? 0 : acceptor ? -1 : 1;
    }

    public boolean acceptor() {
        return acceptor;
    }

    public double segregation(Semiconductor material) {
        return material == Semiconductor.GERMANIUM ? inGermanium : inSilicon;
    }

    /** 硅里的扩散系数，cm²/s。 */
    public double diffusivity(double kelvin) {
        return d0 * Math.exp(-activation / (Semiconductor.BOLTZMANN_EV * kelvin));
    }

    public double limit() {
        return limit;
    }

    /** 氧化层挡不挡得住：镓、铟在二氧化硅里走得比在硅里还快（Frosch, Derick 1957），硼、磷、砷挡得住。 */
    public boolean maskedByOxide() {
        return this != GALLIUM && this != INDIUM;
    }

    /** 这种物质（单质、氧化物、硼酸）里能拿来掺的元素；没有返回 null。 */
    static Dopant of(Substance substance) {
        return switch (substance.id()) {
            case "phosphorus" -> PHOSPHORUS;
            case "boric_acid", "boron_trioxide" -> BORON;
            case "arsenic", "arsenic_trioxide" -> ARSENIC;
            case "indium" -> INDIUM;
            case "gallium" -> GALLIUM;
            default -> null;
        };
    }

    /** 存盘用的名字。 */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
