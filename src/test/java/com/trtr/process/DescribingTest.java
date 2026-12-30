package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.process.Describing.Phrase;
import org.junit.jupiter.api.Test;

/** docs/022 一：信息的五个层次；三：仪器精度表。 */
class DescribingTest {
    private static final Set<Instrument> NONE = Set.of();

    private static Map<String, Double> ore() {
        Map<String, Double> amounts = new LinkedHashMap<>();
        amounts.put("malachite", 6.0);
        amounts.put("silica", 3.2);
        amounts.put("hematite", 0.75);
        amounts.put("troilite", 0.05);
        return amounts;
    }

    private static String flat(Phrase phrase) {
        StringBuilder text = new StringBuilder(phrase.key()).append('(');
        for (Object arg : phrase.args()) {
            text.append(arg instanceof Phrase nested ? flat(nested) : String.valueOf(arg)).append(';');
        }
        return text.append(')').toString();
    }

    @Test
    void levelFollowsTheBestInstrumentInReach() {
        assertEquals(InfoLevel.DESCRIPTION, Describing.level(NONE, false));
        assertEquals(InfoLevel.DESCRIPTION, Describing.level(EnumSet.of(Instrument.FIRE_COLOUR_CARD, Instrument.PYROMETER), false),
                "Thermal instruments say nothing about composition");
        assertEquals(InfoLevel.COMPARISON, Describing.level(EnumSet.of(Instrument.SAMPLE_BARS), false));
        assertEquals(InfoLevel.COMPARISON, Describing.level(EnumSet.of(Instrument.TOUCHSTONE), false));
        assertEquals(InfoLevel.COMPARISON, Describing.level(EnumSet.of(Instrument.BLOWPIPE_KIT), false));
        assertEquals(InfoLevel.MEASUREMENT, Describing.level(EnumSet.of(Instrument.BALANCE), false));
        assertEquals(InfoLevel.MEASUREMENT, Describing.level(EnumSet.of(Instrument.BALANCE, Instrument.SAMPLE_BARS), false));
    }

    @Test
    void anAssayedStackIsAlwaysFullyKnown() {
        assertEquals(InfoLevel.ANALYSIS, Describing.level(NONE, true));
        assertEquals(InfoLevel.ANALYSIS, Describing.level(EnumSet.of(Instrument.SAMPLE_BARS), true));
        assertEquals(InfoLevel.MEASUREMENT, Describing.level(EnumSet.allOf(Instrument.class), false),
                "No instrument in reach gives the full table: only an assay does");
    }

    @Test
    void sensoryLevelHasNoText() {
        assertTrue(Describing.composition(ore(), InfoLevel.SENSORY).isEmpty());
        assertTrue(Describing.composition(Map.of(), InfoLevel.ANALYSIS).isEmpty());
    }

    @Test
    void descriptionNamesOnlyTheMainComponentsWithoutNumbers() {
        List<Phrase> lines = Describing.composition(ore(), InfoLevel.DESCRIPTION);
        assertEquals(1, lines.size());
        Phrase line = lines.getFirst();
        assertEquals(Describing.JOIN, line.key());
        assertEquals("describe.trtr.mostly(substance.trtr.malachite();)", flat((Phrase) line.args().get(0)));
        assertEquals("describe.trtr.some(substance.trtr.silica();)", flat((Phrase) line.args().get(1)));
        assertEquals("describe.trtr.impurities()", flat((Phrase) line.args().get(2)));
        assertEquals(3, line.args().size());
        assertFalse(flat(line).matches(".*\\d.*"), "No digits without instruments: " + flat(line));
    }

    @Test
    void comparisonNamesMinorAndTraceComponentsStillWithoutNumbers() {
        Phrase line = Describing.composition(ore(), InfoLevel.COMPARISON).getFirst();
        assertEquals(4, line.args().size());
        assertEquals("describe.trtr.little(substance.trtr.hematite();)", flat((Phrase) line.args().get(2)));
        assertEquals("describe.trtr.trace(substance.trtr.troilite();)", flat((Phrase) line.args().get(3)));
        assertFalse(flat(line).matches(".*\\d.*"));
    }

    @Test
    void aMixtureWithNoMajorityStillNamesItsLargestPart() {
        Map<String, Double> thirds = Map.of("copper", 4.0, "tin", 3.0, "iron", 3.0);
        Phrase line = Describing.composition(thirds, InfoLevel.DESCRIPTION).getFirst();
        assertEquals("describe.trtr.some(substance.trtr.copper();)", flat((Phrase) line.args().get(0)));
        Phrase lone = Describing.composition(Map.of("copper", 0.2), InfoLevel.DESCRIPTION).getFirst();
        assertEquals("describe.trtr.mostly(substance.trtr.copper();)", flat((Phrase) lone.args().get(0)));
    }

    @Test
    void balanceGivesWholePercentAndLumpsTheRest() {
        List<Phrase> lines = Describing.composition(ore(), InfoLevel.MEASUREMENT);
        assertEquals(4, lines.size());
        assertEquals("tooltip.trtr.component(substance.trtr.malachite();60;)", flat(lines.get(0)));
        assertEquals("tooltip.trtr.component(substance.trtr.silica();32;)", flat(lines.get(1)));
        assertEquals("tooltip.trtr.component(substance.trtr.hematite();8;)", flat(lines.get(2)));
        assertEquals("describe.trtr.rest_unknown()", flat(lines.get(3)));
        List<Phrase> pure = Describing.composition(Map.of("copper", 10.0), InfoLevel.MEASUREMENT);
        assertEquals(List.of("tooltip.trtr.component(substance.trtr.copper();100;)"), pure.stream().map(DescribingTest::flat).toList());
    }
}
