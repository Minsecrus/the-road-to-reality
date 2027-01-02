package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.fluid.FluidItems;
import com.trtr.scene.RectifyMenu;
import com.trtr.scene.RectifyScene;
import com.trtr.scene.RectifyState;
import com.trtr.scene.SceneCanvas;
import com.trtr.semiconductor.Chlorosilanes;
import com.trtr.semiconductor.Dopant;
import com.trtr.semiconductor.SemiconductorModule;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 精馏柱的界面：画面见 {@link RectifyScene}，算法见 {@link Chlorosilanes}，动作见 {@link RectifyMenu}。 */
public final class RectifyScreen extends SceneScreen<RectifyMenu> {
    private int refusals = -1;

    public RectifyScreen(RectifyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        RectifyScene.paint(canvas, t, menu.column().view());
    }

    @Override
    protected int next() {
        RectifyState state = menu.column();
        if (state.full() > 0) return RectifyMenu.RECEIVER;
        if (state.sections() == 0) return RectifyMenu.COLUMN;
        if (state.heart() <= 1e-6) return RectifyMenu.POT;
        return state.bottles() == 0 && state.receiving() <= 0 ? RectifyMenu.RECEIVER : -1;
    }

    @Override
    protected void overlay(net.minecraft.client.gui.GuiGraphics graphics, double t) {
        RectifyState state = menu.column();
        if (!state.pot().isEmpty()) reading(graphics, Component.literal(Math.round(state.kelvin()) + " K"), RectifyScene.SCALE_X + 34, (int) RectifyScene.scaleY(state.kelvin()) - 4);
    }

    @Override
    protected List<Part> parts() {
        RectifyState state = menu.column();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(RectifyMenu.POT, RectifyScene.POT_X, RectifyScene.POT_Y, RectifyScene.POT_W, RectifyScene.POT_H, say("pot")).noting(potNote(state)).taking(stack -> FluidItems.capacity(stack) > 0));
        parts.add(new Part(RectifyMenu.COLUMN, RectifyScene.COLUMN_X - 2, 4, RectifyScene.COLUMN_W + 4, RectifyScene.POT_Y - 5, say("column")).noting(say(state.sections() == 0 ? "column.none" : "column.note")));
        parts.add(new Part(RectifyMenu.HEAT, RectifyScene.SCALE_X, RectifyScene.SCALE_Y - 4, 16, RectifyScene.SCALE_H + 8, say("heat")).noting(say("heat.note")));
        parts.add(new Part(RectifyMenu.RECEIVER, RectifyScene.RECEIVER_X, RectifyScene.RECEIVER_Y, RectifyScene.RECEIVER_W, RectifyScene.RECEIVER_H, say("receiver"))
                .noting(say(state.full() >= 4 ? "receiver.full" : state.bottles() == 0 && state.receiving() <= 0 ? "receiver.none" : "receiver.note")).taking(stack -> stack.is(SemiconductorModule.REAGENT_BOTTLE.get())));
        boolean clean = RectifyState.worst(state.made(state.sections(), state.reflux())) <= RectifyState.CLEAN;
        parts.add(new Part(RectifyMenu.CHART, RectifyScene.GRAPH_X, RectifyScene.GRAPH_Y, RectifyScene.GRAPH_W, RectifyScene.GRAPH_H, say("chart")).noting(say("chart.note"), say(clean ? "chart.goal" : "chart.short")));
        int steps = Chlorosilanes.REFLUX.length;
        for (int i = 0; i < steps; i++) {
            int from = (int) RectifyScene.stepX(i, steps), to = (int) RectifyScene.stepX(i + 1, steps);
            parts.add(new Part(RectifyMenu.REFLUX, from, RectifyScene.STEPS_Y + 3, to - from - 3, RectifyScene.STEPS_H - 6, say("reflux", Chlorosilanes.REFLUX[i]))
                    .noting(say("reflux.note", Chlorosilanes.REFLUX[i]), say("reflux.time", TrialWords.time((int) Math.round(state.secondsPerBottle(i))))));
        }
        return parts;
    }

    private static Component[] potNote(RectifyState state) {
        if (state.pot().isEmpty()) return new Component[] {say("pot.empty")};
        if (state.heart() <= 1e-6) return new Component[] {say("pot.tails")};
        List<Component> lines = new ArrayList<>();
        if (state.ratio() <= 0) lines.add(say("pot.cold"));
        lines.add(say("pot.left", Math.round(state.bottlesLeft() * 10) / 10.0));
        return lines.toArray(Component[]::new);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.rectify." + key, args);
    }

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        switch (part.id()) {
            case RectifyMenu.REFLUX -> send(RectifyMenu.REFLUX, button, RectifyScene.stepAt(x, Chlorosilanes.REFLUX.length));
            case RectifyMenu.POT, RectifyMenu.RECEIVER -> {
                if (held.isEmpty() ? part.id() == RectifyMenu.RECEIVER : part.accepts().test(held)) send(part.id(), button, 0);
                else if (!held.isEmpty()) bounce(held, (int) x, (int) y);
            }
            default -> { }
        }
        return false;
    }
}
