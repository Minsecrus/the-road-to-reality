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
        assertTrue(alone < 3 && behind > 4 * alone, "the carts have no brakes of their own: " + alone + " s, " + behind + " s");
        assertTrue(stopping(8, twenty, 10 * cart) < behind / 2, "a long platform holds the carts as well");
        assertEquals(0, HaulageRules.braked(0, twenty, LOCOMOTIVE, 0, 0.05), "it stands still on the flat");
        assertTrue(HaulageRules.braked(0, twenty, LOCOMOTIVE, twenty, 0.05) < 0, "and runs back down a slope it is too heavy for");
        assertEquals(0, HaulageRules.braked(0, 6.5, LOCOMOTIVE, 6.5, 0.05), "a light one is held there");

        // Brakes on every cart: it stops in a few lengths, and is held on the slope.
        double shoes = LOCOMOTIVE + HaulageRules.SHOES * 20 * cart;
        assertTrue(HaulageRules.stoppingDistance(7, twenty, shoes, 0) < HaulageRules.stoppingDistance(7, twenty, LOCOMOTIVE, 0) / 4);
        assertEquals(0, HaulageRules.braked(0, twenty, shoes, twenty, 0.05), "braked carts hold on a slope");
        double stop = 0.5 * 1000 * cart * 49;
        double stops = 1 / HaulageRules.shoeWear(stop);
        assertTrue(stops > 200 && stops < 5000, "a set of blocks lasts some hundreds of stops: " + stops);
    }
}
