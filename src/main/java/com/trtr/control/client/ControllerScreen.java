package com.trtr.control.client;

import static com.trtr.scene.ControllerScene.*;

import java.util.ArrayList;
import java.util.List;

import com.trtr.circuit.CircuitModule;
import com.trtr.control.ControlMenu;
import com.trtr.control.Panel;
import com.trtr.process.ControlRules;
import com.trtr.scene.ControllerScene;
import com.trtr.scene.PanelArt;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 过程调节器的柜面：画面见 {@link ControllerScene}。 */
public final class ControllerScreen extends PanelScreen {
    private static final int[] KNOBS = {Panel.BAND, Panel.RESET, Panel.CYCLE};
    /** 只给人看的部件：记录纸、开度表、继电器。 */
    private static final int PAPER = 101, OPENING = 102, RELAY = 103;

    private final Glide needle = new Glide(), valve = new Glide();

    public ControllerScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    boolean offered(ItemStack stack) {
        return stack.is(Items.PAPER) || stack.is(CircuitModule.RELAY.get()) && data().getInt("life") < 100;
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CompoundTag data = data();
        double[] knobs = {held(Panel.BAND, ControlRules.bandTurn(Math.max(1, data.getDouble("band")))), held(Panel.RESET, ControlRules.resetTurn(data.getDouble("reset"))),
                held(Panel.CYCLE, ControlRules.cycleTurn(Math.max(2, data.getInt("cycle"))))};
        ControllerScene.paint(canvas, new View(needle.to(fraction(read("reading")), t), setpoint(), valve.to(data.getDouble("output"), t), data.getByteArray("trend"),
                data.getByteArray("opening"), knobs, held(Panel.ACTION, data.getBoolean("reverse") ? 1 : 0) > .5, data.getBoolean("contact"), 1 - data.getInt("life") / 100.0,
                data.getBoolean("by_wire"), data.getBoolean("powered"), data.getBoolean("on"), data.getDouble("low"), data.getDouble("high")), t);
    }

    private double setpoint() {
        return held(Panel.SETPOINT, fraction(data().getDouble("setpoint")));
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        CompoundTag data = data();
        double low = data.getDouble("low"), high = data.getDouble("high");
        fitted(graphics, number(read("reading")), SIDE + 6, READ_Y + 4, 50, 0, GLOW);
        fitted(graphics, number(low + (high - low) * setpoint()), SIDE + 60, READ_Y + 4, 50, 1, RED);
        double band = ControlRules.band(held(Panel.BAND, ControlRules.bandTurn(Math.max(1, data.getDouble("band"))))), reset = data.getDouble("reset");
        String[] values = {Math.round(band) + "%", reset <= 0 ? "--" : Math.round(reset) + " s", data.getInt("cycle") + " s"};
        for (int k = 0; k < 3; k++) fitted(graphics, Component.literal(values[k]), KNOB_X[k] - 18, KNOB_Y + 18, 36, .5, 0xFFF3EFE2);
        plates(graphics, SIDE, QUANTITY_Y, SIDE, RANGE_Y, SIDE_W, SIDE_W);
    }

    @Override
    protected List<Part> parts() {
        CompoundTag data = data();
        List<Part> parts = new ArrayList<>();
        List<Component> lines = lines();
        parts.add(new Part(PAPER, CHART_X, CHART_Y, CHART_W, CHART_H, say("paper")).noting(say("paper_hint")).taking(this::taken));
        parts.add(part(Panel.TEAR, CHART_X, TEAR_Y, CHART_W, 12, "tear"));
        parts.add(part(Panel.SETPOINT, RULE_X, CHART_Y, RULE_W + 9, CHART_H, "setpoint"));
        parts.add(new Part(OPENING, SIDE, OUTPUT_Y, SIDE_W, 24, say("opening")).noting(lines.toArray(Component[]::new)));
        String[] names = {"band", "reset", "cycle"};
        for (int k = 0; k < 3; k++) parts.add(part(KNOBS[k], KNOB_X[k] - 18, KNOB_Y - 18, 36, 46, names[k]));
        parts.add(part(Panel.MEASURE, SIDE, QUANTITY_Y, SIDE_W, 17, "measure"));
        parts.add(part(Panel.RANGE, SIDE, RANGE_Y, SIDE_W, 17, "range"));
        parts.add(part(Panel.SWITCH, POWER_X - 2, LOW_Y, 27, 26, "power"));
        parts.add(new Part(RELAY, RELAY_X, LOW_Y, 58, 24, say("relay", data.getInt("life"))).noting(say(data.getBoolean("by_wire") ? "relay_rests" : "relay_hint")).taking(this::taken));
        parts.add(new Part(Panel.ACTION, SENSE_X, LOW_Y - 1, 54, 27, say("action")).noting(say(data.getBoolean("reverse") ? "reverse_hint" : "direct_hint")));
        return parts;
    }

    @Override
    double turn(int what, double x, double y) {
        return switch (what) {
            case Panel.SETPOINT -> PanelArt.ruleAt(CHART_Y, CHART_H, y);
            case Panel.BAND -> knob(KNOB_X[0], KNOB_Y, x, y);
            case Panel.RESET -> knob(KNOB_X[1], KNOB_Y, x, y);
            case Panel.CYCLE -> knob(KNOB_X[2], KNOB_Y, x, y);
            case Panel.ACTION -> x < SENSE_X + 27 ? 0 : 1;
            default -> Double.NaN;
        };
    }

    @Override
    int stops(int what) {
        return what == Panel.ACTION ? 2 : 0;
    }

    @Override
    boolean click(int what, int button) {
        if (what == Panel.SWITCH) send(what, 0, data().getBoolean("on") ? 0 : 1);
        else if (what < PAPER) send(what, 0, 1);
        return false;
    }
}
