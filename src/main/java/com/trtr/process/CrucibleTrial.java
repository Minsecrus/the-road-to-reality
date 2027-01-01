package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 坩埚炉的试算（docs/056 点火前能算，动手后能补救）：把此刻的炉子抄一份，合着盖往下走，走的就是 {@link FurnaceTrial} 那一处逐秒循环，
 * 所以算出来的和真烧的是同一回事。客户端画虚影和标尺用它，服务端 Shift 添料时用它算该送几块。
 */
public final class CrucibleTrial {
    /** 化开以后还要稳住这么多秒才算烧得成：揭盖、对准范、倒铜要这点工夫。 */
    public static final int POURING_SECONDS = 20;
    /** 还原炭只差这么一点（四分之一块）不催人添：那点铜留在渣里，不值得再开一次盖。 */
    private static final double SLACK_MOL = CharcoalHeap.CHARCOAL_PIECE_MOL / 4;
    /** 料全部还原看的温度：鼓风烧木炭到得了，铜、锡、铅的氧化物都还原得了。 */
    private static final double REDUCED_K = 1400;

    /**
     * @param molten    已经化开，下面几项缺料都是 0
     * @param charcoal  坩埚里还缺几块还原用的木炭
     * @param fuel      火膛缺的是哪种燃料
     * @param fuelShort 还缺几份；再加也化不开时是 0，看 needK 和 blownK 的差
     * @param needK     这锅料化开要的温度；空锅、炼不出金属的料是 0
     * @param stillK    照现在的备料（缺的补齐，怎么也化不开就按装满算），不鼓风烧得到的炉温；没有燃料是 0
     * @param blownK    同上，一直鼓着风
     * @param blast     不鼓风化不开
     */
    public record Plan(boolean molten, int charcoal, FurnaceFuel fuel, int fuelShort, double needK, double stillK, double blownK, boolean blast) {}

    /** 合着盖烧着的一锅：记下化开以后稳了几秒。 */
    private static final class Melt implements FurnaceTrial.Charge {
        private final Crucible pot;
        private final boolean blown;
        private int held;

        Melt(FurnaceModel furnace, boolean blown) {
            pot = new Crucible(furnace);
            this.blown = blown;
        }

        @Override
        public Melt copy() {
            throw new UnsupportedOperationException("the pot belongs to one furnace");
        }

        @Override
        public void second(FurnaceModel furnace, FurnaceParams params) {
            if (pot.molten(furnace.temperature())) held++;
        }

        boolean ready() {
            return held >= POURING_SECONDS;
        }

        @Override
        public boolean done(FurnaceModel furnace) {
            return ready();
        }

        @Override
        public boolean settled(FurnaceModel furnace, FurnaceTrial.Setup setup) {
            return ready() || !furnace.isLit() || !pot.molten(furnace.temperature()) && spent(furnace, setup.params(), blown);
        }

        @Override
        public double[] needsK() {
            return new double[] {pot.liquidus()};
        }

        double needK() {
            return pot.metal().totalMoles() > 1e-6 ? pot.liquidus() : Double.NaN;
        }
    }

    /** 只看炉温到得了哪里。正从更高处往下凉的，算凉到的那个温度。 */
    private static final class Reach implements FurnaceTrial.Charge {
        private final boolean blown;
        private double reached;

        Reach(boolean blown) {
            this.blown = blown;
        }

        @Override
        public Reach copy() {
            return new Reach(blown);
        }

        @Override
        public void second(FurnaceModel furnace, FurnaceParams params) {
            if (furnace.burning() != null) reached = Math.max(reached, Math.min(furnace.temperature(), params.targetK(furnace.burning(), blown)));
        }

        @Override
        public boolean done(FurnaceModel furnace) {
            return false;
        }

        @Override
        public boolean settled(FurnaceModel furnace, FurnaceTrial.Setup setup) {
            return !furnace.isLit() || spent(furnace, setup.params(), blown);
        }

        @Override
        public double[] needsK() {
            return new double[0];
        }
    }

