package com.trtr.compat.recipes;

/**
 * 条目在查看器里的排版，JEI 与 EMI 共用：左边输入格（每行三个），中间箭头，右边输出格（每行两个），
 * 下面是条件文字。只有整数运算，不碰客户端类。
 */
public final class EntryLayout {
    public static final int WIDTH = 170;
    public static final int SLOT = 18;
    public static final int INPUT_COLUMNS = 3;
    public static final int OUTPUT_COLUMNS = 2;
    public static final int ARROW_X = 64;
    public static final int ARROW_WIDTH = 24;
    public static final int ARROW_HEIGHT = 17;
    public static final int OUTPUT_X = 100;
    public static final int LINE_HEIGHT = 10;
    public static final int TEXT_GAP = 4;

    public static int rows(int inputs, int outputs) {
        int inputRows = (inputs + INPUT_COLUMNS - 1) / INPUT_COLUMNS;
        int outputRows = (outputs + OUTPUT_COLUMNS - 1) / OUTPUT_COLUMNS;
        return Math.max(inputRows, outputRows);
    }

    public static int rows(ProcessEntry entry) {
        return rows(entry.inputs().size(), entry.outputs().size());
    }

    public static int inputX(int index) {
        return index % INPUT_COLUMNS * SLOT;
    }

    public static int inputY(int index) {
        return index / INPUT_COLUMNS * SLOT;
    }

    public static int outputX(int index) {
        return OUTPUT_X + index % OUTPUT_COLUMNS * SLOT;
    }

    public static int outputY(int index) {
        return index / OUTPUT_COLUMNS * SLOT;
    }

    public static int arrowY(int rows) {
        return Math.max(0, (rows * SLOT - ARROW_HEIGHT) / 2);
    }

    /** 条件文字第一行的 y。没有格位的条目（反应）从顶上开始。 */
    public static int textY(int rows) {
        return rows == 0 ? 0 : rows * SLOT + TEXT_GAP;
    }

    public static int height(int rows, int lines) {
        return textY(rows) + lines * LINE_HEIGHT;
    }

    private EntryLayout() {}
}
