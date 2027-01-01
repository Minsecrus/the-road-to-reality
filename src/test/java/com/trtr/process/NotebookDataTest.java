package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.Map;

import com.trtr.process.NotebookData.Chapter;
import com.trtr.process.NotebookData.Charge;
import com.trtr.process.NotebookData.Reading;
import com.trtr.process.NotebookData.Site;
import org.junit.jupiter.api.Test;

/** docs/022 四：笔记本的副本完整而且独立（存档、死亡重生都靠它）。 */
class NotebookDataTest {
    private static Charge charge(int index) {
        return new Charge("crucible_furnace", Map.of("malachite", 8.0 + index, "carbon", 20.0), "orange_yellow",
                100 + index, "bright", 99.0);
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
        data.addReading(new Reading("balance", "key", List.of("a", "#b"), new NotebookData.Stamp(30_500, "minecraft:overworld", 1, 2, 3, "block.trtr.kiln", 0)));
        data.wroteDown(new NotebookData.Craft("trtr:temper", "deed.trtr.temper", List.of("#enchantment.minecraft.sharpness")));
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
