package com.trtr.process;

import java.util.function.IntPredicate;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRReactions;
import com.trtr.process.LimeShaft.Pieces;

/**
 * 竖窑料柱的试算：把窑和料柱抄一份，走 {@link FurnaceTrial} 那一处逐秒循环，每秒做的就是窑自己的一秒和 {@link LimeShaft#second}。
 * 省不省炭也这样量出来：同一座窑，从凉的烧一柱就停，和一直添着烧，各烧掉多少炭、出多少灰，一除就是。
 */
public final class LimeTrial<W> {
    /** 连着烧时，先让窑走稳、再量的石头各有几柱。 */
    private static final int SETTLING = 1, MEASURED = 2;
    /** 一柱石头烧这么久还落不完就不等了，秒：这座窑烧不到火候。 */
    private static final int PATIENCE = 7200;
    /** 点火用的炭，块：够把火接到料柱里的炭上。 */
    private static final int KINDLING = 4;

    /**
     * 眼下这一柱烧得怎样。
     *
     * @param stones  料柱里还有几块没落下来的石头
     * @param missing 还缺几块炭才烧得透它们
     * @param seconds 多少秒后最后一块落下来；烧不透是 0
     * @param through 添上 missing 块就烧得透
     */
    public record Plan(int stones, int missing, int seconds, boolean through) {}

    /** 一块石头几块炭：once 是凉窑烧一柱就停，going 是一直添着；烧不成是 −1。 */
    public record Thrift(double once, double going) {}

    private final Pieces<W> rules;
    private final WareFiring<W> known;
    private final W stone, charcoal;

    /** stone 和 charcoal 是添料用的一件石灰岩、一块木炭。 */
    public LimeTrial(Pieces<W> rules, W stone, W charcoal) {
        this.known = new WareFiring<>(rules);
        this.rules = remembering(rules, known.remembering());
        this.stone = known.one(stone);
        this.charcoal = known.one(charcoal);
    }

    private static <W> Pieces<W> remembering(Pieces<W> rules, WareFiring.Wares<W> known) {
        return new Pieces<>() {
            private final java.util.Map<W, FurnaceFuel> fuels = new java.util.IdentityHashMap<>();

            @Override
            public FurnaceFuel fuel(W piece) {
                if (fuels.size() > 256) fuels.clear();
                return fuels.computeIfAbsent(piece, rules::fuel);
            }

            @Override
            public boolean stone(W piece) {
                return rules.stone(piece);
            }

            @Override
            public W fired(W ware, double temperatureK, boolean smothered) {
                return known.fired(ware, temperatureK, smothered);
            }

            @Override
            public int soakSeconds(W ware) {
                return rules.soakSeconds(ware);
            }

            @Override
            public double heat(W before, W after) {
                return known.heat(before, after);
            }

            @Override
            public Mixture load(W ware) {
                return known.load(ware);
            }

            @Override
            public boolean finished(W ware, boolean smothered) {
                return known.finished(ware, smothered);
            }

            @Override
            public boolean same(W a, W b) {
                return rules.same(a, b);
            }
        };
    }

    private final class Burn implements FurnaceTrial.Charge, FurnaceTrial.Tending {
        private final LimeShaft<W> shaft;
        private final int capacity;
        private final Mixture[] shelves;
        private final double ambientK;
        /** 一直添着，烧到落下这么多块为止；0 是烧完这一柱。 */
        private final int until;
        private int fallen, seconds, next, weighed = -1;
        private double put;
        private Mixture[] loads = {};

        Burn(LimeShaft<W> shaft, int capacity, Mixture[] shelves, double ambientK, int until) {
            this.shaft = shaft;
            this.capacity = capacity;
            this.shelves = shelves;
            this.ambientK = ambientK;
            this.until = until;
        }

        @Override
        public FurnaceTrial.Charge copy() {
            throw new UnsupportedOperationException("one column, one kiln");
        }

        @Override
        public FurnaceParams params(FurnaceParams here) {
            return LimeShaft.covered(here, shaft.size(), capacity);
        }

        /** 一块石头配几块炭，轮着往顶上添满。 */
        void fill() {
            for (; shaft.size() < capacity; next++) {
                boolean isStone = next % (1 + LimeRules.CHARCOAL_PER_STONE) == 0;
                shaft.charge(isStone ? stone : charcoal, capacity);
                if (!isStone) put += rules.fuel(charcoal).joules();
            }
        }

        private Mixture[] loads(FurnaceModel furnace) {
            if (weighed == shaft.changes() && loads.length == furnace.tiers()) return loads;
            weighed = shaft.changes();
            loads = new Mixture[furnace.tiers()];
            for (int tier = 0; tier < loads.length; tier++) {
                loads[tier] = shaft.load(tier, loads.length);
                if (tier < shelves.length) loads[tier] = loads[tier].plusAll(shelves[tier]);
            }
            return loads;
        }

        /** 照看：添满，新添的是凉的。 */
        @Override
        public void second(FurnaceModel furnace) {
            if (until > 0) fill();
            int before = weighed;
            Mixture[] now = loads(furnace);
            if (weighed != before) for (int tier = 0; tier < now.length; tier++) furnace.setWare(tier, now[tier], ambientK);
        }

