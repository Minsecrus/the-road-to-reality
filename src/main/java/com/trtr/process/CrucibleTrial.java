package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 坩埚炉的试算（docs/056 点火前能算，动手后能补救）：把此刻的炉子抄一份，合着盖往下走，走的就是 {@link FurnaceModel#step}，
 * 所以算出来的和真烧的是同一回事。客户端画虚影和标尺用它，服务端 Shift 添料时用它算该送几块。
 */
public final class CrucibleTrial {
    /** 化开以后还要稳住这么多秒才算烧得成：揭盖、对准范、倒铜要这点工夫。 */
    public static final int POURING_SECONDS = 20;
    /** 还原炭只差这么一点（四分之一块）不催人添：那点铜留在渣里，不值得再开一次盖。 */
    private static final double SLACK_MOL = CharcoalHeap.CHARCOAL_PIECE_MOL / 4;
    /** 一秒变不了这么多，炉温就算到顶了。 */
    private static final double STEADY_K = 0.05;
    /** 料全部还原看的温度：鼓风烧木炭到得了，铜、锡、铅的氧化物都还原得了。 */
    private static final double REDUCED_K = 1400;
    /**
     * 眼睛分辨成色的细度。矿块分得出贫、中、富三档，相邻两档含铜差四成；锅里的料是按量画的，比一块矿看得细一倍，
     * 所以一格是四成的一半（比例上取平方根）。
     */
    private static final double EYE = Math.sqrt(Ores.malachite(Ores.Grade.RICH).amountOf(TRTRSubstances.MALACHITE)
            / Ores.malachite(Ores.Grade.MEDIUM).amountOf(TRTRSubstances.MALACHITE));

    /**
     * @param molten    已经化开，下面几项缺料都是 0
     * @param charcoal  坩埚里还缺几块还原用的木炭
     * @param fuel      火膛缺的是哪种燃料
     * @param fuelShort 还缺几份；再加也化不开时是 0，看 needK 和 blownK 的差
     * @param needK     这锅料化开要的温度
     * @param stillK    照现在的备料（缺的补齐，怎么也化不开就按装满算），不鼓风烧得到的炉温；没有燃料是 0
     * @param blownK    同上，一直鼓着风
     * @param blast     不鼓风化不开
     */
    public record Plan(boolean molten, int charcoal, FurnaceFuel fuel, int fuelShort, double needK, double stillK, double blownK, boolean blast) {}

    /** 能倒出多少金属，mol。化开了两个数相等；没化开时是眼睛估的下界和上界。 */
    public record Yield(double sure, double most) {
        public boolean exact() {
            return most - sure < 1e-9;
        }
    }

    private record Run(boolean melted, double needK) {}

    public static Plan plan(FurnaceModel now, FurnaceParams params) {
        Crucible pot = new Crucible(now);
        boolean molten = pot.molten(now.temperature());
        int charcoal = pot.isEmpty() || molten ? 0 : pieces(Crucible.reductantRoom(now.contents().plus(TRTRSubstances.CARBON, SLACK_MOL)));
        FurnaceFuel kind = onlyFirewood(now) ? FurnaceFuel.FIREWOOD : FurnaceFuel.CHARCOAL;
        int missing = 0, stocked = 0;
        boolean blast = false;
        double need = pot.metal().totalMoles() > 1e-6 ? pot.liquidus() : TRTRSubstances.COPPER.meltK();
        if (!molten && !pot.isEmpty()) {
            // The charcoal the ore still wants is counted as there: what is short in the pot and under it are shown apart.
            FurnaceModel ready = copy(now);
            ready.setContents(now.contents().plus(TRTRSubstances.CARBON, charcoal * CharcoalHeap.CHARCOAL_PIECE_MOL));
            int room = Math.max(0, params.fuelCapacity() - now.fuelCount());
            Run full = melt(ready, params, kind, room, false);
            if (!full.melted && kind != FurnaceFuel.CHARCOAL) {
                kind = FurnaceFuel.CHARCOAL;
                full = melt(ready, params, kind, room, false);
            }
            if (!full.melted && params.blastAllowed()) {
                blast = true;
                full = melt(ready, params, kind, room, true);
            }
            if (!Double.isNaN(full.needK)) need = full.needK;
            if (full.melted) {
                int low = 0, high = room;
                while (low < high) {
                    int middle = (low + high) / 2;
                    if (melt(ready, params, kind, middle, blast).melted) high = middle; else low = middle + 1;
                }
                missing = low;
            }
            stocked = full.melted ? missing : room; // out of reach: show how far a full firebox gets
        }
        return new Plan(molten, charcoal, kind, missing, need,
                peak(now, params, kind, stocked, false), peak(now, params, kind, stocked, true), blast);
    }

    public static Yield yield(FurnaceModel now) {
        Crucible pot = new Crucible(copy(now));
        if (pot.molten(now.temperature())) return new Yield(pot.pourable(), pot.pourable());
        pot.step(REDUCED_K, false);
        double pourable = pot.pourable();
        if (pourable < 1e-6) return new Yield(0, 0);
        if (pot.slag().totalMoles() < 1e-6) return new Yield(pourable, pourable); // clean metal put back: the pieces can be counted
        // The bounds are the edges of the step the eye can tell, not the true figure give or take: they do not move until the look does.
        double step = Math.floor(Math.log(pourable) / Math.log(EYE) + 1e-9);
        return new Yield(Math.pow(EYE, step), Math.pow(EYE, step + 1));
    }

    private static int pieces(double mol) {
        return (int) Math.round(mol / CharcoalHeap.CHARCOAL_PIECE_MOL);
    }

    private static boolean onlyFirewood(FurnaceModel now) {
        return now.burning() != FurnaceFuel.CHARCOAL && now.fuelCount(FurnaceFuel.CHARCOAL) == 0
                && (now.burning() == FurnaceFuel.FIREWOOD || now.fuelCount(FurnaceFuel.FIREWOOD) > 0);
    }

    private static FurnaceModel copy(FurnaceModel now) {
        FurnaceModel out = new FurnaceModel();
        out.restore(now.temperature(), now.burning(), now.burnLeft(), now.isLit(), now.blastSeconds(), now.liningWear());
        now.fuelBed().forEach(out::setFuel);
        out.setContents(now.contents());
        return out;
    }

    private static FurnaceModel stoked(FurnaceModel now, FurnaceFuel fuel, int extra) {
        FurnaceModel out = copy(now);
        out.setFuel(fuel, out.fuelCount(fuel) + extra);
        out.ignite();
        return out;
    }

    private static void second(FurnaceModel model, FurnaceParams params, boolean blast) {
        if (blast && model.blastSeconds() < FurnaceModel.BLAST_PER_PUMP) model.pump();
        model.step(params, false);
    }

    /** 添上这么多燃料，合着盖烧下去，化不化得开。 */
    private static Run melt(FurnaceModel now, FurnaceParams params, FurnaceFuel fuel, int extra, boolean blast) {
        FurnaceModel model = stoked(now, fuel, extra);
        Crucible pot = new Crucible(model);
        int held = 0;
        while (model.isLit() && held < POURING_SECONDS) {
            double before = model.temperature();
            second(model, params, blast);
            if (pot.molten(model.temperature())) held++;
            else if (Math.abs(model.temperature() - before) < STEADY_K) break; // as hot as it gets
        }
        return new Run(held >= POURING_SECONDS, pot.metal().totalMoles() > 1e-6 ? pot.liquidus() : Double.NaN);
    }

    /** 这样烧下去炉温到得了哪里。正从更高处往下凉的，算凉到的那个温度。 */
    private static double peak(FurnaceModel now, FurnaceParams params, FurnaceFuel fuel, int extra, boolean blast) {
        FurnaceParams heat = params.toBuilder().reactions(null).build(); // the charge does not change the heat
        FurnaceModel model = stoked(now, fuel, extra);
        double peak = 0;
        while (model.isLit()) {
            double before = model.temperature();
            second(model, heat, blast);
            if (model.burning() != null) peak = Math.max(peak, Math.min(model.temperature(), heat.targetK(model.burning(), blast)));
            if (Math.abs(model.temperature() - before) < STEADY_K) break;
        }
        return peak;
    }

    private CrucibleTrial() {}
}
