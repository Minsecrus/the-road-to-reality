package com.trtr.process;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.trtr.process.Manipulator.Grip;
import com.trtr.process.Manipulator.Pose;
import org.junit.jupiter.api.Test;

/** 数控的尺寸怎么跑、怎么补，寄存器存得下什么，机械手走哪条路、提得动多重。 */
class NumericTest {
    @Test
    void everyPieceIsOutByAsMuchAsTheToolIs() {
        Numeric axis = new Numeric();
        axis.lost(0.8);
        axis.toolChanged(0, 1);
        assertTrue(axis.crashes(), "Nobody has homed it: it would run into the work");
        axis.home(0.5);
        assertFalse(axis.crashes());
        double out = axis.spare(0, false, 0);
        assertTrue(out > 100, "A tool set by hand is a tenth of a millimetre or more out, piece after piece: " + out);
        axis.dial(-out);
        assertEquals(0, axis.spare(0, false, 0), 2.5, "Measured once and dialled back, it is on size");

        axis.touch(MachineTools.Measuring.MICROMETER, 0, 1);
        double fresh = axis.spare(0, false, 0), blunt = axis.spare(1, false, 0);
        assertTrue(Math.abs(fresh) < 20 && Math.abs(blunt - fresh - 2 * 300 * Math.tan(Math.toRadians(6))) < 1e-9, "A worn edge draws back and leaves more on: " + fresh + ", then " + blunt);
        for (int second = 0; second < Wear.EDGE_SECONDS; second++) axis.second();
        assertEquals(fresh, axis.spare(1, true, 0), 1, "With a register counting the seconds a hard tool's wear is made good");
        assertEquals(fresh - 0.9 * (blunt - fresh), axis.spare(0.1, true, 0), 1, "but it only guesses: on a tool that wears otherwise the size runs the other way");

        java.util.Random random = new java.util.Random(7);
        long lots = java.util.stream.IntStream.range(0, 500).mapToDouble(piece -> Numeric.lot(axis.spare(0, false, random.nextGaussian()))).distinct().count();
        assertTrue(lots <= 4, "Five hundred alike pieces lie in a few piles, not in five hundred: " + lots);

        assertEquals(60, axis.screw(60), 1e-9);
        axis.survey(60, 0);
        assertTrue(axis.screw(60) < 10 && axis.screw(90) > 25, "A surveyed screw is allowed for, until it has worn since");
        axis.lost(0.1);
        assertFalse(axis.surveyed(), "All of that lives in the memory and goes with it");
        assertTrue(Numeric.misreads(50) < 1e-4 && Numeric.misreads((int) Numeric.TAPE_LIFE) > 0.3, "A tape is good for some hundreds of passes");

        Registers words = new Registers();
        for (int k = 0; k < 3; k++) words.apply(Registers.Op.COUNT, 5, 0);
        words.apply(Registers.Op.STORE, 6, 1350.6);
        words.apply(Registers.Op.STORE, 7, 1e6);
        assertTrue(words.get(5) == 3 && words.get(6) == 1351 && words.get(7) == Registers.MOST && Registers.COUNT == 64, "Whole numbers, four digits, sixty-four of them");
    }

    @Test
    void theArmDrawsInSwingsAndReachesOut() {
        Pose chest = Manipulator.to(0, -0.25, -2), lathe = Manipulator.to(-1.5, -0.75, 0);
        assertTrue(Manipulator.reaches(chest) && Manipulator.reaches(lathe) && !Manipulator.reaches(Manipulator.to(3, 0, 0)));
        double empty = Manipulator.seconds(chest, lathe, 0), loaded = Manipulator.seconds(chest, lathe, 60);
        assertTrue(empty > 2 && empty < 5 && loaded > 1.5 * empty, "A few seconds a trip, longer with a heavy piece: " + empty + ", " + loaded);
        assertEquals(chest, Manipulator.along(chest, lathe, 0));
        Pose half = Manipulator.along(chest, lathe, 0.5), there = Manipulator.along(chest, lathe, 1);
        assertTrue(half.length() == Manipulator.RETRACTED && half.pitch() == 0, "It swings drawn in and level: " + half);
        assertEquals(lathe.length(), there.length(), 1e-9);
        assertEquals(0, Math.IEEEremainder(there.yaw() - lathe.yaw(), 2 * Math.PI), 1e-9);
        double swept = 0;
        for (int k = 1; k <= 100; k++) swept += Math.abs(Math.IEEEremainder(Manipulator.along(chest, lathe, k / 100.0).yaw() - Manipulator.along(chest, lathe, (k - 1) / 100.0).yaw(), 2 * Math.PI));
        assertEquals(Math.PI / 2, swept, 1e-6, "the short way round");
        assertTrue(Grip.JAWS.kg > 25 && Grip.JAWS.kg < 40 && Grip.SUCTION.kg > 20 && Grip.SUCTION.kg < 35 && Grip.MAGNET.kg > 40 && Grip.MAGNET.kg < 80, Grip.JAWS.kg + " " + Grip.SUCTION.kg + " " + Grip.MAGNET.kg);
    }
}
