package com.trtr.scene;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 各种仪表柜面在几种情形下的样子，画出来看（{@link SceneSheets}）。 */
final class PanelSheets {
    static byte[] wave(int length, double middle, double swing, int from, int gapFrom, int gapTo) {
        byte[] out = new byte[length];
        for (int k = 0; k < length; k++) out[k] = k < from || k >= gapFrom && k < gapTo ? -1 : (byte) Math.clamp(Math.round(middle + swing * Math.sin(k / 7.0) * Math.exp(-k / 90.0)), 0, 100);
        return out;
    }

    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        sheets.put("controller", c -> ControllerScene.paint(c, new ControllerScene.View(.76, .64, .38, wave(120, 64, 24, 0, 200, 200), wave(120, 40, -30, 0, 200, 200),
                new double[] {.45, .1, .3}, false, true, .2, false, true, true, 273, 1873), 4));
        sheets.put("controller_wired", c -> ControllerScene.paint(c, new ControllerScene.View(.5, .5, .55, wave(120, 50, 30, 30, 70, 90), wave(120, 55, 20, 30, 70, 90),
                new double[] {.6, .4, .3}, true, false, .9, true, true, true, 0, 1e6), 1));
        sheets.put("controller_dead", c -> ControllerScene.paint(c, new ControllerScene.View(Double.NaN, .3, 0, wave(120, 50, 30, 120, 0, 0), wave(120, 55, 20, 120, 0, 0),
                new double[] {0, 1, 1}, false, false, 1, false, false, false, 0, 200), 1));
        sheets.put("recorder", c -> RecorderScene.paint(c, new RecorderScene.View(.62, wave(240, 55, 30, 20, 120, 150), 0, 0, 3, 1, false, true, true, 0, 1000), 3));
        sheets.put("recorder_count", c -> RecorderScene.paint(c, new RecorderScene.View(.5, wave(240, 50, 8, 0, 0, 0), 2, 2, 3, 60, true, true, true, 0, .1), 3));
        sheets.put("transmitter", c -> HeadScene.paint(c, new HeadScene.View(HeadScene.Kind.CURRENT, .7, Double.NaN, 273, 1873, 15.2, -1, false, false), 2));
        sheets.put("transmitter_broken", c -> HeadScene.paint(c, new HeadScene.View(HeadScene.Kind.CURRENT, .7, Double.NaN, 0, 1000, 21.6, -1, false, true), 2));
        sheets.put("impulse", c -> HeadScene.paint(c, new HeadScene.View(HeadScene.Kind.IMPULSE, .4, Double.NaN, 0, 100, 0, 0, true, false), 2));
        sheets.put("actuator", c -> HeadScene.paint(c, new HeadScene.View(HeadScene.Kind.ACTUATOR, .4, .7, 0, 100, 0, 2, true, false), 2));
        List<ProgramScene.Row> batch = List.of(new ProgramScene.Row(0, 0, 1, 0, 1), new ProgramScene.Row(3, 1, 2, 0, 1), new ProgramScene.Row(3, 0, 3, 0, 1), new ProgramScene.Row(2, 2, 4, 0, 1),
                new ProgramScene.Row(4, 3, 5, 0, 1), new ProgramScene.Row(0, 4, 0, 0, 1));
        sheets.put("program", c -> ProgramScene.paint(c, new ProgramScene.View(batch, 3, 2, true, true, true, true, false, -1), 2.4));
        List<ProgramScene.Row> counted = List.of(new ProgramScene.Row(1, 3, 1, 0, 1), new ProgramScene.Row(3, 1, 2, 3, 2), new ProgramScene.Row(3, 0, 3, 1, 1), new ProgramScene.Row(0, 5, 5, 2, 1),
                new ProgramScene.Row(2, 2, 0, 0, 1), new ProgramScene.Row(4, 3, 0, 2, 12));
        sheets.put("program_memory", c -> ProgramScene.paint(c, new ProgramScene.View(counted, 3, 2, true, true, true, true, true, .7), 2.4));
        sheets.put("numeric", c -> NumericScene.paint(c, new NumericScene.View(3, 0, 1, true, true, .3, false, -1, true, true, true, new boolean[] {true, true, true, false}, false, .38, -1), 2.3));
        sheets.put("numeric_dark", c -> NumericScene.paint(c, new NumericScene.View(9, 1, 2, true, true, .9, true, .6, false, true, true, new boolean[] {false, false, true, true}, true, .5, 4), 0));
        sheets.put("load_switch", c -> LoadSwitchScene.paint(c, new LoadSwitchScene.View(.79, .575, .7, 47, 51, .64, 1, false, .4, true), 1));
        sheets.put("load_switch_dc", c -> LoadSwitchScene.paint(c, new LoadSwitchScene.View(.857, .67, .77, 50, 120, .3, 2, true, 0, true), 1));
        sheets.put("wall_meter", c -> MeterScene.paint(c, new MeterScene.View(.82, .15, .76, 0, 150, 2, true), 0));
        sheets.put("wall_meter_dead", c -> MeterScene.paint(c, new MeterScene.View(Double.NaN, 0, 1, 273, 1873, 0, false), 0));
        byte[] steady = wave(300, 72, 3, 0, 0, 0), falls = wave(300, 72, 3, 0, 0, 0), off = new byte[300];
        byte[] runs = new byte[300];
        java.util.Arrays.fill(runs, 20, 186, (byte) 100);
        for (int k = 190; k < 300; k++) falls[k] = (byte) Math.max(0, 72 - 6 * (k - 190));
        List<TimelineScene.Lane> lanes = List.of(new TimelineScene.Lane(off, new double[] {180, 299}, true, 1), new TimelineScene.Lane(off, new double[] {181.2, 240, 260, 299}, true, 2),
                new TimelineScene.Lane(falls, new double[] {194, 299}, false, 3), new TimelineScene.Lane(steady, new double[0], false, 0), new TimelineScene.Lane(runs, new double[0], true, 0));
        sheets.put("timeline", c -> TimelineScene.paint(c, new TimelineScene.View(lanes, 180, 0, true, true, true, 212), 0));
        sheets.put("timeline_quiet", c -> TimelineScene.paint(c, new TimelineScene.View(java.util.Collections.nCopies(14, new TimelineScene.Lane(steady, new double[0], false, 0)), -1, 3, false, false, true, -1), 0));
        sheets.put("program_empty", c -> ProgramScene.paint(c, new ProgramScene.View(null, 0, 0, false, false, false, false, true, -1), 2.4));
    }

    private PanelSheets() {}
}
