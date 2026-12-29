package com.trtr.crafting;

/** Pure shape rules. Each bit represents a retained flint cell; chips must start at an exposed edge. */
public final class KnappingPattern {
    public static final int SIZE = 5;
    public static final int FULL = (1 << (SIZE * SIZE)) - 1;
    public static final int BLADE = mask("00100", "01110", "01110", "00100", "00100");

    private static int mask(String... rows) {
        int bits = 0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                if (rows[y].charAt(x) == '1') bits |= 1 << (y * SIZE + x);
            }
        }
        return bits;
    }

    public static boolean canChip(int mask, int cell) {
        if (cell < 0 || cell >= SIZE * SIZE || (mask & (1 << cell)) == 0) return false;
        int x = cell % SIZE;
        int y = cell / SIZE;
        return x == 0 || x == SIZE - 1 || y == 0 || y == SIZE - 1
                || (mask & (1 << (cell - 1))) == 0 || (mask & (1 << (cell + 1))) == 0
                || (mask & (1 << (cell - SIZE))) == 0 || (mask & (1 << (cell + SIZE))) == 0;
    }

    public static boolean ruined(int mask) { return (mask & BLADE) != BLADE; }

    // —— docs/020 打制界面扩展：更多形状。刃仍是默认形状，上面的常量与方法保持原样。 ——
    public static final int HAND_AXE = mask("00100", "01110", "11111", "11111", "01110");
    public static final int SPEAR_POINT = mask("00100", "01110", "11111", "01110", "00100");
    public static final int ARROWHEAD = mask("00000", "00100", "01110", "01010", "00000");
    public static final int SCRAPER = mask("00000", "01111", "11111", "11111", "00000");

    /** 目标形状里已经有格子被敲掉，这块燧石废了。 */
    public static boolean ruined(int mask, int target) { return (mask & target) != target; }

    /** 恰好敲成目标形状。 */
    public static boolean complete(int mask, int target) { return mask == target; }

    /** 敲掉的格数：边角料的多少。 */
    public static int offcuts(int target) { return SIZE * SIZE - Integer.bitCount(target & FULL); }

    /** 从整块燧石出发，只敲目标之外、且已经露出边缘的格子，能否敲出目标形状。 */
    public static boolean reachable(int target) {
        int mask = FULL;
        boolean progress = true;
        while (progress && mask != target) {
            progress = false;
            for (int cell = 0; cell < SIZE * SIZE; cell++) {
                if ((target & (1 << cell)) == 0 && canChip(mask, cell)) {
                    mask &= ~(1 << cell);
                    progress = true;
                }
            }
        }
        return mask == target;
    }
    private KnappingPattern() {}
}
