package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 玻璃的规则（docs/013 玻璃）：配合料成分、熔成的玻璃属于哪一种、熔制温度、颜色、吹制壁厚、退火。
 * 玻璃种类由熔体里碱、钙、铅与硅的摩尔比决定，不看配方。
 */
public final class GlassRules {
    /** 一份配合料对应的石英量；摩尔比 SiO2 6 : 碱 1 : CaCO3 1，以一份钾碱（0.9 mol）为准。 */
    public static final double BATCH_ALKALI_MOL = 0.9;
    public static final double BATCH_SILICA_MOL = 6 * BATCH_ALKALI_MOL;
    /** 一份沙带的铁（Fe2O3 mol）：熔成后约 0.74%，绿色。石英只有 0.003。 */
    public static final double SAND_IRON_MOL = 0.04;
    public static final double QUARTZ_IRON_MOL = 0.003;
    /** 挑一次料（一件制品）用的玻璃液：一份配合料熔成的量。 */
    public static final double GATHER_MOL = 5.4;
    public static final double POT_CAPACITY_MOL = 160;
    /** 到熔制温度后的澄清时间。 */
    public static final int FINING_SECONDS = 30;

    public static final double GREEN_IRON = 0.005;
    public static final double PALE_IRON = 0.001;

    public static final double ANNEAL_K = 800;
    public static final int ANNEAL_SECONDS = 60;
    /** 未退火的制品每 5 秒检查一次，2% 炸裂。 */
    public static final double SHATTER_CHANCE = 0.02;
    public static final int SHATTER_CHECK_TICKS = 100;

    private static final double MIN_ALKALI = 0.08;
    private static final double MAX_ALKALI = 0.40;
    private static final double MIN_LIME = 0.05;
    private static final double MAX_LIME = 0.35;
    private static final double MIN_LEAD = 0.10;
    private static final double MIN_BORON = 0.10;
    /** 一份"玻璃匠的肥皂"的 MnO2（mol），正好抵掉一份沙带的铁；给石英料或多加一份就发紫。 */
    public static final double SOAP_MOL = 0.5;
    /** 每 mol MnO2 抵掉的 Fe2O3（mol）：SAND_IRON_MOL ÷ SOAP_MOL。 */
    public static final double IRON_PER_MANGANESE = SAND_IRON_MOL / SOAP_MOL;
    /** MnO2 抵完铁还多出这么大的份额（占熔体）就发紫。 */
    public static final double PURPLE_EXCESS = 0.002;
    /** 硼硅玻璃配合料里一份硼砂的量：B2O3 : SiO2 = 1.3 : 8，一份石英 5.4 mol。 */
    public static final double BATCH_BORAX_MOL = 5.4 * 1.3 / 8 / 2;

    /** 一份密陀僧的 PbO：SiO2 6 : PbO 1.5，一份石英 5.4 mol。 */
    public static final double BATCH_LITHARGE_MOL = 1.35;

    /** 硼硅玻璃配合料：石英 + 硼砂（硼砂自带的钠顶替表里的纯碱）。 */
    public static Mixture borosilicateBatch() {
        return sand(true).plus(LimeChemistry.BORAX, BATCH_BORAX_MOL);
    }

    private static double boron(Mixture m) {
        return m.amountOf(LimeChemistry.BORON_TRIOXIDE) + 2 * m.amountOf(LimeChemistry.BORAX);
    }

    private static double manganese(Mixture m) {
        return m.amountOf(LimeChemistry.PYROLUSITE) + m.amountOf(LimeChemistry.MANGANOUS_OXIDE);
    }

    /** 透镜的成色：铅玻璃折射率高（docs/013），放大镜看得更细。 */
    public static boolean flint(Mixture glass) {
        return type(glass) == GlassType.LEAD;
    }

    public enum GlassType {
        /** 碱太少，石英熔不动。 */
        UNMELTED(Double.POSITIVE_INFINITY),
        /** 没有石灰（或碱太多）：水玻璃，溶于水。 */
        WATER_GLASS(1400),
        /** 钾钙玻璃（森林玻璃）。 */
        POTASH_LIME(1500),
        /** 钠钙玻璃。 */
        SODA_LIME(1550),
        /** 铅玻璃。 */
        LEAD(1350),
        /** 硼硅玻璃：SiO2 8 + B2O3 1.3 + Na2CO3 0.5，耐热耐酸。 */
        BOROSILICATE(1850),
        /** 石灰太多，析晶失透。 */
        DEVITRIFIED(Double.POSITIVE_INFINITY);

        private final double meltingK;

        GlassType(double meltingK) {
            this.meltingK = meltingK;
        }

