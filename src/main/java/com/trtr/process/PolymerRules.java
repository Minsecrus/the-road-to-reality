package com.trtr.process;

import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Substance;

/**
 * 橡胶与塑料从胶乳到成件的规则（docs/046）。数值进、数值出，不碰 Minecraft。
 * 真实依据写在常数旁边；为玩法选的数都注明。
 */
public final class PolymerRules {
    // —— 采胶 ——
    /** 割一刀接一次的胶乳，mB。田间胶乳约 35% 重量是橡胶：50 mL 里约 17 g，即 0.25 mol 链节。 */
    public static final double TAP_MB = 50;
    public static final double TAP_RUBBER_MOL = 0.25;
    // 割一刀流多少、多久割一刀、割多了怎么伤树：process.Tapping，和云杉割脂是同一条规律。

    // —— 橡胶蒲公英（Taraxacum kok-saghyz，苏联 1930 年代的战备胶源）——
    /** 一件干根约 100 g：橡胶 8～14%（取 10 g = 0.147 mol 链节），其余按纤维素计。 */
    public static final double ROOT_RUBBER_MOL = 0.15;
    public static final double ROOT_CELLULOSE_MOL = 0.55;

    /** 一件生胶块 2 mol 链节（约 136 g）；从沉淀里刮出来。 */
    public static final double COAGULUM_MOL = 2.0;

    // —— 硫化（Goodyear 1839）——
    /** 硫化窗口：140～170 ℃。低了不交联，高了返原烧焦——所以锅带蒸汽夹层，把温度压在窗口顶上。 */
    public static final double CURE_MIN_K = 410;
    public static final double CURE_MAX_K = 445;
    /** 保温这么多秒算硫化完（真实几十分钟，按游戏节奏缩短）。 */
    public static final int CURE_SECONDS = 20;
    /** 软胶的硫：橡胶质量的 2%～8%；30% 以上成硬橡胶（埃博纳）。质量分数按链节 68.1、硫 32.1 折算。 */
    public static final double SOFT_SULFUR_MIN = 0.02;
    public static final double SOFT_SULFUR_MAX = 0.08;
    public static final double EBONITE_SULFUR_MIN = 0.25;
    /** 炭黑补强：每份胶配到橡胶质量 20% 以上的炭黑才算胎面料（真实 40~50 phr 上下）。 */
    public static final double REINFORCED_BLACK = 0.20;

    /** 进硫化锅的三种胶。配比按质量算，所以链节大小不同的胶一个公式通用。 */
    public static final java.util.List<Substance> RUBBERS = java.util.List.of(
            PolymerSubstances.NATURAL_RUBBER, PolymerSubstances.POLYBUTADIENE, PolymerSubstances.SBR);

    /** 一份混合物里的橡胶质量，g。 */
    public static double rubberGrams(Mixture mixture) {
        double grams = 0;
        for (Substance rubber : RUBBERS) grams += mixture.amountOf(rubber) * rubber.molarMass();
        return grams;
    }

    /** 这份硫占这份（天然）橡胶的质量分数。 */
    public static double sulfurFraction(double rubberMol, double sulfurMol) {
        return sulfurFractionOf(rubberMol * PolymerSubstances.NATURAL_RUBBER.molarMass(), sulfurMol);
    }

    /** 炭黑占橡胶的质量分数。 */
    public static double blackFraction(double rubberMol, double carbonMol) {
        double rubber = rubberMol * PolymerSubstances.NATURAL_RUBBER.molarMass();
        return rubber <= 0 ? 0 : carbonMol * 12.011 / rubber;
    }

    /** 硫的质量分数，按橡胶的实际克数（天然、丁钠、丁苯的链节轻重不同）。 */
    public static double sulfurFractionOf(double rubberGrams, double sulfurMol) {
        return rubberGrams <= 0 ? 0 : sulfurMol * 32.06 / rubberGrams;
    }

    /** 炭黑的质量分数，按橡胶的实际克数。 */
    public static double blackFractionOf(double rubberGrams, double carbonMol) {
        return rubberGrams <= 0 ? 0 : carbonMol * 12.011 / rubberGrams;
    }

    /** 硫化出什么：配比不对返回 null 的那档。 */
    public enum Cure { UNDER, SOFT, EBONITE }

    public static Cure cure(double sulfurFraction) {
        if (sulfurFraction >= EBONITE_SULFUR_MIN) return Cure.EBONITE;
        if (sulfurFraction >= SOFT_SULFUR_MIN && sulfurFraction <= SOFT_SULFUR_MAX) return Cure.SOFT;
        return Cure.UNDER;
    }

