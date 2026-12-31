package com.trtr.control.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/** 自动控制的客户端一侧：调节器的表盘和程序卡的编辑界面。只在客户端加载。 */
public final class ControlClient {
    static final int INK = 0xFF2E2A24, FACE = 0xFFC9C2B2, DARK = 0xFF14231A, TRACE = 0xFF7CF7A0, OPENING = 0xFFF2C14E;

    /** 服务端发来一台仪表的面板：开着同一台就换上新数，没开就打开。 */
    public static void panel(BlockPos pos, CompoundTag data) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof ControlScreen open && open.pos.equals(pos)) {
                open.update(data);
            } else if (data.getBoolean("opening")) {
                minecraft.setScreen(data.getString("screen").equals("sequencer") ? new ProgramScreen(pos, data) : new ControllerScreen(pos, data));
            }
        });
    }

    static void frame(GuiGraphics g, int x, int y, int width, int height) {
        g.fill(x, y, x + width, y + height, 0xFF1E1B17);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFFE9E3D6);
        g.fill(x + 2, y + 2, x + width - 1, y + height - 1, 0xFF8C8474);
        g.fill(x + 2, y + 2, x + width - 2, y + height - 2, FACE);
    }

    /** 一条线。 */
    static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int colour) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int k = 0; k <= steps; k++) {
            int x = x0 + (x1 - x0) * k / Math.max(1, steps);
            int y = y0 + (y1 - y0) * k / Math.max(1, steps);
            g.fill(x, y, x + 1, y + 1, colour);
        }
    }

    private ControlClient() {}
}
