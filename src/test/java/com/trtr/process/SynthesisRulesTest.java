package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.chem.SynthesisSubstances.*;
import static com.trtr.chem.TRTRSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 合成气、洗涤、硝酸、拜耳法、铝热（docs/014 M4d）的原子账。 */
class SynthesisRulesTest {
    @BeforeAll
    static void load() {
        SynthesisSubstances.all();
        SynthesisReactions.installAqueous();
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) {
            mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return mixture;
    }

    private static Atoms bed(SynGas.Producer bed) {
        return Atoms.of(bed.gas(), mix(CARBON, bed.carbonMol(), SULFUR, bed.sulfurMol(), WATER, bed.waterMol()));
    }

    @Test
    void producerAndShiftConverterConserveAtoms() {
        Mixture air = mix(OXYGEN, 10 * SynGas.OXYGEN_IN_AIR, NITROGEN, 10 * (1 - SynGas.OXYGEN_IN_AIR));
        for (double carbon : new double[] {0.5, 100}) {
            Mixture charge = mix(CARBON, carbon, SULFUR, 1, WATER, 1.5);
            for (double kelvin : new double[] {293, 800, 1300}) {
                Atoms.assertConserved(Atoms.of(charge, air), bed(SynGas.blow(carbon, 1, 1.5, kelvin, 10, 293)), "blow at " + kelvin);
                Atoms.assertConserved(Atoms.of(charge), bed(SynGas.steam(carbon, 1, 1.5, kelvin, 293)), "steam at " + kelvin);
            }
        }
        Mixture gas = mix(CARBON_MONOXIDE, 2, HYDROGEN, 2, NITROGEN, 1);
        for (double water : new double[] {0, 1, 10}) {
            for (double activity : new double[] {0, 0.2, 1}) {
                SynGas.Shift shift = SynGas.shift(gas, water, 700, activity);
                Atoms.assertConserved(Atoms.of(gas, mix(WATER, water)), Atoms.of(shift.gas(), mix(WATER, shift.waterMol())), "shift");
            }
        }
    }

    @Test
    void scrubberAndNitricPlantLoseNothing() {
        NitricPlant.Burn burn = NitricPlant.burn(mix(AMMONIA, 1.5), 0.8);
        assertEquals(1.5, burn.out().amountOf(NITROGEN_DIOXIDE) + burn.out().amountOf(AMMONIA), 1e-9, "what does not burn slips through");
        Mixture carbonic = mix(CARBON_DIOXIDE, 2, HYDROGEN, 6, NITROGEN, 2);
        for (Mixture gas : new Mixture[] {burn.out(), carbonic, mix(AMMONIA, 2), mix(SULFUR_TRIOXIDE, 1)}) {
            for (Solution liquid : new Solution[] {Solution.water(1000), Solution.of(1000, SODIUM_HYDROXIDE, 5),
                    Solution.of(1000, SULFURIC_ACID, 2), Solution.of(1000, NITRIC_ACID, 1)}) {
                Scrubbing.Pass pass = Scrubbing.pass(gas, liquid, Scrubbing.registry());
                Atoms.assertConserved(Atoms.of(liquid, gas), Atoms.of(pass.liquid(), pass.exhaust()), gas + " through " + liquid);
            }
        }
        Solution once = Scrubbing.pass(carbonic, Solution.water(1000), Scrubbing.registry()).liquid();
        assertEquals(2, Scrubbing.pass(carbonic, once, Scrubbing.registry()).exhaust().amountOf(CARBON_DIOXIDE), 1e-6,
                "saturated water takes no more");
    }

    @Test
    void bayerProcessLeavesRedMudAndGivesTheLyeBack() {
        Mixture bauxite = OreType.BAUXITE.composition(Ores.Grade.MEDIUM);
        double gibbsite = bauxite.amountOf(GIBBSITE);
        Solution lye = Solution.of(4000, SODIUM_HYDROXIDE, gibbsite * 1.5);
        assertFalse(Bayer.digest(lye.atTemperature(373), bauxite).occurred(), "not hot enough");
        Bayer.Digestion digestion = Bayer.digest(lye.atTemperature(425), bauxite);
        assertTrue(digestion.occurred());
        Atoms.assertConserved(Atoms.of(lye, bauxite), Atoms.of(digestion.liquor(), digestion.solids()), "digestion");
        assertFalse(Bayer.redMud(digestion.liquor()).contains(GIBBSITE));

        // filtered, cooled and seeded: aluminium hydroxide comes down, all the caustic is back in the liquor
        Solution filtered = digestion.liquor().withSuspended(Mixture.empty(293)).atTemperature(320);
        assertFalse(Solutions.react(filtered, Mixture.empty(293), FluidReactions.AQUEOUS).occurred(), "no seed, no precipitate");
        Solutions.Reacted seeded = Solutions.react(filtered, mix(GIBBSITE, 0.1), FluidReactions.AQUEOUS);
        assertEquals(gibbsite * 1.5, seeded.solution().solutes().amountOf(SODIUM_HYDROXIDE), 1e-6);
        assertEquals(gibbsite + 0.1, seeded.solution().suspended().amountOf(GIBBSITE) + seeded.sediment().amountOf(GIBBSITE), 1e-6);

        Bayer.Calcination burned = Bayer.calcine(mix(GIBBSITE, 4), 1300, 0.7);
        assertEquals(4, Atoms.of(burned.charge(), burned.product()).get(Element.AL), 1e-9);
    }

    @Test
    void thermiteSplitsItsChargeIntoMetalAndSlag() {
        for (Mixture charge : new Mixture[] {mix(HEMATITE, 1, ALUMINUM, 2), mix(CHROMIA, 1, ALUMINUM, 3, SILICA, 1),
                mix(PYROLUSITE, 3, ALUMINUM, 2), mix(CHROMITE, 3, ALUMINUM, 8, SILICA, 2)}) {
            assertTrue(Thermite.ignitable(charge));
            Thermite.Fired fired = Thermite.fire(charge);
            assertTrue(fired.metal().totalMoles() > 0 && Atoms.of(fired.metal()).get(Element.O) == 0);
            Atoms.assertConserved(Atoms.of(charge), Atoms.of(fired.metal(), fired.slag()), "thermite " + charge);
        }
    }

    @Test
    void ammoniaCondensingScalesWithCoolantTemperature() {
        assertEquals(AmmoniaLoop.WATER_COOLED_MOL, AmmoniaLoop.condensingMol(0, Heat.AMBIENT_K), 1e-9);
        assertEquals(AmmoniaLoop.AIR_COOLED_MOL, AmmoniaLoop.condensingMol(0, AmmoniaLoop.COOLANT_MAX_K), 1e-9);
        assertEquals(AmmoniaLoop.AIR_COOLED_MOL, AmmoniaLoop.condensingMol(0, Double.NaN), 1e-9);
        double coldTower = AmmoniaLoop.condensingMol(0, 283);
        double warmPond = AmmoniaLoop.condensingMol(0, 303);
        assertTrue(coldTower > AmmoniaLoop.WATER_COOLED_MOL && warmPond < AmmoniaLoop.WATER_COOLED_MOL && warmPond > AmmoniaLoop.AIR_COOLED_MOL,
                "Cold tower " + coldTower + ", ambient " + AmmoniaLoop.WATER_COOLED_MOL + ", warm pond " + warmPond);
        assertEquals(AmmoniaLoop.REFRIGERATED_MOL, AmmoniaLoop.condensingMol(1.0, 283), 1e-9);
    }
}
