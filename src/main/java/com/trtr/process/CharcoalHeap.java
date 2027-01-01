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
    /** 一窑至少出这么多块炭（即全程封严）才接得到一罐木焦油。 */
    public static final int TAR_MIN_PIECES = 3;
    public static final int STEPS = 8;
    public static final int STEP_TICKS = 300;
    public static final double CELLULOSE_MOL = 8;
    public static final double HEAP_TEMPERATURE_K = 800;
    public static final double SEALED_LEAK_MOL = 2.25;
    public static final double OPEN_FACE_MOL = 1.5;
    public static final double CHARCOAL_PIECE_MOL = 10;

    private static final ReactionRegistry BURNING = TRTRReactions.heapRegistry();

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
        Mixture withAir = heap.atTemperature(HEAP_TEMPERATURE_K).plus(TRTRSubstances.OXYGEN, oxygenPerStep(openFaces));
        return BURNING.settle(withAir).withoutGases();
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
