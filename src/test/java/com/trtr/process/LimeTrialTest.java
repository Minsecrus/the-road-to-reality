package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Enthalpies;
import com.trtr.chem.Mixture;
import com.trtr.process.LimeTrial.Plan;
import com.trtr.process.LimeTrial.Thrift;
import org.junit.jupiter.api.Test;

/** 竖窑的料柱：试算说的，照着真烧一遍都兑现；一直添着烧比一柱一柱烧省炭。 */
class LimeTrialTest {
    private enum Piece { STONE, COAL, LIME }

    private static final LimeShaft.Pieces<Piece> PIECES = new LimeShaft.Pieces<>() {
        @Override
        public FurnaceFuel fuel(Piece piece) {
            return piece == Piece.COAL ? FurnaceFuel.CHARCOAL : null;
        }

        @Override
        public boolean stone(Piece piece) {
            return piece == Piece.STONE;
        }

        @Override
        public Piece fired(Piece piece, double kelvin, boolean smothered) {
            return piece == Piece.STONE && kelvin >= LimeTrial.CALCINES_K ? Piece.LIME : null;
        }

        @Override
        public int soakSeconds(Piece piece) {
            return LimeRules.CALCINE_SECONDS;
        }

        @Override
        public double heat(Piece before, Piece after) {
            return Enthalpies.fired(load(before), load(after));
        }

        @Override
        public Mixture load(Piece piece) {
            return piece == Piece.STONE ? LimeRules.limestone() : piece == Piece.LIME ? LimeRules.quicklime() : FurnaceFuel.CHARCOAL.made();
        }

        @Override
        public boolean finished(Piece piece, boolean smothered) {
            return piece != Piece.STONE;
        }

        @Override
        public boolean same(Piece a, Piece b) {
            return a == b;
        }
    };

    private static FurnaceParams kiln(int height) {
        return FurnaceParams.builder().stack(height).tiers(height).blast(true).tightness(FurnaceParams.DRY_DRAUGHT_FACTOR).fuelCapacity(64)
                .body(FurnaceParams.WALL_BODY_J_PER_K * (4 * height + 1)).build();
    }

    private static LimeShaft<Piece> column(int courses, int capacity) {
        LimeShaft<Piece> column = new LimeShaft<>(PIECES);
        for (int i = 0; i < courses; i++) for (Piece piece : new Piece[] {Piece.STONE, Piece.COAL, Piece.COAL}) assertTrue(column.charge(piece, capacity));
        return column;
    }

    /** 像窑那样真烧：称料、走一秒、料柱往下走，到火灭或者石头落完。返回用了几秒。 */
    private static int burn(FurnaceModel kiln, LimeShaft<Piece> column, int capacity, FurnaceParams params, int kindling) {
        kiln.divide(params);
        kiln.setFuel(FurnaceFuel.CHARCOAL, kindling);
        assertTrue(kiln.ignite());
        int seconds = 0;
        for (; kiln.isLit() && column.stones() > 0; seconds++) {
            for (int tier = 0; tier < kiln.tiers(); tier++) kiln.setWare(tier, column.load(tier, kiln.tiers()), params.ambientK());
            FurnaceParams here = LimeShaft.covered(params, column.size(), capacity);
            kiln.step(here, true);
            column.second(kiln, here, capacity, capacity, (before, after) -> {}, piece -> {});
            for (int tier = 0; tier < kiln.tiers(); tier++) kiln.recallWare(tier, column.load(tier, kiln.tiers()), kiln.temperature(tier));
        }
        return seconds;
    }

    private static FurnaceModel cold() {
        FurnaceModel model = new FurnaceModel();
        model.startAt(293);
        return model;
    }

    @Test
    void theKilnBurnsAsToldAndBurnsLeastWhenItNeverStops() {
        LimeTrial<Piece> trial = new LimeTrial<>(PIECES, Piece.STONE, Piece.COAL);
        for (int height : new int[] {3, 9}) { // a low kiln loses most by going cold between columns
            Thrift thrift = trial.thrift(height * LimeRules.COLUMN_ENTRIES_PER_CELL, kiln(height));
            assertTrue(thrift.going() > 1.5 && thrift.going() < 3 && thrift.once() > 1.3 * thrift.going(), thrift.toString());
        }

        int height = 4, capacity = height * LimeRules.COLUMN_ENTRIES_PER_CELL;
        LimeShaft<Piece> column = column(3, capacity);
        Plan plan = trial.plan(cold(), column, capacity, kiln(height));
        assertTrue(plan.through() && plan.missing() > 1 && plan.stones() == 3 && column.size() == 9, plan.toString());
        assertEquals(plan.seconds(), burn(cold(), column(3, capacity), capacity, kiln(height), plan.missing()));
        LimeShaft<Piece> hungry = column(3, capacity);
        burn(cold(), hungry, capacity, kiln(height), plan.missing() - 1);
        assertTrue(hungry.stones() > 0, "one piece less leaves a stone unburnt");
        assertFalse(trial.plan(cold(), column, capacity, kiln(height).toBuilder().damper(0.05).build()).through(), "no draught, no lime");
    }
}
