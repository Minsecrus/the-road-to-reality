package com.trtr.control.client;

import static com.trtr.scene.RecorderScene.*;

import java.util.List;

import com.trtr.control.ControlMenu;
import com.trtr.control.Panel;
import com.trtr.scene.PanelArt;
import com.trtr.scene.RecorderScene;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 长图记录仪的柜面：画面见 {@link RecorderScene}。 */
public final class RecorderScreen extends PanelScreen {
    private static final int PAPER = 101, COUNTER = 102;

    private final Glide needle = new Glide();

    public RecorderScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    boolean offered(ItemStack stack) {
        return stack.is(Items.PAPER);
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CompoundTag data = data();
        int paces = Math.max(1, data.getInt("paces"));
        RecorderScene.paint(canvas, new View(needle.to(fraction(read("reading")), t), data.getByteArray("trend"), (int) held(Panel.FEED, data.getInt("feed")),
                (int) held(Panel.PACE, data.getInt("pace_stop")), paces, Math.max(1, data.getInt("pace")), data.getBoolean("closed"), data.getBoolean("powered"),
                data.getBoolean("on"), data.getDouble("low"), data.getDouble("high")), t);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        CompoundTag data = data();
        Component span = ChartScreen.span(data.getByteArray("trend").length * data.getInt("pace"));
        fitted(graphics, span, CHART_X + 6, CHART_Y + CHART_H - 14, 90, 0, 0xFF6E7F62);
        fitted(graphics, data.contains("total") ? Component.literal(data.getString("total")) : number(read("reading")), SIDE + 4, COUNT_Y + 4, SIDE_W - 8, 1,
                data.contains("total") ? 0xFFF3EFE2 : GLOW);
        plates(graphics, 48, PLATE_Y, 154, PLATE_Y, 102, 104);
    }

    @Override
    protected List<Part> parts() {
        List<Component> lines = lines();
        return List.of(new Part(PAPER, CHART_X, CHART_Y, CHART_W + 32, CHART_H, say("paper")).noting(lines.toArray(Component[]::new)).taking(this::taken),
                part(Panel.TEAR, CHART_X, CHART_Y + CHART_H, CHART_W, 12, "tear"), part(Panel.FEED, SIDE - 2, FEED_Y - 1, SIDE_W + 4, 28, "feed"),
                part(Panel.PACE, SIDE - 2, PACE_Y - 1, SIDE_W + 4, 28, "pace"), new Part(COUNTER, SIDE, COUNT_Y, SIDE_W, 15, say("counter")).noting(say("counter_hint")),
                part(Panel.REWIND, SIDE + SIDE_W / 2 - 9, ZERO_Y - 1, 18, 18, "zero_total"), part(Panel.MEASURE, 48, PLATE_Y, 102, 17, "measure"),
                part(Panel.RANGE, 154, PLATE_Y, 104, 17, "range"), part(Panel.SWITCH, POWER_X - 2, PLATE_Y - 3, 28, 24, "power"));
    }

    @Override
    double turn(int what, double x, double y) {
        return what == Panel.FEED ? PanelArt.stopAt(SIDE, SIDE_W, 3, x) / 2.0
                : what == Panel.PACE ? (double) PanelArt.stopAt(SIDE, SIDE_W, stops(what), x) / Math.max(1, stops(what) - 1) : Double.NaN;
    }

    @Override
    int stops(int what) {
        return what == Panel.FEED ? 3 : what == Panel.PACE ? Math.max(2, data().getInt("paces")) : 0;
    }

    @Override
    boolean click(int what, int button) {
        if (what == Panel.SWITCH) send(what, 0, data().getBoolean("on") ? 0 : 1);
        else if (what < PAPER) send(what, 0, 1);
        return false;
    }
}
