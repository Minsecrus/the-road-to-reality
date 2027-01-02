package com.trtr.process;

import com.trtr.chem.IronChemistry;
import com.trtr.process.BloomeryRules.Outcome;

/**
 * 块炼炉的试算：把此刻的炉子和料柱抄一份，风箱一直压着，往下走到料走完。走的是 {@link FurnaceTrial} 那一处逐秒循环，
 * 每秒做的就是 {@link ShaftFurnace} 的前一步、炉子的一步、后一步，和真炉子一样。渣快淹到风口时当有人去放了渣。
 */
public final class BloomeryTrial {
    /** 渣涨到风口的七成就去放：再等就来不及了。试算按这个算要放几回，界面也在这里亮出渣口。 */
    public static final double TAP_AT = 0.7;
    /** 渣化得开、流得动的炉缸：低于它，落下来的矿就结成瘤。 */
    public static final double SLAG_RUNS_K = IronChemistry.FAYALITE_FORMATION.condition().minTempK();

    public enum State {
        /** 没有料，也没有铁坯。 */
        EMPTY,
        /** 只有炭：在烘炉。 */
        HEATING,
        /** 出得了铁坯。 */
        GOOD,
        /** 料没走完炭就先烧光了：再添几块。 */
        SHORT,
        /** 结瘤：炉缸不够热，渣化不开。 */
        COLD,
        /** 太热，炭太多：铁化成生铁流走了。 */
        CAST,
        /** 料走完了，铁坯在炉缸里。 */
        DONE
    }

    /**
     * @param charcoal 还缺几块炭：烘炉时是烧到热透还缺的，装了矿以后是料走完还缺的（结瘤的一炉也可能缺，补上也救不了那几层）
     * @param ironMol  铁坯里有多少金属铁
     * @param castMol  化成生铁流走多少
     * @param chilled  有几层料落进了不够热的炉缸，铁坯里夹着生料
     * @param seconds  多少秒后料走完（烘炉时是热透）
     * @param firstTap 多少秒后要放第一次渣，不用放是 −1
     * @param taps     一共要放几次
     * @param peakK    风口前最热到多少
     */
    public record Plan(State state, int charcoal, Outcome outcome, double ironMol, double castMol, double carbonPercent, double slagPercent,
            int chilled, int seconds, int firstTap, int taps, double peakK) {}

    /** 一炉：风箱的节拍、料柱、出渣都在里面。 */
    private static final class Smelt implements FurnaceTrial.Charge, FurnaceTrial.Tending {
        private final ShaftFurnace shaft;
        private final int bellows;
        private final boolean heating;
        private int seconds, chilled, firstTap = -1, taps;

        Smelt(ShaftFurnace shaft, int bellows, boolean heating) {
            this.shaft = shaft;
            this.bellows = bellows;
            this.heating = heating;
        }

        @Override
        public Smelt copy() {
            throw new UnsupportedOperationException("the burden belongs to one furnace");
        }

        /** 炉子走一秒之前：一只风箱五秒一下，不断风。 */
        @Override
        public void second(FurnaceModel furnace) {
            for (int tuyere = 0; tuyere < bellows && seconds % FurnaceModel.BLAST_PER_PUMP == 0; tuyere++) shaft.pump(tuyere);
            shaft.beforeStep(furnace);
        }

        @Override
        public void second(FurnaceModel furnace, FurnaceParams params) {
            ShaftFurnace.Descent fell = shaft.afterStep(furnace);
            seconds++;
            if (fell != null && !fell.slagFlowed()) chilled++;
            if (shaft.slagLevel() >= TAP_AT && furnace.temperature() >= BloomeryRules.SLAG_FREEZE_K) {
                shaft.tapSlag();
                shaft.tapMelt();
                if (taps++ == 0) firstTap = seconds;
            }
        }

        @Override
        public boolean done(FurnaceModel furnace) {
            return heating ? furnace.temperature() >= BloomeryRules.HOT_THROUGH_K : shaft.layerCount() == 0;
        }

        @Override
        public boolean settled(FurnaceModel furnace, FurnaceTrial.Setup setup) {
            return !furnace.isLit() || done(furnace);
        }

        @Override
        public double[] needsK() {
            return new double[] {heating ? BloomeryRules.HOT_THROUGH_K : SLAG_RUNS_K};
        }
    }

    private record Run(Smelt smelt, FurnaceTrial.Outcome outcome) {}

    /**
     * @param params  这一秒真正用的参数（{@code stepParams}）
     * @param bellows 接着几只风箱；一只都没有时按一只算，界面另外说缺风箱
     * @param height  内膛几格高：还添得下几块炭由它定
     */
    public static Plan plan(FurnaceModel now, ShaftFurnace burden, FurnaceParams params, int bellows, int height) {
        int ore = burden.layers().stream().mapToInt(ShaftFurnace.Layer::ore).sum(), blown = Math.max(1, bellows);
        if (burden.layerCount() == 0) {
            boolean bloom = burden.hasBloom();
            return new Plan(bloom ? State.DONE : State.EMPTY, 0, burden.outcome(), burden.bloomIronMol(), burden.meltIronMol(), burden.bloomCarbonPercent(),
                    burden.bloomSlagPercent(), 0, 0, -1, 0, now.temperature());
        }
        boolean heating = ore == 0 && !burden.hasBloom();
        Run run = run(now, burden, params, blown, 0, heating);
        int missing = 0;
        if (!run.outcome.fired()) {
            int room = room(burden, height);
            if (room > 0 && run(now, burden, params, blown, room, heating).outcome.fired()) {
                missing = FurnaceTrial.least(room, extra -> run(now, burden, params, blown, extra, heating).outcome.fired());
                run = run(now, burden, params, blown, missing, heating);
            }
        }
        ShaftFurnace end = run.smelt.shaft;
        Outcome outcome = end.outcome();
        State state = heating ? State.HEATING : outcome == Outcome.COLD || outcome == Outcome.NONE ? State.COLD
                : missing > 0 || !run.outcome.fired() ? State.SHORT : outcome == Outcome.CAST_IRON ? State.CAST : State.GOOD;
        return new Plan(state, missing, outcome, end.bloomIronMol(), end.meltIronMol() + end.castIronTapped(), end.bloomCarbonPercent(), end.bloomSlagPercent(),
                run.smelt.chilled, run.outcome.firedAfter(), run.smelt.firstTap, run.smelt.taps, run.outcome.peakK());
    }

    /** 料柱顶上还码得下几块炭。 */
    private static int room(ShaftFurnace burden, int height) {
        ShaftFurnace full = burden.copy();
        int room = 0;
        while (full.charge(FurnaceFuel.CHARCOAL.made(), height)) room++;
        return room;
    }

    private static Run run(FurnaceModel now, ShaftFurnace burden, FurnaceParams params, int bellows, int extra, boolean heating) {
        Smelt smelt = new Smelt(burden.copy(), bellows, heating);
        for (int i = 0; i < extra; i++) smelt.shaft.charge(FurnaceFuel.CHARCOAL.made(), Integer.MAX_VALUE / BloomeryRules.LAYERS_PER_CELL);
        FurnaceModel furnace = now.copy();
        smelt.shaft.beforeStep(furnace); // the charcoal of the column is what the torch is put to
        return new Run(smelt, FurnaceTrial.drive(furnace, new FurnaceTrial.Setup(params, false, smelt), smelt, true));
    }

    private BloomeryTrial() {}
}
