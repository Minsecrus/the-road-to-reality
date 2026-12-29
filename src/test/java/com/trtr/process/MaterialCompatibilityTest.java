package com.trtr.process;

import static com.trtr.chem.FluidSubstances.*;
import static com.trtr.process.MaterialCompatibility.Content.*;
import static com.trtr.process.MaterialCompatibility.Material.*;
import static com.trtr.process.MaterialCompatibility.Rating.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.MaterialCompatibility.Content;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.MaterialCompatibility.Rating;
import org.junit.jupiter.api.Test;

/** docs/017「耐蚀」的表与读法举例；腐蚀结算；docs/018「气体」的数值。 */
class MaterialCompatibilityTest {
    /** The table of docs/017, row by row: ✓ = O, △ = S, △渗 = P, ✗ = X (conditional cells at their worst). */
    private static final String[][] TABLE = {
            {"WOOD", "OOSXSXXSXXOX"}, {"EARTHENWARE", "PPPPPPXSPOPX"}, {"GLAZED", "OOOOOOXSOOOX"},
            {"GLASS", "OOOOOOXSOOOX"}, {"BOROSILICATE", "OOOOOOXSOOOX"}, {"COPPER", "OSOXSXSOXOXX"},
            {"LEAD", "OOOXSXOSSOOX"}, {"IRON", "SSXOXXXOXOOO"}, {"CAST_IRON", "SSXOXXXOXOOO"},
            {"STAINLESS", "OSSSXOXOXOOS"}, {"PLATINUM", "OOOOOOOOOOOS"}, {"GRAPHITE", "OOOOOSOOOOOO"},
            {"GALVANIZED", "OSXXXXXXXOOX"}};
    private static final double[] MAX_TEMPERATURE = {370, 1300, 1300, 800, 1050, 1300, 550, 1400, 1400, 1300, 2000, 3000, 600};

    @Test
    void theWholeMatrixMatchesTheDocument() {
        assertEquals(Material.values().length, TABLE.length);
        for (int row = 0; row < TABLE.length; row++) {
            Material material = Material.valueOf(TABLE[row][0]);
            assertEquals(MAX_TEMPERATURE[row], material.maxTemperatureK(), 1e-9, material.name());
            for (Content content : Content.values()) {
                Rating expected = switch (TABLE[row][1].charAt(content.ordinal())) {
                    case 'O' -> OK;
                    case 'S' -> SLOW;
                    case 'P' -> SEEP;
                    default -> FAIL;
                };
                assertEquals(expected, MaterialCompatibility.cell(material, content), material + " / " + content);
            }
        }
    }

    @Test
    void conditionalCells() {
        assertEquals(OK, MaterialCompatibility.rating(COPPER, CONCENTRATED_SULFURIC, 293, 0), "cold concentrated acid spares copper");
        assertEquals(FAIL, MaterialCompatibility.rating(COPPER, CONCENTRATED_SULFURIC, 450, 0));
        assertEquals(OK, MaterialCompatibility.rating(IRON, NITRIC, 293, 0.7), "strong nitric acid passivates iron");
        assertEquals(FAIL, MaterialCompatibility.rating(IRON, NITRIC, 293, 0.3));
    }

