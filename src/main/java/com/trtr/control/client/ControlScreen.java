package com.trtr.control.client;

import java.util.List;

import com.trtr.control.ControlPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/** 一台仪表的面板：没有格子，服务端发来什么画什么，每秒要一次新的。 */
abstract class ControlScreen extends Screen {
    static final int WIDTH = 300, HEIGHT = 222;

    final BlockPos pos;
    CompoundTag data;
    int left, top;
    private int ticks;

    ControlScreen(Component title, BlockPos pos, CompoundTag data) {
        super(title);
        this.pos = pos;
        this.data = data;
    }

    void send(int what, int index, int value) {
        PacketDistributor.sendToServer(new ControlPayloads.Action(pos, what, index, value));
    }

    /** 按一下加一，按住 Shift 减一。 */
    static int by() {
        return hasShiftDown() ? -1 : 1;
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        addRenderableWidget(Button.builder(Component.translatable(data.getBoolean("on") ? "menu.trtr.control.on" : "menu.trtr.control.off"),
                press -> send(ControlPayloads.SWITCH, 0, data.getBoolean("on") ? 0 : 1)).bounds(left + WIDTH - 60, top + 4, 52, 14).build());
    }

    /** 摆了哪些按钮由它定：变了才重新摆。 */
    abstract String layout();

    void update(CompoundTag data) {
        String before = layout();
        this.data = data;
        if (!layout().equals(before)) rebuildWidgets();
    }

    @Override
    public void tick() {
        if (++ticks % 20 == 0) send(ControlPayloads.REFRESH, 0, 0);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 几段话折行往下写，返回写到哪里。 */
    int text(GuiGraphics g, List<Component> lines, int x, int y, int wide, int bottom, int colour) {
        for (Component line : lines) {
            for (FormattedCharSequence row : font.split(line, wide)) {
                if (y + 9 > bottom) return y;
                g.drawString(font, row, x, y, colour, false);
                y += 10;
            }
        }
        return y;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        ControlClient.frame(g, left, top, WIDTH, HEIGHT);
        g.drawString(font, title, left + 8, top + 7, ControlClient.INK, false);
        if (!data.getBoolean("powered")) {
            g.drawString(font, Component.translatable("menu.trtr.control.no_power"), left + 120, top + 7, 0xFFB04A3A, false);
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (super.keyPressed(key, scan, modifiers)) return true;
        if (getFocused() == null && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return false;
    }
}
