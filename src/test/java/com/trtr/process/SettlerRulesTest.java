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
    void attractionFollowsTheFormula() {
        assertEquals(3 * 2 + 20 * 0.2 + 60 - 10 * 0.5, SettlerRules.attraction(3, 20, 60, 10), 1e-9);
        assertEquals(56, SettlerRules.attraction(3, 0, SettlerRules.NEUTRAL_SATISFACTION, 0), 1e-9);
    }

    @Test
    void populationCapIsSixPerLevelPlusFour() {
        assertEquals(4, SettlerRules.populationCap(0));
        assertEquals(10, SettlerRules.populationCap(1));
        assertEquals(34, SettlerRules.populationCap(5));
        assertEquals(52, SettlerRules.populationCap(8));
    }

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
    void satisfactionTable() {
        assertEquals(60, SettlerRules.satisfaction(1, FINE, 0));
        assertEquals(40, SettlerRules.satisfaction(1, new Needs(false, true, true, 1, false, false, false, false), 0));
        assertEquals(30, SettlerRules.satisfaction(1, new Needs(true, false, true, 1, false, false, false, false), 0));
        assertEquals(60, SettlerRules.satisfaction(1, new Needs(true, true, false, 1, false, false, false, false), 0),
                "salt is not missed before level 2");
        assertEquals(50, SettlerRules.satisfaction(2, new Needs(true, true, false, 1, false, false, false, false), 0));
        assertEquals(70, SettlerRules.satisfaction(1, new Needs(true, true, true, 3, false, false, false, false), 0));
        assertEquals(60, SettlerRules.satisfaction(1, new Needs(true, true, true, 1, true, true, false, false), 0),
                "clothing and pottery count from level 2");
        assertEquals(70, SettlerRules.satisfaction(2, new Needs(true, true, true, 1, true, true, false, false), 0));
        assertEquals(40, SettlerRules.satisfaction(1, new Needs(true, true, true, 1, false, false, true, false), 0));
        assertEquals(45, SettlerRules.satisfaction(1, new Needs(true, true, true, 1, false, false, false, true), 0));
        assertEquals(40, SettlerRules.satisfaction(1, FINE, SettlerRules.DEATH_PENALTY));
        assertEquals(0, SettlerRules.satisfaction(2, new Needs(false, false, false, 0, false, false, true, true), 20));
        assertEquals(80, SettlerRules.satisfaction(2, new Needs(true, true, true, 4, true, true, false, false), 0));
    }

    @Test
    void efficiencyRunsFromHalfToSixFifths() {
        assertEquals(0.5, SettlerRules.efficiency(0), 1e-9);
        assertEquals(1.2, SettlerRules.efficiency(100), 1e-9);
        assertEquals(0.85, SettlerRules.efficiency(50), 1e-9);
    }

    @Test
    void operationSpeedRunsFromSixtyPercentToPlayerSpeed() {
        assertEquals(0.6, SettlerRules.operationSpeed(0, 0), 1e-9);
        assertEquals(1.0, SettlerRules.operationSpeed(100, SettlerRules.SKILL_FULL_DAYS), 1e-9);
        assertEquals(1.0, SettlerRules.operationSpeed(100, 500), 1e-9);
        assertEquals(0.8, SettlerRules.operationSpeed(100, 0), 1e-9);
        assertTrue(SettlerRules.operationSpeed(60, 10) > SettlerRules.operationSpeed(60, 0), "practice makes faster");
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
