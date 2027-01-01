package com.trtr.control.client;

import static com.trtr.control.ControlModule.plain;

import java.util.Locale;

import com.trtr.control.Chart;
import com.trtr.measure.Stamps;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 摊开的记录纸。两张叠着看时，后面那张的笔迹透过来是淡红的；刻度、快慢不一样的两张也叠得起来，只是对不齐，
 * 各自的刻度写在两边，和真拿两张纸对着亮处看一样。
 */
final class ChartScreen extends Screen {
    static final int PAPER = 0xFFF2EBD6, RULE = 0xFFC9D8C0, PRINT = 0xFF6E7F62, PEN = 0xFF2B3F8C, OPENING = 0xFFC08A2A, BEHIND = 0xFFD77A6A, SETPOINT = 0xFFB04A3A;
    private static final int WIDE = 380, HIGH = 170;

    private final Chart chart, other;

    ChartScreen(Chart chart, Chart other) {
        super(Component.translatable("item.trtr.chart_strip"));
        this.chart = chart;
        this.other = other;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    static Component span(int seconds) {
        return seconds < 3600 ? Component.translatable("menu.trtr.chart.minutes", plain(Math.round(seconds / 6.0) / 10.0))
                : Component.translatable("menu.trtr.chart.hours", plain(Math.round(seconds / 360.0) / 10.0));
    }

    private static Component scale(Chart chart) {
        return Component.translatable("quantity.trtr." + chart.quantity().name().toLowerCase(Locale.ROOT))
                .append(" " + plain(chart.low()) + "–" + plain(chart.high()) + " " + chart.quantity().unit);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        int wide = Math.min(WIDE, width - 20), x = (width - wide) / 2, y = (height - HIGH) / 2;
        g.fill(x - 4, y - 16, x + wide + 4, y + HIGH + (other == null ? 16 : 28), PAPER);
        ControlClient.grid(g, x, y, wide, HIGH, PAPER, RULE);
        if (other != null) ControlClient.plot(g, x, y, wide, HIGH, Chart.points(other.pen()), BEHIND);
        if (!Double.isNaN(chart.setpoint())) {
            int mark = y + HIGH - 1 - (int) Math.round((HIGH - 2) * Math.clamp((chart.setpoint() - chart.low()) / Math.max(1e-9, chart.high() - chart.low()), 0, 1));
            for (int px = x; px < x + wide; px += 6) g.fill(px, mark, px + 3, mark + 1, SETPOINT);
        }
        ControlClient.plot(g, x, y, wide, HIGH, Chart.points(chart.second()), OPENING);
        ControlClient.plot(g, x, y, wide, HIGH, Chart.points(chart.pen()), PEN);
        g.drawString(font, scale(chart), x, y - 12, PEN, false);
        Component span = span(chart.seconds());
        g.drawString(font, span, x + wide - font.width(span), y - 12, PRINT, false);
        g.drawString(font, Stamps.text(chart.stamp()), x, y + HIGH + 4, PRINT, false);
        if (other != null) {
            g.drawString(font, Component.empty().append(scale(other)).append(" · ").append(span(other.seconds())).append(" · ").append(Stamps.text(other.stamp())),
                    x, y + HIGH + 16, BEHIND, false);
        }
    }
}
