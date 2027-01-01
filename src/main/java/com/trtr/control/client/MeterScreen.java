package com.trtr.control.client;

import static com.trtr.scene.MeterScene.*;

import java.util.List;

import com.trtr.control.ControlMenu;
import com.trtr.control.Panel;
import com.trtr.scene.MeterScene;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** 屏装表头：画面见 {@link MeterScene}。两只红针抓着扇形上离得近的那只拖。 */
public final class MeterScreen extends PanelScreen {
    private static final int LAMP = 101, PLATE = 102, READ = 103;

    private final Glide needle = new Glide();
    private boolean low;

    public MeterScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private double limit(boolean low) {
        return low ? held(Panel.LOW, data().getDouble("limit_low")) : held(Panel.HIGH, data().getDouble("limit_high"));
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CompoundTag data = data();
        MeterScene.paint(canvas, new View(needle.to(read("needle"), t), limit(true), limit(false), data.getDouble("low"), data.getDouble("high"), data.getInt("look"), data.getBoolean("powered")), t);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        List<Component> lines = lines();
        if (!lines.isEmpty()) fitted(graphics, lines.getFirst(), SIDE + 4, PLATE_Y + 5, SIDE_W - 8, .5, INK);
        fitted(graphics, number(read("reading")), SIDE + 6, READ_Y + 5, SIDE_W - 12, 1, GLOW);
        plates(graphics, SIDE, QUANTITY_Y, SIDE, RANGE_Y, SIDE_W, SIDE_W);
    }

    @Override
    protected List<Part> parts() {
        return List.of(new Part(Panel.LOW, 18, 12, 184, 126, say("limits")).noting(say("limits_hint")),
                new Part(LAMP, SIDE + SIDE_W / 2 - 10, LAMP_Y - 10, 20, 20, say("limits")).noting(say("limits_hint")),
                new Part(PLATE, SIDE, PLATE_Y, SIDE_W, 17, title).noting(lines().toArray(Component[]::new)), new Part(READ, SIDE, READ_Y, SIDE_W, 17, say("reads")).noting(lines().toArray(Component[]::new)),
                part(Panel.MEASURE, SIDE, QUANTITY_Y, SIDE_W, 17, "measure"), part(Panel.RANGE, SIDE, RANGE_Y, SIDE_W, 17, "range"));
    }

    @Override
    double turn(int what, double x, double y) {
        return what == Panel.LOW ? MeterScene.at(x, y) : Double.NaN;
    }

    /** 按下去抓住离得近的那只，抓住了就不换手。 */
    @Override
    protected boolean press(Part part, int button, double x, double y) {
        if (part.id() == Panel.LOW) {
            double at = MeterScene.at(x, y);
            low = Math.abs(at - limit(true)) < Math.abs(at - limit(false));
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
        return false;
    }

    @Override
    boolean click(int what, int button) {
        if (what < LAMP) send(what, 0, 1);
        return false;
    }
}
