package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.trtr.process.ChargeSheetRules.Kind;
import com.trtr.process.ChargeSheetRules.Op;
import org.junit.jupiter.api.Test;

/** docs/021 配料单：每炉精矿 4、木炭 2；吹炼若干秒；浇斧范。 */
class ChargeSheetRulesTest {
    private static List<Op> batch() {
        return List.of(
                new Op(0, Kind.FUEL, "minecraft:charcoal"), new Op(0, Kind.FUEL, "minecraft:charcoal"),
                new Op(0, Kind.LID, ""),
                new Op(0, Kind.CHARGE, "trtr:ore_concentrate"), new Op(0, Kind.CHARGE, "trtr:ore_concentrate"),
                new Op(0, Kind.CHARGE, "minecraft:charcoal"),
                new Op(0, Kind.LID, ""), new Op(0, Kind.LIGHT, ""),
                new Op(10, Kind.PUMP, ""), new Op(14, Kind.PUMP, ""), new Op(18, Kind.PUMP, ""),
                new Op(30, Kind.LID, ""), new Op(30, Kind.PUMP, ""),
                new Op(36, Kind.CAST, "axe"), new Op(36, Kind.CAST, "ingot"), new Op(37, Kind.SKIM, ""));
    }

    @Test
    void summaryCountsChargeFuelMoldsAndSeparatesBlastFromBlow() {
        var summary = ChargeSheetRules.summarise(batch(), 40, 5, 10, false);
        assertEquals(Map.of("trtr:ore_concentrate", 2, "minecraft:charcoal", 1), summary.charge());
        assertEquals(Map.of("minecraft:charcoal", 2), summary.fuel());
        assertEquals(List.of("axe", "ingot"), summary.molds());
        // Pumps at 10, 14, 18 with the 10 s cap: 5 -> (4 s used) 1+5=6 -> (4 s used) 2+5=7 -> 7 s: blast until 25.
        assertEquals(15, summary.blastSeconds());
        assertEquals(5, summary.blowSeconds(), "the pump after the lid opens is blowing, not blast");
        assertEquals(40, summary.totalSeconds());
    }

    @Test
    void requirementsAddChargeAndFuelOfTheSameItem() {
        assertEquals(Map.of("trtr:ore_concentrate", 2, "minecraft:charcoal", 3), ChargeSheetRules.requirements(batch()));
        assertEquals(List.of("axe", "ingot"), ChargeSheetRules.molds(batch()));
    }

    @Test
    void aSheetMustCastSomethingAndRunForwardInTime() {
        assertTrue(ChargeSheetRules.valid(batch()));
        assertFalse(ChargeSheetRules.valid(List.of(new Op(0, Kind.LIGHT, ""), new Op(3, Kind.PUMP, ""))));
        assertFalse(ChargeSheetRules.valid(List.of(new Op(5, Kind.CAST, "axe"), new Op(3, Kind.PUMP, ""))));
        assertFalse(ChargeSheetRules.valid(List.of()));
    }
}
