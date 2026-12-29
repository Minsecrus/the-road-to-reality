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
    void mediumCompositionsMatchTheDesignTable() {
        assertEquals(5, mol(OreType.MALACHITE, Ores.Grade.MEDIUM, "malachite"), 1e-9);
        assertEquals(0.4, mol(OreType.MALACHITE, Ores.Grade.MEDIUM, "hematite"), 1e-9);
        assertEquals(12, mol(OreType.MALACHITE, Ores.Grade.MEDIUM, "silica"), 1e-9);

        assertEquals(4, mol(OreType.CHALCOCITE, Ores.Grade.MEDIUM, "chalcocite"), 1e-9);
        assertEquals(1.5, mol(OreType.CHALCOCITE, Ores.Grade.MEDIUM, "troilite"), 1e-9);
        assertEquals(10, mol(OreType.CHALCOCITE, Ores.Grade.MEDIUM, "silica"), 1e-9);

        assertEquals(6, mol(OreType.CHALCOPYRITE, Ores.Grade.MEDIUM, "chalcopyrite"), 1e-9);
        assertEquals(3, mol(OreType.CHALCOPYRITE, Ores.Grade.MEDIUM, "pyrite"), 1e-9);
        assertEquals(10, mol(OreType.CHALCOPYRITE, Ores.Grade.MEDIUM, "silica"), 1e-9);

        assertEquals(2, mol(OreType.CASSITERITE_QUARTZ, Ores.Grade.MEDIUM, "cassiterite"), 1e-9);
        assertEquals(20, mol(OreType.CASSITERITE_QUARTZ, Ores.Grade.MEDIUM, "silica"), 1e-9);
        assertEquals(0.3, mol(OreType.CASSITERITE_QUARTZ, Ores.Grade.MEDIUM, "wolframite"), 1e-9);

        assertEquals(9, mol(OreType.HEMATITE, Ores.Grade.MEDIUM, "hematite"), 1e-9);
        assertEquals(6, mol(OreType.HEMATITE, Ores.Grade.MEDIUM, "silica"), 1e-9);
        assertEquals(0.05, 4 * mol(OreType.HEMATITE, Ores.Grade.MEDIUM, "phosphorus"), 1e-9, "P 0.05 stored as P4");

        assertEquals(10, mol(OreType.BOG_IRON, Ores.Grade.MEDIUM, "goethite"), 1e-9);
        assertEquals(5, mol(OreType.BOG_IRON, Ores.Grade.MEDIUM, "silica"), 1e-9);
        assertEquals(0.15, 4 * mol(OreType.BOG_IRON, Ores.Grade.MEDIUM, "phosphorus"), 1e-9);

        assertEquals(8, mol(OreType.GALENA, Ores.Grade.MEDIUM, "galena"), 1e-9);
        assertEquals(3, mol(OreType.GALENA, Ores.Grade.MEDIUM, "sphalerite"), 1e-9);
        assertEquals(0.02, mol(OreType.GALENA, Ores.Grade.MEDIUM, "silver"), 1e-9);
        assertEquals(6, mol(OreType.GALENA, Ores.Grade.MEDIUM, "calcium_carbonate"), 1e-9);
    }

    @Test
    void malachiteAndChalcociteKeepTheM2Numbers() {
        for (Ores.Grade grade : Ores.Grade.values()) {
            Mixture expected = Ores.malachite(grade);
            assertEquals(expected.amountOf(TRTRSubstances.MALACHITE), mol(OreType.MALACHITE, grade, "malachite"), 1e-9);
            assertEquals(expected.amountOf(TRTRSubstances.SILICA), mol(OreType.MALACHITE, grade, "silica"), 1e-9);
        }
        Mixture raw = Ores.chalcocite();
        // The geology table adds the noble-metal trace of sulfide copper ore (silver, gold, platinum) to the M2 numbers.
        Mixture ore = OreType.CHALCOCITE.composition(Ores.Grade.MEDIUM);
        for (var entry : raw.asMap().entrySet()) {
            assertEquals(entry.getValue(), ore.amountOf(entry.getKey()), 1e-9, entry.getKey().id());
        }
        double trace = mol(OreType.CHALCOCITE, Ores.Grade.MEDIUM, "silver") + mol(OreType.CHALCOCITE, Ores.Grade.MEDIUM, "gold")
                + mol(OreType.CHALCOCITE, Ores.Grade.MEDIUM, "platinum");
        assertEquals(raw.totalMoles() + trace, ore.totalMoles(), 1e-9);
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

    @Test
    void fuelAndRockCompositionsFollowTheMaterialTable() {
        Mixture coal = GeoMaterials.bituminous();
        assertEquals(8, coal.amountOf(TRTRSubstances.CARBON), 1e-9);
        assertEquals(3, coal.amountOf(TRTRSubstances.HYDROGEN), 1e-9);
        assertEquals(0.5, coal.amountOf(TRTRSubstances.SILICA), 1e-9);
        assertEquals(0.2, 2 * coal.amountOf(GeoSubstances.get("pyrite")), 1e-9, "S 0.2 per piece, carried as pyrite");
        double lignite = GeoMaterials.lignite().amountOf(TRTRSubstances.CARBON);
        double anthracite = GeoMaterials.anthracite().amountOf(TRTRSubstances.CARBON);
        assertTrue(lignite < 8 && 8 < anthracite, "rank: lignite < bituminous < anthracite");
        assertTrue(GeoMaterials.lignite().amountOf(TRTRSubstances.WATER) > 0, "lignite is wet");
        assertNotNull(GeoMaterials.ofItem("trtr:rock_salt"));
        assertNull(GeoMaterials.ofItem("trtr:shale"));
        for (String id : GeoSubstances.ownIds()) {
            assertTrue(GeoSubstances.get(id).molarMass() > 0, id);
        }
    }

    @Test
    void rockHardnessFollowsTheRockTable() {
        assertEquals(2.5, RockType.SHALE.hardness());
        assertEquals(3.5, RockType.CONGLOMERATE.hardness());
        assertEquals(6.5, RockType.GABBRO.hardness());
        assertEquals(7.0, RockType.QUARTZITE.hardness());
        for (RockType rock : RockType.values()) {
            double min = switch (rock.rockClass()) {
                case CLASTIC, CHEMICAL -> 2;
                case PLUTONIC -> rock == RockType.DIORITE ? 4 : 6; // vanilla diorite keeps its M0 value
                case VOLCANIC -> 3;
                case METAMORPHIC -> 3.5;
                case WEATHERED -> 1;
            };
            double max = switch (rock.rockClass()) {
                case CLASTIC, CHEMICAL -> 3.5;
                case PLUTONIC, METAMORPHIC -> 7;
                case VOLCANIC -> 6;
                case WEATHERED -> 2;
            };
            assertTrue(rock.hardness() >= min && rock.hardness() <= max, rock + " " + rock.hardness());
        }
    }
}