        public double meltingK() {
            return meltingK;
        }

        /** 能不能吹制成器。水玻璃可以成形，但遇水会溶。 */
        public boolean workable() {
            return this != UNMELTED && this != DEVITRIFIED;
        }

        public boolean waterSoluble() {
            return this == WATER_GLASS;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum GlassColor {
        CLEAR, PALE_GREEN, GREEN,
        /** MnO2 加过了头。 */
        PURPLE,
        /** 硒红玻璃。 */
        RED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Wall {
        /** 吹得不够，壁厚。 */
        THICK(16),
        /** 厚薄均匀。 */
        EVEN(32),
        /** 吹过头，壁薄。 */
        THIN(8);

        private final int uses;

        Wall(int uses) {
            this.uses = uses;
        }

        /** 厚薄只影响耐用次数。 */
        public int uses() {
            return uses;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final int EVEN_FROM_TICKS = 15;
    public static final int THIN_FROM_TICKS = 40;

    /** 按住的时间决定壁厚：不到 15 刻偏厚，15～40 刻均匀，超过 40 刻偏薄。 */
    public static Wall wall(int heldTicks) {
        return heldTicks < EVEN_FROM_TICKS ? Wall.THICK : heldTicks <= THIN_FROM_TICKS ? Wall.EVEN : Wall.THIN;
    }

    // ---- 配合料

    private static Mixture sand(boolean quartz) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, BATCH_SILICA_MOL)
                .plus(TRTRSubstances.HEMATITE, quartz ? QUARTZ_IRON_MOL : SAND_IRON_MOL);
    }

    /** 钾玻璃配合料：SiO2 6 + K2CO3 1 + CaCO3 1。quartz 表示用石英代替沙（铁少，无色）。 */
    public static Mixture potashBatch(boolean quartz) {
        return sand(quartz).plus(LimeChemistry.POTASSIUM_CARBONATE, BATCH_ALKALI_MOL)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, BATCH_ALKALI_MOL);
    }

    /** 钠钙玻璃配合料：SiO2 6 + Na2CO3 1 + CaCO3 1。 */
    public static Mixture sodaBatch(boolean quartz) {
        return sand(quartz).plus(LimeChemistry.SODIUM_CARBONATE, BATCH_ALKALI_MOL)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, BATCH_ALKALI_MOL);
    }

    /** 忘了加石灰的配合料：熔成水玻璃。 */
    public static Mixture limelessBatch() {
        return sand(false).plus(LimeChemistry.POTASSIUM_CARBONATE, BATCH_ALKALI_MOL);
    }

    /** 物料里是否只有玻璃窑认识的东西（硅、碱、钙、铅、铁及其硅酸盐）。 */
    public static boolean chargeable(Mixture charge) {
        if (charge.isEmpty()) {
            return false;
        }
        for (Substance substance : charge.components()) {
            if (!isGlassMaking(substance)) return false;
        }
        return true;
    }

    private static boolean isGlassMaking(Substance s) {
        return s == TRTRSubstances.SILICA || s == TRTRSubstances.HEMATITE || s == TRTRSubstances.CALCIUM_CARBONATE
                || s == TRTRSubstances.CALCIUM_OXIDE || s == TRTRSubstances.CALCIUM_HYDROXIDE
                || s == TRTRSubstances.CALCIUM_SILICATE || s == LimeChemistry.POTASSIUM_CARBONATE
                || s == LimeChemistry.SODIUM_CARBONATE || s == LimeChemistry.POTASSIUM_SILICATE
                || s == LimeChemistry.SODIUM_SILICATE || s.id().equals("litharge")
                || s == TRTRSubstances.KAOLINITE || s == TRTRSubstances.METAKAOLIN || s == TRTRSubstances.MULLITE
                || s == LimeChemistry.BORAX || s == LimeChemistry.BORON_TRIOXIDE || s == LimeChemistry.PYROLUSITE || s == LimeChemistry.MANGANOUS_OXIDE
                || s == com.trtr.chem.RareMetals.SELENIUM;
    }

    /** 在窑温下熔制一步：求解到稳态，气体排走。 */
    public static Mixture melt(Mixture batch, double temperatureK) {
        Mixture melt = LimeChemistry.glassRegistry().settle(batch.atTemperature(temperatureK)).withoutGases();
        // Selenium dissolves in the glass before it can boil off.
        return melt.plus(com.trtr.chem.RareMetals.SELENIUM, batch.amountOf(com.trtr.chem.RareMetals.SELENIUM) - melt.amountOf(com.trtr.chem.RareMetals.SELENIUM));
    }

    // ---- 熔体

