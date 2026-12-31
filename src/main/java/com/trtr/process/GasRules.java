package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Substance;

/**
 * 气体在空间里的规则（docs/018「气体」、016「危险物」）：烟囱、烟道、密闭房间的浓度、重气体下沉、毒性阈值。
 * 浓度单位 mol/格（纯气体常压下 40 mol/格）。
 */
public final class GasRules {
    /** 烟囱每格把到达地面的量减 15%。 */
    public static final double CHIMNEY_KEEP = 0.85;
    /** 烟道、沉降室每格截下 25% 的升华物和粉尘。 */
    public static final double FLUE_CAPTURE = 0.25;
    /** 洪泛上限：超过即视为露天。 */
    public static final int ROOM_LIMIT = 4096;
    /** 露天：只在源头周围 4 格内有效，每秒散掉四分之一。 */
    public static final int PLUME_RADIUS = 4;
    public static final double PLUME_VOLUME = 4.0 / 3.0 * Math.PI * PLUME_RADIUS * PLUME_RADIUS * PLUME_RADIUS;
    public static final double PLUME_KEEP = 0.75;
    /** 重气体：摩尔质量超过它的往低处沉（Cl2、CO2、SO2）。空气 29。 */
    public static final double HEAVY_MOLAR_MASS = 40;
    /** 重气体每高一格浓度减半。 */
    public static final double HEAVY_LAYER_FACTOR = 0.5;

    /** 经过 height 格烟囱之后到达地面的比例。 */
    public static double chimneyFactor(int height) {
        return Math.pow(CHIMNEY_KEEP, Math.max(0, height));
    }

    /** 常温下是固体的东西到了烟气里就是粉尘、升华物，会在烟道里沉下来。 */
    public static boolean isFume(Substance substance) {
        return substance.phaseAt(Heat.AMBIENT_K) == Substance.Phase.SOLID;
    }

    public static boolean isHeavy(Substance substance) {
        return substance.molarMass() > HEAVY_MOLAR_MASS;
    }

    /**
     * 密闭房间里某一层的浓度 mol/格。cellsPerLayer[i] 是自下而上第 i 层的空格数。
     * 轻气体均匀分布；重气体每高一层减半，总量守恒。
     */
    public static double roomConcentration(double moles, int[] cellsPerLayer, int layer, boolean heavy) {
        if (layer < 0 || layer >= cellsPerLayer.length) {
            return 0;
        }
        double weightSum = 0;
        for (int i = 0; i < cellsPerLayer.length; i++) {
            weightSum += cellsPerLayer[i] * (heavy ? Math.pow(HEAVY_LAYER_FACTOR, i) : 1);
        }
        if (weightSum <= 0) {
            return 0;
        }
        return moles * (heavy ? Math.pow(HEAVY_LAYER_FACTOR, layer) : 1) / weightSum;
    }

    /** 露天：源头周围 4 格内的浓度。 */
    public static double plumeConcentration(double moles, double distance) {
        return distance > PLUME_RADIUS ? 0 : moles / PLUME_VOLUME;
    }

    /** 毒性（docs/016 危险物）：达到 notice 有征兆，达到 harm 持续伤害。mol/格。 */
    public enum Hazard {
        /** 无色无味：先视野发暗，再伤害；没有气味提示。 */
        CARBON_MONOXIDE("carbon_monoxide", 0.02, 0.08, 1.0F),
        /** 咳嗽，轻微伤害。 */
        SULFUR_DIOXIDE("sulfur_dioxide", 0.004, 0.02, 1.0F),
        /** 腐蚀、窒息。 */
        CHLORINE("chlorine", 0.001, 0.004, 2.0F),
        /** 酸雾：没收下的三氧化硫遇潮气成硫酸雾，从吸收塔顶冒出来；先刺眼呛人，再灼伤。粉尘口罩挡一部分。 */
        ACID_MIST("sulfur_trioxide", 0.0005, 0.002, 1.0F),
        /** 苯蒸气（docs/038 后果）：甜味，先头晕，再伤害。接苯的甑要配冷凝器或气管。 */
        BENZENE("benzene", 0.004, 0.02, 1.0F),
        /** 氯化氢气（烧 PVC、氟化尾气）：呛、灼。 */
        HYDROGEN_CHLORIDE("hydrochloric_acid", 0.002, 0.01, 1.0F),
        /** 氯乙烯单体：闻着发甜，高浓度麻醉；慢性的账（致癌）游戏不记，急性的记。 */
        VINYL_CHLORIDE("vinyl_chloride", 0.01, 0.05, 0.5F),
        /** 苯乙烯蒸气（docs/046 丁苯一节）：也发甜，先晕（"苯乙烯病"），再伤害；接脱氢炉的管要严。 */
        STYRENE("styrene", 0.008, 0.04, 0.5F),
        /** 己二胺蒸气（docs/046 尼龙一节）：苛性的碱雾，呛鼻灼眼——接胺那根管要通到釜，不是通到屋里。 */
        HEXAMETHYLENEDIAMINE("hexamethylenediamine", 0.004, 0.02, 1.0F),
        /**
         * 氨（docs/051 制冷）：冲鼻子，呛得睁不开眼。阈值照实测的接触限值折算——
         * 一格常压纯气 40 mol，所以 0.01 mol/格 ≈ 250 ppm（立即危险的量级），0.04 ≈ 1000 ppm（真伤人）。
         * 冷冻机组漏一整装冷媒就是这个数量级。
         */
        AMMONIA("ammonia", 0.01, 0.04, 1.0F);

        /** 在够灼人的酸雾里待满这么多秒才开始掉血：先看见、先呛着，来得及走开。 */
        public static final int MIST_GRACE_SECONDS = 4;

        private final String substanceId;
        private final double notice;
        private final double harm;
        private final float damage;

        Hazard(String substanceId, double notice, double harm, float damage) {
            this.substanceId = substanceId;
            this.notice = notice;
            this.harm = harm;
            this.damage = damage;
        }

        public String substanceId() {
            return substanceId;
        }

        public double notice() {
            return notice;
        }

        public double harm() {
            return harm;
        }

        /** 每秒伤害（半颗心为 1）。 */
        public float damage() {
            return damage;
        }

        /** 0 无事，1 有征兆，2 伤害。 */
        public int level(double concentration) {
            return concentration >= harm ? 2 : concentration >= notice ? 1 : 0;
        }
    }

    private GasRules() {}
}
