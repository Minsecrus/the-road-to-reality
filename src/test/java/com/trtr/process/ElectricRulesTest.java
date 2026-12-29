package com.trtr.process;

import static com.trtr.chem.ElectricSubstances.*;
import static com.trtr.chem.FluidSubstances.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.ElectricReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.SeriesCellGroup;
import com.trtr.process.Electrolysis.Process;
import org.junit.jupiter.api.Test;

/** 电与电解的数值规则（docs/014 M4c、docs/016 电化学、docs/017 电阻率）。 */
class ElectricRulesTest {
    private static final double K = Heat.AMBIENT_K;

    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((com.trtr.chem.Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    // ---- docs/014 电解表：每 10 mol 产品耗电 = n × 96.5 kJ × E

    @Test
    void electrolysisTableEnergies() {
        assertEquals(0.58, Process.COPPER_REFINING.megajoulesPerTenMol(), 0.005);
        assertEquals(6.8, Process.ZINC_WINNING.megajoulesPerTenMol(), 0.05);
        assertEquals(3.9, Process.WATER_SPLITTING.megajoulesPerTenMol(), 0.05);
        assertEquals(3.4, Process.DIAPHRAGM.megajoulesPerTenMol(), 0.03);
        assertEquals(4.1, Process.MERCURY_CELL.megajoulesPerTenMol(), 0.06);
        assertEquals(11.6, Process.MAGNESIUM_CELL.megajoulesPerTenMol(), 0.05);
        assertEquals(12.2, Process.HALL_HEROULT.megajoulesPerTenMol(), 0.05);
        // The table's 13.5 MJ for sodium is per 10 mol of the equation 2NaCl -> 2Na + Cl2 (20 mol Na, 10 mol Cl2);
        // by n x 96.5 x E one mol of sodium takes one electron at 7 V.
        assertEquals(6.75, Process.DOWNS.megajoulesPerTenMol(), 0.01);
        assertEquals(13.5, 2 * Process.DOWNS.megajoulesPerTenMol(), 0.01);
    }

    @Test
    void faradayLaw() {
        // 96.5 kC moves one mol of electrons.
        assertEquals(1, Electrolysis.electronMol(96.5, 1000), 1e-9);
        assertEquals(96.5 * 4.2, Electrolysis.kilojoules(1, 4.2), 1e-9);
        // An ingot of aluminium (10 mol): 12.2 MJ; 100 kW of hydro makes it in about two minutes.
        double joules = Process.HALL_HEROULT.megajoulesPerTenMol() * 1e6;
        assertEquals(122, joules / 100_000, 1);
        assertEquals(7, joules / 30_000 / 60, 0.3);
    }

    @Test
    void seriesGroupOnTheBus() {
        // 26 aluminium pots at 4.2 V fill the 110 V bus; one pot alone wastes 96% in the resistor.
        assertEquals(26, SeriesCellGroup.idealCount(Process.HALL_HEROULT.cellVolts()));
        SeriesCellGroup full = new SeriesCellGroup(4.2, 26, 900);
        assertEquals(26 * 4.2 / 110, full.usefulFraction(), 1e-9);
        // Energy drawn per mol of aluminium at the ideal count is the table value divided by the useful fraction.
        double molPerSecond = 26 * Electrolysis.electronMol(900, 1) / Process.HALL_HEROULT.electronsPerProduct();
        double kjPerMol = full.demandWatts() / 1000 / molPerSecond;
        assertEquals(Process.HALL_HEROULT.kilojoulesPerMol() / full.usefulFraction(), kjPerMol, 1e-6);
        assertFalse(new SeriesCellGroup(4.2, 27, 900).runs());
    }

    // ---- aqueous cells

    @Test
    void waterGivesHydrogenAndOxygenApart() {
        Solution lye = Solution.of(1000, POTASSIUM_HYDROXIDE, 1);
        Electrolysis.Aqueous step = Electrolysis.water(lye, 4);
        assertEquals(2, step.cathodeGas().amountOf(TRTRSubstances.HYDROGEN), 1e-9);
        assertEquals(1, step.anodeGas().amountOf(TRTRSubstances.OXYGEN), 1e-9);
        assertFalse(step.anodeGas().contains(TRTRSubstances.HYDROGEN));
        assertEquals(1000 - 2 * Solution.WATER_MOLAR_MASS, step.solution().waterMb(), 1e-6);
        assertEquals(1, step.solution().solutes().amountOf(POTASSIUM_HYDROXIDE), 1e-9);
        // Plain water does not conduct.
        assertFalse(Electrolysis.water(Solution.water(1000), 4).ran());
    }

    @Test
    void zincNeedsACleanSolution() {
        Solution clean = Solution.of(1000, ZINC_SULFATE, 2);
        Electrolysis.Aqueous step = Electrolysis.zinc(clean, 2);
        assertEquals(1, step.deposit().amountOf(ZINC), 1e-9);
        assertEquals(1, step.solution().solutes().amountOf(SULFURIC_ACID), 1e-9);
        assertEquals(0.5, step.anodeGas().amountOf(TRTRSubstances.OXYGEN), 1e-9);
        // Copper or iron left in: the current is spent, the zinc goes back into solution.
        Solution dirty = clean.plusSolute(COPPER_SULFATE, 0.05);
        Electrolysis.Aqueous spoiled = Electrolysis.zinc(dirty, 2);
        assertTrue(spoiled.ran());
        assertTrue(spoiled.deposit().isEmpty());
        assertEquals(2, spoiled.solution().solutes().amountOf(ZINC_SULFATE), 1e-9);
        assertEquals(1, spoiled.cathodeGas().amountOf(TRTRSubstances.HYDROGEN), 1e-9);
    }

    @Test
    void chlorAlkaliThreeProducts() {
        Solution brine = Solution.of(1000, SODIUM_CHLORIDE, 5);
        Electrolysis.ChlorAlkali step = Electrolysis.diaphragm(brine, 2);
        assertEquals(2, step.brine().solutes().amountOf(SODIUM_HYDROXIDE), 1e-9);
        assertEquals(1, step.anodeGas().amountOf(CHLORINE), 1e-9);
        assertEquals(1, step.cathodeGas().amountOf(TRTRSubstances.HYDROGEN), 1e-9);
        assertEquals(3, step.brine().solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        // The diaphragm cell stops at half conversion: its liquor always carries salt.
        Electrolysis.ChlorAlkali all = Electrolysis.diaphragm(brine, 100);
        assertEquals(2.5, all.brine().solutes().amountOf(SODIUM_HYDROXIDE), 1e-9);
        assertEquals(2.5, all.brine().solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        assertFalse(Electrolysis.diaphragm(all.brine(), 1).ran());
    }

    @Test
    void mercuryCellMakesPureCausticAndLosesMercury() {
        Solution brine = Solution.of(1000, SODIUM_CHLORIDE, 5);
        Electrolysis.ChlorAlkali step = Electrolysis.mercury(brine, 1, 2);
        assertEquals(2, step.causticMol(), 1e-9);
        assertFalse(step.brine().solutes().contains(SODIUM_HYDROXIDE));
        assertEquals(2 * Electrolysis.MERCURY_LOSS_PER_MOL, step.mercuryLost(), 1e-12);
        assertFalse(Electrolysis.mercury(brine, 0, 2).ran());
    }

    // ---- copper refining

    @Test
    void refiningSplitsTheAnode() {
        // Blister copper: 98 Cu, 1 Fe, 0.5 Zn, with silver, gold and platinum and a little cuprous sulfide.
        Mixture anode = mix(TRTRSubstances.COPPER, 98, TRTRSubstances.IRON, 1, ZINC, 0.5, SILVER, 0.15, GOLD, 0.02,
                PLATINUM, 0.002, TRTRSubstances.CHALCOCITE, 0.03);
        Solution bath = Solution.of(4000, mix(COPPER_SULFATE, 3, SULFURIC_ACID, 4), K);
        double metalBefore = 98 + 1 + 0.5;
        Electrolysis.Refining all = Electrolysis.refineCopper(anode, bath, 1000);
        assertTrue(all.anode().isEmpty());
        // Every electron pair plates one copper; the base metals stay in the bath as sulfates.
        assertEquals(metalBefore, all.cathode().totalMoles(), 1e-6);
        assertEquals(1, all.electrolyte().solutes().amountOf(FERROUS_SULFATE) + all.cathode().amountOf(TRTRSubstances.IRON), 1e-6);
        assertEquals(0.5, all.electrolyte().solutes().amountOf(ZINC_SULFATE), 1e-9);
        assertEquals(metalBefore * 2, all.electrons(), 1e-6);
        // 99.95% cathode copper.
        assertEquals(Electrolysis.CATHODE_PURITY, all.cathode().purityOf(TRTRSubstances.COPPER), 1e-6);
        assertEquals(1.0, Conductors.relativeResistance(all.cathode()), 1e-9);
        // Noble metals and inclusions fall as slime: about 2 mol per 1000 mol.
        assertEquals(0.15, all.slime().amountOf(SILVER), 1e-9);
        assertEquals(0.02, all.slime().amountOf(GOLD), 1e-9);
        assertEquals(0.002, all.slime().amountOf(PLATINUM), 1e-9);
        assertEquals(0.03, all.slime().amountOf(TRTRSubstances.CHALCOCITE), 1e-9);
        assertEquals(2, all.slime().totalMoles() / anode.totalMoles() * 1000, 0.1);
        // Sulfate is conserved: what the base metals took, the copper gave up.
        double sulfate = all.electrolyte().solutes().amountOf(COPPER_SULFATE) + all.electrolyte().solutes().amountOf(FERROUS_SULFATE)
                + all.electrolyte().solutes().amountOf(ZINC_SULFATE);
        assertEquals(3, sulfate, 1e-6);
        // Copper is conserved across anode, cathode and bath.
        assertEquals(98 + 3, all.cathode().amountOf(TRTRSubstances.COPPER) + all.electrolyte().solutes().amountOf(COPPER_SULFATE), 1e-6);
    }

    @Test
    void refiningNeedsItsElectrolyte() {
        Mixture anode = mix(TRTRSubstances.COPPER, 10);
        assertFalse(Electrolysis.refineCopper(anode, Solution.water(1000), 5).ran());
        assertFalse(Electrolysis.refineCopper(anode, Solution.of(1000, COPPER_SULFATE, 1), 5).ran());
        Solution bath = Solution.of(1000, mix(COPPER_SULFATE, 1, SULFURIC_ACID, 1), K);
        Electrolysis.Refining part = Electrolysis.refineCopper(anode, bath, 5);
        assertEquals(2.5, part.cathode().amountOf(TRTRSubstances.COPPER), 1e-9);
        assertEquals(7.5, part.anode().amountOf(TRTRSubstances.COPPER), 1e-9);
        // 0.58 MJ per 10 mol at 0.3 V.
        assertEquals(0.579, Electrolysis.kilojoules(20, 0.3) / 1000, 1e-3);
    }

    // ---- molten salts

    @Test
    void hallHeroultBurnsItsAnodeAndStarvesIntoAnodeEffect() {
        Mixture bath = mix(CRYOLITE, 10, ALUMINA, 6);
        // Cold bath: nothing.
        assertFalse(Electrolysis.molten(Process.HALL_HEROULT, bath, 100, 1000, 30).ran());
        Electrolysis.Molten step = Electrolysis.molten(Process.HALL_HEROULT, bath, 100, 1230, 30);
        assertEquals(10, step.metal(), 1e-9);
        // 7.5 mol of carbon anode per 10 mol of aluminium.
        assertEquals(7.5, step.carbonUsed(), 1e-9);
        assertEquals(7.5, step.gas().amountOf(TRTRSubstances.CARBON_DIOXIDE), 1e-9);
        assertEquals(1, step.bath().amountOf(ALUMINA), 1e-9);
        assertEquals(10, step.bath().amountOf(CRYOLITE), 1e-9);
        assertFalse(step.anodeEffect());
        // Run it dry: the alumina stops at the limit and the pot goes into anode effect.
        Electrolysis.Molten dry = Electrolysis.molten(Process.HALL_HEROULT, bath, 100, 1230, 1000);
        assertTrue(Electrolysis.aluminaFraction(dry.bath()) <= Electrolysis.ANODE_EFFECT_ALUMINA + 1e-9);
        Electrolysis.Molten starved = Electrolysis.molten(Process.HALL_HEROULT, dry.bath().plus(ALUMINA, -0.01), 100, 1230, 30);
        assertTrue(starved.anodeEffect());
        assertEquals(0, starved.metal(), 1e-12);
        assertEquals(Electrolysis.ANODE_EFFECT_VOLTS, Electrolysis.cellVolts(Process.HALL_HEROULT, dry.bath().plus(ALUMINA, -0.01)), 1e-9);
        assertEquals(4.2, Electrolysis.cellVolts(Process.HALL_HEROULT, bath), 1e-9);
        // No carbon anode: no aluminium.
        assertFalse(Electrolysis.molten(Process.HALL_HEROULT, bath, 0, 1230, 30).ran());
    }

    @Test
    void sodiumAndMagnesium() {
        Mixture downs = mix(SODIUM_CHLORIDE, 6, CALCIUM_CHLORIDE, 4);
        Electrolysis.Molten sodium = Electrolysis.molten(Process.DOWNS, downs, 0, 870, 2);
        assertEquals(2, sodium.metal(), 1e-9);
        assertEquals(1, sodium.gas().amountOf(CHLORINE), 1e-9);
        assertEquals(4, sodium.bath().amountOf(CALCIUM_CHLORIDE), 1e-9);
        // Without the calcium chloride flux the salt is still solid at 870 K.
        assertFalse(Electrolysis.molten(Process.DOWNS, mix(SODIUM_CHLORIDE, 6), 0, 870, 2).ran());
        Electrolysis.Molten magnesium = Electrolysis.molten(Process.MAGNESIUM_CELL, mix(MAGNESIUM_CHLORIDE, 5), 0, 1000, 2);
        assertEquals(1, magnesium.metal(), 1e-9);
        assertEquals(1, magnesium.gas().amountOf(CHLORINE), 1e-9);
        // The pot keeps itself hot on its own current and freezes when the current falls away.
        double hot = K;
        for (int i = 0; i < 120; i++) hot = Electrolysis.potTemperature(Process.HALL_HEROULT, hot, 1);
        assertTrue(hot >= 1230);
        for (int i = 0; i < 300; i++) hot = Electrolysis.potTemperature(Process.HALL_HEROULT, hot, 0.1);
        assertTrue(hot < 1230);
    }

    // ---- conductors (docs/017)

    @Test
    void resistivityTable() {
        assertEquals(1.0, Conductors.relativeResistance(mix(TRTRSubstances.COPPER, 10)), 1e-9);
        // Crucible copper, 1% iron by mass: 7.
        double copperGrams = 99;
        Mixture crucible = mix(TRTRSubstances.COPPER, copperGrams / 63.546, TRTRSubstances.IRON, 1 / 55.845);
        assertEquals(7, Conductors.relativeResistance(crucible), 0.01);
        // 0.5% arsenic: 3.5.
        Mixture arsenical = mix(TRTRSubstances.COPPER, (99.5 - 3 * 63.546 * 0.5 / 74.922) / 63.546,
                BronzeSubstances.COPPER_ARSENIDE, 0.5 / 74.922);
        assertEquals(3.5, Conductors.relativeResistance(arsenical), 0.01);
        assertEquals(1.6, Conductors.relativeResistance(mix(ALUMINUM, 10)), 1e-9);
        assertEquals(6, Conductors.relativeResistance(mix(TRTRSubstances.IRON, 10)), 1e-9);
        assertEquals(4, Conductors.relativeResistance(mix(TRTRSubstances.COPPER, 7, ZINC, 3)), 1e-9);
        // A busbar is a twentieth of the wire.
        assertEquals(Conductors.wireOhm(7) / 20, Conductors.busbarOhm(7), 1e-12);
        // Crucible copper wastes seven times what electrolytic copper does.
        assertEquals(7, ElectricSettlement.lineLoss(50, Conductors.wireOhm(7)) / ElectricSettlement.lineLoss(50, Conductors.wireOhm(1)), 0.01);
    }

    @Test
    void fuseGoesBeforeTheWire() {
        assertTrue(Conductors.FUSE_AMPERES < Conductors.WIRE_AMPACITY);
        assertEquals(Conductors.Trip.FUSE, Conductors.trip(true, true));
        assertEquals(Conductors.Trip.WIRE, Conductors.trip(false, true));
        assertEquals(Conductors.Trip.NONE, Conductors.trip(false, false));
    }

    // ---- sources

    @Test
    void voltaicPilePolarises() {
        double factor = 1;
        for (int i = 0; i < 10; i++) factor = ElectricSources.pileFactor(factor, true);
        assertEquals(0.5, factor, 1e-9);
        for (int i = 0; i < 40; i++) factor = ElectricSources.pileFactor(factor, true);
        assertTrue(factor < ElectricSources.PILE_SPENT);
        for (int i = 0; i < 120; i++) factor = ElectricSources.pileFactor(factor, false);
        assertTrue(factor > 0.99);
    }

    @Test
    void primaryCellsEatZinc() {
        // One mol of zinc at 1.1 V gives 212 kJ.
        assertEquals(1, ElectricSources.zincFor(2 * 96_500 * 1.1, ElectricSources.DANIELL_VOLTS), 1e-9);
        // Charge for charge, an ingot of refined copper costs an ingot of zinc.
        double coulombs = 10 * 2 * Electrolysis.COULOMBS_PER_MOL;
        assertEquals(10, ElectricSources.zincFor(coulombs * 1.1, 1.1), 1e-9);
        assertEquals(150_000, ElectricSources.roundTrip(ElectricSources.LEAD_ACID_JOULES), 1e-6);
    }

    @Test
    void turbineByHeadAndFlow() {
        assertEquals(100_000, ElectricSources.turbineWatts(16, 8, false), 1e-6);
        assertEquals(100_000, ElectricSources.turbineWatts(40, 20, false), 1e-6);
        assertEquals(25_000, ElectricSources.turbineWatts(4, 8, false), 1e-6);
        // Too little water to turn the runner.
        assertEquals(0, ElectricSources.turbineWatts(3, 8, false), 1e-9);
        assertEquals(0, ElectricSources.turbineWatts(16, 8, true), 1e-9);
        // Generator and motor: 85% each way.
        assertEquals(85_000, 100_000 * ElectricSettlement.GENERATOR_EFFICIENCY, 1e-6);
    }

    // ---- plating and slime

    @Test
    void platingTakesMetalFromTheBath() {
        Solution bath = Solution.of(1000, ZINC_SULFATE, 1);
        assertEquals(Plating.Metal.ZINC, Plating.bathMetal(bath));
        assertNull(Plating.bathMetal(Solution.water(1000)));
        Electrolysis.Aqueous step = Plating.step(Plating.Metal.ZINC, bath, 1);
        assertEquals(0.5, step.deposit().amountOf(ZINC), 1e-9);
        assertEquals(0.5, step.solution().solutes().amountOf(ZINC_SULFATE), 1e-9);
        // Silver takes one electron, gold three.
        assertEquals(1, Plating.step(Plating.Metal.SILVER, Solution.of(1000, SILVER_NITRATE, 2), 1).deposit().amountOf(SILVER), 1e-9);
        Electrolysis.Aqueous gold = Plating.step(Plating.Metal.GOLD, Solution.of(1000, CHLOROAURIC_ACID, 2), 3);
        assertEquals(1, gold.deposit().amountOf(GOLD), 1e-9);
        assertEquals(1.5, gold.anodeGas().amountOf(CHLORINE), 1e-9);
        assertEquals(1, gold.solution().solutes().amountOf(HYDROCHLORIC_ACID), 1e-9);
        assertTrue(Plating.Metal.ZINC.resists(MaterialCompatibility.Content.BRINE));
        assertFalse(Plating.Metal.ZINC.resists(MaterialCompatibility.Content.HYDROCHLORIC));
        assertTrue(Plating.Metal.GOLD.resists(MaterialCompatibility.Content.NITRIC));
        assertEquals(Plating.Metal.NICKEL, Plating.Metal.byId("nickel"));
    }

    @Test
    void slimeGivesSilverGoldAndALittlePlatinum() {
        Mixture slime = mix(SILVER, 1.5, GOLD, 0.2, PLATINUM, 0.02, TRTRSubstances.CHALCOCITE, 0.3);
        Plating.Parted parted = Plating.partSlime(slime);
        assertEquals(1.425, parted.silver(), 1e-9);
        assertEquals(0.196, parted.gold(), 1e-9);
        assertEquals(0.018, parted.platinum(), 1e-9);
        assertTrue(parted.platinum() < parted.gold() && parted.gold() < parted.silver());
        // Nothing is made: what is not recovered stays in the residue.
        assertEquals(slime.totalMoles(), parted.silver() + parted.gold() + parted.platinum() + parted.residue().totalMoles(), 1e-9);
    }

    // ---- electric heat

    @Test
    void electricFurnaces() {
        assertEquals(3000, ElectricHeat.resistanceWatts(1500), 1e-6);
        assertEquals(1500, ElectricHeat.clampSetpoint(9999), 1e-9);
        assertEquals(1250, ElectricHeat.clampSetpoint(1260), 1e-9);
        // The resistance furnace holds the temperature it is set to.
        FurnaceModel model = new FurnaceModel();
        FurnaceParams params = ElectricHeat.resistanceParams(1250);
        for (int i = 0; i < 400; i++) {
            model.setFuel(ElectricHeat.RESISTANCE, 1);
            model.ignite();
            model.step(params, false);
        }
        assertEquals(1250, model.temperature(), 0.5);
        // The arc furnace reduces chromite, which no fuel-fired furnace here can reach (1900 K).
        FurnaceModel arc = new FurnaceModel();
        FurnaceParams arcParams = ElectricHeat.arcParams(2000);
        arc.charge(mix(CHROMITE, 5, TRTRSubstances.CARBON, 20), arcParams);
        for (int i = 0; i < 200; i++) {
            arc.setFuel(ElectricHeat.ARC, 1);
            arc.ignite();
            arc.step(arcParams, false);
        }
        assertEquals(2000, arc.temperature(), 1);
        assertEquals(10, arc.contents().amountOf(CHROMIUM), 1e-6);
        assertEquals(5, arc.contents().amountOf(TRTRSubstances.IRON), 1e-6);
        assertFalse(arc.contents().contains(CHROMITE));
        // Turned all the way up, the bath boils: chromium (2944 K) and iron (3134 K) leave as vapour.
        FurnaceParams tooHot = ElectricHeat.arcParams(ElectricHeat.ARC_K);
        for (int i = 0; i < 200; i++) {
            arc.setFuel(ElectricHeat.ARC, 1);
            arc.ignite();
            arc.step(tooHot, false);
        }
        assertTrue(arc.temperature() > 3200);
        assertFalse(arc.contents().contains(CHROMIUM));
        assertEquals(60_000, ElectricHeat.arcWatts(ElectricHeat.ARC_K), 1e-6);
        assertEquals(2000, ElectricHeat.clampArc(2040), 1e-9);
        // Half the power: half the temperature rise.
        assertEquals(K + (ElectricHeat.ARC_K - K) / 2, ElectricHeat.reachableK(ElectricHeat.ARC_K, 0.5), 1e-9);
        // Manganese and phosphorus.
        assertEquals(1, ElectricReactions.arcFurnace().settle(mix(PYROLUSITE, 1, TRTRSubstances.CARBON, 2).atTemperature(1600))
                .amountOf(MANGANESE), 1e-9);
        assertEquals(1, ElectricReactions.arcFurnace().settle(mix(TRICALCIUM_PHOSPHATE, 2, TRTRSubstances.SILICA, 6,
                TRTRSubstances.CARBON, 10).atTemperature(1800)).amountOf(PHOSPHORUS), 1e-9);
    }
}
