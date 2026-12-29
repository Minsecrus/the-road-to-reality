package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 成分 → 形态与颜色（ProductForm）。 */
class ProductFormTest {
    @BeforeAll
    static void load() {
        ElectricSubstances.all();
        SynthesisSubstances.all();
        FluidSubstances.all();
        LeadSilverSubstances.all();
    }

    private static Mixture mix(Object... pairs) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < pairs.length; i += 2) {
            mixture = mixture.plus((Substance) pairs[i], ((Number) pairs[i + 1]).doubleValue());
        }
        return mixture;
    }

    private static ProductForm metal(Object... pairs) {
        return ProductForm.ofMetal(mix(pairs));
    }

    private static ProductForm loose(Object... pairs) {
        return ProductForm.ofLoose(mix(pairs));
    }

    @Test
    void metalsTappedInQuantityAreIngots() {
        assertEquals(ProductForm.INGOT, metal(ElectricSubstances.ALUMINUM, 12));
        assertEquals(ProductForm.INGOT, metal(ElectricSubstances.MAGNESIUM, 10));
        assertEquals(ProductForm.INGOT, metal(ElectricSubstances.ZINC, 5));
        assertEquals(ProductForm.INGOT, metal(TRTRSubstances.IRON, 10, TRTRSubstances.CARBON, 0.4));
    }

    @Test
    void theLittleThatComesFromAnodeSlimeIsAButton() {
        assertEquals(ProductForm.BUTTON, metal(ElectricSubstances.GOLD, 0.02));
        assertEquals(ProductForm.BUTTON, metal(ElectricSubstances.SILVER, 0.6));
        assertEquals(ProductForm.BUTTON, metal(ElectricSubstances.PLATINUM, 0.004));
        assertEquals(ProductForm.BUTTON, metal(ElectricSubstances.ZINC, 4.9), "half an ingot is the limit");
        assertEquals(ProductForm.BUTTON, metal(), "a bare sample item");
    }

    @Test
    void ferroalloysAndSiliconAreLumps() {
        assertEquals(ProductForm.LUMP, metal(ElectricSubstances.CHROMIUM, 10, TRTRSubstances.IRON, 5), "from chromite");
        assertEquals(ProductForm.LUMP, metal(ElectricSubstances.MANGANESE, 8, TRTRSubstances.IRON, 2, TRTRSubstances.CARBON, 1));
        assertEquals(ProductForm.LUMP, metal(SynthesisSubstances.SILICON, 10));
        assertEquals(ProductForm.INGOT, metal(ElectricSubstances.CHROMIUM, 10), "pure chromium is not a ferroalloy");
        assertEquals(ProductForm.INGOT, metal(TRTRSubstances.IRON, 10, ElectricSubstances.MANGANESE, 0.2), "nor is manganese steel at 2 %");
    }

    @Test
    void whatCannotLieInTheAirIsKeptInGlass() {
        assertEquals(ProductForm.JAR, metal(ElectricSubstances.SODIUM, 10));
        assertEquals(ProductForm.JAR, metal(ElectricSubstances.SODIUM, 0.1), "however little");
        assertEquals(ProductForm.JAR, loose(ElectricSubstances.PHOSPHORUS, 1));
        assertEquals(ProductForm.FLASK, metal(ElectricSubstances.MERCURY, 1));
        assertEquals(ProductForm.FLASK, metal(ElectricSubstances.MERCURY, 9, ElectricSubstances.GOLD, 1), "amalgam");
    }

    @Test
    void oxidesArePowders() {
        assertEquals(ProductForm.POWDER, loose(ElectricSubstances.ALUMINA, 6));
        assertEquals(ProductForm.POWDER, loose(SynthesisSubstances.GIBBSITE, 6));
        assertEquals(ProductForm.POWDER, loose(SynthesisSubstances.TUNGSTEN_TRIOXIDE, 1));
        assertEquals(ProductForm.POWDER, loose(TRTRSubstances.HEMATITE, 3, TRTRSubstances.SILICA, 1), "red mud");
        assertEquals(ProductForm.POWDER, loose(SynthesisSubstances.TUNGSTEN, 4), "reduced, never melted");
        assertEquals(ProductForm.POWDER, loose(TRTRSubstances.CALCIUM_HYDROXIDE, 4), "slaked lime hardly dissolves");
        assertEquals(ProductForm.LUMP, loose(TRTRSubstances.CARBON, 30));
    }

    @Test
    void saltsAndHalidesAreCrystals() {
        assertEquals(ProductForm.CRYSTALS, loose(FluidSubstances.SODIUM_CHLORIDE, 5));
        assertEquals(ProductForm.CRYSTALS, loose(FluidSubstances.COPPER_SULFATE, 2));
        assertEquals(ProductForm.CRYSTALS, loose(FluidSubstances.SODIUM_HYDROXIDE, 3));
        assertEquals(ProductForm.CRYSTALS, loose(SynthesisSubstances.AMMONIUM_NITRATE, 3));
        assertEquals(ProductForm.CRYSTALS, loose(ElectricSubstances.CRYOLITE, 3), "insoluble, but a halide");
        assertEquals(ProductForm.CRYSTALS, loose(SynthesisSubstances.FLUORITE, 3));
        assertEquals(ProductForm.CRYSTALS, loose(), "a bare sample item");
    }

    @Test
    void theMainSubstanceIsTheOneInTheName() {
        // Metals go by mass, loose solids by moles, as ElectricModule.metal and FluidItems.crystals name them.
        Mixture mixture = mix(ElectricSubstances.GOLD, 1, TRTRSubstances.COPPER, 2);
        assertEquals(ElectricSubstances.GOLD, ProductForm.mainByMass(mixture));
        assertEquals(TRTRSubstances.COPPER, ProductForm.mainByMoles(mixture));
    }

    private static double distance(int a, int b) {
        double sum = 0;
        for (int shift = 0; shift <= 16; shift += 8) sum += Math.pow((a >> shift & 255) - (b >> shift & 255), 2);
        return Math.sqrt(sum);
    }

    /** 同一形态里的两种产物，颜色要分得开。 */
    @Test
    void productsOfOneFormDifferInColour() {
        List<Substance> metals = List.of(ElectricSubstances.ALUMINUM, ElectricSubstances.MAGNESIUM, ElectricSubstances.ZINC,
                ElectricSubstances.CHROMIUM, ElectricSubstances.MANGANESE, ElectricSubstances.NICKEL, SynthesisSubstances.TUNGSTEN,
                SynthesisSubstances.VANADIUM, TRTRSubstances.COPPER, ElectricSubstances.GOLD);
        List<String> close = new ArrayList<>();
        for (int i = 0; i < metals.size(); i++) {
            for (int j = i + 1; j < metals.size(); j++) {
                double distance = distance(ProductForm.tintOfMetal(mix(metals.get(i), 10)), ProductForm.tintOfMetal(mix(metals.get(j), 10)));
                if (distance < 28) close.add(metals.get(i) + " / " + metals.get(j) + ": " + distance);
            }
        }
        assertTrue(close.isEmpty(), "Too alike in the inventory: " + close);
        assertTrue(distance(ProductForm.tintOfLoose(mix(ElectricSubstances.ALUMINA, 1)),
                ProductForm.tintOfLoose(mix(ElectricSubstances.CRYOLITE, 1))) > 28, "alumina and cryolite");
    }

    @Test
    void colourFollowsTheMainSubstanceAndLeansToTheSecond() {
        assertEquals(TRTRSubstances.COPPER.colorTint(), ProductForm.tintOfMetal(mix(TRTRSubstances.COPPER, 10)));
        int alloy = ProductForm.tintOfMetal(mix(ElectricSubstances.CHROMIUM, 10, TRTRSubstances.IRON, 5));
        assertNotEquals(ElectricSubstances.CHROMIUM.colorTint(), alloy);
        assertTrue(distance(alloy, ElectricSubstances.CHROMIUM.colorTint()) < distance(alloy, TRTRSubstances.IRON.colorTint()));
        assertEquals(0xffffff, ProductForm.tintOfMetal(mix()));
        // Soot-black substances are lifted, or the sprite would be one black blot.
        int carbon = ProductForm.tintOfLoose(mix(TRTRSubstances.CARBON, 1));
        assertTrue((carbon & 255) >= 0x58, Integer.toHexString(carbon));
    }

    @Test
    void alloySteelsTellThemselvesApart() {
        int plain = ProductForm.tintOfSteel(mix(TRTRSubstances.IRON, 10, TRTRSubstances.CARBON, 0.2));
        int stainless = ProductForm.tintOfSteel(mix(TRTRSubstances.IRON, 14, ElectricSubstances.CHROMIUM, 3.6, ElectricSubstances.NICKEL, 1.3));
        int highSpeed = ProductForm.tintOfSteel(mix(TRTRSubstances.IRON, 14, SynthesisSubstances.TUNGSTEN, 1, ElectricSubstances.CHROMIUM, 0.8));
        assertTrue(distance(plain, stainless) > 28 && distance(plain, highSpeed) > 28 && distance(stainless, highSpeed) > 100);
        assertTrue((stainless & 255) > (highSpeed & 255), "stainless is the bright one");
    }

    /** docs/033: a catalyst goes from bright platinum to a dull grey-brown as its activity is lost. */
    @Test
    void catalystDarkensAsItIsPoisoned() {
        int fresh = ProductForm.tintOfCatalyst(1);
        int half = ProductForm.tintOfCatalyst(0.5);
        int dead = ProductForm.tintOfCatalyst(0);
        assertTrue((fresh >> 8 & 255) > (half >> 8 & 255) && (half >> 8 & 255) > (dead >> 8 & 255), "steadily darker");
        assertEquals(fresh, ProductForm.tintOfCatalyst(7), "activity is clamped");
        assertEquals(dead, ProductForm.tintOfCatalyst(-1));
        assertTrue((dead >> 16 & 255) > (dead & 255), "the poisoned end is brownish, not blue");
    }
}
