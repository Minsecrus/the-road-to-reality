package com.trtr.circuit.client;

import java.util.List;

import com.trtr.circuit.Board;
import com.trtr.circuit.CircuitPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** 一台机器的面板：没有格子，服务端发来什么画什么，每秒要一次新的。 */
abstract class MachineScreen extends Screen {
    static final int WIDTH = 320, HEIGHT = 226;

    final BlockPos pos;
    CompoundTag data;
    int left, top;
    BoardView view;
    ItemStack board = ItemStack.EMPTY;
    private int ticks;

    MachineScreen(Component title, BlockPos pos, CompoundTag data) {
        super(title);
        this.pos = pos;
        this.data = data;
    }

    void send(int what, int index, float value, String text) {
        PacketDistributor.sendToServer(new CircuitPayloads.Action(pos, what, index, value, text));
    }

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        read();
    }

    /** 服务端发来了新的数。 */
    void update(CompoundTag data) {
        this.data = data;
        read();
    }

    private void read() {
        board = ItemStack.parseOptional(minecraft.level.registryAccess(), data.getCompound("board"));
        Board it = board.isEmpty() ? null : Board.of(board);
        view = it == null ? null : new BoardView(it, left + 7, top + 18);
    }

    @Override
    public void tick() {
        if (++ticks % 20 == 0) send(CircuitPayloads.REFRESH, 0, 0, "");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** 几段话折行往下写，返回写到哪里。 */
    int text(GuiGraphics g, List<Component> lines, int x, int y, int width, int bottom, int color) {
        for (Component line : lines) {
            for (FormattedCharSequence row : font.split(line, width)) {
                if (y + 9 > bottom) return y;
                g.drawString(font, row, x, y, color, false);
                y += 10;
            }
        }
        return y;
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
