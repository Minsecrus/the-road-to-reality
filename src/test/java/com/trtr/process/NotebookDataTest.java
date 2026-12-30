package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import com.trtr.process.NotebookData.Chapter;
import com.trtr.process.NotebookData.Charge;
import com.trtr.process.NotebookData.Reading;
import com.trtr.process.NotebookData.Site;
import org.junit.jupiter.api.Test;

/** docs/022 四：笔记本只记已经观察到的事实。 */
class NotebookDataTest {
    private static Charge charge(int index) {
        return new Charge("crucible_furnace", Map.of("malachite", 8.0 + index, "carbon", 20.0), "orange_yellow",
                100 + index, "bright", 99.0);
    }

    @Test
    void anEmptyNotebookHasNoChapters() {
        NotebookData data = new NotebookData();
        assertTrue(data.isEmpty());
        assertTrue(data.chapters().isEmpty(), "Unknown entries take no space, not even a chapter heading");
        assertEquals(1, data.pages(Chapter.SUBSTANCES, 10));
    }

    @Test
    void substancesAreSeenOnceAndFormulasComeOnlyWithAnAssay() {
        NotebookData data = new NotebookData();
        assertTrue(data.sawSubstance("malachite"));
        assertFalse(data.sawSubstance("malachite"));
        assertTrue(data.knowsSubstance("malachite"));
        assertFalse(data.knowsFormula("malachite"));
        assertTrue(data.learnFormula("malachite"));
        assertFalse(data.learnFormula("malachite"));
        assertTrue(data.knowsFormula("malachite"));
        assertFalse(data.sawSubstance("malachite"), "Seeing it again must not forget the formula");
        assertTrue(data.knowsFormula("malachite"));
        assertTrue(data.learnFormula("copper"), "An assay also counts as seeing the substance");
        assertEquals(List.of("malachite", "copper"), data.substances());
        assertEquals(List.of(Chapter.SUBSTANCES), data.chapters());
    }

    @Test
    void propertiesFillInOneObservationAtATime() {
        NotebookData data = new NotebookData();
        assertTrue(data.noteProperty("calcium_oxide", "property.trtr.heats_in_water"));
        assertFalse(data.noteProperty("calcium_oxide", "property.trtr.heats_in_water"));
        assertTrue(data.knowsSubstance("calcium_oxide"));
        assertEquals(1, data.propertiesOf("calcium_oxide").size());
        assertTrue(data.propertiesOf("copper").isEmpty());
    }

    @Test
    void equationsNeedEveryFormulaOnBothSides() {
        NotebookData data = new NotebookData();
        assertTrue(data.causedReaction("cupric_reduction"));
        assertFalse(data.causedReaction("cupric_reduction"));
        List<String> substances = List.of("copper_oxide", "carbon", "copper", "carbon_dioxide");
        assertFalse(data.equationVisible(substances));
        data.learnFormula("copper_oxide");
        data.learnFormula("carbon");
        data.learnFormula("copper");
        data.sawSubstance("carbon_dioxide");
        assertFalse(data.equationVisible(substances), "Seen is not assayed");
        data.learnFormula("carbon_dioxide");
        assertTrue(data.equationVisible(substances));
        assertTrue(data.knowsReaction("cupric_reduction"));
        assertFalse(data.knowsReaction("iron_reduction"));
    }

    @Test
    void onlyTheLastTwentyChargesAreKeptNewestFirst() {
        NotebookData data = new NotebookData();
        for (int index = 0; index < 25; index++) {
            data.logCharge(charge(index));
        }
        assertEquals(NotebookData.MAX_CHARGES, data.charges().size());
        assertEquals(124, data.charges().getFirst().seconds());
        assertEquals(105, data.charges().getLast().seconds());
        assertEquals(2, data.pages(Chapter.CHARGES, 10));
        assertEquals(3, data.pages(Chapter.CHARGES, 8));
    }

    @Test
    void nearbySitesOfTheSameKindAreOneSite() {
        NotebookData data = new NotebookData();
        assertTrue(data.markSite(new Site("malachite_float", "minecraft:overworld", 100, 70, 100)));
        assertFalse(data.markSite(new Site("malachite_float", "minecraft:overworld", 110, 72, 95)));
        assertTrue(data.markSite(new Site("malachite_ore", "minecraft:overworld", 110, 72, 95)), "Another kind is another site");
        assertTrue(data.markSite(new Site("malachite_float", "minecraft:overworld", 117, 70, 100)), "17 blocks away is a new site");
        assertTrue(data.markSite(new Site("malachite_float", "minecraft:the_nether", 100, 70, 100)));
        assertEquals(4, data.sites().size());
    }

    @Test
    void readingsKeepTheLatestTwenty() {
        NotebookData data = new NotebookData();
        for (int index = 0; index < 23; index++) {
            data.addReading(new Reading("pyrometer", "message.trtr.knowledge.pyrometer", List.of(String.valueOf(1000 + index), "5")));
        }
        assertEquals(NotebookData.MAX_READINGS, data.readings().size());
        assertEquals("1022", data.readings().getFirst().args().getFirst());
    }

    @Test
    void aCopyIsEqualAndIndependent() {
        NotebookData data = new NotebookData();
        data.learnFormula("copper");
        data.sawSubstance("malachite");
        data.noteProperty("copper", "property.trtr.red");
        data.causedReaction("malachite_decomposition");
        data.logCharge(charge(1));
        data.logCharge(charge(2));
        data.logSheet(new NotebookData.Sheet("block.trtr.kiln", 90, List.of(new Reading("", "key", List.of("1")))));
        data.markSite(new Site("malachite_float", "minecraft:overworld", 1, 2, 3));
        data.addReading(new Reading("balance", "key", List.of("a", "#b")));
        NotebookData copy = data.copy();
        assertEquals(data, copy);
        assertEquals(List.of(Chapter.values()), copy.chapters());
        copy.sawSubstance("tin");
        assertNotEquals(data, copy);
        assertFalse(data.knowsSubstance("tin"));
        NotebookData restored = new NotebookData();
        restored.copyFrom(copy);
        assertEquals(copy, restored);
    }
}
