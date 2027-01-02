package com.trtr.process;

import java.util.Arrays;
import java.util.function.IntPredicate;

/**
 * 点火前的试算（docs/001 第 8 条，docs/054 第 17 条），给所有用 {@link FurnaceModel} 的炉子。把此刻的炉子抄一份，一秒一秒推到火灭炉凉：
 * 炉温、燃料、炉膛里的化学走 {@link FurnaceModel#step}，和设备每秒做的是同一件事，这里没有另外的公式。
 * <p>
 * 炉子之间不同的只有三样，由设备给出：参数和怎么照看（{@link Setup}）、装的是什么料、怎样算成（{@link Charge}）。
 * 一件件放进去保温的东西用现成的 {@link WareFiring}；料直接化在炉膛里的，看着 {@link FurnaceModel#contents()} 写一个 Charge 就行。
 */
public final class FurnaceTrial {
    /** 炉里的料。推算时用抄出来的一份，不动真的。 */
    public interface Charge {
        Charge copy();

        /** 炉子刚走完一秒，料跟着走一秒。料就是炉膛内容物的，化学已经在炉子的步进里算过，不用管。 */
        default void second(FurnaceModel furnace, FurnaceParams params) {}

        /** 装着的东西改了炉子自己的参数（料柱盖住窑口，火光少照出去）；这一秒就按改过的走。 */
        default FurnaceParams params(FurnaceParams here) {
            return here;
        }

        /** 此刻成了没有。 */
        boolean done(FurnaceModel furnace);

        /** 火灭炉凉以后再看一遍，还是要的那个样子。过了头、跑掉了的在这里不算成。 */
        default boolean keeps(FurnaceModel furnace) {
            return done(furnace);
        }

        /** 要烧到多热，K，从低到高；没有要烧的是空的。只用来标在火色标尺上、分清差在哪里。 */
        double[] needsK();

        /** 这些料要见空气，而这样烧的炉子给不了。 */
        default boolean starved(FurnaceParams params) {
            return false;
        }

        /** 再往下推也不会有新结果了，可以停：化开稳住了，或者烧到头也就这么热。不知道就一直推到炉凉。 */
        default boolean settled(FurnaceModel furnace, Setup setup) {
            return false;
        }

        /** 窑膛的第 tier 层照这样一直烧下去也就 steadyK 度：有没有哪一件放在它那一层永远烧不到。 */
        default boolean outOfReach(java.util.function.IntToDoubleFunction steadyK) {
            return false;
        }

        /** 里头还有没有此刻取出来会裂的东西。 */
        default boolean hot(FurnaceModel furnace) {
            return furnace.temperature() > safeK();
        }

        /** 推到这里为止，有没有哪一件是热过了头才没成的。分得清“太热”和“热得够、火不够久”。 */
        default boolean overshot() {
            return false;
        }

        /** 炉子凉到多少度，里头的东西才经得起开门取出；不怕急冷的是无穷大。 */
        default double safeK() {
            return Double.POSITIVE_INFINITY;
        }
    }

    /** 烧着的时候人（或者轴、电）每秒在旁边做什么。 */
    public interface Tending {
        /** 点了火就不管。 */
        Tending NONE = furnace -> {};
        /** 风箱一直压着。 */
        Tending BLOWN = furnace -> {
            if (furnace.blastSeconds() < FurnaceModel.BLAST_PER_PUMP) furnace.pump();
        };

        void second(FurnaceModel furnace);
    }

    /** 怎么烧：炉子的参数（气温、烟囱、风门都在里面）、炉门炉盖开着没有、怎么照看。 */
    public record Setup(FurnaceParams params, boolean open, Tending tending) {
        public static Setup of(FurnaceParams params) {
            return new Setup(params, true, Tending.NONE);
        }

        public Setup tended(Tending by) {
            return new Setup(params, open, by);
        }
    }

    /** 推到底的结果：成没成、最热到多少、多少秒后成、多少秒后凉到能放心取。 */
    public record Outcome(boolean fired, double peakK, int firedAfter, int coolAfter, boolean overshot) {}

    public enum State {
        /** 没有要烧的。 */
        IDLE,
        /** 现有的燃料够了。 */
        READY,
        /** 同样的燃料再加几份就够。 */
        SHORT,
        /** 这种燃料加满也不够热。 */
        TOO_COOL,
        /** 热是够热，可是过了头：有的矿只在一段炉温里焙得动，有的焙好了再热就跑掉。 */
        TOO_HOT,
        /** 热是够热，可是吃热的料太多，这一膛燃料添满了也烧不透：烧着再添，或者压风箱、少装些。 */
        LONG,
        /** 热是够热，可是闷着，料见不到空气。 */
        NO_AIR,
        /** 这座炉子改到最好也不够热，要换一种炉子。 */
        BEYOND
    }

    /**
     * @param needs   标尺上要标的火色，K
     * @param fuel    缺燃料时按哪种补
     * @param missing 还缺几份，只在 SHORT 时不是 0
     * @param outcome 补够以后的结果；烧不成时是加满的结果
     * @param coolNow 照现在这样放着、不另外点火，多少秒后凉到能放心取
     */
    public record Plan(double[] needs, State state, FurnaceFuel fuel, int missing, Outcome outcome, int coolNow) {
        public double hottestNeed() {
            return needs.length == 0 ? 0 : needs[needs.length - 1];
        }
    }

