package com.trtr.chem;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

/** docs/012 第六节的青铜表与 docs/017 的铜基公式、材料族数值。 */
class CopperAlloyTest {
    private static Mixture copperWith(Substance alloying, double percent) {
        return Mixture.of(293, TRTRSubstances.COPPER, 100.0 - percent).plus(alloying, percent);
    }

    private static Mixture bronze(double tinPercent) {
        return copperWith(TRTRSubstances.TIN, tinPercent);
    }

    /** docs/012 青铜表：锡含量 → 硬度增量、韧性。 */
    @Test
    void bronzeTableFromTheSpec() {
        double[][] rows = {
                // tin %, hardness gain, toughness
                {0, 0.0, 1.0},
                {5, 0.75, 1.0},
                {10, 1.5, 1.0},
                {15, 1.8, 0.8},
                {22, 2.22, 0.52},
        };
        for (double[] row : rows) {
            Mixture metal = bronze(row[0]);
            assertEquals(row[1], CopperAlloy.alloyHardening(metal), 1e-9, "hardness gain at " + row[0] + "% tin");
            assertEquals(row[2], CopperAlloy.toughness(metal), 1e-9, "toughness at " + row[0] + "% tin");
        }
        assertEquals(5.5, CopperAlloy.fullyWorkedHardness(bronze(10)), 1e-9, "tool bronze");
    }

    @Test
    void gainIsLinearBetweenTableRows() {
        assertEquals((0.75 + 1.5) / 2, CopperAlloy.tinHardening(7.5), 1e-9);
        assertEquals((1.5 + 1.8) / 2, CopperAlloy.tinHardening(12.5), 1e-9);
    }

    /** docs/017 铜基硬度表：成分 → 冷锻上限、满硬化硬度。 */
    @Test
    void copperBaseHardnessTable() {
        Mixture pure = Mixture.of(293, TRTRSubstances.COPPER, 100);
        assertEquals(5, CopperAlloy.workLimit(pure));
        assertEquals(4.0, CopperAlloy.fullyWorkedHardness(pure), 1e-9);

        Mixture arsenical = Mixture.of(293, TRTRSubstances.COPPER, 88).plus(BronzeSubstances.COPPER_ARSENIDE, 3);
        assertEquals(3.0, CopperAlloy.arsenic(arsenical), 1e-9, "3 As in 97 Cu");
        assertEquals(5, CopperAlloy.workLimit(arsenical));
        assertEquals(4.3, CopperAlloy.fullyWorkedHardness(arsenical), 1e-9);

        assertEquals(5, CopperAlloy.workLimit(bronze(10)));
        assertEquals(5.5, CopperAlloy.fullyWorkedHardness(bronze(10)), 1e-9);

        assertEquals(2, CopperAlloy.workLimit(bronze(15)));
        assertEquals(5.2, CopperAlloy.fullyWorkedHardness(bronze(15)), 1e-9);

        Mixture brass = Mixture.of(293, TRTRSubstances.COPPER, 70).plus(zinc(), 30);
        assertEquals(5, CopperAlloy.workLimit(brass));
        assertEquals(5.2, CopperAlloy.fullyWorkedHardness(brass), 1e-9);
    }

    private static Substance zinc() {
        return new Substance("test_zinc", Formula.parse("Zn"), 693, 1180, 0xb0b8c0, 7.14);
    }

    @Test
    void arsenicAndZincContributionsAreCapped() {
        Mixture arsenic = Mixture.of(293, TRTRSubstances.COPPER, 60).plus(BronzeSubstances.COPPER_ARSENIDE, 10);
        assertEquals(10.0, CopperAlloy.arsenic(arsenic), 1e-9);
        assertEquals(0.6, CopperAlloy.alloyHardening(arsenic), 1e-9, "arsenic counts up to 6%");
        Mixture zinc = Mixture.of(293, TRTRSubstances.COPPER, 60).plus(zinc(), 40);
        assertEquals(1.2, CopperAlloy.alloyHardening(zinc), 1e-9, "zinc counts up to 30%");
    }

