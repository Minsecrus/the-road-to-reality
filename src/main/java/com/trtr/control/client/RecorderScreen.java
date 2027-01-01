package com.trtr.control.client;

import static com.trtr.control.ControlModule.plain;

import com.trtr.control.ControlPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/** 长图记录仪：左边是露在外面的那截纸，右边一列旋钮。 */
final class RecorderScreen extends ControlScreen {
    private static final int CHART_X = 8, CHART_Y = 26, CHART_W = 180, CHART_H = 120, KNOB = 20, BUTTON = 72;

    RecorderScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable("block.trtr.chart_recorder"), pos, data);
    }

    @Override
    String layout() {
        return String.valueOf(data.getBoolean("on"));
    }

    @Override
    protected void init() {
        super.init();
        knobs(left + CHART_X + CHART_W + 8, top + CHART_Y, KNOB, BUTTON);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = left + CHART_X, y = top + CHART_Y;
        byte[] trend = data.getByteArray("trend");
        ControlClient.grid(g, x, y, CHART_W, CHART_H, ChartScreen.PAPER, ChartScreen.RULE);
        ControlClient.plot(g, x, y, CHART_W, CHART_H, trend, ChartScreen.PEN);
        String high = plain(data.getDouble("high")) + " " + data.getString("unit"), low = plain(data.getDouble("low"));
        g.drawString(font, high, x + 2, y + 2, ChartScreen.PRINT, false);
        g.drawString(font, low, x + 2, y + CHART_H - 10, ChartScreen.PRINT, false);
        Component span = ChartScreen.span(trend.length * data.getInt("pace"));
        g.drawString(font, span, x + CHART_W - font.width(span) - 2, y + CHART_H - 10, ChartScreen.PRINT, false);
        knobValues(g, x + CHART_W + 8 + BUTTON + 3, y + 6, KNOB);
        text(g, ControlPayloads.texts(data, minecraft.level.registryAccess()), left + 8, y + CHART_H + 8, WIDTH - 16, top + HEIGHT - 6, ControlClient.INK);
    }
}
