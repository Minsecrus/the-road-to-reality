package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.process.PileControl;
import com.trtr.process.PileRules;
import com.trtr.process.PileTrial;
import com.trtr.reactor.ReactorModule;
import com.trtr.scene.PanelArt;
import com.trtr.scene.PileMenu;
import com.trtr.scene.PileScene;
import com.trtr.scene.PileState;
import com.trtr.scene.SceneCanvas;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 反应堆控制台的界面：画面见 {@link PileScene}，试算见 {@link PileTrial}，动作见 {@link PileMenu}。 */
public final class PileScreen extends SceneScreen<PileMenu> {
    private static final int GRIP_MILLIS = 700;

    /** 推两遍：照这样，和冷却这会儿就没了。 */
    private record Ahead2(PileTrial.Plan goes, PileTrial.Plan lost) {}

    private record Asked(PileState state, int setting) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Asked asked && asked.state == state && asked.setting == setting;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(state);
        }
    }

    private static final Ahead2 NOTHING = new Ahead2(new PileTrial.Plan(List.of(), -1, "", -1, -1), new PileTrial.Plan(List.of(), -1, "", -1, -1));
    private final Ahead<Ahead2> plans = new Ahead<>(NOTHING);
    private Ahead2 charted;
    private List<PileScene.Point> curve = List.of();
    /** 手正捏着的那一档，松手后世界没跟上之前也照它画；没捏是 −1。 */
    private int grip = -1;
    private boolean dragging;
    private long grippedAt;
    private int refusals = -1;

    public PileScreen(PileMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private int setting() {
        if (!dragging && grip >= 0 && (menu.pile().setting() == grip || Util.getMillis() - grippedAt > GRIP_MILLIS)) grip = -1;
        return grip < 0 ? menu.pile().setting() : grip;
    }

    private Ahead2 plan() {
        PileState state = menu.pile();
        int setting = setting();
        return state.empty() ? NOTHING : plans.ask(new Asked(state, setting), () -> new Ahead2(state.plan(setting, true), state.plan(setting, false)));
    }

    // ---- 画面

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        PileState state = menu.pile();
        Ahead2 plan = plan();
        if (plan != charted) {
            charted = plan;
            List<PileScene.Point> points = new ArrayList<>();
            for (int i = 0; i < plan.goes.moments().size(); i++) {
                PileTrial.Moment each = plan.goes.at(i);
                points.add(new PileScene.Point(each.watts(), each.xenon(), each.fuelK(), plan.lost.at(i).fuelK(), each.tripped()));
            }
            curve = points;
        }
        PileTrial.Pile pile = state.pile();
        PileRules.Lattice lattice = pile.lattice();
        PileRules.Core core = pile.core();
        double speed = pile.fans().stream().mapToDouble(PileTrial.Fan::speed).max().orElse(0);
        var boilers = pile.fans().stream().filter(fan -> fan.boiler() != null).map(PileTrial.Fan::boiler).toList();
        double water = boilers.stream().mapToDouble(com.trtr.process.SteamRules.Boiler::waterFraction).min().orElse(0);
        PileScene.paint(canvas, t, new PileScene.View(
                new PileScene.Pile(state.empty() ? 0 : Math.max(lattice.dx(), lattice.dz()), lattice.dy(), lattice.channels() == 0 ? 0 : (double) lattice.slugs() / (lattice.channels() * PileRules.SLUGS_PER_CHANNEL),
                        pile.rods().size(), pile.withdrawn(), pile.fans().size(), speed, !boilers.isEmpty(), water),
                new PileScene.Desk(pile.powered(), core.watts, PileControl.watts(setting()), core.fuelK, state.empty() ? 0 : lattice.cold() - 1, PileRules.rodWorth(pile.inserted(), lattice.blocks()), PileRules.rodWorth(pile.reach(), lattice.blocks()),
                        PileRules.xenonWorth(core.xenon), Math.max(0, PileRules.heatWorth(core.fuelK)), state.setting(), grip, PileControl.settings(), pile.tripped(), pile.source()),
                curve, PileRules.TRIP_K, PileRules.DAMAGE_K, PileRules.VISIBLE_WATTS));
    }

    private static String power(double watts) {
        return watts >= 1e6 ? String.format(Locale.ROOT, "%.1f MW", watts / 1e6) : watts >= 1000 ? Math.round(watts / 1000) + " kW" : Math.round(watts) + " W";
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        PileState state = menu.pile();
        double watts = state.pile().core().watts;
        if (state.pile().powered()) {
            if (watts >= PileRules.VISIBLE_WATTS) reading(graphics, Component.literal(watts < .5 ? "<1 W" : power(watts)), PileScene.DESK_X + 25, PileScene.DESK_Y + 30);
            reading(graphics, com.trtr.knowledge.Senses.dial(null, com.trtr.measure.Quantity.TEMPERATURE, state.pile().core().fuelK, 1500), PileScene.DESK_X + 68, PileScene.DESK_Y + 30);
        }
        double target = PileControl.watts(setting());
        fitted(graphics, target <= 0 ? say("off") : Component.literal(power(target)), Math.clamp((int) PanelArt.stop(PileScene.SLIDE_X, PileScene.SLIDE_W, PileControl.settings(), setting()) - 20, PileScene.SLIDE_X - 4, PileScene.SLIDE_X + PileScene.SLIDE_W - 36), PileScene.SLIDE_Y - 7, 40, .5, 0xFFF4EEDB);
        if (state.pile().fans().size() > 1) count(graphics, state.pile().fans().size(), PileScene.FAN_X + 34, PileScene.FAN_Y + 44, false);
    }

    // ---- 部件和说明

    @Override
    protected int next() {
        PileState state = menu.pile();
        if (state.empty() || state.pile().lattice().cold() <= 1) return PileMenu.PILE;
        if (!state.pile().powered()) return PileMenu.POWER;
        if (state.pile().fans().stream().allMatch(fan -> fan.speed() <= .05 || fan.boiler() != null && fan.boiler().waterMb() <= 1e-6)) return PileMenu.FAN;
        if (!state.pile().source()) return PileMenu.PORT;
        return state.pile().tripped() ? PileMenu.SCRAM : state.setting() == 0 ? PileMenu.SETTING : -1;
    }

    @Override
    protected List<Part> parts() {
        PileState state = menu.pile();
        PileTrial.Pile pile = state.pile();
        Ahead2 plan = plan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(PileMenu.PORT);
            refusals = menu.refusals();
        }
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(PileMenu.PILE, PileScene.PILE_X, 4, PileScene.PILE_W, 96, say("pile")).noting(pileNote(state)));
        parts.add(new Part(PileMenu.FAN, PileScene.FAN_X, PileScene.FAN_Y, PileScene.FAN_W, PileScene.FAN_H, say("cooling")).noting(coolingNote(state, plan)));
        parts.add(new Part(PileMenu.POWER, PileScene.DESK_X + 6, PileScene.DESK_Y + 3, 38, 38, say("power")).noting(!pile.powered() ? say("no_current") : pile.core().watts < PileRules.VISIBLE_WATTS ? say(pile.source() ? "power.blind" : "power.no_source") : say("power.note")));
        parts.add(new Part(PileMenu.HEAT, PileScene.DESK_X + 49, PileScene.DESK_Y + 3, 38, 38, say("heat")).noting(say("heat.note")));
        parts.add(new Part(PileMenu.SCRAM, PileScene.SCRAM_X - 13, PileScene.SCRAM_Y - 14, 27, 27, say(pile.tripped() ? "scram.reset" : "scram")).noting(say(pile.tripped() ? "why." + (state.why().isEmpty() ? "hand" : state.why()) : "scram.note")));
        parts.add(new Part(PileMenu.PORT, PileScene.SOURCE_X - 2, PileScene.SOURCE_Y, 22, 9, say("port")).holding(!state.sample().isEmpty() ? state.sample() : pile.source() ? new ItemStack(ReactorModule.NEUTRON_SOURCE.get()) : ItemStack.EMPTY)
                .noting(state.sample().isEmpty() ? say(pile.source() ? "port.sample" : "port.source") : say("port.shining", Math.round(10 * state.irradiated())))
                .taking(stack -> stack.is(ReactorModule.NEUTRON_SOURCE.get()) && !pile.source() || stack.is(ReactorModule.SULFUR_CAPSULE.get()) && state.sample().isEmpty()));
        parts.add(new Part(PileMenu.LEDGER, PileScene.LEDGER_X, PileScene.LEDGER_Y, PileScene.LEDGER_W, PileScene.LEDGER_H, say("ledger")).noting(ledgerNote(state)));
        parts.add(new Part(PileMenu.SETTING, PileScene.SLIDE_X - 2, PileScene.SLIDE_Y - 8, PileScene.SLIDE_W + 4, 22, say("setting")).noting(settingNote(state, plan)));
        parts.add(new Part(PileMenu.CHART, PileScene.CHART_X, PileScene.CHART_Y, PileScene.CHART_W, PileScene.CHART_H, say("chart")).noting(say("chart.note"), say("chart.red")));
        return parts;
    }

    private static Component[] pileNote(PileState state) {
        return state.verdict().isEmpty() ? new Component[] {say("none")} : state.verdict().toArray(Component[]::new);
    }

    private static Component[] coolingNote(PileState state, Ahead2 plan) {
        PileTrial.Pile pile = state.pile();
        List<Component> lines = new ArrayList<>();
        if (pile.fans().isEmpty()) return new Component[] {say("cooling.none")};
        if (pile.fans().stream().allMatch(fan -> fan.speed() <= .05)) lines.add(say("cooling.stopped"));
        if (pile.fans().stream().anyMatch(fan -> fan.boiler() == null)) lines.add(say("cooling.no_boiler"));
        else if (pile.fans().stream().anyMatch(fan -> fan.boiler().waterMb() <= 1e-6)) lines.add(say("cooling.dry"));
        else if (plan.goes.dry() > 0) lines.add(say("cooling.dries", TrialWords.time(plan.goes.dry())));
        if (pile.core().watts > 1000) {
            if (plan.lost.breaks() > 0) lines.add(say("cooling.lost", TrialWords.time(plan.lost.breaks())));
            else lines.add(say("cooling.safe"));
        }
        if (lines.isEmpty()) lines.add(say("cooling.note"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] ledgerNote(PileState state) {
        PileRules.Lattice lattice = state.pile().lattice();
        List<Component> lines = new ArrayList<>(List.of(say("ledger.note")));
        if (!state.empty() && lattice.cold() > 1) {
            if (PileRules.rodWorth(state.pile().reach(), lattice.blocks()) < lattice.cold() - 1 + .005) lines.add(say("ledger.few_rods"));
            else if (PileRules.xenonWorth(state.pile().core().xenon) > lattice.cold() - 1 - .002) lines.add(say("ledger.poisoned"));
        }
        return lines.toArray(Component[]::new);
    }

    private Component[] settingNote(PileState state, Ahead2 plan) {
        List<Component> lines = new ArrayList<>();
        if (state.pile().tripped()) lines.add(say("setting.tripped"));
        else if (plan.goes.trips() > 0) lines.add(say("setting.trips", TrialWords.time(plan.goes.trips()), say("why." + plan.goes.why())));
        if (plan.goes.breaks() > 0) lines.add(say("setting.breaks", TrialWords.time(plan.goes.breaks())));
        lines.add(say("setting.note"));
        return lines.toArray(Component[]::new);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.pile." + key, args);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        switch (part.id()) {
            case PileMenu.SETTING -> {
                dragging = true;
                drag(part, button, x, y);
                return true;
            }
            case PileMenu.SCRAM -> send(PileMenu.SCRAM, button, 0);
            case PileMenu.PORT -> {
                ItemStack held = menu.getCarried();
                if (held.isEmpty()) return false;
                if (part.accepts().test(held)) send(PileMenu.PORT, button, 0);
                else bounce(held, PileScene.SOURCE_X + 8, PileScene.SOURCE_Y);
            }
            default -> { }
        }
        return false;
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        if (part.id() != PileMenu.SETTING) return;
        grip = PanelArt.stopAt(PileScene.SLIDE_X, PileScene.SLIDE_W, PileControl.settings(), x);
        grippedAt = Util.getMillis();
        repaint();
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        if (dragging) send(PileMenu.SETTING, 0, grip);
        dragging = false;
    }
}