    @Test
    void solutionsFallIntoTheRightColumns() {
        assertEquals(Set.of(WATER), MaterialCompatibility.classify(Solution.water(100)));
        assertEquals(Set.of(), MaterialCompatibility.classify(Solution.EMPTY));
        assertEquals(Set.of(BRINE), MaterialCompatibility.classify(Brines.seaWater(1000)));
        assertEquals(Set.of(DILUTE_SULFURIC), MaterialCompatibility.classify(Solution.of(1000, SULFURIC_ACID, 1)));
        assertEquals(Set.of(CONCENTRATED_SULFURIC), MaterialCompatibility.classify(Solution.of(10, SULFURIC_ACID, 1)));
        assertEquals(Set.of(HYDROCHLORIC, BRINE), MaterialCompatibility.classify(
                Solution.of(1000, HYDROCHLORIC_ACID, 1).plusSolute(SODIUM_CHLORIDE, 1)));
        assertEquals(Set.of(CAUSTIC), MaterialCompatibility.classify(Solution.of(1000, POTASSIUM_HYDROXIDE, 1)));
        assertEquals(Set.of(NITRIC), MaterialCompatibility.classify(Solution.of(1000, NITRIC_ACID, 1)));
        assertEquals(Set.of(AMMONIA_WATER), MaterialCompatibility.classify(Solution.of(1000, AMMONIA, 1)));
        assertEquals(Set.of(WET_CHLORINE), MaterialCompatibility.classify(Solution.of(1000, CHLORINE, 0.05)));
        assertEquals(Set.of(WATER), MaterialCompatibility.classify(Solution.of(1000, SULFURIC_ACID, 0.001)), "traces do not count");
    }

    @Test
    void theReadingExamplesOfTheDocument() {
        Solution dilute = Solution.of(1000, SULFURIC_ACID, 2);
        Solution strong = Solution.of(10, SULFURIC_ACID, 2);
        // dilute sulfuric acid in lead, concentrated in iron; the line is 78%
        assertEquals(OK, MaterialCompatibility.rating(Material.LEAD, dilute));
        assertEquals(FAIL, MaterialCompatibility.rating(Material.LEAD, strong));
        assertEquals(FAIL, MaterialCompatibility.rating(IRON, dilute));
        assertEquals(OK, MaterialCompatibility.rating(IRON, strong));
        // hydrochloric acid only in pottery and glass
        Solution muriatic = Solution.of(1000, HYDROCHLORIC_ACID, 1);
        assertEquals(OK, MaterialCompatibility.rating(GLAZED, muriatic));
        assertEquals(OK, MaterialCompatibility.rating(GLASS, muriatic));
        assertEquals(FAIL, MaterialCompatibility.rating(IRON, muriatic));
        assertEquals(SLOW, MaterialCompatibility.rating(Material.LEAD, muriatic));
        // caustic in iron, never in glass
        Solution lye = Solution.of(1000, SODIUM_HYDROXIDE, 1);
        assertEquals(OK, MaterialCompatibility.rating(IRON, lye));
        assertEquals(SLOW, MaterialCompatibility.rating(GLASS, lye));
        // the worst column decides
        assertEquals(FAIL, MaterialCompatibility.rating(WOOD, dilute.plusSolute(NITRIC_ACID, 1)));
        assertEquals(SEEP, MaterialCompatibility.rating(EARTHENWARE, Solution.water(250)));
        assertEquals(OK, MaterialCompatibility.rating(IRON, Solution.EMPTY), "an empty vessel does not corrode");
    }

    @Test
    void acidEatsAnIronTankAndPicksUpGreenVitriol() {
        Solution acid = Solution.of(4000, SULFURIC_ACID, 4);
        Corrosion.Result minute = Corrosion.minute(IRON, acid);
        assertEquals(FAIL, minute.rating());
        assertEquals(20, minute.integrityLoss());
        assertEquals(1.0, minute.solution().solutes().amountOf(FERROUS_SULFATE), 1e-9, "20 points × 0.05 mol of wall");
        assertEquals(3.0, minute.solution().solutes().amountOf(SULFURIC_ACID), 1e-9);
        assertEquals(1.0, minute.gas().amountOf(TRTRSubstances.HYDROGEN), 1e-9);
        assertEquals(0.25, Corrosion.impurityShare(minute.solution(), FERROUS_SULFATE), 1e-9);
        assertEquals(Corrosion.FULL_INTEGRITY, 5 * minute.integrityLoss(), "pierced in five minutes");

        Corrosion.Result glazed = Corrosion.minute(GLAZED, acid);
        assertEquals(OK, glazed.rating());
        assertEquals(0, glazed.integrityLoss());
        assertEquals(acid, glazed.solution(), "untouched");
    }

