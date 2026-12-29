package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.GeoMaterials;

/**
 * 炼焦（docs/014 焦炭）。烟煤隔绝空气加热到 1300 K，挥发分跑掉，剩下焦炭。纯数值。
 *
 * <pre>
 * 设备        每块烟煤的产物
 * 堆焦        焦炭 0.6；副产全丢，硫味污染
 * 蜂窝焦炉    焦炭 0.7
 * 副产焦炉    焦炭 0.7、煤气 3 mol、煤焦油 20 mB、粗氨水 0.2 mol NH3
 * </pre>
 *
 * 一块焦炭 = 10 mol C（3.9 MJ，与木炭相同），灰分和留下的硫按煤的成分分摊。煤的挥发分在 016 里折成 H2，
 * 所以煤气、焦油、氨的氢和碳不与煤逐原子对账；对账的是固定碳（焦炭的碳不超过煤的碳）、硫和灰分。
 */
public final class Coking {
    public enum Method {
        HEAP(0.6, false), BEEHIVE(0.7, false), BYPRODUCT(0.7, true);

        private final double cokePerCoal;
        private final boolean recovers;

        Method(double cokePerCoal, boolean recovers) {
            this.cokePerCoal = cokePerCoal;
            this.recovers = recovers;
        }

        public double cokePerCoal() {
            return cokePerCoal;
        }

        /** 是否回收煤气、焦油和氨。 */
        public boolean recovers() {
            return recovers;
        }
    }

    /** 炼焦温度。 */
    public static final double COKING_K = 1300;
    /** 一炉的保温时间，秒。 */
    public static final int COKING_SECONDS = 120;
    /** 堆焦闷烧的时间，秒。 */
    public static final int HEAP_SECONDS = 180;
    /** 一个煤堆方块的煤块数。 */
    public static final int HEAP_COAL = 5;
    /** 每格炉室装多少块煤。 */
    public static final int COAL_PER_CELL = 10;
    public static final double COKE_CARBON_MOL = 10;
    public static final double GAS_MOL_PER_COAL = 3;
    public static final double TAR_MB_PER_COAL = 20;
    public static final double AMMONIA_MOL_PER_COAL = 0.2;
    /** 煤里的硫留在焦炭里的份额；其余随煤气走（H2S 记作 SO2 排放）。 */
    public static final double SULFUR_RETAINED = 0.6;
    /** 冷凝氨水时每 mol NH3 带下来的水，mB。 */
    public static final double LIQUOR_WATER_MB_PER_MOL = 100;

    /** 一炉的产物。coke 是整块数；余下不足一块的碎焦计入 breeze（丢弃）。 */
    public record Batch(int coke, double breeze, Mixture gas, double tarMol, double ammoniaMol, double sulfurToAirMol) {}

    public static Mixture coal() {
        return GeoMaterials.bituminous();
    }

    /** 煤里的硫，mol S（黄铁矿每 mol 两个硫）。 */
    public static double sulfurMol(Mixture coal) {
        return 2 * coal.amountOf(IronworksChemistry.PYRITE) + coal.amountOf(IronworksChemistry.SULFUR)
                + coal.amountOf(TRTRSubstances.TROILITE);
    }

    /** 一块焦炭的成分：C 10，灰分与硫来自 1 ÷ 产率 块煤。硫记作 FeS（黄铁矿失去一个硫之后）。 */
    public static Mixture coke(Mixture coal, Method method) {
        double coalPerCoke = 1.0 / method.cokePerCoal();
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, COKE_CARBON_MOL)
                .plus(TRTRSubstances.SILICA, coal.amountOf(TRTRSubstances.SILICA) * coalPerCoke)
                .plus(TRTRSubstances.TROILITE, sulfurMol(coal) * SULFUR_RETAINED * coalPerCoke);
    }

    /** 蜂窝焦炉出的标准焦炭。 */
    public static Mixture coke() {
        return coke(coal(), Method.BEEHIVE);
    }

    /** 每块煤的焦炉煤气（016 焦炉煤气：H2 0.5、燃料气 0.3、CO 0.1，余为 N2），共 3 mol。 */
    public static Mixture gasPerCoal() {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, GAS_MOL_PER_COAL * 0.5)
                .plus(IronworksChemistry.METHANE, GAS_MOL_PER_COAL * 0.3)
                .plus(TRTRSubstances.CARBON_MONOXIDE, GAS_MOL_PER_COAL * 0.1)
                .plus(IronworksChemistry.NITROGEN, GAS_MOL_PER_COAL * 0.1);
    }

    /** 20 mB 焦油折成的物质的量。 */
    public static double tarMolPerCoal() {
        return TAR_MB_PER_COAL * IronworksChemistry.COAL_TAR.density() / IronworksChemistry.COAL_TAR.molarMass();
    }

    public static Batch batch(int coalBlocks, Method method) {
        return batch(coalBlocks, method, coal());
    }

    public static Batch batch(int coalBlocks, Method method, Mixture coal) {
        double exact = coalBlocks * method.cokePerCoal();
        int coke = (int) Math.floor(exact + 1e-9);
        double lostSulfur = coalBlocks * sulfurMol(coal) * (1 - SULFUR_RETAINED);
        if (!method.recovers()) {
            return new Batch(coke, exact - coke, Mixture.empty(Heat.AMBIENT_K), 0, 0, lostSulfur);
        }
        return new Batch(coke, exact - coke, gasPerCoal().scaled(coalBlocks), tarMolPerCoal() * coalBlocks,
                AMMONIA_MOL_PER_COAL * coalBlocks, lostSulfur);
    }

    /** 焦炭里的碳不能多于煤里的碳。 */
    public static boolean carbonConserved(int coalBlocks, Method method) {
        return batch(coalBlocks, method).coke() * COKE_CARBON_MOL
                <= coalBlocks * coal().amountOf(TRTRSubstances.CARBON) + 1e-9;
    }

    private Coking() {}
}