    private static double potassium(Mixture m) {
        return m.amountOf(LimeChemistry.POTASSIUM_SILICATE) + m.amountOf(LimeChemistry.POTASSIUM_CARBONATE);
    }

    private static double sodium(Mixture m) {
        return m.amountOf(LimeChemistry.SODIUM_SILICATE) + m.amountOf(LimeChemistry.SODIUM_CARBONATE);
    }

    private static double calcium(Mixture m) {
        return m.amountOf(TRTRSubstances.CALCIUM_SILICATE) + m.amountOf(TRTRSubstances.CALCIUM_OXIDE)
                + m.amountOf(TRTRSubstances.CALCIUM_CARBONATE) + m.amountOf(TRTRSubstances.CALCIUM_HYDROXIDE);
    }

    private static double silicon(Mixture m) {
        return m.amountOf(TRTRSubstances.SILICA) + m.amountOf(TRTRSubstances.CALCIUM_SILICATE)
                + m.amountOf(LimeChemistry.POTASSIUM_SILICATE) + m.amountOf(LimeChemistry.SODIUM_SILICATE);
    }

    private static double lead(Mixture m) {
        Substance litharge = TRTRSubstances.byId("litharge");
        return litharge == null ? 0 : m.amountOf(litharge);
    }

    /** 玻璃种类：只看碱、钙、铅与硅的摩尔比。对配合料和熔体给出相同的结果。 */
    public static GlassType type(Mixture melt) {
        double si = silicon(melt);
        if (si <= 1e-9) {
            return GlassType.UNMELTED;
        }
        double k = potassium(melt), na = sodium(melt);
        double alkali = (k + na) / si, lime = calcium(melt) / si, pb = lead(melt) / si;
        if (boron(melt) / si >= MIN_BORON && lime < MIN_LIME && alkali <= MAX_ALKALI) {
            return GlassType.BOROSILICATE;
        }
        if (alkali < MIN_ALKALI) {
            return GlassType.UNMELTED;
        }
        if (alkali > MAX_ALKALI) {
            return GlassType.WATER_GLASS;
        }
        if (pb >= MIN_LEAD) {
            return GlassType.LEAD;
        }
        if (lime < MIN_LIME) {
            return GlassType.WATER_GLASS;
        }
        if (lime > MAX_LIME) {
            return GlassType.DEVITRIFIED;
        }
        return k >= na ? GlassType.POTASH_LIME : GlassType.SODA_LIME;
    }

    /** 反应是否走完：没有剩下的碳酸盐、氢氧化物和游离氧化钙。 */
    public static boolean reacted(Mixture melt) {
        return !melt.isEmpty() && !melt.contains(LimeChemistry.POTASSIUM_CARBONATE)
                && !melt.contains(LimeChemistry.SODIUM_CARBONATE) && !melt.contains(TRTRSubstances.CALCIUM_CARBONATE)
                && !melt.contains(TRTRSubstances.CALCIUM_HYDROXIDE) && !melt.contains(TRTRSubstances.CALCIUM_OXIDE)
                && !melt.contains(LimeChemistry.BORAX);
    }

    /** 这一秒算不算在澄清：反应走完、种类可用、炉温到了该种玻璃的熔制温度。 */
    public static boolean fining(Mixture melt, double temperatureK) {
        GlassType type = type(melt);
        return reacted(melt) && type.workable() && temperatureK >= type.meltingK();
    }

    public static double ironFraction(Mixture glass) {
        double total = glass.totalMoles();
        return total == 0 ? 0 : glass.amountOf(TRTRSubstances.HEMATITE) / total;
    }

    /** 硒占熔体到这个份额就成红玻璃：一份硒（0.1 mol）染得了两炉。 */
    public static final double RED_SELENIUM = 0.004;

    /** 铁决定颜色：Fe2O3 > 0.5% 绿，> 0.1% 淡绿；硒盖过铁色。 */
    public static GlassColor color(Mixture glass) {
        double total = glass.totalMoles();
        if (total > 0 && glass.amountOf(com.trtr.chem.RareMetals.SELENIUM) / total >= RED_SELENIUM) {
            return GlassColor.RED;
        }
        double spare = total == 0 ? 0 : manganese(glass) * IRON_PER_MANGANESE / total - ironFraction(glass);
        if (spare > PURPLE_EXCESS) {
            return GlassColor.PURPLE;
        }
        double iron = Math.max(0, -spare);
        return iron > GREEN_IRON ? GlassColor.GREEN : iron > PALE_IRON ? GlassColor.PALE_GREEN : GlassColor.CLEAR;
    }

    public static boolean annealing(double temperatureK) {
        return temperatureK >= ANNEAL_K;
    }

    private GlassRules() {}
}
