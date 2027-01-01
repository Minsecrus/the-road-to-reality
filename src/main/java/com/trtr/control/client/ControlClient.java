package com.trtr.control.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

/** 自动控制的客户端一侧：各种仪表的面板、程序卡的编辑界面、摊开的记录纸。只在客户端加载。 */
public final class ControlClient {
    static final int INK = 0xFF2E2A24, FACE = 0xFFC9C2B2, DARK = 0xFF14231A, TRACE = 0xFF7CF7A0, OPENING = 0xFFF2C14E;

    /** 服务端发来一台仪表的面板：开着同一台就换上新数，没开就打开。 */
    public static void panel(BlockPos pos, CompoundTag data) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof ControlScreen open && open.pos.equals(pos)) {
                open.update(data);
            } else if (data.getBoolean("opening")) {
                minecraft.setScreen(switch (data.getString("screen")) {
                    case "sequencer" -> new ProgramScreen(pos, data);
                    case "recorder" -> new RecorderScreen(pos, data);
                    case "plain" -> new PlainScreen(pos, data);
                    default -> new ControllerScreen(pos, data);
                });
            }
        });
    }

    /** 摊开一张撕下来的记录纸；other 是另一只手里那张，没有就是 null。 */
    public static void read(com.trtr.control.Chart chart, com.trtr.control.Chart other) {
        Minecraft.getInstance().setScreen(new ChartScreen(chart, other));
    }

    /** 一块记录纸：底色和四分格。 */
    static void grid(GuiGraphics g, int x, int y, int wide, int high, int paper, int rule) {
        g.fill(x, y, x + wide, y + high, paper);
        for (int k = 1; k < 4; k++) {
            g.fill(x + wide * k / 4, y, x + wide * k / 4 + 1, y + high, rule);
            g.fill(x, y + high * k / 4, x + wide, y + high * k / 4 + 1, rule);
        }
    }

    /** 一条 0～100 的线画进图里；没读到的那几点留白，不连成一条掉到底的线。 */
    static void plot(GuiGraphics g, int x, int y, int wide, int high, byte[] values, int colour) {
        for (int k = 1; k < values.length; k++) {
            if (values[k - 1] < 0 || values[k] < 0) continue;
            int x0 = x + (k - 1) * (wide - 1) / (values.length - 1), x1 = x + k * (wide - 1) / (values.length - 1);
            int y0 = y + high - 1 - (high - 2) * Math.clamp(values[k - 1], 0, 100) / 100;
            int y1 = y + high - 1 - (high - 2) * Math.clamp(values[k], 0, 100) / 100;
            line(g, x0, y0, x1, y1, colour);
        }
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
