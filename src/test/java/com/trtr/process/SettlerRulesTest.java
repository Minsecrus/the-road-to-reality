package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.SettlerRules.Needs;
import org.junit.jupiter.api.Test;

/** docs/021 三：到来、需求、效率、离开。 */
class SettlerRulesTest {
    private static final Needs FINE = Needs.comfortable();

    @Test
    void partiesAreOneToThreeAndNeedEnoughAttraction() {
        assertEquals(0, SettlerRules.partySize(39.9));
        assertEquals(1, SettlerRules.partySize(40));
        assertEquals(2, SettlerRules.partySize(70));
        assertEquals(3, SettlerRules.partySize(100));
        assertEquals(3, SettlerRules.partySize(1000));
    }

    @Test
    void arrivalsNeedLevelOnePlazaBedsAndRoomUnderTheCap() {
        assertEquals(0, SettlerRules.arrivals(0, true, 5, 0, 200), "wilderness attracts nobody");
        assertEquals(0, SettlerRules.arrivals(1, false, 5, 0, 200), "no plaza");
        assertEquals(0, SettlerRules.arrivals(1, true, 0, 3, 200), "no empty bed");
        assertEquals(3, SettlerRules.arrivals(1, true, 5, 0, 200));
        assertEquals(2, SettlerRules.arrivals(1, true, 2, 0, 200), "limited by beds");
        assertEquals(1, SettlerRules.arrivals(1, true, 5, 9, 200), "limited by the cap of ten");
        assertEquals(0, SettlerRules.arrivals(1, true, 5, 10, 200));
        assertEquals(0, SettlerRules.arrivals(1, true, 3, 4, SettlerRules.attraction(3, 0, 20, 0)), "unhappy residents repel");
        assertEquals(1, SettlerRules.arrivals(1, true, 3, 0, SettlerRules.attraction(3, 0, 50, 0)), "a bare new plaza draws one");
    }

    @Test
    void unpaidWorkersAtLevelFiveWorkAtHalfRate() {
        assertEquals(1.0, SettlerRules.wageFactor(4, false), 1e-9);
        assertEquals(0.5, SettlerRules.wageFactor(5, false), 1e-9);
        assertEquals(1.0, SettlerRules.wageFactor(5, true), 1e-9);
        assertEquals(SettlerRules.output(60, 5, 5, true) / 2, SettlerRules.output(60, 5, 5, false), 1e-9);
        assertTrue(SettlerRules.actionTicks(20, 100, 20, 1, true) < 20, "a happy master beats the player's pace: 120%");
        assertEquals(67, SettlerRules.actionTicks(20, 0, 0, 1, true), "20 / (0.5 * 0.6)");
    }

    @Test
    void leavingAfterThreeHungryDaysOrFiveUnhappyOnes() {
        assertFalse(SettlerRules.leaves(2, 4));
        assertTrue(SettlerRules.leaves(3, 0));
        assertTrue(SettlerRules.leaves(0, 5));
    }

    @Test
    void rationsAreCountedInBreadEquivalents() {
        assertEquals(2.0, SettlerRules.rationDays(10), 1e-9);
    }
}
