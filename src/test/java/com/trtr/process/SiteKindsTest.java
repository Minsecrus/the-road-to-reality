package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

/** 地图标记的种类（docs/022 笔记本"矿点"；docs/029）。 */
class SiteKindsTest {

    @Test
    void theThreeKindsAreKnown() {
        assertEquals(java.util.List.of("ore_site", "settlement", "furnace"), SiteKinds.ALL);
        for (String kind : SiteKinds.ALL) {
            assertEquals(kind, SiteKinds.normalize(kind));
            assertEquals("map.trtr.site." + kind, SiteKinds.translationKey(kind));
        }
    }

    @Test
    void sloppyInputIsNormalised() {
        assertEquals(SiteKinds.ORE_SITE, SiteKinds.normalize(" Ore_Site "));
        assertEquals(SiteKinds.FURNACE, SiteKinds.normalize("trtr:furnace"));
        assertEquals(SiteKinds.OTHER, SiteKinds.normalize("volcano"));
        assertEquals(SiteKinds.OTHER, SiteKinds.normalize(null));
        assertEquals("map.trtr.site.site", SiteKinds.translationKey("volcano"));
    }

    @Test
    void kindsAreTellableApartOnTheMap() {
        Set<Integer> colors = new HashSet<>();
        Set<String> symbols = new HashSet<>();
        for (String kind : SiteKinds.ALL) {
            assertTrue(colors.add(SiteKinds.color(kind)));
            assertTrue(symbols.add(SiteKinds.symbol(kind)));
            assertTrue(SiteKinds.color(kind) >= 0 && SiteKinds.color(kind) <= 0xFFFFFF);
        }
        assertFalse(colors.contains(SiteKinds.color("volcano")));
        assertFalse(symbols.contains(SiteKinds.symbol("volcano")));
    }

    @Test
    void unnamedMarkersAreNamedByKindAndPlace() {
        assertEquals("Ore site (10, 64, -3)", SiteKinds.defaultLabel("Ore site", 10, 64, -3));
    }
}
