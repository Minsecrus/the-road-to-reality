package com.trtr.circuit.client;

import com.trtr.TRTR;
import com.trtr.circuit.CircuitModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 电路的客户端一侧：电工台、机器面板、示波器的界面。只在客户端加载。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class CircuitClient {
    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(CircuitModule.BENCH_MENU.get(), BenchScreen::new);
    }

    /** 服务端发来一台机器的面板：开着同一台就换上新数，没开就打开。 */
    public static void panel(BlockPos pos, CompoundTag data) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.screen instanceof MachineScreen open && open.pos.equals(pos)) {
                open.update(data);
            } else if (data.getBoolean("opening")) {
                minecraft.setScreen(data.getBoolean("scope") ? new ScopeScreen(pos, data) : new PanelScreen(pos, data));
            }
        });
    }

    // ---- shared drawing

    static final int INK = 0xFF2E2A24, FACE = 0xFFC9C2B2;

    static void frame(GuiGraphics g, int x, int y, int width, int height) {
        g.fill(x, y, x + width, y + height, 0xFF1E1B17);
        g.fill(x + 1, y + 1, x + width - 1, y + height - 1, 0xFFE9E3D6);
        g.fill(x + 2, y + 2, x + width - 1, y + height - 1, 0xFF8C8474);
        g.fill(x + 2, y + 2, x + width - 2, y + height - 2, FACE);
    }

    static void slot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF5E574A);
        g.fill(x, y, x + 17, y + 17, 0xFFF1ECE0);
        g.fill(x, y, x + 16, y + 16, 0xFF9F9786);
    }

    /** 一张小图：黑底绿线，values 从左到右 0～1。 */
    static void graph(GuiGraphics g, int x, int y, int width, int height, float[] values) {
        g.fill(x, y, x + width, y + height, 0xFF14231A);
        for (int k = 1; k < 4; k++) g.fill(x + width * k / 4, y, x + width * k / 4 + 1, y + height, 0xFF23402E);
        for (int k = 1; k < 3; k++) g.fill(x, y + height * k / 3, x + width, y + height * k / 3 + 1, 0xFF23402E);
        for (int k = 1; k < values.length; k++) {
            BoardView.line(g, x + (k - 1F) * (width - 1) / (values.length - 1), y + height - 2 - values[k - 1] * (height - 4),
                    x + (float) k * (width - 1) / (values.length - 1), y + height - 2 - values[k] * (height - 4), 1, 0xFF7CF7A0);
        }
    }

    private CircuitClient() {}
}
