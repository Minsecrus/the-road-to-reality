package com.trtr.measure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/** 仪器把真值变成读数（docs/022）：粗仪器两次读得不一样，对过零点的准，读不到不是 0。 */
class GaugeTest {
    /** 量两百次：{平均偏多少, 各次散开多少}。 */
    private static double[] errors(Gauge gauge, double zero, double truth, Random random) {
        double sum = 0, squares = 0;
        for (int i = 0; i < 200; i++) {
            double off = gauge.read(truth, zero, random.nextGaussian()).value() - truth;
            sum += off;
            squares += off * off;
        }
        return new double[] {sum / 200, Math.sqrt(squares / 200 - sum * sum / 40_000)};
    }

    @Test
    void crudeInstrumentsScatterAndOneReadingOfAKnownThingSetsTheZero() {
        Random random = new Random(7);
        Gauge crude = Gauges.PYROMETER.made(4, 2.5), fine = Gauges.PYROMETER.made(0.5, 2.5);
        double truth = 1231.7;
        assertTrue(errors(crude, 0, truth, random)[1] > 3 * errors(fine, 0, truth, random)[1], "the crude one never says the same thing twice");

        // Out by thirty degrees: repeating the reading does not show it, the ice point does.
        double zero = 30;
        assertTrue(errors(crude, zero, truth, random)[0] > 20);
        double ice = 273.15;
        zero -= crude.read(ice, zero, random.nextGaussian()).value() - ice;
        assertTrue(Math.abs(errors(crude, zero, truth, random)[0]) < 25 && Math.abs(zero) < 30, "better after the ice, still a crude one: " + zero);
        double fineZero = 4;
        fineZero -= fine.read(ice, fineZero, 0.3).value() - ice;
        assertEquals(0, errors(fine, fineZero, truth, random)[0], 2.5);
    }

    @Test
    void nothingToReadIsNotZeroAndThePointerStopsAtTheEnds() {
        for (Quantity quantity : Quantity.values()) {
            for (Gauge dial : Gauges.dials(quantity)) {
                assertTrue(Double.isNaN(dial.read(Double.NaN, 0, 0).value()) && dial.read(Double.NaN, 0, 0).missing(), quantity + " unread");
                assertEquals(Gauge.State.ABOVE, dial.read(dial.high() + dial.span(), 0, 0).state());
                assertEquals(dial.high(), dial.read(dial.high() + dial.span(), 0, 0).value());
                double middle = (dial.low() + dial.high()) / 2;
                assertEquals(middle, dial.read(middle, 0, 0).value(), dial.step(), quantity + " " + dial);
                assertNotEquals(0, Gauges.knob(dial));
            }
        }
        assertEquals("--", Gauge.write(Double.NaN, 1));
        assertEquals("1.20", Gauge.write(1.2, 0.01));
        assertEquals("1230", Gauge.write(1230, 5));
    }
}
