package com.trtr.process;

import com.trtr.chem.Atoms;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.BloomeryRules.Kind;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 块炼竖炉（docs/013 M3b）：一炉的铁账、地质矿石能不能进炉。 */
class BloomeryRulesTest {
    private static final Mixture CHARCOAL = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, CharcoalHeap.CHARCOAL_PIECE_MOL);
    private static final FurnaceParams BASE = FurnaceParams.builder().build();
    private static final int HEIGHT = 4;

    /** 预热后按 fuel 炭 : 1 矿装满，鼓风到料层走完或堵死；最后铁团、渣、铁水和没走完的料层里的铁要等于装进去的。 */
    private static void assertIronAccounted(int fuel, Mixture ore, Mixture flux, int bellows, boolean tap) {
        ShaftFurnace shaft = new ShaftFurnace();
        FurnaceModel model = new FurnaceModel();
        for (int i = 0; i < 2; i++) shaft.charge(CHARCOAL, HEIGHT);
        shaft.beforeStep(model);
        assertTrue(model.ignite());
        for (int i = 0; i < 60; i++) shaft.second(model, BASE);
        double charged = 0;
        for (boolean full = false; !full; ) {
            for (int i = 0; i < fuel && !full; i++) full = !shaft.charge(CHARCOAL, HEIGHT);
            if (!full && shaft.charge(ore, HEIGHT)) charged += Atoms.of(ore).get(Element.FE);
            else full = true;
            if (!full && flux != null) shaft.charge(flux, HEIGHT);
        }
        Atoms out = new Atoms();
        for (int second = 0; second < 3000 && shaft.layerCount() > 0; second++) {
            if (second % FurnaceModel.BLAST_PER_PUMP == 0) {
                for (int tuyere = 0; tuyere < bellows; tuyere++) shaft.pump(tuyere);
            }
            shaft.second(model, BASE);
            if (tap && shaft.slagLevel() > 0.7) out.add(shaft.tapSlag()).add(shaft.tapMelt());
        }
        assertEquals(tap, shaft.layerCount() == 0, "an untapped shaft chokes, a tapped one runs through");
        out.add(shaft.rawBloom()).add(shaft.slag()).add(shaft.melt());
        shaft.removeLayers().forEach(layer -> out.add(layer.solids()));
        assertTrue(charged > 0);
        assertEquals(charged, out.get(Element.FE), 1e-6, fuel + ":1, " + bellows + " bellows, tapped " + tap);
    }

    @Test
    void everyMolOfIronEndsInTheBloomTheSlagOrThePig() {
        assertIronAccounted(1, BloomeryRules.richHematite(), null, 1, true);
        assertIronAccounted(1, BloomeryRules.richHematite(), BloomeryRules.limeFlux(), 1, true);
        assertIronAccounted(1, BloomeryRules.roast(BloomeryRules.bogIron(), 900), BloomeryRules.limeFlux(), 1, true);
        assertIronAccounted(2, BloomeryRules.richHematite(), null, 3, true); // runs out as cast iron
        assertIronAccounted(1, BloomeryRules.richHematite(), null, 1, false); // chokes on its slag
    }

    @Test
    void geologyOresRoastAndBreakIntoStandardPortions() {
        for (OreType type : new OreType[] {OreType.HEMATITE, OreType.BOG_IRON, OreType.GOSSAN, OreType.SIDERITE, OreType.MAGNETITE,
                OreType.BANDED_IRON}) {
            Mixture lump = type.composition(Ores.Grade.MEDIUM);
            assertEquals(Kind.ORE, BloomeryRules.kindOf(lump), type.key());
            assertTrue(BloomeryRules.tooBig(lump), type.key() + " comes out of the ground as a lump");
            Mixture piece = lump.scaled(1.0 / BloomeryRules.portions(lump));
            assertFalse(BloomeryRules.tooBig(piece), type.key());
            assertEquals(BloomeryRules.ORE_IRON_MOL, BloomeryRules.oreIronMol(piece), 0.5 * BloomeryRules.ORE_IRON_MOL, type.key());
            Mixture roasted = BloomeryRules.roast(piece, 900);
            for (Element kept : new Element[] {Element.FE, Element.P, Element.SI}) {
                assertEquals(Atoms.of(piece).get(kept), Atoms.of(roasted).get(kept), 1e-9, type.key() + " " + kept);
            }
            assertFalse(roasted.contains(IronChemistry.GOETHITE) || roasted.contains(TRTRSubstances.WATER), type.key());
            assertEquals(1.0, BloomeryRules.reducibility(roasted), 1e-9, type.key());
        }
        for (OreType type : new OreType[] {OreType.MALACHITE, OreType.CHALCOPYRITE, OreType.GALENA, OreType.PYROLUSITE}) {
            assertNull(BloomeryRules.kindOf(type.composition(Ores.Grade.RICH)), type.key() + " is not an iron ore");
        }
    }
}
