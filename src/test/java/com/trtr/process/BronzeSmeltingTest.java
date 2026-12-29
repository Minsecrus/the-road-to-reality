package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import java.util.function.ToDoubleFunction;

import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** docs/012 第六节：锡的还原、铜锡合炼、砷黝铜矿的焙烧与残砷、砂锡的淘得率。 */
class BronzeSmeltingTest {
    private static ReactionRegistry savedReactions;

    /** 与 BronzeModule.init 相同的接线；测完恢复，免得影响别的坩埚测试。 */
    @BeforeAll
    static void wire() {
        savedReactions = Crucible.reactions();
        Crucible.setReactions(BronzeSmelting.crucibleRegistry(TRTRReactions.crucibleRegistry()));
        Crucible.registerMetalPhase(BronzeSubstances.COPPER_ARSENIDE);
        Crucible.setLiquidus(CopperAlloy::liquidus);
    }

    @AfterAll
    static void unwire() {
        Crucible.setReactions(savedReactions);
        ToDoubleFunction<Mixture> copper = MaterialProperties::copperLiquidus;
        Crucible.setLiquidus(copper);
    }

    private static Mixture carbon(double mol) {
        return Mixture.of(293, TRTRSubstances.CARBON, mol);
    }

    private static Mixture copper(double mol) {
        return Mixture.of(293, TRTRSubstances.COPPER, mol);
    }

    private static Mixture tin(double mol) {
        return Mixture.of(293, TRTRSubstances.TIN, mol);
    }

    @Test
    void placerTinTurnsUpFourTimesInAHundred() {
        assertEquals(0.04, BronzeSmelting.PLACER_TIN_CHANCE, 1e-12);
        assertTrue(BronzeSmelting.placerFind(0.0));
        assertTrue(BronzeSmelting.placerFind(0.0399));
        assertFalse(BronzeSmelting.placerFind(0.04));
        assertFalse(BronzeSmelting.placerFind(0.999));
        assertEquals(5.0, BronzeSmelting.tinConcentrate().amountOf(BronzeSubstances.CASSITERITE), 1e-9);
        assertEquals(OreDressing.HEAVY_KEPT, OreDressing.keptFraction(BronzeSubstances.CASSITERITE), 1e-12,
                "cassiterite stays in the pan");
    }

    @Test
    void insertedReactionsKeepTheThermodynamicOrder() {
        var ids = BronzeSmelting.crucibleRegistry(TRTRReactions.crucibleRegistry()).all().stream().map(r -> r.id()).toList();
        assertEquals(java.util.List.of("malachite_decomposition", "cupric_reduction", "cuprous_reduction",
                "arsenate_reduction", "tin_reduction", "hematite_carbothermal", "refining_carbon", "chalcocite_roasting",
                "tennantite_roasting", "troilite_roasting", "refining_iron", "tin_oxidation", "arsenide_oxidation",
                "refining_copper"), ids);
        var twice = BronzeSmelting.crucibleRegistry(BronzeSmelting.crucibleRegistry(TRTRReactions.crucibleRegistry()));
        assertEquals(ids.size(), twice.all().size(), "inserting twice adds nothing");
    }

    /** SnO2 + 2C → Sn + 2CO，1200 K 以上。两份砂锡配两块木炭正好一锭锡。 */
    @Test
    void tinReducesAboveTwelveHundredKelvin() {
        Crucible crucible = new Crucible();
        crucible.add(BronzeSmelting.tinConcentrate());
        crucible.add(BronzeSmelting.tinConcentrate());
        crucible.add(carbon(20));
        crucible.step(1199, false);
        assertFalse(crucible.contents().contains(TRTRSubstances.TIN), "too cool");
        assertFalse(crucible.molten(1199));
        crucible.step(1200, false);
        assertEquals(10.0, crucible.metal().amountOf(TRTRSubstances.TIN), 1e-9);
        assertEquals(0, crucible.carbon(), 1e-9);
        assertTrue(crucible.slag().isEmpty(), "clean concentrate leaves no slag");
        assertTrue(crucible.canPour(1200, 10), "one ingot of tin");
        Mixture poured = crucible.pour(10);
        assertTrue(MaterialProperties.atomPercent(poured, Element.SN) >= BronzeSmelting.TIN_INGOT_GRADE_PERCENT);
        assertTrue(crucible.isEmpty(), "nothing created, nothing lost");
    }

