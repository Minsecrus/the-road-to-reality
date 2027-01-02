package com.trtr.scene;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.List;
import java.util.Random;

import com.trtr.crafting.MoldClay;
import com.trtr.crafting.MoldStroke;
import org.junit.jupiter.api.Test;

/** 刻范（docs/056）：每种形状照着轮廓都刮得成，补回去的泥不多不少，一笔送到服务端、存下再读都还是那一笔。 */
class MoldClayTest {
    private static final List<String> SHAPES = List.of("ingot", "pickaxe", "axe", "shovel", "hoe", "knife", "sword", "plate");
    private static final BitSet EMPTIED = new BitSet();

    static {
        EMPTIED.set(0, MoldClay.WIDTH * MoldClay.HEIGHT);
    }

    /** 大方地刮：一下最多带掉线外几格，过后再补。 */
    static final int GENEROUS = 4;

    /**
     * 一排排横着走：刮的时候刀口碰到的线外、补的时候泥团碰到的线里，不超过 misses 格的地方才下手。
     * upTo 是走到泥面多宽的地方停手。
     */
    static void sweep(MoldClay clay, BitSet outline, double upTo, boolean fill, int misses) {
        for (double y = 0.5; y < MoldClay.HEIGHT; y++) {
            double from = -1;
            for (double x = 0; x <= MoldClay.WIDTH + 0.5; x += 0.5) {
                boolean fits = x <= MoldClay.WIDTH * upTo && wrong(outline, x, y, fill) <= misses;
                if (fits && from < 0) from = x;
                if (!fits && from >= 0) {
                    clay.stroke(path(from, y, x - 0.5, y), fill);
                    from = -1;
                }
            }
        }
    }

    private static int wrong(BitSet outline, double x, double y, boolean fill) {
        MoldClay one = new MoldClay(fill ? EMPTIED : new BitSet());
        BitSet before = one.dug();
        one.stroke(path(x, y), fill);
        BitSet touched = one.dug();
        touched.xor(before);
        if (fill) touched.and(outline); else touched.andNot(outline);
        return touched.cardinality();
    }

    private static byte[] path(double... points) {
        MoldStroke stroke = new MoldStroke(64);
        for (int i = 0; i < points.length; i += 2) { // not a JUnit check: SceneSheets draws with this and runs on the JDK alone
            if (!stroke.move(points[i], points[i + 1], (a, b, c, d) -> {})) throw new IllegalStateException("the stroke is full");
        }
        return stroke.bytes();
    }

    @Test
    void clayIsScrapedPatchedJudgedAndReadBack() {
        int area = MoldClay.WIDTH * MoldClay.HEIGHT;
        for (String shape : SHAPES) {
            BitSet outline = MoldArt.outline(shape);
            assertTrue(outline.cardinality() > area / 12 && outline.cardinality() < area * 3 / 4, shape + " is drawn on the slab: " + outline.cardinality());
            MoldClay clay = new MoldClay();
            sweep(clay, outline, 0.5, false, GENEROUS);
            assertFalse(clay.fit(outline).good(), shape + " is not done halfway");
            assertFalse(clay.copy().press(outline), "A scratched slab must be smoothed first");
            sweep(clay, outline, 1, false, GENEROUS);
            clay.stroke(path(2, 2, 78, 2, 78, 38, 2, 38), false); // and a slip right round the slab
            assertTrue(clay.fit(outline).inside() >= MoldClay.ENOUGH && !clay.fit(outline).good(), shape + " is spoiled by the clay lost past the line: " + clay.fit(outline));
            int heap = clay.heap();
            sweep(clay, outline, 1, true, 0);
            assertTrue(clay.fit(outline).good(), shape + " is mended with the clay that came out: " + clay.fit(outline));
            assertTrue(clay.heap() < heap && clay.heap() == clay.dug().cardinality(), "What goes back comes off the heap");
            assertEquals(clay, new MoldClay(BitSet.valueOf(clay.dug().toLongArray())), "A half made mould reads back as it was");

            // patching never brings back more than was taken out
            for (double y = 0; y <= MoldClay.HEIGHT; y += 2) clay.stroke(path(0, y, MoldClay.WIDTH, y), true);
            assertTrue(clay.untouched() && clay.heap() == 0, "All of the clay goes back and the heap is gone");
            assertTrue(clay.press(outline) && clay.fit(outline).good() && clay.heap() == outline.cardinality(), "A pattern presses its own outline");
        }

        // the client draws while the mouse moves, the server replays the bytes: the same clay, whatever the path
        Random random = new Random(56);
        for (int round = 0; round < 40; round++) {
            boolean fill = round % 4 == 3;
            MoldClay drawn = new MoldClay(MoldArt.outline(SHAPES.get(round % SHAPES.size()))), replayed = drawn.copy();
            MoldStroke stroke = new MoldStroke(64);
            double x = random.nextDouble(-20, 100), y = random.nextDouble(-20, 60), reach = round % 2 == 0 ? 3 : 60;
            int moves = 0;
            while (stroke.move(x, y, (a, b, c, d) -> drawn.leg(a, b, c, d, fill))) {
                moves++;
                x += random.nextDouble(-reach, reach);
                y += random.nextDouble(-reach, reach);
            }
            assertTrue(moves > 15 && stroke.bytes().length <= 64, "The path is packed: " + moves);
            replayed.stroke(stroke.bytes(), fill);
            assertEquals(drawn, replayed, "Replayed stroke " + round);
        }
        byte[] forged = new byte[2048];
        random.nextBytes(forged);
        MoldClay clay = new MoldClay();
        clay.stroke(forged, false);
        clay.stroke(new byte[] {7}, false);
        assertTrue(clay.heap() <= area, "Bytes from nowhere stay on the slab");
        BitSet wide = new BitSet();
        wide.set(0, 9000);
        assertEquals(area, new MoldClay(wide).heap(), "So does a saved mould from nowhere");
        assertArrayEquals(new byte[0], new MoldStroke(8).bytes());
    }
}
