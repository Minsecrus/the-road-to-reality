package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.knowledge.Senses;
import com.trtr.process.BoilerTrial;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.Solutions;
import com.trtr.process.SteamRules;
import com.trtr.process.SteamRules.Boiler;
import com.trtr.scene.BoilerMenu;
import com.trtr.scene.BoilerScene;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 锅炉的界面：画面见 {@link BoilerScene}，试算见 {@link BoilerTrial}，动作见 {@link BoilerMenu}。没装的表，读数就不在画面里。 */
public final class BoilerScreen extends SceneScreen<BoilerMenu> {
    private BoilerTrial.Plan plan, stopped;
    private int planned = -1, refusals = -1;
    private double shownAtm = Double.NaN, paintedAt;

    public BoilerScreen(BoilerMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private BoilerBlockEntity boiler() {
        return menu.boiler();
    }

    /** 锅里的事一秒一变，跟着状态重算。 */
    private BoilerTrial.Plan plan() {
        if (planned != menu.version()) {
            planned = menu.version();
            Boiler boiler = boiler().boiler();
            plan = boiler.lit() ? BoilerTrial.plan(boiler, menu.ambientK(), menu.fed(), true) : BoilerTrial.lit(boiler, menu.ambientK());
            stopped = boiler.drawnJoules() > 0 ? BoilerTrial.plan(boiler, menu.ambientK(), menu.fed(), false) : plan;
        }
        return plan;
    }

    /** 照这样下去，或者机器忽然一停，汽压顶到炸。 */
    private boolean danger() {
        plan();
        return !boiler().boiler().safetyValve() && (plan.failure() == SteamRules.Failure.OVERPRESSURE || stopped.failure() == SteamRules.Failure.OVERPRESSURE);
    }

    // ---- 画面

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        BoilerBlockEntity at = boiler();
        Boiler boiler = at.boiler();
        BoilerTrial.Plan plan = plan();
        double atm = boiler.gaugeAtm();
        shownAtm = Double.isNaN(shownAtm) || t < paintedAt ? atm : shownAtm + (atm - shownAtm) * Math.min(1, (t - paintedAt) * 3);
        paintedAt = t;
        double water = boiler.waterFraction(), full = boiler.tier().maxFireWatts();
        double red = !boiler.lit() ? 0 : water <= 1e-6 ? .4 + .6 * boiler.drySeconds() / SteamRules.DRY_SECONDS : Math.clamp(.3 * (1 - water / .1), 0, .3);
        BoilerScene.paint(canvas, t, new BoilerScene.View(boiler.tier().ordinal(), water, at.hasWaterGauge(), shownAtm, boiler.tier().ratedGaugeAtm(), at.hasPressureGauge(),
                boiler.safetyValve(), menu.venting(), at.hasFeedPump(), at.pumping(), menu.badWater(), boiler.lit(), boiler.fireWatts() / full, pieces(boiler), boiler.scale(),
                boiler.lit() && boiler.waterK() > Solutions.BOILING_K - 1, red, boiler.drawnJoules() / (full * boiler.tier().heatShare()), boiler.lit() ? plan.dry() : -1,
                boiler.fuelJoules() <= 0 ? 0 : plan.out(), danger()));
    }

    /** 炉排上的东西相当于几块煤。 */
    private static double pieces(Boiler boiler) {
        return boiler.fuelJoules() / FurnaceFuel.COAL.joules();
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        int coal = (int) Math.ceil(pieces(boiler().boiler()) - 1e-6);
        if (coal > 0) count(graphics, coal, 218, 141, false);
        Boiler boiler = boiler().boiler();
        if (boiler().hasPressureGauge()) reading(graphics, Senses.atmText(null, boiler.gaugeAtm(), boiler.tier().ratedGaugeAtm()), BoilerScene.DIAL_X, BoilerScene.DIAL_Y + 17);
        if (boiler().hasWaterGauge()) reading(graphics, Component.literal(glass(boiler) + "%"), BoilerScene.GLASS_X + 2, BoilerScene.GLASS_BOTTOM + 8);
    }

    // ---- 部件和说明

    @Override
    protected int next() {
        Boiler boiler = boiler().boiler();
        if (boiler.waterMb() <= 1e-6) return BoilerMenu.WATER;
        if (danger()) return BoilerMenu.VALVE;
        return boiler.lit() ? -1 : BoilerMenu.GRATE;
    }

