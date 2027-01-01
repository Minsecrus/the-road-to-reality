package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** 读数变成电流、变成一通一断，再变回来（docs/052）。 */
class SignalRulesTest {
    @Test
    void zeroIsNotSilenceAndALongLineOnlyRunsOutOfVolts() {
        for (double reading = 0; reading <= 1; reading += 0.05) {
            double amps = CurrentLoop.milliamps(reading);
            assertTrue(CurrentLoop.reads(amps));
            assertEquals(reading, CurrentLoop.fraction(amps), 1e-9);
            assertEquals(reading, Impulses.fraction(Impulses.closedTicks(reading)), 0.5 / (0.6 * Impulses.CYCLE) + 1e-9);
        }
        assertTrue(CurrentLoop.reads(CurrentLoop.milliamps(-3)) && CurrentLoop.reads(CurrentLoop.milliamps(7)), "off the scale is still a sound line");
        assertFalse(CurrentLoop.reads(0));
        assertFalse(CurrentLoop.reads(CurrentLoop.BROKEN_ELEMENT_MA));
        assertFalse(CurrentLoop.reads(CurrentLoop.NOTHING_MA));
        // One instrument and a kilometre of wire: the current does not notice. Three instruments: the top of the scale is lost.
        double kilometre = 1000 * CurrentLoop.WIRE_OHMS;
        assertEquals(20, CurrentLoop.reaches(20, CurrentLoop.SUPPLY_VOLTS, CurrentLoop.SENDER_VOLTS, CurrentLoop.RECEIVER_OHMS + kilometre), 1e-9);
        double three = CurrentLoop.reaches(20, CurrentLoop.SUPPLY_VOLTS, CurrentLoop.SENDER_VOLTS, 3 * CurrentLoop.RECEIVER_OHMS);
        assertTrue(three < 20 && three > 12, "three in one loop reach " + three);
        assertEquals(8, CurrentLoop.reaches(8, CurrentLoop.SUPPLY_VOLTS, CurrentLoop.SENDER_VOLTS, 3 * CurrentLoop.RECEIVER_OHMS), 1e-9);

        assertTrue(Double.isNaN(Impulses.fraction(4)), "a counting pulse is not a duration");
        assertEquals(50, Impulses.rate(100, 40, 10), 1e-9);
        assertTrue(Impulses.rate(100, 40, 400) < 6, "no pulse for a while: the rate falls away");
    }
}