    @Test
    void highTinShrinksTheColdWorkLimit() {
        int[][] expected = {{0, 5}, {5, 5}, {10, 5}, {11, 4}, {12, 3}, {13, 3}, {14, 2}, {15, 2}, {17, 1}, {18, 0},
                {19, 0}, {20, 0}, {22, 0}, {30, 0}};
        for (int[] row : expected) {
            assertEquals(row[1], CopperAlloy.tinWorkLimit(row[0]), "limit at " + row[0] + "% tin");
        }
        assertEquals(3, CopperAlloy.tinWorkLimit(12.4), "5 - 1.44 = 3.56, floored");
        assertEquals(1, CopperAlloy.tinWorkLimit(16), "2 - 0.4 = 1.6, floored");
        Mixture dirty = Mixture.of(293, TRTRSubstances.COPPER, 83).plus(TRTRSubstances.TIN, 15).plus(TRTRSubstances.IRON, 2);
        assertEquals(1, CopperAlloy.workLimit(dirty), "iron still takes its share");
        Mixture worse = Mixture.of(293, TRTRSubstances.COPPER, 79).plus(TRTRSubstances.TIN, 15).plus(TRTRSubstances.IRON, 6);
        assertEquals(0, CopperAlloy.workLimit(worse), "never below zero");
    }

    @Test
    void toughnessPenalties() {
        assertEquals(1.0, CopperAlloy.toughness(bronze(10)), 1e-9, "no penalty up to 10% tin");
        assertEquals(0.96, CopperAlloy.toughness(bronze(11)), 1e-9);
        assertEquals(CopperAlloy.MIN_TOUGHNESS, CopperAlloy.toughness(bronze(40)), 1e-9, "floor");
        Mixture leaded = Mixture.of(293, TRTRSubstances.COPPER, 96)
                .plus(new Substance("test_lead", Formula.parse("Pb"), 600, 2022, 0x555555, 11.34), 4);
        assertEquals(0.8, CopperAlloy.toughness(leaded), 1e-9, "0.05 per percent of lead");
        Mixture ironTin = Mixture.of(293, TRTRSubstances.COPPER, 82).plus(TRTRSubstances.TIN, 15).plus(TRTRSubstances.IRON, 3);
        assertEquals(1.0 - 0.16 - 0.2, CopperAlloy.toughness(ironTin), 1e-9, "penalties add up");
    }

    /** docs/017 工具数值：青铜族基础耐久 320、基础速度 5.5、族基准硬度 5.5；铜族 180、5.0、4.0。 */
    @Test
    void bronzeFamilyNumbers() {
        Mixture tool = bronze(10);
        assertTrue(CopperAlloy.isBronze(tool));
        assertEquals(320, CopperAlloy.durability(tool, 1.0));
        assertEquals(256, CopperAlloy.durability(tool, 0.8), "hoe and knife");
        assertEquals(5.5, CopperAlloy.speed(tool, 5), 1e-9, "fully worked tool bronze cuts at the family speed");
        assertEquals(5.5 * 0.9, CopperAlloy.speed(tool, 0), 1e-9, "as cast it is one hardness point short");
        assertEquals(256, CopperAlloy.durability(bronze(15), 1.0), "320 x 0.8");
        assertEquals(166, CopperAlloy.durability(bronze(22), 1.0), "bell metal: 320 x 0.52");
        assertEquals(5.22, CopperAlloy.fullyWorkedHardness(bronze(22)), 1e-9, "and it cannot be worked at all");

        Mixture lowTin = bronze(4.9);
        assertFalse(CopperAlloy.isBronze(lowTin), "below 5% tin it is still copper");
        assertEquals(180, CopperAlloy.durability(lowTin, 1.0));
        assertTrue(CopperAlloy.isBronze(bronze(5)));
        assertEquals(320, CopperAlloy.durability(bronze(5), 1.0));
    }

