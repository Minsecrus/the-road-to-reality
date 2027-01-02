package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Head, length and bore decide what a pipe carries (docs/058); a network shares it out by resistance. */
class PipeFlowTest {
    private static final PipeFlow.Bore SMALL = new PipeFlow.Bore(0.05, 110), LARGE = new PipeFlow.Bore(0.08, 100);

    @Test
    void onePipeFollowsHeadLengthAndBore() {
        double near = PipeFlow.flow(1, SMALL.resistance(10)), far = PipeFlow.flow(1, SMALL.resistance(100)), high = PipeFlow.flow(4, SMALL.resistance(10));
        // 50 mm glazed pipe falling 1 in 10: 3.3 litres a second by any water engineer's table
        assertEquals(3.3, WaterScale.cubicMetresPerSecond(near) * 1000, 0.15);
        assertTrue(far < 0.35 * near && high > 2 * near && high < 2.3 * near, near + ", " + far + ", " + high);
        assertTrue(PipeFlow.flow(1, LARGE.resistance(10)) > 3 * near, "A wider pipe carries far more");
        assertEquals(1, PipeFlow.loss(near, SMALL.resistance(10)), 1e-9);
        double shut = PipeFlow.flow(1, SMALL.resistance(10) + SMALL.fitting(PipeFlow.valveDiameters(0.25))), open = PipeFlow.flow(1, SMALL.resistance(10) + SMALL.fitting(PipeFlow.valveDiameters(1)));
        assertTrue(shut < 0.35 * open && shut > 0.15 * open, "A quarter open lets about a quarter through: " + shut + ", " + open);
    }

    @Test
    void aForkSharesByResistanceAndNothingIsLost() {
        PipeFlow.Net net = new PipeFlow.Net();
        int tower = net.fixed(20), fork = net.joint(), low = net.fixed(5), lowFar = net.fixed(5), above = net.fixed(30);
        int trunk = net.pipe(tower, fork, SMALL.resistance(50), 0, false);
        int near = net.pipe(fork, low, SMALL.resistance(10), 0, true);
        int far = net.pipe(fork, lowFar, SMALL.resistance(200), 0, true);
        int uphill = net.pipe(fork, above, SMALL.resistance(1), 0, true);
        net.solve();
        assertEquals(net.flow(trunk), net.flow(near) + net.flow(far) + net.flow(uphill), 1e-3);
        assertTrue(net.flow(near) > 4 * net.flow(far) && net.flow(far) > 1, "The near tap robs the far one: " + net.flow(near) + ", " + net.flow(far));
        assertEquals(0, net.flow(uphill), 1e-3, "Nothing runs up to the tank above the tower, nor back out of it");
        assertTrue(net.head(fork) < 20 && net.head(fork) > 5);

        // A loop: two ways round carry more than one.
        PipeFlow.Net loop = new PipeFlow.Net();
        int a = loop.fixed(10), b = loop.joint(), c = loop.joint(), d = loop.fixed(0);
        int in = loop.pipe(a, b, SMALL.resistance(5), 0, false);
        loop.pipe(b, c, SMALL.resistance(60), 0, false);
        loop.pipe(b, c, SMALL.resistance(60), 0, false);
        loop.pipe(c, d, SMALL.resistance(5), 0, true);
        loop.solve();
        assertTrue(loop.flow(in) > 1.3 * PipeFlow.flow(10, SMALL.resistance(70)) && loop.flow(in) < 2 * PipeFlow.flow(10, SMALL.resistance(70)));
    }

    @Test
    void aPumpPushesWhatItsSpeedSaysAndSucksOnlySoHigh() {
        PipeFlow.Net net = new PipeFlow.Net();
        int well = net.fixed(0), delivery = net.joint(), tank = net.fixed(20), lower = net.fixed(12);
        int pump = net.pump(well, delivery, 100);
        int up = net.pipe(delivery, tank, SMALL.resistance(30), 0, true);
        int side = net.pipe(delivery, lower, SMALL.resistance(300), 0, true);
        net.solve();
        assertEquals(100, net.flow(pump), 1e-9);
        assertEquals(100, net.flow(up) + net.flow(side), 1e-3);
        assertTrue(net.head(delivery) > 12, "It presses until the water goes somewhere: " + net.head(delivery));

        double cold = PipeFlow.airHead(0) - PipeFlow.vapourHead(288), hot = PipeFlow.airHead(0) - PipeFlow.vapourHead(353), high = PipeFlow.airHead(200) - PipeFlow.vapourHead(288);
        assertEquals(1, PipeFlow.suction(cold - 7), 1e-9, "Seven blocks of suction go");
        assertEquals(0, PipeFlow.suction(cold - 11), 1e-9, "eleven never will");
        // Steam tables: 1.69 kPa at 14.85 °C, 47.1 kPa at 79.85 °C; standard atmosphere: 0.866 of an atmosphere at 1200 m, which is 200 blocks.
        assertEquals(1690 / 9810.0, PipeFlow.vapourHead(288), 0.01 * 1690 / 9810, "Cold water");
        assertEquals(47_100 / 9810.0, PipeFlow.vapourHead(353), 0.02 * 47_100 / 9810, "Hot water lifts less");
        assertEquals(0.866, PipeFlow.airHead(200) / PipeFlow.airHead(0), 0.005, "and thin air");
        assertTrue(hot < cold && high < cold);
    }
}
