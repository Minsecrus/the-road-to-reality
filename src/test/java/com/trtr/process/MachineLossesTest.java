package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 一条律从十千瓦推到大机组，和铭牌对得上；铜差的机器照样差。 */
class MachineLossesTest {
    @Test
    void bigMachinesWasteLessOfWhatTheyCarry() {
        // IEC 60034-30, IE1, four poles: 11 kW 87.6, 45 kW 91.7, 110 kW 93.3. Past that, large machines: 1 MW about 96, hydro generators of 100 MW and more 98 and over.
        double[][] plates = {{11e3, 87.6}, {45e3, 91.7}, {110e3, 93.3}, {1e6, 96}, {1e8, 98.5}};
        for (double[] plate : plates) assertEquals(plate[1], 100 * MachineLosses.efficiency(1, 0.5, plate[0]), 1.0, plate[0] + " W");
        assertEquals(MachineLosses.efficiency(1, 1, 200), MachineLosses.efficiency(1, 1, 10e3), 0, "No frame is smaller than ten kilowatts");
        assertTrue(MachineLosses.efficiency(7, 1, 1600) < 0.4 && MachineLosses.efficiency(7, 1, 1600) > 0.25, "Crucible copper is as bad as it was");
        // two coils, as on the rating plates of oil-cooled distribution transformers
        assertEquals(96, 100 * Math.pow(MachineLosses.coil(1, 1, 10e3), 2), 0.5);
        assertEquals(98, 100 * Math.pow(MachineLosses.coil(1, 1, 100e3), 2), 0.5);
        assertEquals(98.8, 100 * Math.pow(MachineLosses.coil(1, 1, 1e6), 2), 0.4);
    }
}
