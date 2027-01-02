package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 列车多长由机车拖得动、停得住定：没有辆数的上限。 */
class HaulageRulesTest {
    private static final double WATTS = 30_000;
    private static final double LOCOMOTIVE = HaulageRules.LOCOMOTIVE_TONNES * HaulageRules.ADHESION;

    /** 从 speed 刹到停要多少秒。 */
    private static double stopping(double speed, double tonnes, double held) {
        double left = speed;
        for (int tick = 0; tick < 20 * 600; tick++) {
            left = HaulageRules.braked(left, tonnes, LOCOMOTIVE + HaulageRules.ADHESION * held, 0, 0.05);
            if (left == 0) return tick / 20.0;
        }
        return Double.POSITIVE_INFINITY;
    }

    /** 人和牲口只有那么大的劲：路越好装得越多，超载不划算；行商和自己的牛车是同一头牛。 */
    @Test
    void aBeastPullsWhatTheRoadLetsItPull() {
        double field = EngineRules.rolling(RoadRules.Surface.NONE), earth = EngineRules.rolling(RoadRules.Surface.EARTH), paved = EngineRules.rolling(RoadRules.Surface.PAVED);
        for (Muscle.Beast beast : new Muscle.Beast[] {Muscle.Beast.OX, Muscle.Beast.HORSE, Muscle.Beast.DONKEY}) {
            double best = HaulageRules.cartBest(earth, beast), moved = best * HaulageRules.cartSpeed(earth, beast, best);
            for (double kg : new double[] {0.5 * best, 2 * best}) assertTrue(kg * HaulageRules.cartSpeed(earth, beast, kg) < moved, beast + " moves more with " + best + " kg than with " + kg);
            assertEquals(Muscle.STRIDE * beast.pace, HaulageRules.cartSpeed(earth, beast, best), 1e-9, "There it walks the pace it can keep all day");
            assertTrue(HaulageRules.cartBest(paved, beast) > 3.5 * best && HaulageRules.cartBest(field, beast) < 0.5 * best, "A road is worth several beasts");
        }
        assertEquals(1000, HaulageRules.cartBest(earth, Muscle.Beast.OX), 100, "One ox draws about a tonne on a dirt road");
        Way road = new Way(0, 1000, 0, 0, 0, 0), street = new Way(0, 0, 0, 1000, 0, 0);
        assertEquals(HaulageRules.cartBest(earth, Muscle.Beast.OX), Freight.cheapest(road).capacityKg(), 1e-9, "The carrier's ox is no stronger than yours");
        assertTrue(Freight.cheapest(street).perKg() < 0.4 * Freight.cheapest(road).perKg());
        assertEquals(earth, RoadRules.rolling(RoadRules.Surface.EARTH.quality()), 1e-9);
        assertTrue(RoadRules.rolling(0.5) < earth && RoadRules.rolling(0.5) > EngineRules.rolling(RoadRules.Surface.GRAVEL) && RoadRules.rolling(1) == paved && RoadRules.rolling(0) == field);
        // A man with a barrow: a couple of hundredweight on dirt, most of a tonne on flags; what he pushes he pays for by the metre.
        assertTrue(HaulageRules.barrowPace(earth, 215) > 0.45 && HaulageRules.barrowPace(earth, 215) < 0.55 && HaulageRules.barrowPace(paved, 900) > 0.45);
        assertTrue(HaulageRules.barrowPace(earth, 1300) <= 0.051, "Overloaded it only creeps");
        assertEquals(120, HaulageRules.barrowJoules(earth, 215), 5);
    }

    @Test
    void aTrainIsAsLongAsItsEngineCanPullAndStop() {
        double cart = HaulageRules.CART_TONNES + 2;
        double twenty = HaulageRules.LOCOMOTIVE_TONNES + 20 * cart, sixty = HaulageRules.LOCOMOTIVE_TONNES + 60 * cart;
        assertTrue(HaulageRules.trainAcceleration(1, 0, twenty, 0, WATTS) > 0, "twenty laden carts on the flat");
        assertEquals(0, HaulageRules.trainAcceleration(1, 0, sixty, 0, WATTS), "sixty will not start: the wheels slip");
        assertTrue(HaulageRules.resistance(sixty, 0) > HaulageRules.adhesion());
        assertTrue(HaulageRules.trainAcceleration(1, 0, twenty, twenty, WATTS) < 0, "nor will twenty go up a slope");
        assertTrue(HaulageRules.trainAcceleration(1, 0, 6.5, 6.5, WATTS) > 0, "one cart will");

        double alone = stopping(8, HaulageRules.LOCOMOTIVE_TONNES, 0), behind = stopping(8, twenty, 0);
        // Force by time is mass by speed.
        double lent = HaulageRules.adhesion() / HaulageRules.LOCOMOTIVE_TONNES * 10 * cart;
        double due = twenty / (HaulageRules.adhesion() + HaulageRules.resistance(twenty, 0)) * (HaulageRules.adhesion() + HaulageRules.resistance(HaulageRules.LOCOMOTIVE_TONNES, 0)) / HaulageRules.LOCOMOTIVE_TONNES;
        assertEquals(due, behind / alone, 0.04 * due, "the carts have no brakes of their own: " + alone + " s, " + behind + " s");
        double held = stopping(8, twenty, 10 * cart), eased = (HaulageRules.adhesion() + HaulageRules.resistance(twenty, 0)) / (HaulageRules.adhesion() + lent + HaulageRules.resistance(twenty, 0));
        assertEquals(eased, held / behind, 0.04 * eased, "a long platform holds the carts as well");
        assertEquals(0, HaulageRules.braked(0, twenty, LOCOMOTIVE, 0, 0.05), "it stands still on the flat");
        assertTrue(HaulageRules.braked(0, twenty, LOCOMOTIVE, twenty, 0.05) < 0, "and runs back down a slope it is too heavy for");
        assertEquals(0, HaulageRules.braked(0, 6.5, LOCOMOTIVE, 6.5, 0.05), "a light one is held there");

        // Brakes on every cart: it stops in a few lengths, and is held on the slope.
        double shoes = LOCOMOTIVE + HaulageRules.SHOES * 20 * cart;
        double perTonne = HaulageRules.adhesion() / LOCOMOTIVE, rolling = HaulageRules.resistance(twenty, 0); // force by way is the same energy, whoever brakes
        assertEquals(HaulageRules.stoppingDistance(7, twenty, LOCOMOTIVE, 0) * (LOCOMOTIVE * perTonne + rolling), HaulageRules.stoppingDistance(7, twenty, shoes, 0) * (shoes * perTonne + rolling), 1e-6);
        assertEquals(0, HaulageRules.braked(0, twenty, shoes, twenty, 0.05), "braked carts hold on a slope");
        double stop = 0.5 * 1000 * cart * 49;
        double stops = 1 / HaulageRules.shoeWear(stop);
        assertTrue(stops > 200 && stops < 5000, "a set of blocks lasts some hundreds of stops: " + stops);
    }
}
