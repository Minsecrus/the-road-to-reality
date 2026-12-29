package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.process.ClimateRules.Season;
import org.junit.jupiter.api.Test;

/** 气候接缝的规则（docs/013 水力、017 冷脆、018 风车；docs/029）。 */
class ClimateRulesTest {

    @Test
    void withoutSeasonsOnlyTheBiomeCounts() {
        // The behaviour before the seam existed: a biome cold enough to snow, nothing else.
        assertTrue(ClimateRules.freezing(true, false, null));
        assertFalse(ClimateRules.freezing(false, false, null));
        assertTrue(ClimateRules.winter(true, false, null));
        assertFalse(ClimateRules.winter(false, false, null));
        assertEquals(1.0, ClimateRules.windFactor(false, null));
    }

    @Test
    void seasonalBiomesFreezeInWinterOnly() {
        for (Season season : Season.values()) {
            boolean winter = season == Season.WINTER;
            assertEquals(winter, ClimateRules.freezing(false, true, season), "temperate biome in " + season);
            assertEquals(winter, ClimateRules.winter(false, true, season));
            assertTrue(ClimateRules.freezing(true, true, season), "a snowy biome stays frozen all year");
            assertEquals(winter, ClimateRules.winter(true, true, season), "but its winter is still the season");
        }
    }

    @Test
    void tropicalBiomesIgnoreTheSeason() {
        for (Season season : Season.values()) {
            assertFalse(ClimateRules.freezing(false, false, season));
            assertFalse(ClimateRules.winter(false, false, season));
            assertEquals(1.0, ClimateRules.windFactor(false, season));
        }
    }

    @Test
    void seasonDataNotReadyFallsBackToTheBiome() {
        assertFalse(ClimateRules.freezing(false, true, null));
        assertTrue(ClimateRules.winter(true, true, null));
        assertEquals(1.0, ClimateRules.windFactor(true, null));
    }

    @Test
    void windChangesALittleWithTheSeason() {
        assertEquals(1.15, ClimateRules.windFactor(true, Season.WINTER));
        assertEquals(1.05, ClimateRules.windFactor(true, Season.SPRING));
        assertEquals(0.9, ClimateRules.windFactor(true, Season.SUMMER));
        assertEquals(1.0, ClimateRules.windFactor(true, Season.AUTUMN));
        double sum = 0;
        for (Season season : Season.values()) {
            double factor = ClimateRules.windFactor(true, season);
            assertTrue(factor >= 0.85 && factor <= 1.15, "a small factor");
            sum += factor;
        }
        assertEquals(1.0, sum / 4, 0.03, "about neutral over the year");
    }
}