    @Override
    protected List<Part> parts() {
        BoilerBlockEntity at = boiler();
        Boiler boiler = at.boiler();
        BoilerTrial.Plan plan = plan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(BoilerMenu.WATER, BoilerScene.DRUM_X, BoilerScene.DRUM_Y, BoilerScene.DRUM_W, BoilerScene.DRUM_H, say("water")).noting(waterNote(at, plan)).taking(fits(BoilerMenu.WATER)));
        parts.add(new Part(BoilerMenu.GRATE, 112, 98, 112, 46, say("grate")).noting(grateNote(boiler, plan)).taking(fits(BoilerMenu.GRATE)
                .and(stack -> !FirewoodStackBlock.isTorch(stack) || !boiler.lit() && boiler.fuelJoules() > 0)));
        parts.add(new Part(BoilerMenu.DIAL, BoilerScene.DIAL_X - 14, 1, 28, 29, say("dial")).noting(say(at.hasPressureGauge() ? "dial.reads" : "dial.none",
                at.hasPressureGauge() ? Senses.atmText(null, boiler.gaugeAtm(), boiler.tier().ratedGaugeAtm()) : "")).taking(fits(BoilerMenu.DIAL).and(stack -> !at.hasPressureGauge())));
        parts.add(new Part(BoilerMenu.VALVE, 159, 5, 44, 26, say("valve")).noting(say(boiler.safetyValve() ? "valve.fitted" : danger() ? "valve.danger" : "valve.none"))
                .taking(fits(BoilerMenu.VALVE).and(stack -> !boiler.safetyValve())));
        parts.add(new Part(BoilerMenu.STEAM, 214, 8, 48, 24, say("steam")).noting(say(boiler.drawnJoules() > 0 ? "steam.drawn" : "steam.idle")));
        parts.add(new Part(BoilerMenu.GLASS, BoilerScene.GLASS_X - 7, BoilerScene.GLASS_TOP - 7, 18, BoilerScene.GLASS_BOTTOM - BoilerScene.GLASS_TOP + 14, say("glass"))
                .noting(say(at.hasWaterGauge() ? "glass.fitted" : "glass.none")).taking(fits(BoilerMenu.GLASS).and(stack -> !at.hasWaterGauge())));
        parts.add(new Part(BoilerMenu.PUMP, 12, 92, 66, 54, say("pump")).noting(say(!at.hasFeedPump() ? "pump.none" : menu.badWater() ? "pump.bad" : at.pumping() ? "pump.on" : "pump.off"))
                .taking(fits(BoilerMenu.PUMP).and(stack -> !at.hasFeedPump())));
        parts.add(new Part(BoilerMenu.LEFT, BoilerScene.LEFT_X, BoilerScene.LEFT_Y, BoilerScene.LEFT_W, BoilerScene.LEFT_H, say("left")).noting(leftNote(at, plan)));
        return parts;
    }

    private java.util.function.Predicate<ItemStack> fits(int part) {
        return stack -> BoilerMenu.partFor(stack, boiler()) == part;
    }

    /** 水位计读到最近的二十分之一。 */
    private static long glass(Boiler boiler) {
        return Math.round(boiler.waterFraction() * 20) * 5;
    }

    private static Component[] waterNote(BoilerBlockEntity at, BoilerTrial.Plan plan) {
        Boiler boiler = at.boiler();
        List<Component> lines = new ArrayList<>();
        lines.add(at.hasWaterGauge() ? say("water.reads", glass(boiler)) : say("water.blind"));
        if (boiler.lit() && boiler.waterMb() <= 1e-6) lines.add(say("water.dry"));
        else if (boiler.lit() && boiler.waterFraction() < .1) lines.add(say("water.low"));
        lines.add(Component.translatable("sense.trtr.scale." + (boiler.scale() < 0.02 ? "clean" : boiler.scale() < 0.15 ? "thin" : boiler.scale() < 0.35 ? "thick" : "caked")));
        lines.add(say("water.how"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] grateNote(Boiler boiler, BoilerTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        if (boiler.fuelJoules() <= 0) lines.add(say("grate.empty"));
        else if (!boiler.lit()) lines.add(say("grate.light"));
        if (boiler.fuelJoules() > 0 && plan.steam() > 0) lines.add(say("grate.steam", TrialWords.time(plan.steam())));
        if (plan.out() > 0) lines.add(say("grate.lasts", TrialWords.time(plan.out())));
        lines.add(say("grate.how"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] leftNote(BoilerBlockEntity at, BoilerTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        Boiler boiler = at.boiler();
        if (!at.hasWaterGauge()) lines.add(say("left.blind"));
        else if (boiler.lit()) lines.add(plan.dry() < 0 ? say("left.water_holds") : say("left.water", TrialWords.time(plan.dry())));
        if (boiler.fuelJoules() > 0) lines.add(plan.out() < 0 ? say("left.coal_holds") : say("left.coal", TrialWords.time(plan.out())));
        if (lines.isEmpty()) lines.add(say("grate.empty"));
        return lines.toArray(Component[]::new);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.boiler." + key, args);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        if (held.isEmpty() && part.id() != BoilerMenu.GRATE) return false;
        if (held.isEmpty() && boiler().boiler().lit()) return false;
        if (!held.isEmpty() && !part.accepts().test(held)) {
            if (BoilerMenu.partFor(held, boiler()) >= 0) bump(BoilerMenu.partFor(held, boiler())); // it goes on, only not there
            else bounce(held, part.x() + part.w() / 2, part.y() + part.h() / 2);
            return false;
        }
        send(part.id(), button, 0);
        return false;
    }
}
