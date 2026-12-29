package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.LimeRules.Glaze;
import com.trtr.process.LimeRules.LimeProduct;
import org.junit.jupiter.api.Test;

/** M3a 石灰、耐火材料、草木灰、釉（docs/013）：每张表一组断言。 */
class LimeRulesTest {
    private static final double EPS = 1e-9;

    private static Map<Element, Integer> atoms(Map<Substance, Integer> side) {
        Map<Element, Integer> total = new EnumMap<>(Element.class);
        side.forEach((substance, coefficient) -> substance.formula().atoms()
                .forEach((element, count) -> total.merge(element, count * coefficient, Integer::sum)));
        return total;
    }

    @Test
    void reactionsConserveAtoms() {
        for (Reaction reaction : LimeChemistry.all()) {
            assertEquals(atoms(reaction.reactants()), atoms(reaction.products()), reaction.id());
        }
    }

    @Test
    void limestoneBurnsToQuicklimeFrom1170K() {
        Mixture stone = LimeRules.limestone();
        assertEquals(LimeProduct.NONE, LimeRules.product(stone, 1169));
        assertEquals(LimeProduct.QUICKLIME, LimeRules.product(stone, 1170));
        assertEquals(LimeProduct.QUICKLIME, LimeRules.product(stone, 1420));
        Mixture lime = LimeRules.calcine(stone, 1300);
        assertEquals(18, lime.amountOf(TRTRSubstances.CALCIUM_OXIDE), EPS);
        assertFalse(lime.contains(TRTRSubstances.CALCIUM_CARBONATE));
        assertFalse(lime.contains(TRTRSubstances.CARBON_DIOXIDE));
        assertEquals(18, LimeRules.quicklime().amountOf(TRTRSubstances.CALCIUM_OXIDE), EPS);
        assertEquals(60, LimeRules.CALCINE_SECONDS);
        // Something that is not limestone does not become lime.
        assertEquals(LimeProduct.NONE, LimeRules.product(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, 5), 1400));
    }

    @Test
    void clayContentDecidesBetweenQuicklimeAndHydraulicLime() {
        // docs/013: 水硬石灰 = 含黏土 10～20% 的石灰岩煅烧。
        assertEquals(0.05, LimeRules.clayFraction(LimeRules.limestone()), EPS);
        assertEquals(0.15, LimeRules.clayFraction(LimeRules.marl()), EPS);
        assertEquals(LimeProduct.HYDRAULIC_LIME, LimeRules.product(LimeRules.marl(), 1300));
        assertEquals(LimeProduct.NONE, LimeRules.product(LimeRules.marl(), 1100));
        double[] clay = {0, 1.9, 2, 3, 4, 4.5, 8};
        LimeProduct[] expected = {LimeProduct.QUICKLIME, LimeProduct.QUICKLIME, LimeProduct.HYDRAULIC_LIME,
                LimeProduct.HYDRAULIC_LIME, LimeProduct.HYDRAULIC_LIME, LimeProduct.DEAD_BURNT, LimeProduct.DEAD_BURNT};
        for (int i = 0; i < clay.length; i++) {
            Mixture stone = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_CARBONATE, 20 - clay[i])
                    .plus(TRTRSubstances.KAOLINITE, clay[i]);
            assertEquals(expected[i], LimeRules.product(stone, 1300), "clay " + clay[i]);
        }
    }

    @Test
    void slakingNeedsWaterMolForMolAndGivesOffHeat() {
        Mixture lime = LimeRules.quicklime();
        assertEquals(18, LimeRules.waterDemandMol(lime), EPS);
        Mixture putty = LimeRules.slake(lime, LimeRules.BUCKET_WATER_MOL);
        assertEquals(18, putty.amountOf(TRTRSubstances.CALCIUM_HYDROXIDE), EPS);
        assertEquals(LimeRules.BUCKET_WATER_MOL - 18, putty.amountOf(TRTRSubstances.WATER), EPS);
        assertFalse(putty.contains(TRTRSubstances.CALCIUM_OXIDE));
        // One bucket slakes three pieces of quicklime, not four.
        assertEquals(3, (int) (LimeRules.BUCKET_WATER_MOL / LimeRules.waterDemandMol(lime)));
        Mixture thirsty = LimeRules.slake(lime, 10);
        assertEquals(10, thirsty.amountOf(TRTRSubstances.CALCIUM_HYDROXIDE), EPS);
        assertEquals(8, thirsty.amountOf(TRTRSubstances.CALCIUM_OXIDE), EPS);
        assertEquals(18 * 65, LimeRules.slakingHeatKJ(lime), EPS);
        assertEquals(2, LimeRules.SCALD_RADIUS);
        // docs/016: lime_slaking only below 700 K.
        Mixture hot = lime.atTemperature(700.5).plus(TRTRSubstances.WATER, 20);
        assertFalse(LimeChemistry.LIME_SLAKING.applicableTo(hot));
        assertTrue(LimeChemistry.LIME_SLAKING.applicableTo(hot.atTemperature(699)));
    }

    @Test
    void puttyAgesFiveMinutesFromTheLastCharge() {
        assertEquals(5 * 60 * 20, LimeRules.AGEING_TICKS);
        assertFalse(LimeRules.aged(1000, 1000));
        assertFalse(LimeRules.aged(1000, 1000 + 5999));
        assertTrue(LimeRules.aged(1000, 1000 + 6000));
        assertEquals(6000, LimeRules.ageingLeftTicks(1000, 1000));
        assertEquals(1, LimeRules.ageingLeftTicks(1000, 6999));
        assertEquals(0, LimeRules.ageingLeftTicks(1000, 99999));
    }

    @Test
    void mortarHardensByTakingUpCarbonDioxide() {
        Mixture putty = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_HYDROXIDE, 18);
        Mixture set = LimeRules.carbonate(putty, 100);
        assertEquals(18, set.amountOf(TRTRSubstances.CALCIUM_CARBONATE), EPS);
        assertFalse(set.contains(TRTRSubstances.CALCIUM_HYDROXIDE));
        assertEquals(5, LimeRules.carbonate(putty, 5).amountOf(TRTRSubstances.CALCIUM_CARBONATE), EPS);
        // docs/016: lime_carbonation only below 600 K.
        assertFalse(LimeChemistry.LIME_CARBONATION.applicableTo(
                putty.atTemperature(650).plus(TRTRSubstances.CARBON_DIOXIDE, 1)));
        // docs/013: 砌好后 10 分钟内硬化。
        assertEquals(600, LimeRules.MORTAR_SET_SECONDS);
        assertEquals(LimeRules.MORTAR_SET_SECONDS, LimeRules.expectedCureSeconds(), 30);
    }

    @Test
    void refractoryBrickNeedsTheRedBrickLimit() {
        // docs/013: 耐火砖窑温 ≥ 1500 K，正好是红砖的耐温上限。
        assertFalse(LimeRules.refractoryFired(1499));
        assertTrue(LimeRules.refractoryFired(1500));
        assertEquals(com.trtr.multiblock.RefractoryTier.TIER_2.ratingK(), LimeRules.REFRACTORY_FIRING_K);
        // 熟料：耐火黏土烧到土器（1050 K）。
        assertFalse(LimeRules.chamotteFired(1049));
        assertTrue(LimeRules.chamotteFired(1050));
    }

    @Test
    void woodAshAndPotash() {
        // docs/016: 草木灰每份 K2CO3 0.3、CaCO3 1.2、SiO2 0.5；每烧 8 份木柴得 1 份。
        Mixture ash = LimeRules.woodAsh();
        assertEquals(0.3, ash.amountOf(LimeChemistry.POTASSIUM_CARBONATE), EPS);
        assertEquals(1.2, ash.amountOf(TRTRSubstances.CALCIUM_CARBONATE), EPS);
        assertEquals(0.5, ash.amountOf(TRTRSubstances.SILICA), EPS);
        assertEquals(0, LimeRules.ashFrom(7));
        assertEquals(1, LimeRules.ashFrom(8));
        assertEquals(2, LimeRules.ashFrom(17));
        // 淋洗只带走可溶的碱；三份灰一份钾碱。
        Mixture leached = LimeRules.leach(ash);
        assertEquals(0.3, leached.totalMoles(), EPS);
        assertEquals(0.9, LimeRules.potash().amountOf(LimeChemistry.POTASSIUM_CARBONATE), EPS);
        assertEquals(0.9, LimeRules.potash().totalMoles(), EPS);
        assertEquals(GlassRules.BATCH_ALKALI_MOL, LimeRules.potash().totalMoles(), EPS);
    }

    @Test
    void glazesMatureAtTheirOwnTemperatures() {
        // docs/013 釉：灰釉 1500 K，铅釉 1150 K，盐釉 1500 K；不上釉的坯要到炻器的 1500 K。
        assertEquals(1500, Glaze.ASH.maturingK());
        assertEquals(1150, Glaze.LEAD.maturingK());
        assertEquals(1500, Glaze.SALT.maturingK());
        assertFalse(LimeRules.wareMatures(Glaze.ASH, 1499));
        assertTrue(LimeRules.wareMatures(Glaze.ASH, 1500));
        assertFalse(LimeRules.wareMatures(Glaze.LEAD, 1149));
        assertTrue(LimeRules.wareMatures(Glaze.LEAD, 1150));
        assertFalse(LimeRules.wareMatures(Glaze.SALT, 1420));
        assertTrue(LimeRules.wareMatures(Glaze.SALT, 1500));
        assertFalse(LimeRules.wareMatures(null, 1499));
        assertTrue(LimeRules.wareMatures(null, 1500));
        for (Glaze glaze : Glaze.values()) {
            assertEquals(glaze, Glaze.byKey(glaze.key()));
        }
        assertNull(Glaze.byKey("celadon"));
    }
}