    @Test
    void slowCorrosionAndSeepage() {
        Corrosion.Result rust = Corrosion.minute(IRON, Solution.water(1000));
        assertEquals(SLOW, rust.rating());
        assertEquals(1, rust.integrityLoss());
        assertEquals(0.025, rust.solution().suspended().amountOf(TRTRSubstances.HEMATITE), 1e-9, "rust in the water");
        Corrosion.Result barrel = Corrosion.minute(WOOD, Solution.of(1000, SULFURIC_ACID, 1));
        assertEquals(1, barrel.integrityLoss());
        assertEquals(0.05, barrel.solution().suspended().amountOf(TRTRSubstances.CELLULOSE), 1e-9);
        Corrosion.Result jar = Corrosion.minute(EARTHENWARE, Solution.of(250, SODIUM_CHLORIDE, 0.5));
        assertEquals(SEEP, jar.rating());
        assertEquals(0, jar.integrityLoss(), "seeping does not wear the jar");
        assertEquals(247.5, jar.solution().waterMb(), 1e-9);
        assertEquals(0.495, jar.solution().solutes().amountOf(SODIUM_CHLORIDE), 1e-9);
        assertTrue(jar.seepedMb() > 2.4);
        Corrosion.Result copper = Corrosion.minute(COPPER, Brines.seaWater(1000));
        assertEquals(0.05, copper.solution().solutes().amountOf(CUPRIC_CHLORIDE), 1e-9);
    }

    @Test
    void chimneysFluesAndRooms() {
        assertEquals(0.85, GasRules.chimneyFactor(1), 1e-9);
        assertEquals(Math.pow(0.85, 8), GasRules.chimneyFactor(8), 1e-9);
        assertEquals(1, GasRules.chimneyFactor(0), 1e-9);
        assertEquals(0.75 * 0.75, GasRules.flueRemaining(2), 1e-9);
        assertTrue(GasRules.isFume(com.trtr.chem.BronzeSubstances.ARSENIC_TRIOXIDE), "white arsenic settles in the flue");
        assertTrue(!GasRules.isFume(TRTRSubstances.SULFUR_DIOXIDE));
        assertTrue(GasRules.isHeavy(CHLORINE) && GasRules.isHeavy(TRTRSubstances.CARBON_DIOXIDE)
                && GasRules.isHeavy(TRTRSubstances.SULFUR_DIOXIDE));
        assertTrue(!GasRules.isHeavy(TRTRSubstances.CARBON_MONOXIDE) && !GasRules.isHeavy(AMMONIA));
        int[] room = {9, 9, 9};
        assertEquals(4.0 / 27, GasRules.roomConcentration(4, room, 0, false), 1e-9, "light gas spreads evenly");
        assertEquals(4.0 / 27, GasRules.roomConcentration(4, room, 2, false), 1e-9);
        double floor = GasRules.roomConcentration(4, room, 0, true);
        double head = GasRules.roomConcentration(4, room, 1, true);
        double top = GasRules.roomConcentration(4, room, 2, true);
        assertEquals(floor / 2, head, 1e-12, "heavy gas halves with every block of height");
        assertEquals(4, 9 * (floor + head + top), 1e-9, "the total is conserved");
        assertEquals(0, GasRules.plumeConcentration(10, 4.5), 1e-9, "open air: nothing beyond four blocks");
        assertEquals(10 / GasRules.PLUME_VOLUME, GasRules.plumeConcentration(10, 2), 1e-12);
        assertEquals(0, GasRules.Hazard.CARBON_MONOXIDE.level(0.01));
        assertEquals(1, GasRules.Hazard.CARBON_MONOXIDE.level(0.02));
        assertEquals(2, GasRules.Hazard.CARBON_MONOXIDE.level(0.08));
        assertTrue(GasRules.Hazard.CHLORINE.harm() < GasRules.Hazard.SULFUR_DIOXIDE.harm(), "chlorine is the worst of the three");
    }

}
