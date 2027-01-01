package com.trtr.haulage;

/**
 * 界面右边那片背包格子摆在哪里。全是界面像素，不依赖 Minecraft：最小的窗口是 320×240，物品栏宽 176，
 * 剩下的宽度放不下九列就少放几列、多滚几行。上下各留出配方查看器搜索框的高度。
 *
 * @param left    界面左上角的横坐标
 * @param x       这片的左上角（含边框）
 * @param columns 0 表示摆不下，不画
 * @param visible 一次看得见几行
 */
public record PackLayout(int left, int x, int y, int width, int height, int columns, int rows, int visible) {
    public static final int CELL = 18, PAD = 7, TITLE = 17, BAR = 8;
    private static final int GAP = 2, EDGE = 2, SEARCH = 24, WIDEST = 9;
    /** 窗口再窄也不少于两列，再矮也不少于四行。 */
    private static final int NARROWEST = 2, LOWEST = 4;

    /** 格子区连滚动条多宽。 */
    public static int gridWidth(int columns, boolean scrolls) {
        return columns * CELL + (scrolls ? BAR : 0);
    }

    public static int rows(int slots, int columns) {
        return (slots + columns - 1) / columns;
    }

    /** 高度够一次看见几行。 */
    public static int visible(int rows, int screenHeight) {
        return Math.min(rows, Math.max(LOWEST, (screenHeight - 2 * SEARCH - TITLE - PAD) / CELL));
    }

    /**
     * @param fixedLeft 界面的位置已经定了（配方书开着，或者界面不能挪），只用它右边剩下的；没定传 -1，界面往左让
     * @param reserve   右边给配方查看器留多宽。让一让就留得出的一定留。界面不能挪、两样放不下时，查看器优先，
     *                  除非窗口窄得查看器本来就没地方
     */
    public static PackLayout of(int screenWidth, int screenHeight, int imageWidth, int imageHeight, int slots, int fixedLeft, int reserve) {
        PackLayout roomy = place(screenWidth, screenHeight, imageWidth, imageHeight, slots, fixedLeft, reserve);
        boolean viewerFits = fixedLeft >= 0 && screenWidth - fixedLeft - imageWidth >= reserve;
        return roomy.columns >= 4 || viewerFits || reserve == 0 ? roomy
                : place(screenWidth, screenHeight, imageWidth, imageHeight, slots, fixedLeft, 0);
    }

    private static PackLayout place(int screenWidth, int screenHeight, int imageWidth, int imageHeight, int slots, int fixedLeft, int reserve) {
        int room = screenWidth - reserve - Math.max(fixedLeft, EDGE) - imageWidth - GAP - (reserve == 0 ? EDGE : 0) - 2 * PAD;
        for (int columns = WIDEST; columns >= NARROWEST; columns--) {
            int rows = rows(slots, columns), visible = visible(rows, screenHeight);
            int grid = gridWidth(columns, rows > visible);
            if (grid > room) continue;
            int width = grid + 2 * PAD, height = TITLE + visible * CELL + PAD;
            int whole = imageWidth + GAP + width;
            int left = fixedLeft >= 0 ? fixedLeft : Math.max(EDGE, Math.min((screenWidth - whole) / 2, screenWidth - reserve - whole));
            return new PackLayout(left, left + imageWidth + GAP, (screenHeight - Math.max(height, imageHeight)) / 2, width, height, columns, rows, visible);
        }
        return new PackLayout(fixedLeft >= 0 ? fixedLeft : (screenWidth - imageWidth) / 2, 0, 0, 0, 0, 0, 0, 0);
    }
}
