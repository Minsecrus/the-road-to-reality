package com.trtr.control.client;

import java.util.Locale;

import static com.trtr.control.ControlModule.plain;

import com.trtr.control.ControlPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

/**
 * 过程调节器的表盘：左边两分钟的趋势图（绿线是测得的值，黄线是开度），右边七只旋钮。
 * 设定值那条横线和测量线之间的距离就是偏差，调不好的时候这张图自己会说话。
 */
final class ControllerScreen extends ControlScreen {
    private static final int CHART_X = 8, CHART_Y = 40, CHART_W = 180, CHART_H = 120;
    /** 七只旋钮上下排满图的高度。 */
    private static final int KNOB = 17;

    ControllerScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable("block.trtr.process_controller"), pos, data);
    }

    @Override
    String layout() {
        return data.getBoolean("on") + "/" + data.getString("measure") + data.getInt("range");
    }

    @Override
    protected void init() {
        super.init();
        int x = left + CHART_X + CHART_W + 10;
        int y = top + CHART_Y;
        knob(x, y, "measure", press -> send(ControlPayloads.MEASURE, 0, 1));
        knob(x, y + KNOB, "range", press -> send(ControlPayloads.RANGE, 0, 1));
        knob(x, y + 2 * KNOB, "setpoint", press -> send(ControlPayloads.SETPOINT, 0, by()));
        knob(x, y + 3 * KNOB, "band", press -> send(ControlPayloads.BAND, 0, by()));
        knob(x, y + 4 * KNOB, "reset", press -> send(ControlPayloads.RESET, 0, by()));
        knob(x, y + 5 * KNOB, "cycle", press -> send(ControlPayloads.CYCLE, 0, by()));
        knob(x, y + 6 * KNOB, "action", press -> send(ControlPayloads.ACTION, 0, 1));
    }

    private void knob(int x, int y, String name, Button.OnPress press) {
        addRenderableWidget(Button.builder(Component.translatable("menu.trtr.control." + name), press).bounds(x, y, 94, 16)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("menu.trtr.control." + name + "_hint"))).build());
    }

    private String number(double value, int digits) {
        return String.format(Locale.ROOT, "%." + digits + "f", value);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int x = left + CHART_X, y = top + CHART_Y;
        double low = data.getDouble("low"), high = data.getDouble("high");
        double reading = data.getDouble("reading"), setpoint = data.getDouble("setpoint");
        String unit = data.getString("unit");
        int digits = data.getInt("digits");

        // 表头：读数、设定值、开度。
        g.drawString(font, Component.translatable("menu.trtr.control.reading",
                Double.isNaN(reading) ? "--" : number(reading, digits) + " " + unit), x, top + 22, ControlClient.INK, false);
        g.drawString(font, Component.translatable("menu.trtr.control.setpoint_is", number(setpoint, digits) + " " + unit),
                x + 92, top + 22, ControlClient.INK, false);
        g.drawString(font, Component.translatable("menu.trtr.control.output_is", (int) Math.round(100 * data.getDouble("output"))),
                x + CHART_W + 10, top + 22, data.getBoolean("contact") ? 0xFF2C7A3F : ControlClient.INK, false);
        g.drawString(font, Component.translatable("menu.trtr.control.contact_life", data.getInt("life")),
                x + CHART_W + 10, top + CHART_Y + CHART_H + 8, data.getInt("life") < 25 ? 0xFFB04A3A : 0xFF6A6355, false);

        // 趋势图。
        g.fill(x, y, x + CHART_W, y + CHART_H, ControlClient.DARK);
        for (int k = 1; k < 4; k++) g.fill(x + CHART_W * k / 4, y, x + CHART_W * k / 4 + 1, y + CHART_H, 0xFF23402E);
        for (int k = 1; k < 4; k++) g.fill(x, y + CHART_H * k / 4, x + CHART_W, y + CHART_H * k / 4 + 1, 0xFF23402E);
        int mark = y + CHART_H - 1 - (int) Math.round((CHART_H - 2) * Math.clamp((setpoint - low) / Math.max(1e-9, high - low), 0, 1));
        for (int px = x; px < x + CHART_W; px += 4) g.fill(px, mark, px + 2, mark + 1, 0xFFE0604A);
        plot(g, x, y, data.getByteArray("opening"), ControlClient.OPENING);
        plot(g, x, y, data.getByteArray("trend"), ControlClient.TRACE);
        g.drawString(font, plain(high), x + CHART_W - font.width(plain(high)) - 2, y + 2, 0xFF6E9C7E, false);
        g.drawString(font, plain(low), x + CHART_W - font.width(plain(low)) - 2, y + CHART_H - 10, 0xFF6E9C7E, false);
        g.drawString(font, Component.translatable("menu.trtr.control.two_minutes"), x + 2, y + CHART_H - 10, 0xFF6E9C7E, false);

        // 旋钮此刻的数，写在按钮右边。
        int px = left + CHART_X + CHART_W + 10 + 96, py = top + CHART_Y + 4;
        g.drawString(font, Component.translatable("quantity.trtr." + data.getString("measure")), px, py, ControlClient.INK, false);
        g.drawString(font, plain(low) + "–" + plain(high), px, py + KNOB, ControlClient.INK, false);
        g.drawString(font, number(setpoint, digits), px, py + 2 * KNOB, ControlClient.INK, false);
        g.drawString(font, number(data.getDouble("band"), 0) + "%", px, py + 3 * KNOB, ControlClient.INK, false);
        g.drawString(font, data.getDouble("reset") <= 0 ? "--" : number(data.getDouble("reset"), 0) + " s", px, py + 4 * KNOB, ControlClient.INK, false);
        g.drawString(font, data.getInt("cycle") + " s", px, py + 5 * KNOB, ControlClient.INK, false);
        g.drawString(font, Component.translatable(data.getBoolean("reverse") ? "menu.trtr.control.reverse" : "menu.trtr.control.direct"),
                px, py + 6 * KNOB, ControlClient.INK, false);

        // The first line of the report is what the head of the panel already says; the rest is the tuning and the faults.
        java.util.List<Component> lines = ControlPayloads.texts(data, minecraft.level.registryAccess());
        text(g, lines.subList(Math.min(1, lines.size()), lines.size()), left + 8, top + CHART_Y + CHART_H + 8, WIDTH - 16,
                top + HEIGHT - 6, ControlClient.INK);
    }

    /** 一条 0～100 的线画进图里；没读到的那几秒留白，不连成一条掉到底的线。 */
    private void plot(GuiGraphics g, int x, int y, byte[] values, int colour) {
        if (values.length < 2) return;
        for (int k = 1; k < values.length; k++) {
            if (values[k - 1] < 0 || values[k] < 0) continue;
            int x0 = x + (k - 1) * (CHART_W - 1) / (values.length - 1), x1 = x + k * (CHART_W - 1) / (values.length - 1);
            int y0 = y + CHART_H - 1 - (CHART_H - 2) * Math.clamp(values[k - 1], 0, 100) / 100;
            int y1 = y + CHART_H - 1 - (CHART_H - 2) * Math.clamp(values[k], 0, 100) / 100;
            ControlClient.line(g, x0, y0, x1, y1, colour);
        }
    }
}