    /**
     * 点火前算一遍；已经点着的从这一刻接着算。
     *
     * @param best    这座炉子改到最好的样子，用最旺的燃料 hottest；不知道就给 null，那样不会答 BEYOND
     */
    public static Plan plan(FurnaceModel now, Setup setup, Charge charge, FurnaceFuel fuel, Setup best, FurnaceFuel hottest) {
        double[] needs = charge.needsK();
        int coolNow = run(now, setup, charge, false).coolAfter;
        Outcome base = run(now, setup, charge, true);
        if (needs.length == 0) return new Plan(needs, State.IDLE, fuel, 0, base, coolNow);
        if (base.fired) return new Plan(needs, State.READY, fuel, 0, base, coolNow);
        int room = Math.max(0, setup.params.fuelCapacity() - now.fuelCount());
        Outcome[] with = new Outcome[room + 1];
        with[0] = base;
        IntPredicate fires = extra -> {
            if (with[extra] == null) with[extra] = run(stoked(now, fuel, extra), setup, charge, true);
            return with[extra].fired;
        };
        double need = needs[needs.length - 1];
        int missing = 0;
        if (fires.test(room)) {
            missing = least(room, fires); // a full hearth is not too much, so neither is anything less: halve the distance
        } else if (with[room].overshot && !charge.starved(setup.params)) {
            for (int extra = 1; extra < room && missing == 0; extra++) { // a small fire may do what a full hearth overshoots
                if (fires.test(extra)) missing = extra;
                else if (with[extra].peakK > with[room].peakK - 1) break; // as hot as it gets already: more of it only burns longer
            }
        }
        if (missing > 0) return new Plan(needs, State.SHORT, fuel, missing, with[missing], coolNow);
        double blast = setup.tending == Tending.BLOWN ? FurnaceModel.STROKE_MOL / FurnaceModel.BLAST_PER_PUMP : 0;
        State state = with[room].peakK < need ? State.TOO_COOL : charge.starved(setup.params) ? State.NO_AIR
                : charge.outOfReach(tier -> setup.params.targetK(fuel, blast, tier)) ? State.TOO_COOL : with[room].overshot ? State.TOO_HOT : State.LONG;
        if (state == State.TOO_COOL && best != null) {
            FurnaceModel cold = now.copy();
            cold.fuelBed().keySet().stream().toList().forEach(kind -> cold.setFuel(kind, 0));
            if (run(stoked(cold, hottest, best.params.fuelCapacity()), best, charge, true).peakK < need) state = State.BEYOND;
        }
        return new Plan(needs, state, fuel, 0, with[room], coolNow);
    }

    /** 1 到 room 之间最少要几份；已知 room 份够、0 份不够，而且多了不会反而不够。配还原剂也用得上。 */
    public static int least(int room, IntPredicate enough) {
        int few = 0, many = room;
        while (many - few > 1) {
            int middle = (few + many) / 2;
            if (enough.test(middle)) many = middle; else few = middle;
        }
        return many;
    }

    /** 抄一份，添上这么多燃料。 */
    static FurnaceModel stoked(FurnaceModel now, FurnaceFuel fuel, int extra) {
        FurnaceModel out = now.copy();
        if (extra > 0) out.setFuel(fuel, out.fuelCount(fuel) + extra);
        return out;
    }

    /** 从这一刻一直推到火灭炉凉。light：先点上火。 */
    public static Outcome run(FurnaceModel now, Setup setup, Charge start, boolean light) {
        return drive(now.copy(), setup, start.copy(), light);
    }

    /** 同上，推的就是手里这一份：推完看得到炉子和料停在什么样子。所有试算的逐秒循环只有这一处。 */
    public static Outcome drive(FurnaceModel furnace, Setup setup, Charge charge, boolean light) {
        FurnaceParams params = setup.params;
        if (params.draughtMol() <= 0) furnace.extinguish(); // no air at all: nothing burns, and the fire would never end
        else if (light) furnace.ignite();
        double peak = furnace.temperature(), surroundings = params.targetK(null, false);
        int second = 0, hotUntil = charge.hot(furnace) ? 1 : 0, doneAfter = charge.done(furnace) ? 0 : -1;
        while ((furnace.isLit() || furnace.temperature() > surroundings + 1 && (doneAfter < 0 || charge.hot(furnace)))
                && !charge.settled(furnace, setup)) {
            setup.tending.second(furnace);
            FurnaceParams here = charge.params(params);
            furnace.step(here, setup.open);
            charge.second(furnace, here);
            second++;
            peak = Math.max(peak, furnace.temperature());
            if (charge.hot(furnace)) hotUntil = second + 1;
            if (doneAfter < 0 && charge.done(furnace)) doneAfter = second;
        }
        boolean kept = charge.keeps(furnace);
        return new Outcome(doneAfter >= 0 && kept, peak, Math.max(0, doneAfter), hotUntil, charge.overshot() || doneAfter >= 0 && !kept);
    }

    /** 几个火色去掉重复，从低到高。 */
    static double[] sorted(double... needs) {
        return Arrays.stream(needs).sorted().distinct().toArray();
    }

    private FurnaceTrial() {}
}
