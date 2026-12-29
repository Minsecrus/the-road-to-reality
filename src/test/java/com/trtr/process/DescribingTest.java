package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.process.Describing.FireKind;
import com.trtr.process.Describing.FireReading;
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

    @Test
    void assayGivesEveryComponentToOneDecimal() {
        List<Phrase> lines = Describing.composition(ore(), InfoLevel.ANALYSIS);
        assertEquals(4, lines.size());
        assertEquals("tooltip.trtr.component(substance.trtr.malachite();60.0;)", flat(lines.get(0)));
        assertEquals("tooltip.trtr.component(substance.trtr.hematite();7.5;)", flat(lines.get(2)));
        assertEquals("tooltip.trtr.component(substance.trtr.troilite();0.5;)", flat(lines.get(3)));
        Map<String, Double> faint = Map.of("copper", 9999.0, "iron", 1.0);
        assertEquals("tooltip.trtr.component(substance.trtr.iron();<0.1;)",
                flat(Describing.composition(faint, InfoLevel.ANALYSIS).get(1)));
    }

    @Test
    void fireReadingPrecisionFollowsTheInstrument() {
        assertEquals(FireKind.COLOUR, Describing.fire(1234, NONE).kind());
        assertEquals(new FireReading(FireKind.RANGE, 1200, 1300), Describing.fire(1234, EnumSet.of(Instrument.FIRE_COLOUR_CARD)));
        assertEquals(new FireReading(FireKind.RANGE, 800, 900), Describing.fire(800, EnumSet.of(Instrument.FIRE_COLOUR_CARD)));
        assertEquals(FireKind.COLOUR, Describing.fire(799, EnumSet.of(Instrument.FIRE_COLOUR_CARD)).kind(),
                "A card cannot read a fire that does not glow");
        assertEquals(new FireReading(FireKind.EXACT, 1235, 1235), Describing.fire(1234, EnumSet.of(Instrument.PYROMETER)));
        assertEquals(new FireReading(FireKind.EXACT, 1235, 1235),
                Describing.fire(1234, EnumSet.of(Instrument.PYROMETER, Instrument.FIRE_COLOUR_CARD)));
    }

    @Test
    void mercuryThermometerOnlyReadsItsRange() {
        Set<Instrument> thermometer = EnumSet.of(Instrument.MERCURY_THERMOMETER);
        assertEquals(new FireReading(FireKind.EXACT, 293, 293), Describing.fire(293.2, thermometer));
        assertEquals(new FireReading(FireKind.EXACT, 630, 630), Describing.fire(630, thermometer));
        assertEquals(FireKind.COLOUR, Describing.fire(631, thermometer).kind());
        assertEquals(FireKind.COLOUR, Describing.fire(239, thermometer).kind());
        assertEquals(FireKind.RANGE, Describing.fire(1000, EnumSet.of(Instrument.MERCURY_THERMOMETER, Instrument.FIRE_COLOUR_CARD)).kind());
    }

    @Test
    void pyrometricConeReadsToTwentyKelvin() {
        assertEquals(0, Describing.coneReading(799));
        assertEquals(800, Describing.coneReading(800));
        assertEquals(1300, Describing.coneReading(1291));
        assertEquals(1280, Describing.coneReading(1289));
        for (double kelvin = 800; kelvin < 1700; kelvin += 7) {
            assertTrue(Math.abs(Describing.coneReading(kelvin) - kelvin) <= 10 + 1e-9);
        }
    }

    @Test
    void touchstoneReadsToFivePercent() {
        assertEquals(90, Describing.touchstoneFineness(91.7));
        assertEquals(95, Describing.touchstoneFineness(93.0));
        assertEquals(100, Describing.touchstoneFineness(99.9));
        assertEquals(0, Describing.touchstoneFineness(1.0));
    }

    @Test
    void flameColoursAndBlowpipeMetals() {
        assertEquals("blue_green", Describing.flameColour("CU"));
        assertEquals("yellow", Describing.flameColour("NA"));
        assertEquals("lilac", Describing.flameColour("K"));
        assertEquals("brick_red", Describing.flameColour("CA"));
        assertEquals("bright_green", Describing.flameColour("B"));
        assertNull(Describing.flameColour("FE"));
        assertNull(Describing.flameColour("SN"));
        assertTrue(Describing.isMetal("CU") && Describing.isMetal("SN") && Describing.isMetal("FE") && Describing.isMetal("AS"));
        assertFalse(Describing.isMetal("O") || Describing.isMetal("S") || Describing.isMetal("C") || Describing.isMetal("SI"));
    }

    @Test
    void sampleBarsOnlyGiveADirection() {
        assertEquals("same", Describing.compareToStandard(-0.3, 0.0, 0.3));
        assertEquals("greyer", Describing.compareToStandard(-2.5, 0.0, 2.5));
        assertEquals("paler", Describing.compareToStandard(-6.0, 6.0, 0.0));
        assertEquals("redder", Describing.compareToStandard(4.0, -4.0, 0.0));
        assertEquals("greyer", Describing.compareToStandard(-6.0, 4.0, 2.0), "Iron shows before tin");
    }
}
