package com.trtr.control.client;

import static com.trtr.scene.TimelineScene.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.control.ControlMenu;
import com.trtr.control.Panel;
import com.trtr.scene.SceneCanvas;
import com.trtr.scene.TimelineScene;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 事件记录仪：画面见 {@link TimelineScene}。滚轮往下卷；鼠标在哪一刻，下面就写离首发几秒。 */
public final class EventsScreen extends PanelScreen {
    private static final int ROW_ID = 200;

    private record Row(Component plate, TimelineScene.Lane lane, double after) {}

    private CompoundTag seen;
    private List<Row> rows = List.of();
    private double first = -1;
    private int skip;
    private double hover = -1;

    public EventsScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private void look() {
        CompoundTag data = data();
        if (seen == data) return;
        seen = data;
        long wrote = data.getLong("wrote_at"), began = data.getLong("first_at");
        List<Row> fresh = new ArrayList<>();
        int length = 300;
        for (Tag entry : data.getList("lanes", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            byte[] curve = each.getByteArray("curve");
            length = curve.length;
            List<Double> on = new ArrayList<>();
            for (long mark : each.getLongArray("marks")) {
                double at = length - 1 - (wrote - Math.abs(mark)) / 20.0;
                if (mark > 0 == (on.size() % 2 == 0)) on.add(at);
                else if (mark < 0) { // it was on when the record begins
                    on.add(0.0);
                    on.add(at);
                }
            }
            if (on.size() % 2 == 1) on.add(length - 1.0);
            Component plate = Component.Serializer.fromJson(each.getString("plate"), minecraft.level.registryAccess());
            fresh.add(new Row(plate == null ? Component.empty() : plate, new TimelineScene.Lane(curve, on.stream().mapToDouble(Double::doubleValue).toArray(), each.getBoolean("contact"), each.getInt("order")),
                    (each.getLong("since") - began) / 20.0));
        }
        rows = fresh;
        first = began < 0 ? -1 : length - 1 - (wrote - began) / 20.0;
        skip = Math.clamp(skip, 0, Math.max(0, rows.size() - ROWS));
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        look();
        CompoundTag data = data();
        TimelineScene.paint(canvas, new View(rows.stream().map(Row::lane).toList(), first, skip, data.getBoolean("triggered"), data.getBoolean("held"), data.getBoolean("powered"), hover), t);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        look();
        for (int k = 0; k < ROWS && k + skip < rows.size(); k++) {
            Row row = rows.get(k + skip);
            int y = TOP + k * ROW + 2;
            fitted(graphics, row.plate, NAME_X + 4, y, NAME_W - 6, 0, INK);
            if (row.lane.order() == 0) continue;
            fitted(graphics, Component.literal(row.lane.order() == 1 ? "1" : row.lane.order() + "  +" + String.format(Locale.ROOT, row.after < 10 ? "%.2f" : "%.0f", row.after)), ORDER_X + 2, y, ORDER_W - 6, 0,
                    row.lane.order() == 1 ? 0xFFB03428 : INK);
        }
        List<Component> lines = lines();
        Component foot = hover >= 0 && first >= 0 ? Component.literal(String.format(Locale.ROOT, "%+.0f s", hover - first)) : lines.isEmpty() ? Component.empty() : lines.getFirst();
        fitted(graphics, foot, NOTE_X + 3, FOOT_Y + 3, NOTE_W - 10, 0, first >= 0 ? RED : GLOW);
    }

    @Override
    protected List<Part> parts() {
        look();
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(Panel.SEEN, RESET_X - 10, RESET_Y - 8, 20, 16, say("reset_events")).noting(say("reset_events_hint")));
        for (int k = 0; k < ROWS && k + skip < rows.size(); k++) {
            Row row = rows.get(k + skip);
            Component note = row.lane.order() == 0 ? say("lane_quiet") : row.lane.order() == 1 ? say("lane_first", row.plate) : say("lane_later", String.format(Locale.ROOT, "%.2f", row.after));
            parts.add(new Part(ROW_ID + k, NAME_X, TOP + k * ROW, ORDER_X + ORDER_W - NAME_X, ROW, row.plate).noting(note));
        }
        return parts;
    }

    @Override
    protected void mouseAt(double x, double y) {
        double now = x >= LANE_X && x < LANE_X + LANE_W && y >= TOP && y < TOP + ROWS * ROW && !rows.isEmpty() ? TimelineScene.point(x, rows.getFirst().lane.curve().length) : -1;
        if (now == hover) return;
        hover = now;
        repaint();
    }

    @Override
    double turn(int what, double x, double y) {
        return Double.NaN;
    }

    @Override
    boolean click(int what, int button) {
        if (what == Panel.SEEN) send(what, 0, 1);
        return false;
    }

    @Override
    protected boolean wheel(Part part, double amount) {
        int next = Math.clamp(skip - (int) Math.signum(amount), 0, Math.max(0, rows.size() - ROWS));
        if (next == skip) return false;
        skip = next;
        repaint();
        return true;
    }
}
