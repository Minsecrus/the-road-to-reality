package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRSubstances;

/**
 * M3a 石灰、耐火材料、草木灰与釉的规则（docs/013）。数值进、数值出，不依赖 Minecraft。
 */
public final class LimeRules {
    // ---- 石灰
    /** 煅烧保温时间（秒）。温度门槛来自 lime_calcination 的条件（1170 K），不在这里重复。 */
    public static final int CALCINE_SECONDS = 60;
    /** 陈伏 5 分钟。 */
    public static final long AGEING_TICKS = 6000;
    /** 一桶水 1000 mB ≈ 55.5 mol。 */
    public static final double BUCKET_WATER_MOL = 55.5;
    /** 消化时周围 2 格烫伤。 */
    public static final double SCALD_RADIUS = 2;
    /** 水硬石灰：黏土占 10～20%（摩尔）。 */
    public static final double HYDRAULIC_MIN_CLAY = 0.10;
    public static final double HYDRAULIC_MAX_CLAY = 0.20;
    /** 石灰砂浆从勾缝到硬化：10 分钟。只存到点的时刻，用到时再算（docs/023 惰性求值），整座炉子一起干。 */
    public static final int MORTAR_CURE_TICKS = 12_000;

    // ---- 竖窑分层装料（docs/013："一层石灰岩一层木炭装料，底部出灰"）
    /**
     * 一份木炭烧得透这么多块石头；炭没烧够，石头在窑里等着。混装竖窑每千克石灰岩要一两兆焦，
     * 一块石头 2 kg，一份木炭 3.9 MJ；热气往上走时顺便把上面的石头烘热，所以比一窑一窑烧省一半燃料。
     */
    public static final int STONES_PER_CHARCOAL = 2;
    /** 每格内膛高装 4 份料。 */
    public static final int COLUMN_ENTRIES_PER_CELL = 4;

    /** 料柱每这么多秒下行一份：从窑口走到窑底，正好是烧透一块石头要的工夫。 */
    public static int drawSeconds(int columnCapacity) {
        return Math.max(1, CALCINE_SECONDS / Math.max(1, columnCapacity));
    }

    // ---- 生灰砂浆（未陈伏的石灰膏砌墙会爆裂）
    /** 勾缝后这么多刻之内爆裂：2～5 分钟。 */
    public static final int POP_MIN_TICKS = 2400;
    public static final int POP_MAX_TICKS = 6000;

    // ---- 耐火材料
    /** 耐火砖烧成温度：正好是红砖的耐温上限。 */
    public static final double REFRACTORY_FIRING_K = 1500;

    // ---- 草木灰
    /** 每烧 8 份木柴得 1 份草木灰（docs/016 非计量物料）。 */
    public static final int FIREWOOD_PER_ASH = 8;
    /** 一份钾碱由 3 份草木灰淋洗而来。 */
    public static final int ASH_PER_POTASH = 3;

    private static final ReactionRegistry KILN = LimeChemistry.limeKilnRegistry();

    public enum LimeProduct { NONE, QUICKLIME, HYDRAULIC_LIME, DEAD_BURNT }