    @Test
    void tooLittleCharcoalLeavesCassiteriteAsSlag() {
        Crucible crucible = new Crucible();
        crucible.add(BronzeSmelting.tinConcentrate());
        crucible.add(BronzeSmelting.tinConcentrate());
        crucible.add(carbon(10));
        crucible.step(1300, false);
        assertEquals(5.0, crucible.metal().amountOf(TRTRSubstances.TIN), 1e-9);
        assertEquals(5.0, crucible.slag().amountOf(BronzeSubstances.CASSITERITE), 1e-9);
        assertEquals(4.5, crucible.pourable(), 1e-9, "the unreduced half holds on to some tin");
    }

    /** 铜比锡先夺炭：炭不够时锡留在渣里，铜先出来。 */
    @Test
    void copperOxideTakesTheCarbonBeforeTin() {
        Crucible crucible = new Crucible();
        crucible.add(Mixture.of(293, TRTRSubstances.COPPER_OXIDE, 20));
        crucible.add(BronzeSmelting.tinConcentrate());
        crucible.add(carbon(10));
        crucible.step(1400, false);
        assertEquals(20.0, crucible.metal().amountOf(TRTRSubstances.COPPER), 1e-9);
        assertFalse(crucible.metal().contains(TRTRSubstances.TIN));
        assertEquals(5.0, crucible.slag().amountOf(BronzeSubstances.CASSITERITE), 1e-9);
    }

    /** 九锭铜加一锭锡：10% 锡青铜，1278 K 即可浇铸，冷锻满硬度 5.5，耐久按青铜族 320。 */
    @Test
    void nineCopperAndOneTinMakeToolBronze() {
        Crucible crucible = new Crucible();
        for (int i = 0; i < 9; i++) {
            assertTrue(crucible.add(copper(10)));
        }
        assertFalse(crucible.molten(1300), "plain copper needs 1358 K");
        assertTrue(crucible.add(tin(10)));
        crucible.step(1300, false);
        assertEquals(1278, crucible.liquidus(), 1e-9);
        assertFalse(crucible.molten(1270));
        assertTrue(crucible.molten(1300), "bronze pours from an unblown charcoal fire");
        Mixture head = crucible.pour(30);
        assertEquals(10.0, CopperAlloy.tin(head), 1e-9);
        assertEquals(27.0, head.amountOf(TRTRSubstances.COPPER), 1e-9);
        assertTrue(CopperAlloy.isBronze(head));
        assertEquals(5, CopperAlloy.workLimit(head));
        assertEquals(5.5, CopperAlloy.fullyWorkedHardness(head), 1e-9);
        assertEquals(320, CopperAlloy.durability(head, 1.0));
        assertEquals(70.0, crucible.contents().totalMoles(), 1e-9, "the rest stays in the crucible");
    }

    /** 开盖吹炼：炭护着时锡不动；没有炭，锡先于铜烧损成渣。 */
    @Test
    void blowingBurnsTinBeforeCopperUnlessCharcoalCoversIt() {
        Crucible covered = new Crucible();
        covered.add(copper(90));
        covered.add(tin(10));
        covered.add(carbon(5));
        for (int i = 0; i < 10; i++) covered.step(1400, true);
        assertEquals(10.0, covered.metal().amountOf(TRTRSubstances.TIN), 1e-9);
        assertEquals(5.0 - 10 * Crucible.AIR_PER_STEP_MOL, covered.carbon(), 1e-9);

        Crucible bare = new Crucible();
        bare.add(copper(90));
        bare.add(tin(10));
        for (int i = 0; i < 10; i++) bare.step(1400, true);
        assertEquals(10.0 - 10 * Crucible.AIR_PER_STEP_MOL, bare.metal().amountOf(TRTRSubstances.TIN), 1e-9);
        assertEquals(90.0, bare.metal().amountOf(TRTRSubstances.COPPER), 1e-9);
        assertEquals(10 * Crucible.AIR_PER_STEP_MOL, bare.slag().amountOf(BronzeSubstances.CASSITERITE), 1e-9);
    }

