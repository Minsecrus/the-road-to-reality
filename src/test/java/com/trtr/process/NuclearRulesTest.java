package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.Uranium;
import org.junit.jupiter.api.Test;

/** What would go wrong unseen in the rules of docs/045. */
class NuclearRulesTest {
    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, count) -> substance.formula().atoms().forEach((element, n) -> total.merge(element, n * count, Integer::sum)));
        return total;
    }

    @Test
    void uraniumReactionsKeepTheirAtoms() {
        for (Reaction reaction : Uranium.all()) assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
    }

    /** A closed heading fills with radon and stays full; one open to a draught never does. */
    @Test
    void ventilationIsWhatClearsRadon() {
        double closed = 0, aired = 500;
        for (int second = 0; second < 3600; second++) {
            closed = RadiationRules.radonStep(closed, 20, 100, 0);
            aired = RadiationRules.radonStep(aired, 20, 100, 0.2);
        }
        assertTrue(closed > 100, "closed heading: " + closed + " kBq/m3");
        assertTrue(aired < 1, "aired heading: " + aired + " kBq/m3");
    }

    // ---- the pile: metres, whole cubes, fuel channels running through them every `pitch` metres both ways

    private static final double CLEAN = 0;
    private static final double ELECTRODE = PileRules.graphitePoison(com.trtr.chem.Mixture.of(293, com.trtr.chem.ElectricSubstances.GRAPHITE, 5)
            .plus(Uranium.BORON_CARBIDE, 0.005));

    private static PileRules.Lattice cube(int side, int pitch, double metal, double graphite, double fuel) {
        int rows = 0;
        for (int at = pitch == 1 ? 0 : 1; at < side; at += pitch) rows++;
        int channels = rows * rows * side;
        return new PileRules.Lattice(side * side * side - channels, 0, channels, channels * PileRules.SLUGS_PER_CHANNEL, metal, graphite, fuel, 0, side, side, side);
    }

    /** Size, spacing and purity all have to be right: one of them wrong and no pile of a sensible size goes critical. */
    @Test
    void latticeDecidesWhetherItGoesCritical() {
        assertTrue(cube(7, 2, 1, CLEAN, 0).cold() > 1.02, "seven metres of clean graphite, metal every other metre: " + cube(7, 2, 1, CLEAN, 0).cold());
        assertTrue(cube(9, 2, 0, CLEAN, 0).cold() > 1.005, "oxide needs a bigger one: " + cube(9, 2, 0, CLEAN, 0).cold());
        assertTrue(cube(6, 2, 0, CLEAN, 0).cold() < 1, "and not a small one: " + cube(6, 2, 0, CLEAN, 0).cold());
        assertTrue(cube(5, 2, 1, CLEAN, 0).cold() < 1, "too small: " + cube(5, 2, 1, CLEAN, 0).cold());
        assertTrue(cube(12, 1, 1, CLEAN, 0).cold() < 1, "too much uranium: " + cube(12, 1, 1, CLEAN, 0).cold());
        assertTrue(cube(12, 5, 1, CLEAN, 0).cold() < 1, "too little: " + cube(12, 5, 1, CLEAN, 0).cold());
        assertTrue(cube(16, 2, 1, ELECTRODE, 0).cold() < 1, "boron in electrode graphite: " + cube(16, 2, 1, ELECTRODE, 0).cold());
        assertTrue(new PileRules.Lattice(0, 48, 16, 64, 1, CLEAN, 0, 0, 4, 4, 4).cold() > 1.05, "four metres of heavy water are plenty");
        double crude = PileRules.fuelPoison(com.trtr.chem.Mixture.of(293, Uranium.URANIUM_DIOXIDE, 3).plus(Uranium.MANGANESE_HYDROXIDE, 1));
        assertTrue(cube(16, 2, 0, CLEAN, crude).cold() < 1, "manganese in crude fuel: " + cube(16, 2, 0, CLEAN, crude).cold());
    }

    /** Started, run at power, tripped, held down by its xenon; and with every rod out and no coolant it burns its cans but stays finite. */
    @Test
    void pileFollowsItsRods() {
        PileRules.Lattice pile = cube(7, 2, 1, CLEAN, 0);
        double all = 35, full = pile.slugs() * PileRules.RATED_SLUG_WATTS;
        PileRules.Core core = new PileRules.Core();
        double rods = all, heat = 0;
        for (int second = 0; second < 7200; second++) {
            boolean raise = core.watts < 0.8 * full && core.period() > 30 && core.fuelK < 800;
            rods = Math.max(0, Math.min(all, rods + (raise ? -0.05 : core.watts > 0.85 * full || core.period() < 20 ? 0.3 : 0)));
            heat = PileRules.step(core, pile, rods, true, 4 * 4500, 474, 293);
        }
        assertTrue(core.watts > 0.6 * full && Math.abs(heat - core.heatWatts()) < 0.2 * full, "steady at power: " + core.watts + " W, " + core.fuelK + " K, rods " + rods);
        double steadyXenon = core.xenon;
        for (int second = 0; second < 25; second++) PileRules.step(core, pile, all, true, 4 * 4500, 474, 293);
        assertTrue(core.watts < 0.02 * full && core.decayWatts() > 0.02 * full, "tripped: " + core.watts + " W and " + core.decayWatts() + " W of decay heat");
        assertTrue(core.xenon > steadyXenon, "xenon climbs after the trip: " + steadyXenon + " -> " + core.xenon);

        PileRules.Core wild = new PileRules.Core();
        for (int second = 0; second < 3600; second++) PileRules.step(wild, pile, 0, true, 0, 293, 293);
        assertTrue(Double.isFinite(wild.watts) && wild.fuelK > PileRules.DAMAGE_K && wild.fuelK < 2500, "uncooled with the rods out: " + wild.watts + " W, " + wild.fuelK + " K");
    }
}
