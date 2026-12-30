package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.trtr.process.ChargeSheetRules.Kind;
import com.trtr.process.ChargeSheetRules.Op;
import com.trtr.process.SettlerRules.Needs;
import org.junit.jupiter.api.Test;

/** docs/021 需求表、聚落成长、道路与运费、找零，以及设备通用的配料单。 */
class SettlerGrowthRulesTest {
    private static Needs needs(boolean housed, boolean door, boolean water, boolean safe, boolean market) {
        return new Needs(true, housed, true, 1, false, false, false, false, door, water, safe, market);
    }

    @Test
    void housingNeedsARoofABedAndADoor() {
        assertEquals(60, SettlerRules.satisfaction(1, needs(true, true, true, false, false), 0));
        assertEquals(50, SettlerRules.satisfaction(1, needs(true, false, true, false, false), 0), "a bed under a roof but no door");
        assertEquals(30, SettlerRules.satisfaction(1, needs(false, false, true, false, false), 0), "no lodging at all");
        assertEquals(30, SettlerRules.satisfaction(1, needs(false, true, true, false, false), 0), "a door without a bed is no lodging");
    }

    @Test
    void wellAndSafetyCountFromLevelTwoAndTheMarketWhenItSells() {
        assertEquals(60, SettlerRules.satisfaction(1, needs(true, true, false, true, false), 0), "level 1 asks for neither");
        assertEquals(50, SettlerRules.satisfaction(2, needs(true, true, false, false, false), 0), "no well");
        assertEquals(65, SettlerRules.satisfaction(2, needs(true, true, true, true, false), 0), "lit and walled");
        assertEquals(70, SettlerRules.satisfaction(2, needs(true, true, true, true, true), 0), "and a market that sells");
    }

    @Test
    void injuryAndSicknessKeepASettlerOffWorkAndAnInfirmaryHalvesIt() {
        assertEquals(0, SettlerRules.offWorkAfterNight(0, false, false, false));
        assertEquals(SettlerRules.INJURY_DAYS, SettlerRules.offWorkAfterNight(0, false, true, false));
        assertEquals(SettlerRules.SICK_DAYS, SettlerRules.offWorkAfterNight(0, false, false, true));
        assertEquals(SettlerRules.SICK_DAYS, SettlerRules.offWorkAfterNight(0, false, true, true), "the longer of the two, not the sum");
        assertEquals(2, SettlerRules.offWorkAfterNight(3, false, false, false), "a day's rest heals a day");
        assertEquals(1, SettlerRules.offWorkAfterNight(3, true, false, false), "the infirmary heals two");
        assertEquals(0, SettlerRules.offWorkAfterNight(1, true, false, false));
        assertEquals(SettlerRules.SICK_DAYS, SettlerRules.offWorkAfterNight(1, true, false, true), "still breathing the fumes: no better");
    }

    @Test
    void roadsShortenTripsAndLowerFreight() {
        assertEquals(460, RoadRules.tripTicks(100, 1.0));
        assertEquals(307, RoadRules.tripTicks(100, RoadRules.Surface.PAVED.speed()));
        assertTrue(RoadRules.tripTicks(100, RoadRules.Surface.EARTH.speed()) > RoadRules.tripTicks(100, RoadRules.Surface.GRAVEL.speed()));
        assertTrue(RoadRules.boatTicks(100) < RoadRules.tripTicks(100, RoadRules.Surface.PAVED.speed()));
        assertEquals(1.5, RoadRules.freight(1.5, 0, false), 1e-12, "no road: the listed freight");
        assertEquals(1.2, RoadRules.freight(1.5, 1, false), 1e-12, "a paved road saves six tenths of the surcharge");
        assertEquals(1.35, RoadRules.freight(1.5, 0, true), 1e-12, "a dock takes three tenths off");
        assertEquals(1.14, RoadRules.freight(1.5, 1, true), 1e-12);
        assertEquals(1.4, RoadRules.freight(1.5, 1.0 / 3, false), 1e-12, "packed earth is a third of the way");
        assertTrue(RoadRules.freight(1.0, 1, true) >= 1.0, "freight never turns into a discount");
    }

    @Test
    void changeIsMadeInTheLargestPiecesFirst() {
        Map<String, Double> values = new java.util.LinkedHashMap<>();
        values.put("salt", 3.0);
        values.put("cloth", 1.2);
        values.put("ring", 0.5);
        TradeRules.Change change = TradeRules.change(8.0, values, Map.of("salt", 2, "cloth", 10, "ring", 10));
        assertEquals(Map.of("salt", 2, "cloth", 1, "ring", 1), change.pieces(), "two salt, then cloth, then a ring");
        assertEquals(0.3, change.remainder(), 1e-9, "what no piece is small enough for stays on account");
        TradeRules.Change none = TradeRules.change(0.4, values, Map.of("salt", 2, "cloth", 10, "ring", 10));
        assertTrue(none.pieces().isEmpty());
        assertEquals(0.4, none.remainder(), 1e-9);
        assertEquals(0, TradeRules.change(5, values, Map.of()).pieces().size(), "an empty till gives no change");
    }

    @Test
    void sheetsRecordedOnOtherDevicesAreListsOfClicks() {
        List<Op> ops = List.of(Op.click(0, "trtr:sulfur", "up", false, 1), Op.click(0, "trtr:sulfur", "up", false, 1),
                Op.click(1, "minecraft:charcoal", "north", false, 2), Op.click(3, "minecraft:torch", "up", false, 0),
                Op.click(9, "", "up", true, 0));
        assertTrue(ChargeSheetRules.valid(ops), "an effective click makes a sheet");
        assertFalse(ChargeSheetRules.valid(List.of(new Op(0, Kind.FUEL, "minecraft:charcoal"))), "fuel alone made nothing");
        assertEquals(Map.of("trtr:sulfur", 2, "minecraft:charcoal", 2, "minecraft:torch", 1), ChargeSheetRules.requirements(ops),
                "what is used up, one of each tool, nothing for an empty hand");
        assertEquals(Map.of("trtr:sulfur", 2, "minecraft:charcoal", 2), ChargeSheetRules.summarise(ops, 10, 5, 10, false).charge());
        assertEquals("up", new Op(0, Kind.LIGHT, "").face());
    }
}
