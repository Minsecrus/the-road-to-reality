package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemReactions;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

/** 后期化学补缺模块（latechem）的规则。 */
class LateChemRulesTest {
    /** A slurry like the Bayer vat's: lye with hydroxide hanging in it, amounts that are not round numbers. */
    private static Solution slurry() {
        return Solution.of(3000, Mixture.of(293, FluidSubstances.SODIUM_HYDROXIDE, 7.0 / 3)
                        .plus(SynthesisSubstances.SODIUM_ALUMINATE, 0.0123456),
                Mixture.of(293, SynthesisSubstances.GIBBSITE, 20.0 / 7), 293.04);
    }

    @Test
    void aStoredBucketNeverHoldsMoreThanWasScooped() {
        Solution vat = slurry();
        int roundedUp = 0;
        for (double scoop = 1000; scoop > 990; scoop -= 0.37) {
            Solution taken = vat.portion(scoop);
            Solution stored = ContainerRounding.stored(taken);
            assertTrue(stored.volumeMb() <= taken.volumeMb() + 1e-9, "stored " + stored.volumeMb() + " of " + taken.volumeMb());
            assertTrue(taken.volumeMb() - stored.volumeMb() < 0.1, "and loses no more than rounding");
            // What plain nearest-rounding would have written.
            double plain = Math.round(taken.waterMb() * 100.0) / 100.0;
            if (Solution.of(plain, stored.solutes(), stored.suspended(), 293).volumeMb() > taken.volumeMb() + 1e-9) roundedUp++;
            assertEquals(taken.solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE),
                    stored.solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE), 0.0005 + 1e-12, "solutes to the nearest 0.001 mol");
            assertEquals(293.0, stored.temperatureK(), 1e-9);
        }
        assertTrue(roundedUp > 0, "the case the fix is for does occur in this sweep");
    }

    @Test
    void aFullBucketPoursOutCompletelyIntoAnEqualEmptyVessel() {
        double capacity = 1000;
        Solution scooped = ContainerRounding.stored(slurry().portion(capacity));
        // VesselBlock.pourOrScoop: everything goes when the vessel takes the whole volume.
        assertTrue(scooped.volumeMb() <= capacity, "fits the rack it is poured into");
        // And a sliver that does stay behind (the vessel was a hair short) does not count as contents.
        Solution sliver = scooped.scaled(0.00002);
        assertTrue(sliver.volumeMb() > 0 && !sliver.solutes().isEmpty());
        assertTrue(ContainerRounding.empty(sliver), "0.02 mB of slurry rounds to an empty bucket");
        assertFalse(ContainerRounding.empty(scooped.scaled(0.01)), "ten mB is still something");
        assertFalse(ContainerRounding.empty(Solution.of(0.2, FluidSubstances.SODIUM_HYDROXIDE, 0.01)),
                "a few drops of strong lye are still lye");
        assertTrue(ContainerRounding.empty(Solution.EMPTY));
    }

    // ---- noble-metal trace of sulfide copper ore

    @Test
    void theNobleTraceFollowsTheCopperThroughDressingRoastingAndRefining() {
        for (OreType type : new OreType[] {OreType.CHALCOPYRITE, OreType.CHALCOCITE}) {
            Mixture ore = type.composition(Ores.Grade.MEDIUM);
            double platinum = ore.amountOf(ElectricSubstances.PLATINUM);
            assertEquals(0.002, platinum, 1e-12);
            assertEquals(NobleMetals.trace(ore), ore.amountOf(ElectricSubstances.SILVER) + ore.amountOf(ElectricSubstances.GOLD) + platinum, 1e-12);
            // Gravity keeps what is heavy: platinum and gold are the heaviest things in the ore.
            Mixture washed = OreDressing.wash(ore);
            assertEquals(platinum * OreDressing.HEAVY_KEPT, washed.amountOf(ElectricSubstances.PLATINUM), 1e-12);
            assertEquals(0.002, Math.round(washed.amountOf(ElectricSubstances.PLATINUM) * 1000) / 1000.0, 1e-12,
                    "and on the item's composition it is still the same step");
            // Roasting burns sulfur, not platinum.
            Mixture calcine = Roasting.fire(washed, 1100).solids();
            assertEquals(washed.amountOf(ElectricSubstances.PLATINUM), calcine.amountOf(ElectricSubstances.PLATINUM), 1e-12);
            assertEquals(washed.amountOf(ElectricSubstances.SILVER), calcine.amountOf(ElectricSubstances.SILVER), 1e-12);
        }
        // In the refining cell the noble metals take no current and fall as slime, mole for mole.
        Mixture anode = Mixture.of(293, TRTRSubstances.COPPER, 50).plus(TRTRSubstances.IRON, 0.2)
                .plus(ElectricSubstances.SILVER, 0.19).plus(ElectricSubstances.GOLD, 0.019).plus(ElectricSubstances.PLATINUM, 0.015);
        assertTrue(NobleMetals.worthKeeping(anode.scaled(0.2)), "a ten-mole ingot of it carries a recordable trace");
        assertFalse(NobleMetals.worthKeeping(Mixture.of(293, TRTRSubstances.COPPER, 10)), "plain copper does not");
        Solution bath = Solution.of(800, Mixture.of(293, FluidSubstances.COPPER_SULFATE, 1.5).plus(FluidSubstances.SULFURIC_ACID, 0.5), 293);
        Electrolysis.Refining all = Electrolysis.refineCopper(anode, bath, 1000);
        assertTrue(all.anode().isEmpty());
        assertEquals(0.015, all.slime().amountOf(ElectricSubstances.PLATINUM), 1e-12);
        assertEquals(0.019, all.slime().amountOf(ElectricSubstances.GOLD), 1e-12);
        assertEquals(0.19, all.slime().amountOf(ElectricSubstances.SILVER), 1e-12);
        assertEquals(0, all.cathode().amountOf(ElectricSubstances.PLATINUM), 1e-12);
        Plating.Parted parted = Plating.partSlime(all.slime());
        assertEquals(0.015 * Plating.PLATINUM_RECOVERY, parted.platinum(), 1e-12);
    }

    // ---- aqua regia and platinum recovery

    private static ReactionRegistry aquaRegia() {
        ReactionRegistry registry = new ReactionRegistry();
        LateChemReactions.aqueous().forEach(registry::register);
        return registry;
    }

    @Test
    void platinumNeedsHotAquaRegiaAndGoldOnlyAquaRegia() {
        Mixture acids = Mixture.of(293, FluidSubstances.HYDROCHLORIC_ACID, 3).plus(FluidSubstances.NITRIC_ACID, 1);
        Mixture metals = Mixture.of(293, LateChemSubstances.PLATINUM, 0.13).plus(LateChemSubstances.GOLD, 0.05)
                .plus(BronzeSubstances.ARSENIC_TRIOXIDE, 0.4);
        Solutions.Reacted cold = Solutions.react(Solution.of(1000, acids, 293), metals, aquaRegia());
        assertEquals(0.13, cold.sediment().amountOf(LateChemSubstances.PLATINUM), 1e-12, "cold: the platinum is untouched");
        assertEquals(0.05, cold.solution().solutes().amountOf(ElectricSubstances.CHLOROAURIC_ACID), 1e-9, "but the gold is gone");
        assertEquals(0.05, cold.gas().amountOf(LateChemSubstances.NITRIC_OXIDE), 1e-9, "one NO for each gold");

        Solutions.Reacted hot = Solutions.react(Solution.of(1000, acids, 340), metals, aquaRegia());
        assertEquals(0, hot.sediment().amountOf(LateChemSubstances.PLATINUM), 1e-12);
        assertEquals(0.13, hot.solution().solutes().amountOf(LateChemSubstances.CHLOROPLATINIC_ACID), 1e-9);
        assertEquals(0.4, hot.sediment().amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 1e-12, "the poison stays on the bottom");
        assertEquals(3 - 6 * 0.13 - 4 * 0.05, hot.solution().solutes().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9,
                "six HCl for a platinum, four for a gold");
        assertEquals(0.05 + 0.13 * 4 / 3, hot.gas().amountOf(LateChemSubstances.NITRIC_OXIDE), 1e-9);
        // Neither acid alone.
        for (Mixture one : new Mixture[] {Mixture.of(340, FluidSubstances.HYDROCHLORIC_ACID, 3), Mixture.of(340, FluidSubstances.NITRIC_ACID, 1)}) {
            Solutions.Reacted alone = Solutions.react(Solution.of(1000, one, 340), metals, aquaRegia());
            assertEquals(0.13, alone.sediment().amountOf(LateChemSubstances.PLATINUM), 1e-12);
            assertEquals(0.05, alone.sediment().amountOf(LateChemSubstances.GOLD), 1e-12);
        }

        // Sal ammoniac: the chloroplatinate comes down, the acid is given back.
        Solutions.Reacted salted = Solutions.react(hot.solution().atTemperature(300),
                Mixture.of(300, LateChemSubstances.AMMONIUM_CHLORIDE, 0.4), aquaRegia());
        Mixture yellow = salted.solution().suspended();
        assertEquals(0.13, yellow.amountOf(LateChemSubstances.AMMONIUM_CHLOROPLATINATE), 1e-9);
        assertEquals(0, salted.solution().solutes().amountOf(LateChemSubstances.CHLOROPLATINIC_ACID), 1e-9);
        assertEquals(0.05, salted.solution().solutes().amountOf(ElectricSubstances.CHLOROAURIC_ACID), 1e-9, "the gold stays in the liquor");

        // The kiln.
        assertTrue(PlatinumRecovery.ignitable(yellow));
        assertFalse(PlatinumRecovery.ignitable(metals));
        PlatinumRecovery.Ignited cool = PlatinumRecovery.ignite(yellow, 650);
        assertTrue(cool.gases().isEmpty());
        assertEquals(0.13, cool.solids().amountOf(LateChemSubstances.AMMONIUM_CHLOROPLATINATE), 1e-9);
        PlatinumRecovery.Ignited ignited = PlatinumRecovery.ignite(yellow, 800);
        assertEquals(0.13, ignited.solids().amountOf(LateChemSubstances.PLATINUM), 1e-9, "every atom of platinum is back");
        assertEquals(0.13, ignited.solids().totalMoles(), 1e-9, "and nothing else stays in the kiln");
        assertEquals(0.13 * 16 / 3, ignited.gases().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9);
        assertEquals(0.13 * 2 / 3, ignited.gases().amountOf(LateChemSubstances.AMMONIUM_CHLORIDE), 1e-9, "sal ammoniac sublimes");
        assertEquals(0.13 * 2 / 3, ignited.gases().amountOf(FluidSubstances.NITROGEN), 1e-9);
    }

    @Test
    void aWornGauzeHoldsWhatIsLeftOfItsPlatinum() {
        assertEquals(0.05, PlatinumRecovery.gauzeMetal(1).amountOf(LateChemSubstances.PLATINUM), 1e-12);
        assertEquals(0.03, PlatinumRecovery.gauzeMetal(0.6).amountOf(LateChemSubstances.PLATINUM), 1e-12);
        assertTrue(PlatinumRecovery.gauzeMetal(0).isEmpty());
        assertEquals(0.1, PlatinumRecovery.NET_PLATINUM_MOL, 1e-12);
        assertEquals(330, PlatinumRecovery.DISSOLVE_MIN_K, 1e-12);
        assertEquals(700, PlatinumRecovery.IGNITION_K, 1e-12);
    }

    // ---- Deacon process

    private static Mixture deaconFeed(double hcl, double oxygen, double nitrogen) {
        return Mixture.of(700, FluidSubstances.HYDROCHLORIC_ACID, hcl).plus(TRTRSubstances.OXYGEN, oxygen).plus(FluidSubstances.NITROGEN, nitrogen);
    }

    @Test
    void deaconConversionIsLimitedByEquilibrium() {
        assertEquals(292, Deacon.equilibriumConstant(650), 1);
        assertEquals(64.4, Deacon.equilibriumConstant(700), 0.1);
        assertEquals(17.4, Deacon.equilibriumConstant(750), 0.1);
        // The table in Deacon's javadoc: stoichiometric air, pure oxygen, double air.
        double[][] table = {{650, 0.7725, 0.7953, 0.8203}, {700, 0.7114, 0.7383, 0.7598}, {750, 0.6504, 0.6804, 0.6974}};
        for (double[] row : table) {
            assertEquals(row[1], Deacon.equilibrium(deaconFeed(4, 1, Deacon.NITROGEN_PER_OXYGEN), row[0]).convertedHcl() / 4, 5e-4);
            assertEquals(row[2], Deacon.equilibrium(deaconFeed(4, 1, 0), row[0]).convertedHcl() / 4, 5e-4);
            assertEquals(row[3], Deacon.equilibrium(deaconFeed(4, 2, 2 * Deacon.NITROGEN_PER_OXYGEN), row[0]).convertedHcl() / 4, 5e-4);
        }
        // Atoms are conserved and the products come out in the 2 : 2 of the equation.
        Mixture feed = deaconFeed(4, 1, Deacon.NITROGEN_PER_OXYGEN);
        Deacon.Pass pass = Deacon.equilibrium(feed, 700);
        double converted = pass.convertedHcl();
        assertEquals(4 - converted, pass.out().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9);
        assertEquals(1 - converted / 4, pass.out().amountOf(TRTRSubstances.OXYGEN), 1e-9);
        assertEquals(converted / 2, pass.out().amountOf(FluidSubstances.CHLORINE), 1e-9);
        assertEquals(converted / 2, pass.out().amountOf(TRTRSubstances.WATER), 1e-9);
        assertEquals(Deacon.NITROGEN_PER_OXYGEN, pass.out().amountOf(FluidSubstances.NITROGEN), 1e-9);
        assertEquals(converted / 2, pass.chlorine(), 1e-12);
        // At equilibrium the reaction quotient is K: a second pass changes nothing.
        assertEquals(0, Deacon.equilibrium(pass.out(), 700).convertedHcl(), 1e-6);
        // Gas that is already over-converted for a hotter bed is not un-made by this one-way solver, but makes no more.
        assertEquals(0, Deacon.equilibrium(pass.out(), 750).convertedHcl(), 1e-9);
        // Nothing to react with: nothing happens.
        assertEquals(0, Deacon.equilibrium(deaconFeed(4, 0, 3), 700).convertedHcl(), 1e-12);
    }

    @Test
    void deaconReactorNeedsItsCatalystAndItsWindow() {
        Mixture feed = deaconFeed(4, 0, 0).plusAll(Deacon.airFor(4, 0));
        assertEquals(1, feed.amountOf(TRTRSubstances.OXYGEN), 1e-12, "air for the stoichiometric oxygen");
        assertEquals(3.762, feed.amountOf(FluidSubstances.NITROGEN), 1e-3);
        assertTrue(Deacon.airFor(4, 1).isEmpty(), "oxygen from the gas line needs no air");
        assertEquals(0.5, Deacon.airFor(4, 0.5).amountOf(TRTRSubstances.OXYGEN), 1e-12);

        assertEquals(0, Deacon.step(feed, 640, 1).convertedHcl(), 1e-12, "too cold: the gas passes unchanged");
        assertEquals(0, Deacon.step(feed, 700, 0).convertedHcl(), 1e-12, "no catalyst: unchanged");
        double full = Deacon.step(feed, 700, 1).convertedHcl();
        assertEquals(4 * 0.7114, full, 2e-3);
        assertEquals(full / 2, Deacon.step(feed, 700, 0.5).convertedHcl(), 1e-9, "half a bed reaches half the gas");
        assertEquals(4 - full / 2, Deacon.step(feed, 700, 0.5).out().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9);
        assertEquals(full, Deacon.step(feed, 700, 2).convertedHcl(), 1e-9, "more than a bed is no better");
        assertTrue(Deacon.step(feed, 800, 1).convertedHcl() < Deacon.step(feed, 740, 1).convertedHcl(), "hotter converts less");

        assertEquals(1, Deacon.catalystAfter(1, 750), 1e-12);
        assertEquals(0.99, Deacon.catalystAfter(1, 760), 1e-12, "above the window the cupric chloride boils off");
        assertTrue(Deacon.inWindow(650) && Deacon.inWindow(750) && !Deacon.inWindow(649) && !Deacon.inWindow(751));

        // Over a campfire (900 K) the idle bed settles at 700 K; at full flow the reaction's own heat lifts it, still inside.
        double idle = 293;
        double busy = 293;
        for (int i = 0; i < 2000; i++) {
            idle = Deacon.bedTemperature(idle, 900, 0);
            busy = Deacon.bedTemperature(busy, 900, busy >= Deacon.MIN_K
                    ? Deacon.step(deaconFeed(4, 0, 0).plusAll(Deacon.airFor(4, 0)), busy, 1).convertedHcl() : 0);
        }
        assertEquals(700, idle, 0.5);
        assertTrue(busy > 730 && busy < Deacon.MAX_K, "full flow over a campfire: " + busy);
        // Over a furnace (1100 K) it runs at 900 K: outside the window.
        double hot = 293;
        for (int i = 0; i < 2000; i++) hot = Deacon.bedTemperature(hot, 1100, 0);
        assertEquals(900, hot, 0.5);
        double cold = 700;
        for (int i = 0; i < 2000; i++) cold = Deacon.bedTemperature(cold, Double.NaN, 0);
        assertEquals(293, cold, 0.5, "no fire, no heat");
    }

    // ---- cell voltage: decomposition voltage plus IR drop

    @Test
    void cellVoltageIsTheTableValueAtTheDesignPoint() {
        for (Electrolysis.Process process : Electrolysis.Process.values()) {
            double reference = CellVoltage.cell(process).referenceMolPerL();
            assertEquals(process.cellVolts(), CellVoltage.volts(process, CellVoltage.DESIGN_AMPERES, reference), 1e-9, process.name());
            assertTrue(CellVoltage.cell(process).decompositionVolts() < process.cellVolts(), process.name());
            assertEquals(CellVoltage.cell(process).decompositionVolts(), CellVoltage.volts(process, 0, reference), 1e-12,
                    "no current, no drop");
            // R = gap / (conductivity × area).
            CellVoltage.Cell cell = CellVoltage.cell(process);
            assertEquals(cell.gapM() / (CellVoltage.referenceConductivity(process) * cell.areaM2()), CellVoltage.ohm(process, reference), 1e-12);
            assertEquals(process.kilojoulesPerMol(), CellVoltage.kilojoulesPerMol(process, 1000, reference), 1e-9);
        }
        // The conductivities the geometry implies (S/m): sensible figures for these electrolytes.
        assertEquals(60, CellVoltage.referenceConductivity(Electrolysis.Process.COPPER_REFINING), 1e-9);
        assertEquals(40, CellVoltage.referenceConductivity(Electrolysis.Process.ZINC_WINNING), 1e-9);
        assertEquals(60, CellVoltage.referenceConductivity(Electrolysis.Process.WATER_SPLITTING), 1e-9);
        assertEquals(25, CellVoltage.referenceConductivity(Electrolysis.Process.DIAPHRAGM), 1e-9);
        assertEquals(25, CellVoltage.referenceConductivity(Electrolysis.Process.MERCURY_CELL), 1e-9);
        assertEquals(250, CellVoltage.referenceConductivity(Electrolysis.Process.DOWNS), 1e-9);
        assertEquals(200, CellVoltage.referenceConductivity(Electrolysis.Process.MAGNESIUM_CELL), 1e-9);
        assertEquals(220, CellVoltage.referenceConductivity(Electrolysis.Process.HALL_HEROULT), 1e-9);
        assertEquals(1000, CellVoltage.currentDensity(Electrolysis.Process.WATER_SPLITTING, 1000), 1e-9, "A/m2");
        assertEquals(10_000, CellVoltage.currentDensity(Electrolysis.Process.HALL_HEROULT, 1000), 1e-9, "1 A/cm2 in the pot");
    }

    @Test
    void lowerCurrentDensityAndStrongerElectrolyteMeanLowerVoltage() {
        Electrolysis.Process water = Electrolysis.Process.WATER_SPLITTING;
        assertEquals(2.0, CellVoltage.volts(water, 1000, 5), 1e-9);
        assertEquals(1.8, CellVoltage.volts(water, 500, 5), 1e-9, "half the current density, half the drop");
        assertEquals(1.64, CellVoltage.volts(water, 100, 5), 1e-9);
        assertEquals(1.604, CellVoltage.volts(water, 10, 5), 1e-9);
        assertEquals(2.4, CellVoltage.volts(water, 1000, 2.5), 1e-9, "half-strength lye, twice the drop");
        assertEquals(5.6, CellVoltage.volts(water, 1000, 0.5), 1e-9);
        assertEquals(2.0, CellVoltage.volts(water, 1000, 8), 1e-9, "stronger than the reference is no better");
        assertEquals(1.6 + 0.4 * 50, CellVoltage.volts(water, 1000, 0.01), 1e-9, "the floor: 2% of the reference conductivity");
        // Energy per mole follows the voltage; so does the number of cells one 110 V bus can drive in series.
        assertEquals(2 * 96.5 * 2.0, CellVoltage.kilojoulesPerMol(water, 1000, 5), 1e-9);
        assertEquals(2 * 96.5 * 1.64, CellVoltage.kilojoulesPerMol(water, 100, 5), 1e-9, "18% less energy a mole at a tenth of the rate");
        assertEquals(55, CellVoltage.cellsOnBus(water, 1000, 5));
        assertEquals(67, CellVoltage.cellsOnBus(water, 100, 5));
        assertEquals(19, CellVoltage.cellsOnBus(water, 1000, 0.5));
        assertEquals(26, CellVoltage.cellsOnBus(Electrolysis.Process.HALL_HEROULT, 1000, 0));
        assertEquals(37, CellVoltage.cellsOnBus(Electrolysis.Process.HALL_HEROULT, 500, 0), "1.7 + 1.25 = 2.95 V a pot");
        // Molten salts have no concentration to speak of.
        assertEquals(CellVoltage.volts(Electrolysis.Process.DOWNS, 300, 0), CellVoltage.volts(Electrolysis.Process.DOWNS, 300, 99), 1e-12);
        // What carries the current in each bath.
        Solution acid = Solution.of(1000, Mixture.of(293, FluidSubstances.SULFURIC_ACID, 1.0).plus(FluidSubstances.COPPER_SULFATE, 0.5), 293);
        assertEquals(acid.concentration(FluidSubstances.SULFURIC_ACID) + acid.concentration(FluidSubstances.COPPER_SULFATE),
                CellVoltage.carrier(Electrolysis.Process.COPPER_REFINING, acid), 1e-12);
        assertEquals(0, CellVoltage.carrier(water, acid), 1e-12, "acid is not lye");
        assertEquals(0, CellVoltage.carrier(Electrolysis.Process.HALL_HEROULT, acid), 1e-12);
        // The anode effect overrides everything.
        Mixture starved = Mixture.of(1230, ElectricSubstances.CRYOLITE, 10);
        assertEquals(Electrolysis.ANODE_EFFECT_VOLTS, CellVoltage.volts(Electrolysis.Process.HALL_HEROULT, starved, Solution.EMPTY, 10), 1e-12);
        Mixture fed = starved.plus(ElectricSubstances.ALUMINA, 3);
        assertEquals(1.7 + 2.5 * 0.3, CellVoltage.volts(Electrolysis.Process.HALL_HEROULT, fed, Solution.EMPTY, 300), 1e-9);
    }

    @Test
    void theIrDropHeatsTheElectrolyte() {
        Electrolysis.Process water = Electrolysis.Process.WATER_SPLITTING;
        assertEquals(400, CellVoltage.heatWatts(water, 1000, 5), 1e-9, "I2R: 0.4 V at 1000 A");
        assertEquals(4, CellVoltage.heatWatts(water, 100, 5), 1e-9);
        assertEquals(40, CellVoltage.steadyRiseK(water, 1000, 5), 1e-9);
        assertEquals(0.4, CellVoltage.steadyRiseK(water, 100, 5), 1e-9);
        assertEquals(80, CellVoltage.steadyRiseK(water, 1000, 2.5), 1e-9);
        // With the vessel's own cooling (Heat.step towards ambient) the bath settles forty kelvin up.
        Solution lye = Solution.of(1000, FluidSubstances.POTASSIUM_HYDROXIDE, 6.5);
        assertTrue(CellVoltage.carrier(water, lye) >= 5);
        for (int i = 0; i < 600; i++) {
            lye = CellVoltage.warm(water, lye, 1000);
            lye = lye.atTemperature(Heat.step(lye.temperatureK(), Heat.AMBIENT_K));
        }
        assertEquals(Heat.AMBIENT_K + 40, lye.temperatureK(), 0.01);
        assertEquals(1000, lye.waterMb(), 1e-9, "nothing boils");
        // Weak lye at full current: it boils, the water goes and the lye gets stronger.
        Solution weak = Solution.of(1000, FluidSubstances.POTASSIUM_HYDROXIDE, 0.5);
        double before = CellVoltage.carrier(water, weak);
        for (int i = 0; i < 600; i++) {
            weak = CellVoltage.warm(water, weak, 1000);
            weak = weak.atTemperature(Heat.step(weak.temperatureK(), Heat.AMBIENT_K));
        }
        assertTrue(weak.waterMb() < 900, "water boiled off: " + weak.waterMb());
        assertEquals(0.5, weak.solutes().amountOf(FluidSubstances.POTASSIUM_HYDROXIDE), 1e-12, "the potash stays");
        assertTrue(CellVoltage.carrier(water, weak) > before);
        assertEquals(Solutions.BOILING_K, CellVoltage.warm(water, weak.atTemperature(372.9), 1000).temperatureK(), 1e-9);
        // No current, no heat; molten pots keep their own heat rule.
        assertEquals(293, CellVoltage.warm(water, Solution.of(1000, FluidSubstances.POTASSIUM_HYDROXIDE, 1), 0).temperatureK(), 1e-12);
        assertEquals(2.26, CellVoltage.boilOffMb(1000, 1.2217) , 0.01, "4.18 kJ a kelvin against 2260 J a gram");
    }

    // ---- hazards

    @Test
    void hydrogenExplodesBetweenFourAndSeventyFivePercent() {
        int room = 27;
        assertEquals(0.04, LateHazards.hydrogenFraction(0.04 * 40 * room, room), 1e-12);
        assertFalse(LateHazards.hydrogenExplosive(0.039));
        assertTrue(LateHazards.hydrogenExplosive(0.04));
        assertTrue(LateHazards.hydrogenExplosive(0.30));
        assertTrue(LateHazards.hydrogenExplosive(0.75));
        assertFalse(LateHazards.hydrogenExplosive(0.76), "too rich to burn");
        assertEquals(0, LateHazards.hydrogenFraction(5, 0), 1e-12);
        assertEquals(1, LateHazards.hydrogenFraction(1e6, room), 1e-12);
        // Lean: all of it burns. Rich: only as much as the room's oxygen allows (2 H2 to an O2).
        assertEquals(60, LateHazards.hydrogenBurnt(60, room), 1e-9);
        double rich = 0.6 * 40 * room;
        assertEquals(2 * 0.21 * 0.4 * 40 * room, LateHazards.hydrogenBurnt(rich, room), 1e-9);
        assertTrue(LateHazards.hydrogenBurnt(rich, room) < rich);
        // Power grows with what burnt, within 2..7; weaker than firedamp mole for mole.
        assertEquals(2, LateHazards.hydrogenBlastPower(0), 1e-6);
        assertEquals(2 + Math.sqrt(60) / 3, LateHazards.hydrogenBlastPower(60), 1e-6);
        assertEquals(7, LateHazards.hydrogenBlastPower(1e6), 1e-6);
        assertTrue(LateHazards.hydrogenBlastPower(60) < MineAir.explosionPower(60));
        // The flash is worst near the stoichiometric mixture.
        assertEquals(0, LateHazards.hydrogenBurnDamage(0.02), 1e-6);
        assertEquals(6, LateHazards.hydrogenBurnDamage(0.04), 1e-6);
        assertEquals(20, LateHazards.hydrogenBurnDamage(0.296), 1e-6);
        assertEquals(6, LateHazards.hydrogenBurnDamage(0.75), 1e-6);
        assertTrue(LateHazards.hydrogenBurnDamage(0.15) > 6 && LateHazards.hydrogenBurnDamage(0.15) < 20);
    }

    @Test
    void sodiumOnWaterIsAnExplosionAndHydrogen() {
        assertEquals(0, LateHazards.sodiumBlastPower(0.005), 1e-6, "a crumb only fizzes");
        assertEquals(1.1, LateHazards.sodiumBlastPower(0.01), 1e-6);
        assertEquals(3, LateHazards.sodiumBlastPower(4), 1e-6);
        assertEquals(1 + Math.sqrt(10), LateHazards.sodiumBlastPower(10), 1e-6, "a jar of ten moles: about a block of TNT");
        assertEquals(6, LateHazards.sodiumBlastPower(640), 1e-6);
        assertEquals(5, LateHazards.sodiumHydrogen(10), 1e-12, "2Na + 2H2O -> 2NaOH + H2");
    }

    @Test
    void nitrogenDioxideHurtsHoursLater() {
        assertEquals(0, LateHazards.nitrousDose(0.0019, 0), 1e-12, "below 50 ppm nothing is counted");
        assertEquals(1, LateHazards.nitrousDose(0.002, 0), 1e-12);
        assertEquals(3, LateHazards.nitrousDose(0.006, 0), 1e-12);
        assertEquals(5, LateHazards.nitrousDose(1, 0), 1e-12, "capped");
        assertEquals(1.5, LateHazards.nitrousDose(0.006, 0.5), 1e-12, "a mask halves it");
        // A minute in thin fumes from tick 1000.
        LateHazards.Lungs lungs = LateHazards.Lungs.CLEAR;
        for (int second = 0; second < 60; second++) {
            lungs = LateHazards.inhale(lungs, 1, 1000 + second * 20L);
            lungs = LateHazards.mature(lungs, 1000 + second * 20L);
            assertEquals(0, LateHazards.nitrousHit(lungs), 1e-6, "nothing is felt while breathing it");
        }
        assertEquals(60, lungs.latent(), 1e-9);
        assertEquals(1000 + LateHazards.NO2_LATENCY_TICKS, lungs.dueTick(), "the clock runs from the first breath");
        assertEquals(3, lungs.pendingDamage(), 1e-9);
        assertEquals(6000, LateHazards.NO2_LATENCY_TICKS, "six game hours");
        // Nothing until the hour comes.
        lungs = LateHazards.mature(lungs, 1000 + 5999);
        assertEquals(0, lungs.active(), 1e-12);
        lungs = LateHazards.mature(lungs, 1000 + 6000);
        assertEquals(60, lungs.active(), 1e-9);
        assertEquals(0, lungs.latent(), 1e-12);
        double total = 0;
        int hits = 0;
        while (LateHazards.nitrousHit(lungs) > 0) {
            total += LateHazards.nitrousHit(lungs);
            lungs = LateHazards.afterHit(lungs);
            hits++;
        }
        assertEquals(3, total, 1e-6, "sixty doses at 0.05: three half-hearts in all");
        assertEquals(3, hits);
        assertTrue(lungs.clear());
        // A second exposure during the latent period does not put the clock back; one after the attack starts a new clock.
        LateHazards.Lungs again = LateHazards.inhale(LateHazards.inhale(LateHazards.Lungs.CLEAR, 10, 0), 10, 3000);
        assertEquals(6000, again.dueTick());
        assertEquals(20, again.latent(), 1e-12);
        LateHazards.Lungs later = LateHazards.inhale(LateHazards.mature(again, 6000), 5, 7000);
        assertEquals(20, later.active(), 1e-12);
        assertEquals(13000, later.dueTick());
        // The load is capped at a lethal forty.
        LateHazards.Lungs soaked = LateHazards.inhale(LateHazards.Lungs.CLEAR, 1e9, 0);
        assertEquals(LateHazards.NO2_MAX_DAMAGE, soaked.pendingDamage(), 1e-9);
    }

    @Test
    void sulfurTrioxideWantsStrongAcidOrItGoesUpTheStackAsMist() {
        assertEquals(0.5, LateHazards.mistFraction(0), 1e-12, "water: half is mist");
        assertEquals(0.5 * (1 - 0.65 / 0.98), LateHazards.mistFraction(0.65), 1e-12);
        assertEquals(0.102, LateHazards.mistFraction(0.78), 1e-3);
        assertEquals(0, LateHazards.mistFraction(0.98), 1e-12);
        assertEquals(0, LateHazards.mistFraction(1.0), 1e-12);
        // Through a three-segment tower: the same gas, three sprays.
        Mixture gas = Mixture.of(293, FluidSubstances.SULFUR_TRIOXIDE, 1);
        double reach = Absorption.fraction(3);
        Absorption.Pass water = Absorption.pass(gas, Solution.water(800), 3, FluidReactions.AQUEOUS);
        assertEquals(reach * 0.5, water.liquid().solutes().amountOf(FluidSubstances.SULFURIC_ACID), 1e-9);
        assertEquals(1 - reach * 0.5, water.exhaust().amountOf(FluidSubstances.SULFUR_TRIOXIDE), 1e-9, "the mist leaves with the tail gas");
        Solution strong = Solution.of(36, FluidSubstances.SULFURIC_ACID, 18);
        assertEquals(0.98, strong.massFraction(FluidSubstances.SULFURIC_ACID), 1e-3);
        Absorption.Pass acid = Absorption.pass(gas, strong, 3, FluidReactions.AQUEOUS);
        assertEquals(18 + reach * (1 - LateHazards.mistFraction(strong.massFraction(FluidSubstances.SULFURIC_ACID))),
                acid.liquid().solutes().amountOf(FluidSubstances.SULFURIC_ACID), 1e-9);
        assertTrue(acid.liquid().solutes().amountOf(FluidSubstances.SULFURIC_ACID) - 18 > 0.99 * reach, "98% acid takes all the tower can reach");
        Solution chamber = Solution.of(350, FluidSubstances.SULFURIC_ACID, 6.63);
        assertEquals(0.65, chamber.massFraction(FluidSubstances.SULFURIC_ACID), 2e-3);
        Absorption.Pass weak = Absorption.pass(gas, chamber, 3, FluidReactions.AQUEOUS);
        double made = weak.liquid().solutes().amountOf(FluidSubstances.SULFURIC_ACID) - 6.63;
        assertTrue(made > reach * 0.8 && made < reach * 0.85, "chamber acid loses a sixth: " + made / reach);
        // Other gases are untouched by this.
        Absorption.Pass hcl = Absorption.pass(Mixture.of(293, FluidSubstances.HYDROCHLORIC_ACID, 1), Solution.water(1000), 3, FluidReactions.AQUEOUS);
        assertEquals(reach, hcl.liquid().solutes().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 1e-9);
    }
}
