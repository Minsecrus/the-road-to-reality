package com.trtr.process;

import static com.trtr.process.CementRules.NO_BEARING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.Test;

/** 水泥与混凝土（docs/014 M4b 水泥、docs/017 结构材料）。 */
class CementRulesTest {
    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    @Test
    void clinkerReactionIsBalanced() {
        CementRules.all().forEach(reaction -> assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id()));
    }

    @Test
    void oneItemOfRawMixIsAQuarterOfWhatWentIntoIt() {
        Mixture mix = CementRules.rawMix();
        assertEquals(9, mix.amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1e-9);
        assertEquals(1.25, mix.amountOf(TRTRSubstances.KAOLINITE), 1e-9);
        assertEquals(1.85, mix.amountOf(TRTRSubstances.SILICA), 1e-9);
    }

    @Test
    void clinkerNeedsSeventeenHundredKelvin() {
        Mixture mix = CementRules.rawMix();
        assertFalse(CementRules.makesClinker(mix, 1100));
        assertFalse(CementRules.makesClinker(mix, 1650), "lime is burnt but has not combined");
        assertTrue(CementRules.burn(mix, 1650).amountOf(TRTRSubstances.CALCIUM_OXIDE) > 8.9);
        Mixture clinker = CementRules.burn(mix, 1720);
        assertTrue(CementRules.makesClinker(mix, 1720));
        assertEquals(3, clinker.amountOf(CementRules.ALITE), 1e-6);
        assertEquals(0, CementRules.freeLime(clinker), 1e-6);
    }

    @Test
    void limestoneAloneLeavesFreeLime() {
        Mixture limestone = LimeRules.limestone();
        assertTrue(CementRules.freeLime(CementRules.burn(limestone, 1750)) > CementRules.FREE_LIME_LIMIT);
        assertFalse(CementRules.makesClinker(limestone, 1750), "without clay and sand the lime has nothing to combine with");
    }

    @Test
    void onlyCharcoalAndANearlyFullSpeedDrumReachClinkerHeat() {
        assertEquals(1750, CementRules.kilnParams(1).targetK(FurnaceFuel.CHARCOAL, false), 1e-9);
        assertEquals(1400, CementRules.kilnParams(1).targetK(FurnaceFuel.FIREWOOD, false), 1e-9);
        assertTrue(CementRules.kilnParams(0.9).targetK(FurnaceFuel.CHARCOAL, false) > 1700);
        assertTrue(CementRules.kilnParams(0.8).targetK(FurnaceFuel.CHARCOAL, false) < 1700);
        assertEquals(1300, CementRules.kilnParams(0).targetK(FurnaceFuel.CHARCOAL, false), 1e-9);
    }

    @Test
    void concreteHardensTenMinutesAfterPouringHoweverOftenItIsLookedAt() {
        assertFalse(CementRules.hardened(500, 500 + 11999));
        assertTrue(CementRules.hardened(500, 500 + 12000));
        assertEquals(12000, CementRules.ticksLeft(500, 500));
        assertEquals(0, CementRules.ticksLeft(500, 1_000_000));
    }

    @Test
    void onlyReinforcedConcreteSpansAndOverhangs() {
        assertFalse(CementRules.bears(false, 1, 1), "plain concrete has no strength in tension");
        assertTrue(CementRules.bears(true, 6, 7), "12 unsupported blocks");
        assertFalse(CementRules.bears(true, 7, 7), "13 are too many");
        assertTrue(CementRules.bears(true, 3, NO_BEARING));
        assertFalse(CementRules.bears(true, 4, NO_BEARING));
        assertFalse(CementRules.bears(true, NO_BEARING, NO_BEARING));
        assertTrue(CementRules.bears(true, 12, 2), "near one end of too long a beam it still overhangs");
    }
}