    @Test
    void withoutAlloyingElementsItIsTheCopperFormula() {
        Mixture[] samples = {
                Mixture.of(293, TRTRSubstances.COPPER, 100),
                Mixture.of(293, TRTRSubstances.COPPER, 97).plus(TRTRSubstances.IRON, 3),
                Mixture.of(293, TRTRSubstances.COPPER, 92).plus(TRTRSubstances.IRON, 8),
                Mixture.of(293, TRTRSubstances.COPPER, 97).plus(TRTRSubstances.CHALCOCITE, 1),
        };
        for (Mixture metal : samples) {
            for (int worked = 0; worked <= 5; worked++) {
                assertEquals(MaterialProperties.copperHardness(metal, worked), CopperAlloy.hardness(metal, worked), 1e-12);
                assertEquals(5.0 * MaterialProperties.copperSpeedFactor(metal, worked), CopperAlloy.speed(metal, worked), 1e-6);
            }
            assertEquals(MaterialProperties.copperWorkLimit(metal), CopperAlloy.workLimit(metal));
            assertEquals(MaterialProperties.copperToughness(metal), CopperAlloy.toughness(metal), 1e-12);
            assertEquals(MaterialProperties.copperDurability(metal, 0.8), CopperAlloy.durability(metal, 0.8));
            assertEquals(MaterialProperties.copperLiquidus(metal), CopperAlloy.liquidus(metal), 1e-12);
            assertEquals(MaterialProperties.copperAppearance(metal), CopperAlloy.appearance(metal));
        }
    }

    /** docs/017 熔点与液相线：Sn 每 1% −8 K，Zn 每 1% −4 K，As 每 1% −10 K。 */
    @Test
    void alloyingLowersTheLiquidus() {
        assertEquals(1358, CopperAlloy.liquidus(bronze(0)), 1e-9);
        assertEquals(1278, CopperAlloy.liquidus(bronze(10)), 1e-9);
        assertEquals(1238, CopperAlloy.liquidus(bronze(15)), 1e-9);
        assertEquals(1358 - 120, CopperAlloy.liquidus(Mixture.of(293, TRTRSubstances.COPPER, 70).plus(zinc(), 30)), 1e-9);
        Mixture arsenical = Mixture.of(293, TRTRSubstances.COPPER, 88).plus(BronzeSubstances.COPPER_ARSENIDE, 3);
        assertEquals(1358 - 30, CopperAlloy.liquidus(arsenical), 1e-9);
        Mixture ironBronze = Mixture.of(293, TRTRSubstances.COPPER, 88).plus(TRTRSubstances.TIN, 10).plus(TRTRSubstances.IRON, 2);
        assertEquals(1358 - 80 + 6, CopperAlloy.liquidus(ironBronze), 1e-9);
        double tinRich = CopperAlloy.liquidus(Mixture.of(293, TRTRSubstances.TIN, 10));
        assertEquals(558, tinRich, 1e-9, "the linear rule run out to pure tin");
        assertTrue(tinRich >= CopperAlloy.TIN_MELT_K, "never below the melting point of tin");
    }

    /** docs/017 成色与断口描述表。 */
    @Test
    void appearanceFollowsTheFractureTable() {
        assertEquals("bright", CopperAlloy.appearance(bronze(0)));
        assertEquals("ruddy", CopperAlloy.appearance(bronze(4)), "4% tin is neither bronze nor copper of 99.5% (docs/017)");
        assertEquals("bronze_low", CopperAlloy.appearance(bronze(5)));
        assertEquals("bronze_golden", CopperAlloy.appearance(bronze(8)));
        assertEquals("bronze_golden", CopperAlloy.appearance(bronze(12)));
        assertEquals("bronze_pale", CopperAlloy.appearance(bronze(15)));
        assertEquals("bronze_white", CopperAlloy.appearance(bronze(15.5)));
        assertEquals("bronze_white", CopperAlloy.appearance(bronze(22)));
        assertEquals("arsenical", CopperAlloy.appearance(Mixture.of(293, TRTRSubstances.COPPER, 88)
                .plus(BronzeSubstances.COPPER_ARSENIDE, 3)));
        Mixture sulfurous = Mixture.of(293, TRTRSubstances.COPPER, 87).plus(TRTRSubstances.TIN, 10)
                .plus(TRTRSubstances.CHALCOCITE, 1);
        assertEquals("sulfur", CopperAlloy.appearance(sulfurous), "defects are named before the alloy colour");
    }

    @Test
    void tinIsNotAHardMetal() {
        Mixture tin = Mixture.of(293, TRTRSubstances.TIN, 10);
        assertFalse(CopperAlloy.isBronze(tin), "bronze is copper-based");
        assertEquals(CopperAlloy.PURE_TIN_HARDNESS, CopperAlloy.fullyWorkedHardness(tin), 1e-9);
        assertEquals(2.4, CopperAlloy.tinHardening(25), 1e-9, "the tin term peaks at 25%");
        assertTrue(CopperAlloy.tinHardening(40) < CopperAlloy.tinHardening(25));
    }
}
