package com.trtr.control.client;

import static com.trtr.scene.HeadScene.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.control.ControlMenu;
import com.trtr.control.Panel;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.scene.HeadScene;
import com.trtr.scene.PanelArt;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 变送器、发讯器、执行机构的柜面：画面见 {@link HeadScene}。 */
public final class HeadScreen extends PanelScreen {
    private static final int DIAL = 101, OUTLET = 102;

    private final Glide needle = new Glide();

    public HeadScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private Kind kind() {
        return switch (data().getString("kind")) {
            case "impulse" -> Kind.IMPULSE;
            case "actuator" -> Kind.ACTUATOR;
            default -> Kind.CURRENT;
        };
    }

    private int lever() {
        return kind() == Kind.ACTUATOR ? Panel.ACTION : Panel.FEED;
    }

    @Override
    boolean offered(ItemStack stack) {
        return data().getBoolean("broken") && stack.is(LeadSilverModule.BRASS_FITTING.get()) || kind() == Kind.CURRENT && !data().getString("measure").isEmpty()
                && com.trtr.knowledge.InstrumentItem.measures(stack, com.trtr.measure.Quantity.valueOf(data().getString("measure").toUpperCase(Locale.ROOT)));
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CompoundTag data = data();
        int lever = data.contains("lever") ? (int) held(lever(), data.getInt("lever")) : -1;
        HeadScene.paint(canvas, new View(kind(), needle.to(read("needle"), t), read("red"), data.getDouble("low"), data.getDouble("high"), data.getDouble("milliamps"), lever,
                data.getBoolean("closed"), data.getBoolean("broken")), t);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        if (kind() != Kind.ACTUATOR) plates(graphics, SIDE, QUANTITY_Y, SIDE, RANGE_Y, SIDE_W, SIDE_W);
        double at = read("needle"), low = data().getDouble("low"), high = data().getDouble("high"); // what the needle says, its zero out or not
        reading(graphics, kind() != Kind.ACTUATOR ? number(low + (high - low) * at) : Component.literal(Double.isNaN(at) ? "--" : Math.round(100 * at) + "%"), DIAL_X, DIAL_Y + 27);
    }

    @Override
    protected List<Part> parts() {
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(DIAL, DIAL_X - DIAL_R - 3, DIAL_Y - DIAL_R - 3, 2 * DIAL_R + 6, 2 * DIAL_R + 6, title).noting(lines().toArray(Component[]::new)).taking(this::taken));
        if (kind() == Kind.ACTUATOR) parts.add(new Part(OUTLET, SIDE, 10, SIDE_W, 82, say("gate")).noting(say("gate_hint")));
        else {
            parts.add(new Part(OUTLET, SIDE, LINE_Y, SIDE_W, 26, say(kind() == Kind.CURRENT ? "line" : "contact")).noting(say(kind() == Kind.CURRENT ? "line_hint" : "contact_hint")));
            parts.add(part(Panel.MEASURE, SIDE, QUANTITY_Y, SIDE_W, 17, "measure"));
            parts.add(part(Panel.RANGE, SIDE, RANGE_Y, SIDE_W, 17, "range"));
        }
        if (data().contains("lever")) parts.add(part(lever(), LEVER_X - 4, LEVER_Y - 6, LEVER_W + 8, 38, kind() == Kind.ACTUATOR ? "failing" : "impulse"));
        return parts;
    }

    @Override
    double turn(int what, double x, double y) {
        return data().contains("lever") && what == lever() ? (double) PanelArt.stopAt(LEVER_X, LEVER_W, stops(what), x) / (stops(what) - 1) : Double.NaN;
    }

    @Override
    int stops(int what) {
        return !data().contains("lever") || what != lever() ? 0 : kind() == Kind.ACTUATOR ? 3 : 2;
    }

    @Override
    boolean click(int what, int button) {
        if (what < DIAL) send(what, 0, 1);
        return false;
    }
}