        @Override
        public void second(FurnaceModel furnace, FurnaceParams params) {
            shaft.second(furnace, params, capacity, capacity, (before, after) -> {}, piece -> fallen++);
            int before = weighed;
            Mixture[] now = loads(furnace);
            if (weighed != before) for (int tier = 0; tier < now.length; tier++) furnace.recallWare(tier, now[tier], furnace.temperature(tier));
            seconds++;
        }

        @Override
        public boolean done(FurnaceModel furnace) {
            return until > 0 ? fallen >= until : shaft.stones() == 0;
        }

        @Override
        public boolean settled(FurnaceModel furnace, FurnaceTrial.Setup setup) {
            return done(furnace) || !furnace.isLit() || seconds >= PATIENCE;
        }

        @Override
        public double[] needsK() {
            return new double[] {CALCINES_K};
        }

        /** 窑里、料柱里还没烧的炭，J。 */
        double unburnt(FurnaceModel furnace) {
            double joules = furnace.burning() == null ? 0 : furnace.left() * furnace.burning().joules();
            for (var entry : furnace.fuelBed().entrySet()) joules += entry.getValue() * entry.getKey().joules();
            for (W piece : shaft.pieces()) if (rules.fuel(piece) != null) joules += rules.fuel(piece).joules();
            return joules;
        }

        Burn run(FurnaceModel furnace, FurnaceParams params) {
            furnace.divide(params);
            if (until > 0) fill();
            if (furnace.fuelCount() == 0 && furnace.burning() == null) { // the lowest charcoal comes down to the grate before there is anything to light
                shaft.second(furnace, params, capacity, capacity, (before, after) -> {}, piece -> fallen++);
            }
            FurnaceTrial.drive(furnace, FurnaceTrial.Setup.of(params).tended(this), this, true);
            return this;
        }
    }

    /** 石灰岩从这么热起分解，K。 */
    public static final double CALCINES_K = TRTRReactions.LIME_CALCINATION.condition().minTempK();

    /** 眼下这一柱。params 不含料柱盖着的那一份；shelves 是各层架子上别的东西，当一份料。 */
    public Plan plan(FurnaceModel now, LimeShaft<W> column, int capacity, FurnaceParams params, Mixture... shelves) {
        int stones = column.stones();
        if (stones == 0) return new Plan(0, 0, 0, true);
        int[] seconds = new int[1];
        IntPredicate through = extra -> {
            FurnaceModel furnace = now.copy();
            if (extra > 0) furnace.setFuel(FurnaceFuel.CHARCOAL, furnace.fuelCount(FurnaceFuel.CHARCOAL) + extra);
            LimeShaft<W> own = new LimeShaft<>(rules);
            own.restore(column.pieces().stream().map(known::one).toList(), column.soakMs());
            Burn burn = new Burn(own, capacity, shelves, params.ambientK(), 0).run(furnace, params);
            seconds[0] = burn.seconds;
            return own.stones() == 0;
        };
        if (through.test(0)) return new Plan(stones, 0, seconds[0], true);
        int room = params.fuelCapacity() - now.fuelCount();
        if (room <= 0 || !through.test(room)) return new Plan(stones, 0, 0, false);
        int missing = FurnaceTrial.least(room, through);
        through.test(missing);
        return new Plan(stones, missing, seconds[0], true);
    }

    /** 这座窑烧一块石头要几块炭。只看窑，不看里头此刻装着什么；算一次要一会儿，窑没改就别重算。 */
    public Thrift thrift(int capacity, FurnaceParams params) {
        double piece = FurnaceFuel.CHARCOAL.joules();
        Burn once = new Burn(new LimeShaft<>(rules), capacity, new Mixture[0], params.ambientK(), 0);
        once.fill();
        int stones = once.shaft.stones();
        FurnaceModel cold = at(params, params.fuelCapacity());
        double had = once.unburnt(cold);
        once.run(cold, params);
        double batch = once.shaft.stones() > 0 ? -1 : (had - once.unburnt(cold)) / piece / stones;

        FurnaceModel kept = at(params, KINDLING);
        Burn warming = new Burn(new LimeShaft<>(rules), capacity, new Mixture[0], params.ambientK(), SETTLING * stones).run(kept, params);
        if (warming.fallen < SETTLING * stones) return new Thrift(batch, -1);
        Burn steady = new Burn(warming.shaft, capacity, new Mixture[0], params.ambientK(), MEASURED * stones);
        steady.next = warming.next;
        double before = steady.unburnt(kept);
        steady.run(kept, params);
        return new Thrift(batch, steady.fallen < MEASURED * stones ? -1 : (before + steady.put - steady.unburnt(kept)) / piece / steady.fallen);
    }

    private static FurnaceModel at(FurnaceParams params, int charcoal) {
        FurnaceModel model = new FurnaceModel();
        model.startAt(params.ambientK());
        model.setFuel(FurnaceFuel.CHARCOAL, charcoal);
        return model;
    }
}
