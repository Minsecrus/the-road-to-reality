package com.trtr.control.client;

import com.trtr.control.ControlPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** 变送器、发讯器、执行机构的铭牌：几只旋钮，几行字。有几只旋钮由服务端说了算。 */
final class PlainScreen extends ControlScreen {
    private static final int KNOB = 18;

    PlainScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable(data.getString("title")), pos, data);
    }

    @Override
    String layout() {
        return String.valueOf(data.getList("knobs", 10).size());
    }

    @Override
    protected void init() {
        super.init();
        knobs(left + 8, top + 26, KNOB, 94);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        knobValues(g, left + 108, top + 31, KNOB);
        int y = top + 26 + KNOB * data.getList("knobs", 10).size() + 8;
        text(g, ControlPayloads.texts(data, minecraft.level.registryAccess()), left + 8, y, WIDTH - 16, top + HEIGHT - 6, ControlClient.INK);
    }
}