    /** 一块石灰岩：CaCO3 18、石英 1、黏土 1（黏土 5%）。 */
    public static Mixture limestone() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_CARBONATE, 18)
                .plus(TRTRSubstances.SILICA, 1).plus(TRTRSubstances.KAOLINITE, 1);
    }

    /** 一块泥灰岩：CaCO3 16、黏土 3、石英 1（黏土 15%）。 */
    public static Mixture marl() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_CARBONATE, 16)
                .plus(TRTRSubstances.KAOLINITE, 3).plus(TRTRSubstances.SILICA, 1);
    }

    /** 一份生石灰（由一块石灰岩烧成）。 */
    public static Mixture quicklime() {
        return calcine(limestone(), 1300).atTemperature(Heat.AMBIENT_K);
    }

    /** 扩展点（脚本）：往石灰窑的反应表末尾加一条反应。 */
    public static synchronized void registerKilnReaction(com.trtr.chem.Reaction reaction) {
        KILN.register(reaction);
    }

    /** 石灰窑此刻实际求解用的反应表。 */
    public static java.util.List<com.trtr.chem.Reaction> kilnReactions() {
        return KILN.all();
    }

    /** 窑温下的稳态成分，气体已排走。 */
    public static Mixture calcine(Mixture stone, double temperatureK) {
        return KILN.settle(stone.atTemperature(temperatureK)).withoutGases();
    }

    public static double clayFraction(Mixture stone) {
        double total = stone.totalMoles();
        double clay = stone.amountOf(TRTRSubstances.KAOLINITE) + stone.amountOf(TRTRSubstances.METAKAOLIN);
        return total == 0 ? 0 : clay / total;
    }

    /** 这块石头在该窑温下烧成什么：方解石没分解完就是没烧成；烧成后按原石的黏土含量分级。 */
    public static LimeProduct product(Mixture stone, double temperatureK) {
        Mixture fired = calcine(stone, temperatureK);
        if (!stone.contains(TRTRSubstances.CALCIUM_CARBONATE) || fired.contains(TRTRSubstances.CALCIUM_CARBONATE)) {
            return LimeProduct.NONE;
        }
        double clay = clayFraction(stone);
        if (clay < HYDRAULIC_MIN_CLAY) {
            return LimeProduct.QUICKLIME;
        }
        return clay <= HYDRAULIC_MAX_CLAY + 1e-9 ? LimeProduct.HYDRAULIC_LIME : LimeProduct.DEAD_BURNT;
    }

    /** 消化：生石灰遇水成熟石灰，水不够则剩下生石灰。常温求解。 */
    public static Mixture slake(Mixture lime, double waterMol) {
        Mixture wet = lime.atTemperature(Heat.AMBIENT_K).plus(TRTRSubstances.WATER, waterMol);
        return LimeChemistry.LIME_SLAKING.solve(wet).output();
    }

    /** 消化一份物料要耗多少水（mol）。 */
    public static double waterDemandMol(Mixture lime) {
        return lime.amountOf(TRTRSubstances.CALCIUM_OXIDE);
    }

    /** 陈伏是否完成：只存消化时刻，用到时再算（docs/023 惰性求值）。 */
    public static boolean aged(long slakedAtTick, long nowTick) {
        return nowTick - slakedAtTick >= AGEING_TICKS;
    }

    public static long ageingLeftTicks(long slakedAtTick, long nowTick) {
        return Math.max(0, AGEING_TICKS - (nowTick - slakedAtTick));
    }

    // ---- 耐火材料

    /** 熟料：耐火黏土烧到土器以上（高岭石脱羟基）。 */
    public static boolean chamotteFired(double temperatureK) {
        return KilnRules.ceramicStage(temperatureK) != KilnRules.CeramicStage.RAW;
    }

    public static boolean refractoryFired(double temperatureK) {
        return temperatureK >= REFRACTORY_FIRING_K;
    }

    // ---- 草木灰

    /** 一份草木灰：K2CO3 0.3、CaCO3 1.2、SiO2 0.5（docs/016）。 */
    public static Mixture woodAsh() {
        return Mixture.of(Heat.AMBIENT_K, LimeChemistry.POTASSIUM_CARBONATE, 0.3)
                .plus(TRTRSubstances.CALCIUM_CARBONATE, 1.2).plus(TRTRSubstances.SILICA, 0.5);
    }

    /** 淋洗：可溶的碱进溶液，蒸干得到；其余留作灰渣。 */
    public static Mixture leach(Mixture ash) {
        return ash.filter(substance -> substance == LimeChemistry.POTASSIUM_CARBONATE
                || substance == LimeChemistry.SODIUM_CARBONATE);
    }

    /** 一份钾碱：3 份草木灰的可溶部分，K2CO3 0.9 mol。 */
    public static Mixture potash() {
        return leach(woodAsh().scaled(ASH_PER_POTASH));
    }

    // ---- 釉与炻器

    public enum Glaze {
        /** 灰釉：草木灰 + 黏土，要高温。 */
        ASH(1500, () -> woodAsh().plus(TRTRSubstances.SILICA, 3).plus(com.trtr.chem.ElectricSubstances.ALUMINA, 0.4)),
        /** 铅釉：PbO + 石英，低温。 */
        LEAD(1150, () -> Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LeadSilverSubstances.LITHARGE, 1).plus(TRTRSubstances.SILICA, 1.7).plus(com.trtr.chem.ElectricSubstances.ALUMINA, 0.15)),
        /** 盐釉：窑内投盐，炻器温度。盐里的钠和坯面上的硅、铝化成一层 Na2O·Al2O3·5.5SiO2。 */
        SALT(1500, () -> Mixture.of(Heat.AMBIENT_K, LimeChemistry.SODIUM_SILICATE, 1).plus(TRTRSubstances.SILICA, 4.5).plus(com.trtr.chem.ElectricSubstances.ALUMINA, 1));

        private final double maturingK;
        private final java.util.function.Supplier<Mixture> melt;
        private double expansion;

        /** melt：熔成的釉里有什么，按常见釉方；比例定它冷下来缩多少（{@link Fusing}）。 */
        Glaze(double maturingK, java.util.function.Supplier<Mixture> melt) {
            this.maturingK = maturingK;
            this.melt = melt;
        }

        /** 线膨胀，1e-6/K。 */
        public double expansion() {
            if (expansion == 0) expansion = com.trtr.chem.MaterialProperties.glassExpansion(melt.get());
            return expansion;
        }

        public double maturingK() {
            return maturingK;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Glaze byKey(String key) {
            for (Glaze glaze : values()) {
                if (glaze.key().equals(key)) return glaze;
            }
            return null;
        }
    }

    /** 炻器烧成温度（docs/017 陶瓷品级）。 */
    public static final double STONEWARE_K = 1500;

    /** 坯体（可带釉）在该窑温下能否烧成。不上釉的要到炻器温度；上了釉的看釉的成熟温度。 */
    public static boolean wareMatures(Glaze glaze, double temperatureK) {
        return temperatureK >= (glaze == null ? STONEWARE_K : glaze.maturingK());
    }

    private LimeRules() {}
}
