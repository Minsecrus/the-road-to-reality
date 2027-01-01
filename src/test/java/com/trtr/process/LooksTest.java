package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.SlagLooks.Kind;
import com.trtr.process.geo.OreType;
import org.junit.jupiter.api.Test;

/** 从贴图上读得出来的档位：一块矿一路加工下去仍是原来那一档；从坩埚里弄出来的料看得出缺炭、缺火还是已经炼完。 */
class LooksTest {
    @Test
    void anOreKeepsItsGradeThroughTheWorksAndTheDugOutChargeSaysWhatWasMissing() {
        for (OreType type : OreType.values()) {
            if (!type.graded() || type == OreType.BANDED_IRON) continue; // 条带状铁矿和赤铁矿比，本来就都是贫的
            for (Ores.Grade grade : Ores.Grade.values()) {
                Mixture ore = type.composition(grade);
                assertEquals(grade, OreLooks.of(ore, false).grade(), type + " in the lump");
                assertEquals(grade, OreLooks.of(OreDressing.wash(ore), true).grade(), type + " washed");
            }
        }
        for (Ores.Grade grade : Ores.Grade.values()) {
            assertEquals(grade, OreLooks.of(KilnRules.fire(Ores.malachite(grade), 1100), false).grade(), "roasted black");
        }

        assertEquals(Kind.UNREDUCED, dug(0, 293).kind(), "never heated");
        assertEquals(Kind.UNREDUCED, dug(0, 1535).kind(), "hot enough, no charcoal");
        assertEquals(Kind.UNMELTED, dug(1, 1299).kind(), "reduced, not hot enough");
        Crucible done = charged(1, 1535);
        assertEquals(Kind.PRILLS, SlagLooks.of(done.skim()).kind(), "slag takes some copper along");
        assertEquals(Kind.CLEAN, SlagLooks.of(Mixture.of(293, TRTRSubstances.SILICA, 20).plus(TRTRSubstances.HEMATITE, 1)).kind());
    }

    private static SlagLooks.Look dug(int charcoal, double temperatureK) {
        return SlagLooks.of(charged(charcoal, temperatureK).dump());
    }

    private static Crucible charged(int charcoal, double temperatureK) {
        Crucible crucible = new Crucible();
        for (int i = 0; i < 2; i++) crucible.add(Ores.malachite(Ores.Grade.MEDIUM));
        if (charcoal > 0) crucible.add(Mixture.of(293, TRTRSubstances.CARBON, charcoal * CharcoalHeap.CHARCOAL_PIECE_MOL));
        for (int i = 0; i < 5; i++) crucible.step(temperatureK, false);
        return crucible;
    }
}
