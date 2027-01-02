package com.trtr.process;

import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/**
 * 柴堆烧炭（docs/012）：四份木柴合 8 mol 纤维素当量（48 mol C）。
 * 每步漏进来的氧气烧掉等量的碳，烧满八步后余下的木材热解成炭。
 */
public final class CharcoalHeap {
    private static final ReactionRegistry BURNING = TRTRReactions.heapRegistry();

    /** 一窑至少出这么多块炭（即全程封严）才接得到一罐木焦油。 */
    public static final int TAR_MIN_PIECES = 3;
    public static final int STEPS = 8;
    public static final int STEP_TICKS = 300;
    public static final double CELLULOSE_MOL = 8;
    public static final double HEAP_TEMPERATURE_K = 800;
    public static final double SEALED_LEAK_MOL = 2.25;
    public static final double OPEN_FACE_MOL = 1.5;
    public static final double CHARCOAL_PIECE_MOL = 10;

    /**
     * 一根原木（四份木柴）隔绝空气热解出什么。干的硬木 100 份重出 25～30 份炭、1.6 份甲醇、6 份醋酸、10 份焦油，
     * 其余是水和不凝的煤气（木材干馏手册值）。封严的柴堆、干馏釜烧的是同一根木头，炭也一样多：
     * 柴堆差在漏进的空气会烧掉炭（{@link #burnStep}），液体和气全散在天上；釜从外面加热，别的都收得住。
     */
    public static final int CHARCOAL_PER_LOG = simulate(0);
    private static final double LOG_GRAMS = CELLULOSE_MOL * TRTRSubstances.CELLULOSE.molarMass();
    public static final double METHANOL_GRAMS_PER_LOG = 0.016 * LOG_GRAMS, ACETIC_ACID_GRAMS_PER_LOG = 0.06 * LOG_GRAMS;
    /** 一件焦油是四根原木的。 */
    public static final int LOGS_PER_TAR = 4;
    /** 炭、焦油（按七成碳算）、甲醇、醋酸以外的碳都在煤气里，mol。 */
    public static final double GAS_CARBON_MOL_PER_LOG = 6 * CELLULOSE_MOL - CHARCOAL_PIECE_MOL * CHARCOAL_PER_LOG
            - 0.1 * 0.7 * LOG_GRAMS / TRTRSubstances.CARBON.molarMass() - METHANOL_GRAMS_PER_LOG / 32.04 - 2 * ACETIC_ACID_GRAMS_PER_LOG / 60.05;

    /** 扩展点（脚本）：往柴堆闷烧的反应表末尾加一条反应。 */
    public static synchronized void registerReaction(com.trtr.chem.Reaction reaction) {
        BURNING.register(reaction);
    }

    /** 柴堆闷烧此刻实际求解用的反应表。 */
    public static java.util.List<com.trtr.chem.Reaction> reactions() {
        return BURNING.all();
    }

    public static Mixture fresh() {
        return Mixture.of(HEAP_TEMPERATURE_K, TRTRSubstances.CELLULOSE, CELLULOSE_MOL);
    }

    public static double oxygenPerStep(int openFaces) {
        return SEALED_LEAK_MOL + OPEN_FACE_MOL * openFaces;
    }

    /** 一步闷烧：加入漏进来的氧气，求解，排走气体。 */
    public static Mixture burnStep(Mixture heap, int openFaces) {
        return burnBatch(heap, 1, openFaces);
    }

    /** 固定炭窑等多柴堆规模的一步闷烧：氧气与规模成比例，与单堆同一本账。 */
    public static Mixture burnBatch(Mixture heap, double batches, int openFaces) {
        Mixture withAir = heap.atTemperature(HEAP_TEMPERATURE_K).plus(TRTRSubstances.OXYGEN, batches * oxygenPerStep(openFaces));
        return BURNING.settle(withAir).withoutGases();
    }

    /** 湿柴堆一步赶得走多少水，kg。 */
    public static final double DRIED_PER_STEP_KG = 0.35;

    /** 赶走 kg 的水，得先烧掉够热的木头。 */
    public static Mixture driedOut(Mixture heap, double kg) {
        double wood = kg * WoodDrying.BOIL_J_PER_KG / Combustion.joules(Mixture.of(HEAP_TEMPERATURE_K, TRTRSubstances.CELLULOSE, 1));
        return heap.plus(TRTRSubstances.CELLULOSE, -Math.min(wood, heap.amountOf(TRTRSubstances.CELLULOSE)));
    }

    /** 收尾：余下的木材全部热解。 */
    public static Mixture finish(Mixture heap) {
        return TRTRReactions.WOOD_PYROLYSIS.solve(heap.atTemperature(HEAP_TEMPERATURE_K)).output().withoutGases();
    }

    public static int charcoalPieces(Mixture finished) {
        return (int) Math.floor(finished.amountOf(TRTRSubstances.CARBON) / CHARCOAL_PIECE_MOL + 1e-9);
    }

    /** 全程敞开面数不变时的结果，供测试和文档参考值使用。 */
    public static int simulate(int openFaces) {
        Mixture heap = fresh();
        for (int step = 0; step < STEPS; step++) {
            heap = burnStep(heap, openFaces);
        }
        return charcoalPieces(finish(heap));
    }

    /** 烧成的炭堆从闷烧的温度凉到 endK 要多少刻：与炉子熄火后同一条冷却曲线。周围本来就这么热，返回 0。 */
    public static int coolingTicks(double ambientK, double endK) {
        return endK <= ambientK ? 0 : (int) Math.ceil(20 * Math.log((HEAP_TEMPERATURE_K - ambientK) / (endK - ambientK)) / com.trtr.chem.Heat.COOLING_RATE);
    }

    private CharcoalHeap() {}
}