    // —— 聚合釜 ——
    /** 釜的自由容积，格：比合成氨回路小得多，同一台压缩机把它打到上千 atm。 */
    public static final double AUTOCLAVE_VOLUME_BLOCKS = 0.004;
    /** 壳体受得住的压力。ICI 的釜做到 2000 atm 上下。 */
    public static final double AUTOCLAVE_MAX_ATM = 2500;
    /** 高压聚乙烯要的最低压力（ICI 1200～3000 atm）。 */
    public static final double LDPE_MIN_ATM = 1200;
    /** 氧超过乙烯的这个摩尔比就飞温（真实限在万分之几；游戏里的阀门没那么细，为玩法选的数）。 */
    public static final double RUNAWAY_OXYGEN = 0.05;
    /** 飞温后釜内温度与爆裂威力（同合成塔的量级）。 */
    public static final double RUNAWAY_K = 1100;
    public static final float BURST_POWER = 3.0F;
    /** 悬浮聚合（PVC、PTFE）要的水相，mB；带水的釜被水相恒温在沸点上。 */
    public static final double AUTOCLAVE_WATER_MB = 250;
    /** 低压聚乙烯（Phillips 1951）要的最低压力：真实 30～40 atm——压缩机一台就够，不要高压家当。 */
    public static final double HDPE_MIN_ATM = 30;
    /** 氧占乙烯超过这个摩尔比就毒死铬催化剂（真实限在 ppm；游戏的阀门没那么细，为玩法选的数）。 */
    public static final double PHILLIPS_OXYGEN_POISON = 0.001;
    /** 带水的釜是低压设备：顶上的安全阀在这个压力放气——顺带把不聚的氢（脱氢副产）吹出去。 */
    public static final double WATER_POT_VENT_ATM = 50;
    /** 干釜被厚壁和夹套压住的温度：LDPE 的工作点（ICI 在 440～570 K 之间操作；为玩法取一个点）。 */
    public static final double JACKET_K = 540;

    /**
     * 一件树脂 / 胶的链节（链段）数：聚乙烯（高压、低压都是）2 mol（56 g）、PVC 1 mol（62.5 g）、
     * PTFE 1 mol（100 g）、丁钠胶 2 mol（108 g）、丁苯胶 0.5 段（214 g——它的"段"按 6 丁二烯 + 1 苯乙烯记，大）。
     */
    public static double resinMolPerItem(Substance polymer) {
        if (polymer == PolymerSubstances.POLYETHYLENE || polymer == PolymerSubstances.HDPE
                || polymer == PolymerSubstances.POLYBUTADIENE) return 2.0;
        if (polymer == PolymerSubstances.SBR) return 0.5;
        if (polymer == PolymerSubstances.NYLON66) return 0.5; // 一件切片 113 g
        return 1.0;
    }

    // —— 挤出机与压延机 ——
    /** 挤出机的功率（1900 年代的电线包覆机几个千瓦）。 */
    public static final double EXTRUDER_WATTS = 3000;
    public static final double CALENDER_WATTS = 2000;
    /** 机筒要烧到的温度：热塑性塑料要熔，橡胶温热就行。 */
    public static final double BARREL_MIN_K = 380;
    /** 机筒过热：PVC 到 480 K 分解放氯化氢（见 pvc_decomposition）。 */
    public static final double PVC_DECOMPOSES_K = 480;
    /** 出一件要的秒数。 */
    public static final int EXTRUDE_SECONDS = 5;
    public static final int CALENDER_SECONDS = 4;

    /** 挤出一件产品吃的链节 mol。 */
    public static final double CABLE_POLYMER_MOL = 0.5;
    public static final double PIPE_POLYMER_MOL = 2.0;
    public static final double FILM_POLYMER_MOL = 0.25;
    public static final double HOSE_RUBBER_MOL = 1.0;

    // —— 纺丝口模（docs/046 纤维一节）——
    /** 熔纺尼龙要的机筒温度：尼龙 66 熔 537 K，纺位比熔点高几度。 */
    public static final double NYLON_SPIN_K = 543;
    /** 一绞丝 0.25 mol 链节（尼龙 57 g、芳纶 60 g）；四绞织一匹布。 */
    public static final double YARN_MOL = 0.25;
    /** 湿纺芳纶：机筒里至少这么多浓硫酸当纺丝原液的溶剂（真实原液八成是酸）。 */
    public static final double DOPE_ACID_MOL = 2.0;
    /** 每绞芳纶丝随洗丝水带走的酸，mol（真实厂把酸收回大半；为玩法选的数）。 */
    public static final double ACID_PER_YARN = 0.25;

    // —— 槽法炭黑 ——
    /** 每秒舔槽的天然气，mol；真实槽法收率不到 5%，这里取 20%（为玩法选的数），其余烧成烟放走。 */
    public static final double CHANNEL_GAS_MOL = 0.2;
    public static final double CHANNEL_YIELD = 0.20;
    /** 一件炭黑 2 mol 碳（24 g）。 */
    public static final double BLACK_MOL_PER_ITEM = 2.0;

    // —— 绝缘线 ——
    /** 橡胶手套管得住的电压：Class 0 绝缘手套按 1000 V 交流用。 */
    public static final double GLOVES_MAX_VOLTS = 1000;

    private PolymerRules() {}
}
