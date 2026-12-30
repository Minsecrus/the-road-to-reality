package com.trtr.process.geo;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Ores;
import org.junit.jupiter.api.Test;

/** docs/015 矿石的数据表示：中品位成分表、品位缩放、敲样鉴定。 */
class OreTypeTest {
    private static double mol(OreType type, Ores.Grade grade, String substance) {
        return type.composition(grade).amountOf(GeoSubstances.get(substance));
    }

    @Test
    void sulfideCopperOresCarryANobleMetalTraceAtEveryGrade() {
        for (OreType type : new OreType[] {OreType.CHALCOCITE, OreType.CHALCOPYRITE}) {
            for (Ores.Grade grade : Ores.Grade.values()) {
                double silver = mol(type, grade, "silver");
                double gold = mol(type, grade, "gold");
                double platinum = mol(type, grade, "platinum");
                assertTrue(platinum >= 0.002 && gold >= platinum && silver >= 5 * gold,
                        type + " " + grade + ": mostly silver, a little gold, less platinum");
                assertTrue(silver + gold + platinum < 0.05, "a trace, not an ore of them");
                assertEquals(mol(type, Ores.Grade.MEDIUM, "platinum"), platinum, 1e-12, "the trace does not follow the grade");
            }
        }
        // The oxidised cap carries none: malachite is what the M2 tables say it is.
        assertEquals(0, mol(OreType.MALACHITE, Ores.Grade.MEDIUM, "platinum"), 1e-12);
        assertEquals(0, mol(OreType.GOSSAN, Ores.Grade.MEDIUM, "platinum"), 1e-12);
    }

    @Test
    void richerGradesCarryMoreOreMineralAndLessGangue() {
        for (OreType type : OreType.values()) {
            if (!type.graded()) {
                assertEquals(type.composition(Ores.Grade.POOR).totalMoles(), type.composition(Ores.Grade.RICH).totalMoles(), 1e-9,
                        type + " has no grade");
                continue;
            }
            var mineral = GeoSubstances.get(type.mineral());
            double poor = type.composition(Ores.Grade.POOR).purityOf(mineral);
            double medium = type.composition(Ores.Grade.MEDIUM).purityOf(mineral);
            double rich = type.composition(Ores.Grade.RICH).purityOf(mineral);
            assertTrue(poor < medium && medium < rich, type + ": " + poor + " " + medium + " " + rich);
        }
    }

    @Test
    void everyAssemblageIsRecognisedFromItsChunk() {
        for (OreType type : OreType.values()) {
            for (Ores.Grade grade : Ores.Grade.values()) {
                Assay.Result result = Assay.identify(type.composition(grade));
                assertNotNull(result, type.toString());
                assertEquals(type, result.type(), "chunk of " + type + " " + grade);
                assertEquals(type.graded() ? grade : Ores.Grade.MEDIUM, result.grade(), type + " " + grade);
                assertEquals(type.mineral(), result.mineral());
            }
        }
        assertNull(Assay.identify(Mixture.of(293, TRTRSubstances.SILICA, 20)), "barren quartz is not an ore");
    }

    @Test
    void washingAnOreChunkDoesNotChangeWhatTheHammerTestSays() {
        Mixture washed = com.trtr.process.OreDressing.wash(OreType.GALENA.composition(Ores.Grade.RICH));
        assertEquals(OreType.GALENA, Assay.identify(washed).type());
    }

    @Test
    void vanillaBlocksAndDeepslateVariantsMapToTheirAssemblage() {
        assertEquals(OreType.CHALCOCITE, OreType.ofBlock("minecraft:copper_ore"));
        assertEquals(OreType.HEMATITE, OreType.ofBlock("minecraft:deepslate_iron_ore"));
        assertEquals(OreType.GOLD_QUARTZ, OreType.ofBlock("minecraft:gold_ore"));
        assertNull(OreType.ofBlock("minecraft:stone"));
    }
}
