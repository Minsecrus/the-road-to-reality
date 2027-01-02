package com.trtr.process;

/**
 * 一块存储板记得住的数：四片静态存储器，每片 256 位（Intel 1101，1969）。四位十进制一位占四个触发器，一个数十六位，
 * 合起来 {@value #COUNT} 个，编号从 1 起。
 *
 * <p>触发器靠电撑着，断了电就忘，所以板上要有电池；磁芯存储器不怕停电，可是贵，也大。只存整数，存不下的停在最大的数上。
 */
public final class Registers {
    private static final int CHIPS = 4, CHIP_BITS = 256, WORD_BITS = 16;
    public static final int COUNT = CHIPS * CHIP_BITS / WORD_BITS;
    /** 四位十进制。 */
    public static final int MOST = 9999;

    private final int[] words = new int[COUNT];

    public int get(int index) {
        return index < 0 || index >= COUNT ? 0 : words[index];
    }

    public void set(int index, double value) {
        if (index >= 0 && index < COUNT && !Double.isNaN(value)) words[index] = (int) Math.clamp(Math.round(value), 0, MOST);
    }

    public void clear() {
        java.util.Arrays.fill(words, 0);
    }

    public boolean blank() {
        return java.util.Arrays.stream(words).allMatch(word -> word == 0);
    }

    public int[] words() {
        return words.clone();
    }

    public void restore(int[] saved) {
        clear();
        System.arraycopy(saved, 0, words, 0, Math.min(saved.length, COUNT));
    }

    /** 一步走完时顺手做的一件事。 */
    public enum Op {
        NONE, COUNT, CLEAR, STORE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public void apply(Op op, int index, double reading) {
        switch (op) {
            case COUNT -> set(index, get(index) + 1);
            case CLEAR -> set(index, 0);
            case STORE -> set(index, reading);
            default -> { }
        }
    }
}
