package com.trtr.process.geo;

import static org.junit.jupiter.api.Assertions.*;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Ores;
import org.junit.jupiter.api.Test;

/** docs/015 每种矿石、每档品位都能从成分认回来。 */
class OreTypeTest {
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
}