    public static Plan plan(FurnaceModel now, FurnaceParams params) {
        Crucible pot = new Crucible(now);
        boolean molten = pot.molten(now.temperature());
        int charcoal = pot.isEmpty() || molten ? 0 : pieces(Crucible.reductantRoom(now.contents().plus(TRTRSubstances.CARBON, SLACK_MOL)));
        FurnaceFuel kind = onlyFirewood(now) ? FurnaceFuel.FIREWOOD : FurnaceFuel.CHARCOAL;
        int missing = 0, stocked = 0;
        boolean blast = false;
        double need = pot.metal().totalMoles() > 1e-6 ? pot.liquidus() : 0;
        if (!molten && !pot.isEmpty()) {
            // The charcoal the ore still wants is counted as there: what is short in the pot and under it are shown apart.
            FurnaceModel ready = now.copy();
            ready.setContents(now.contents().plus(TRTRSubstances.CARBON, charcoal * CharcoalHeap.CHARCOAL_PIECE_MOL));
            int room = Math.max(0, params.fuelCapacity() - now.fuelCount());
            Melt full = melt(ready, params, kind, room, false);
            if (!full.ready() && kind != FurnaceFuel.CHARCOAL) {
                kind = FurnaceFuel.CHARCOAL;
                full = melt(ready, params, kind, room, false);
            }
            if (!full.ready() && params.blastAllowed()) {
                blast = true;
                full = melt(ready, params, kind, room, true);
            }
            if (!Double.isNaN(full.needK())) need = full.needK();
            if (full.ready() && !melt(ready, params, kind, 0, blast).ready()) {
                FurnaceFuel stoked = kind;
                boolean blown = blast;
                missing = FurnaceTrial.least(room, extra -> melt(ready, params, stoked, extra, blown).ready());
            }
            stocked = full.ready() ? missing : room; // out of reach: show how far a full firebox gets
        }
        return new Plan(molten, charcoal, kind, missing, need,
                peak(now, params, kind, stocked, false), peak(now, params, kind, stocked, true), blast);
    }

    /** 锅里现有的炭把料还原完以后的那只坩埚：炼出来的是什么金属、有多少，都从它看。化开了就是现在这一锅。 */
    public static Crucible finished(FurnaceModel now) {
        Crucible pot = new Crucible(now.copy());
        if (!pot.molten(now.temperature())) pot.step(REDUCED_K, false);
        return pot;
    }

    /** 这一锅能倒出多少：化开了是准数；回炉的干净金属数得清；还在矿里的只能估。 */
    public static PourEstimate pour(FurnaceModel now) {
        Crucible pot = finished(now);
        boolean counted = new Crucible(now).molten(now.temperature()) || pot.slag().totalMoles() < 1e-6;
        return counted ? PourEstimate.measured(pot.pourable()) : PourEstimate.byEye(pot.pourable());
    }

    private static int pieces(double mol) {
        return (int) Math.round(mol / CharcoalHeap.CHARCOAL_PIECE_MOL);
    }

    private static boolean onlyFirewood(FurnaceModel now) {
        return now.burning() != FurnaceFuel.CHARCOAL && now.fuelCount(FurnaceFuel.CHARCOAL) == 0
                && (now.burning() != null && now.burning().wood() || now.fuelCount(FurnaceFuel.FIREWOOD) + now.fuelCount(FurnaceFuel.GREEN_FIREWOOD) > 0);
    }

    private static FurnaceTrial.Setup shut(FurnaceParams params, boolean blown) {
        return new FurnaceTrial.Setup(params, false, blown ? FurnaceTrial.Tending.BLOWN : FurnaceTrial.Tending.NONE);
    }

    /**
     * 再烧也不会更热了：到了模型给这种燃料的目标温度，火膛里也没有火焰更高的等着接上。只用来少走几步；
     * 看的是目标温度，不看炉温还动不动，所以料吸热熔化、炉温停住的时候不会误当成到头。
     */
    private static boolean spent(FurnaceModel model, FurnaceParams params, boolean blast) {
        FurnaceFuel burning = model.burning();
        return burning != null && model.temperature() >= params.targetK(burning, blast) - 1
                && model.fuelBed().keySet().stream().noneMatch(next -> next.flameK() > burning.flameK());
    }

    /** 添上这么多燃料，合着盖烧下去，化不化得开。 */
    private static Melt melt(FurnaceModel now, FurnaceParams params, FurnaceFuel fuel, int extra, boolean blast) {
        FurnaceModel model = FurnaceTrial.stoked(now, fuel, extra);
        Melt charge = new Melt(model, blast);
        FurnaceTrial.drive(model, shut(params, blast), charge, true);
        return charge;
    }

    /** 这样烧下去炉温到得了哪里。 */
    private static double peak(FurnaceModel now, FurnaceParams params, FurnaceFuel fuel, int extra, boolean blast) {
        Reach charge = new Reach(blast);
        FurnaceParams heat = params.toBuilder().reactions(null).build(); // what the charge turns into does not change the heat
        FurnaceTrial.drive(FurnaceTrial.stoked(now, fuel, extra), shut(heat, blast), charge, true);
        return charge.reached;
    }

    private CrucibleTrial() {}
}
