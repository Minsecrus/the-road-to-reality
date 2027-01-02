package com.trtr.control.client;

import static com.trtr.scene.LoadSwitchScene.*;

import java.util.List;
import java.util.Locale;

import com.trtr.control.ControlMenu;
import com.trtr.control.Panel;
import com.trtr.process.LoadShedding;
import com.trtr.scene.LoadSwitchScene;
import com.trtr.scene.MeterScene;
import com.trtr.scene.PanelArt;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 减载开关的面板：画面见 {@link LoadSwitchScene}。红绿两只针抓着离得近的那只拖。 */
public final class LoadSwitchScreen extends PanelScreen {
    private static final int LAMP = 101, READ = 102;

    private final Glide needle = new Glide();
    private boolean low;

    public LoadSwitchScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private double pointer(boolean low) {
        return low ? held(Panel.LOW, data().getDouble("drop")) : held(Panel.HIGH, data().getDouble("pick"));
    }

    private double turn() {
        return held(Panel.CYCLE, LoadShedding.waitTurn(Math.max(1, data().getInt("wait"))));
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CompoundTag data = data();
        LoadSwitchScene.paint(canvas, new View(needle.to(read("needle"), t), pointer(true), pointer(false), data.getDouble("low"), data.getDouble("high"), turn(), (int) held(Panel.ACTION, data.getInt("lever")),
                data.getBoolean("closed"), data.getInt("good") / (double) Math.max(1, data.getInt("wait")), data.contains("needle")), t);
    }

    private String value(double fraction) {
        CompoundTag data = data();
        double value = data.getDouble("low") + (data.getDouble("high") - data.getDouble("low")) * fraction;
        return String.format(Locale.ROOT, data.getBoolean("alternating") ? "%.2f" : "%.0f", value);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        CompoundTag data = data();
        fitted(graphics, say("grade." + (data.getString("grade").isEmpty() ? "own" : data.getString("grade"))), LAMP_X + 16, GRADE_Y + 5, SIDE + SIDE_W - LAMP_X - 20, .5, INK);
        fitted(graphics, Component.literal(data.contains("needle") ? value(data.getDouble("needle")) : "--"), SIDE + 6, READ_Y + 4, 34, 0, GLOW);
        fitted(graphics, Component.literal(value(pointer(true)) + " / " + value(pointer(false)) + (data.getBoolean("alternating") ? " Hz" : " V")), SIDE + 42, READ_Y + 4, SIDE_W - 48, 1, RED);
        int seconds = LoadShedding.wait(turn()), left = data.getInt("wait") - data.getInt("good");
        fitted(graphics, Component.literal(data.getInt("good") > 0 ? left + " s" : seconds < 120 ? seconds + " s" : String.format(Locale.ROOT, "%.1f min", seconds / 60.0)), KNOB_X - 22, KNOB_Y + 19, 44, .5, 0xFFF3EFE2);
    }

    @Override
    protected List<Part> parts() {
        return List.of(new Part(Panel.LOW, 18, 12, 184, 126, say("thresholds")).noting(say("thresholds_hint")),
                new Part(LAMP, LAMP_X - 8, LAMP_Y - 8, 17, 17, title).noting(lines().toArray(Component[]::new)),
                new Part(Panel.RANGE, LAMP_X + 12, GRADE_Y, SIDE + SIDE_W - LAMP_X - 12, 17, say("grade")).noting(say("grade_hint." + (data().getString("grade").isEmpty() ? "own" : data().getString("grade")))),
                new Part(READ, SIDE, READ_Y, SIDE_W, 15, say("reads")).noting(lines().toArray(Component[]::new)),
                new Part(Panel.CYCLE, KNOB_X - 22, KNOB_Y - 20, 44, 48, say("wait")).noting(say("wait_hint")),
                new Part(Panel.SEEN, PUSH_X - 14, PUSH_Y - 12, 28, 26, say("reclose")).noting(say("reclose_hint")),
                new Part(Panel.ACTION, LEVER_X - 4, LEVER_Y - 4, LEVER_W + 8, 32, say("lever")).noting(say("lever_hint." + data().getInt("lever"))));
    }

    @Override
    double turn(int what, double x, double y) {
        return switch (what) {
            case Panel.LOW -> MeterScene.at(x, y);
            case Panel.CYCLE -> knob(KNOB_X, KNOB_Y, x, y);
            case Panel.ACTION -> PanelArt.stopAt(LEVER_X, LEVER_W, 3, x) / 2.0;
            default -> Double.NaN;
        };
    }

    @Override
    int stops(int what) {
        return what == Panel.ACTION ? 3 : 0;
    }

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        if (part.id() == Panel.LOW) {
            double at = MeterScene.at(x, y);
            low = Math.abs(at - pointer(true)) < Math.abs(at - pointer(false));
        }
        return super.press(part, button, x, y);
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        if (part.id() == Panel.LOW) move(low ? Panel.LOW : Panel.HIGH, MeterScene.at(x, y), false); else super.drag(part, button, x, y);
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        if (part.id() != Panel.LOW) {
            super.release(part, button, x, y);
            return;
        }
        let();
        move(low ? Panel.LOW : Panel.HIGH, MeterScene.at(x, y), true);
    }

    @Override
    protected boolean wheel(Part part, double amount) {
        if (part.id() != Panel.LOW) return super.wheel(part, amount);
        send(low ? Panel.LOW : Panel.HIGH, 0, (int) Math.signum(amount) * (hasShiftDown() ? 10 : 1));
        return true;
    }

    @Override
    boolean click(int what, int button) {
        if (what < LAMP) send(what, 0, 1);
        return false;
    }
}
