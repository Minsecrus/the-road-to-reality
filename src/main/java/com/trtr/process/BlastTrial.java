package com.trtr.process;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastFurnaceRules.Result;
import com.trtr.process.BlastFurnaceRules.State;

/**
 * 高炉的试算：料柱一层一层问 {@link BlastFurnaceRules#solve}，和炉子每秒问的是同一条规则，只是提前问。高炉里改不动已经装进去的层，
 * 要紧的是最上面那一批还没压住的：还差几块焦、几块石灰石。
 */
public final class BlastTrial {
    /** 再多也没有用：一批料里加到这么多块还不够，问题就不在它身上（风没来、矿里没铁）。 */
    private static final int HOPELESS = 1 << 12;

    /**
     * 一层料走到炉缸会怎样。
     *
     * @param ironMol 出多少铁，slagMol 出多少渣；state 是 FROZEN 时都是 0
     * @param seconds 这么大的风，吃完它要几秒
     */
    public record Layer(State state, double silicon, double basicity, double hearthK, double ironMol, double slagMol, int seconds) {}

    /**
     * @param layers    从下往上，和料柱一一对着
     * @param coke      最上面那一批还差几块焦
     * @param flux      还差几块熔剂
     * @param tooBasic  熔剂多了，渣熔不开：要添矿，或者带砂的矿
     * @param ironFull  多少秒后铁水淹到风口，不会是 −1；slagFull 是渣
     * @param ironMol   现有的料一共还出多少铁
     */
    public record Plan(List<Layer> layers, int coke, int flux, boolean tooBasic, int ironFull, int slagFull, double ironMol) {
        /** 最上面一批，没有料是 null。 */
        public Layer top() {
            return layers.isEmpty() ? null : layers.getLast();
        }
    }

    /**
     * @param column     从下往上
     * @param ratio      鼓风机的转速比；没有风时按满风算，界面另外说没有风
     * @param cokePiece  一块焦、一块熔剂的成分：添的就是玩家手边那一种
     * @param ironRoomMol 炉缸里还容得下多少铁、多少渣
     */
    public static Plan plan(List<Burden> column, double blastK, int height, double ratio, Mixture cokePiece, Mixture fluxPiece, double ironRoomMol, double slagRoomMol) {
        double blown = ratio > 0 ? ratio : 1;
        List<Layer> layers = new ArrayList<>();
        double iron = 0, slag = 0, seconds = 0;
        int ironFull = -1, slagFull = -1;
        for (Burden batch : column) {
            Layer layer = layer(batch, blastK, height, blown);
            layers.add(layer);
            if (ironFull < 0 && iron + layer.ironMol > ironRoomMol) ironFull = (int) (seconds + layer.seconds * (ironRoomMol - iron) / layer.ironMol);
            if (slagFull < 0 && slag + layer.slagMol > slagRoomMol) slagFull = (int) (seconds + layer.seconds * (slagRoomMol - slag) / layer.slagMol);
            iron += layer.ironMol;
            slag += layer.slagMol;
            seconds += layer.seconds;
        }
        int coke = 0, flux = 0;
        boolean tooBasic = false;
        if (!column.isEmpty() && BlastFurnaceRules.ironMol(column.getLast().ore()) > 1e-9) {
            Burden batch = column.getLast();
            tooBasic = BlastFurnaceRules.basicity(batch) > BlastFurnaceRules.MAX_BASICITY + 1e-9;
            // The ash of the coke wants flux and the flux wants heat: a round of each settles it.
            for (int round = 0; round < 3; round++) {
                int lime = flux;
                coke = fewest(n -> burns(with(batch, cokePiece, n, fluxPiece, lime), blastK, height, blown));
                int fuel = coke;
                flux = tooBasic ? 0 : fewest(n -> BlastFurnaceRules.basicity(with(batch, cokePiece, fuel, fluxPiece, n)) >= BlastFurnaceRules.MIN_BASICITY - 1e-9);
                if (flux == lime) break;
            }
        }
        return new Plan(List.copyOf(layers), coke, flux, tooBasic, ironFull, slagFull, iron);
    }

    private static Layer layer(Burden batch, double blastK, int height, double ratio) {
        Result result = BlastFurnaceRules.solve(batch, blastK, height, ratio);
        if (result.fraction() <= 0) { // the bed of coke put in first, or a batch the hearth will not melt
            double carbon = batch.coke().amountOf(TRTRSubstances.CARBON);
            return new Layer(result.state(), 0, result.basicity(), result.hearthK(), 0, 0,
                    result.state() == State.IDLE ? (int) Math.ceil(carbon / (2 * BlastFurnaceRules.blastOxygen(blastK, ratio))) : 0);
        }
        return new Layer(result.state(), result.siliconPercent(), result.basicity(), result.hearthK(), result.hotMetal().amountOf(TRTRSubstances.IRON) / result.fraction(),
                result.slag().totalMoles() / result.fraction(), (int) Math.ceil(1 / result.fraction()));
    }

    /** 这一批够热：炉缸不偏冷。熔剂眼下多了是另一回事，只按化得开的那么多算，不然一块焦配一批石灰石冻住了，也会当成不缺焦。 */
    private static boolean burns(Burden batch, double blastK, int height, double ratio) {
        double basicity = BlastFurnaceRules.basicity(batch);
        Burden runs = basicity <= BlastFurnaceRules.MAX_BASICITY ? batch
                : new Burden(batch.ore(), batch.coke(), batch.flux().scaled(0.999 * BlastFurnaceRules.MAX_BASICITY / basicity));
        return BlastFurnaceRules.solve(runs, blastK, height, ratio).state() == State.RUNNING;
    }

    private static Burden with(Burden batch, Mixture coke, int cokes, Mixture flux, int fluxes) {
        return new Burden(batch.ore(), batch.coke().plusAll(coke.scaled(cokes)), batch.flux().plusAll(flux.scaled(fluxes)));
    }

    /** 最少几块；一块不用就是 0，加多少都没用也是 0。 */
    private static int fewest(IntPredicate enough) {
        if (enough.test(0)) return 0;
        int many = 1;
        while (!enough.test(many)) if ((many *= 2) > HOPELESS) return 0;
        return many == 1 ? 1 : FurnaceTrial.least(many, enough);
    }

    private BlastTrial() {}
}