    /** 焙烧砷黝铜矿：硫全部脱去，八分之七的砷成砒霜随烟走，八分之一留在焙砂里。 */
    @Test
    void roastingTennantiteDrivesOffMostOfTheArsenic() {
        Mixture ore = BronzeSmelting.tennantiteOre();
        Mixture cool = BronzeSmelting.roast(ore, 899);
        assertTrue(KilnRules.sameComposition(ore, cool), "nothing below 900 K");
        assertEquals(0, BronzeSmelting.arsenicFume(ore, 899), 1e-12);

        Mixture calcine = BronzeSmelting.roast(ore, 950);
        assertFalse(calcine.contains(BronzeSubstances.TENNANTITE));
        assertFalse(calcine.contains(TRTRSubstances.CHALCOCITE));
        assertFalse(calcine.contains(TRTRSubstances.TROILITE));
        assertFalse(calcine.contains(BronzeSubstances.ARSENIC_TRIOXIDE), "white arsenic is a gas at kiln heat");
        assertEquals(0.5 / 4 * 45 + 2, calcine.amountOf(TRTRSubstances.COPPER_OXIDE), 1e-9);
        assertEquals(0.125, calcine.amountOf(BronzeSubstances.COPPER_ARSENATE), 1e-9);
        assertEquals(0.5, calcine.amountOf(TRTRSubstances.HEMATITE), 1e-9);
        assertEquals(10.0, calcine.amountOf(TRTRSubstances.SILICA), 1e-9);
        assertEquals(0.875, BronzeSmelting.arsenicFume(ore, 950), 1e-9, "7/8 of two moles of arsenic, as As2O3");
        assertEquals(0, BronzeSmelting.arsenicFume(calcine, 950), 1e-12, "a roasted charge no longer fumes");
        assertEquals(0, BronzeSmelting.arsenicFume(Ores.chalcocite(), 950), 1e-12, "ordinary sulfide ore never does");
        assertTrue(KilnRules.sameComposition(calcine, BronzeSmelting.roast(calcine, 950)), "roasting is finished");
    }

    @Test
    void aThreeBlockChimneyCarriesTheFumesAway() {
        assertTrue(BronzeSmelting.fumesReachPeople(0.875, 0));
        assertTrue(BronzeSmelting.fumesReachPeople(0.875, 2));
        assertFalse(BronzeSmelting.fumesReachPeople(0.875, 3));
        assertFalse(BronzeSmelting.fumesReachPeople(0, 0));
        assertEquals(4, BronzeSmelting.FUME_RADIUS);
    }

    private static Mixture smeltArsenical(Mixture ore) {
        Mixture calcine = OreDressing.wash(BronzeSmelting.roast(ore, 950));
        double needed = calcine.amountOf(TRTRSubstances.COPPER_OXIDE) / 2 + 4 * calcine.amountOf(BronzeSubstances.COPPER_ARSENATE);
        Crucible crucible = new Crucible();
        crucible.add(calcine);
        crucible.add(carbon(needed));
        crucible.step(1400, false);
        assertFalse(crucible.contents().contains(BronzeSubstances.COPPER_ARSENATE), "arsenate is reduced into the melt");
        return crucible.metal();
    }

    /** 残留 2～6% 砷的铜就是砷青铜：纯砷黝铜矿 4%，与辉铜矿共生的矿块约 3%，硬度见 docs/017。 */
    @Test
    void residualArsenicStaysInTheCopperAndHardensIt() {
        Mixture pure = smeltArsenical(Mixture.of(293, BronzeSubstances.TENNANTITE, 1));
        assertEquals(4.0, CopperAlloy.arsenic(pure), 1e-6);

        Mixture metal = smeltArsenical(BronzeSmelting.tennantiteOre());
        double arsenic = CopperAlloy.arsenic(metal);
        assertTrue(arsenic >= 2.0 && arsenic <= 6.0, "arsenic " + arsenic);
        assertEquals(0.25 * 0.95 / (8.25 * 0.95) * 100, arsenic, 1e-6, "0.25 mol As in 8 mol Cu");
        assertEquals(0, MaterialProperties.atomPercent(metal, Element.FE), 1e-9, "no spare carbon, no iron");
        assertEquals(4.0 + 0.1 * arsenic, CopperAlloy.fullyWorkedHardness(metal), 1e-9);
        assertEquals("arsenical", CopperAlloy.appearance(metal));
        assertFalse(CopperAlloy.isBronze(metal), "arsenical copper keeps the copper family numbers");
        assertEquals(180, CopperAlloy.durability(metal, 1.0));
        assertTrue(CopperAlloy.liquidus(metal) < MaterialProperties.COPPER_MELT_K);
    }

    @Test
    void blowingTakesTheArsenicOutAgain() {
        Crucible crucible = new Crucible();
        crucible.add(copper(9));
        crucible.add(Mixture.of(293, BronzeSubstances.COPPER_ARSENIDE, 0.25));
        assertEquals(2.5, CopperAlloy.arsenic(crucible.metal()), 1e-9);
        crucible.step(1400, true);
        assertEquals(0.05, crucible.metal().amountOf(BronzeSubstances.COPPER_ARSENIDE), 1e-9, "0.15 mol O2 frees 0.2 mol");
        crucible.step(1400, true);
        assertFalse(crucible.metal().contains(BronzeSubstances.COPPER_ARSENIDE));
        assertEquals(9.75 - 4 * 0.1125, crucible.metal().amountOf(TRTRSubstances.COPPER), 1e-9,
                "the bound copper comes back, then the rest of that second's air starts on the copper");
    }
}
