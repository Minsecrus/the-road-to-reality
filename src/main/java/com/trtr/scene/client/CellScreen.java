package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.electric.CellBlockEntity;
import com.trtr.network.SeriesCellGroup;
import com.trtr.process.CellTrial;
import com.trtr.process.CellTrial.End;
import com.trtr.scene.CellMenu;
import com.trtr.scene.CellScene;
import com.trtr.scene.CellState;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 电解槽的界面：画面见 {@link CellScene}，试算见 {@link CellTrial}，动作见 {@link CellMenu}。 */
public final class CellScreen extends SceneScreen<CellMenu> {
    /** 推的是哪一只：状态，拿着的那一件，和正捏着哪道推子拖到哪里。 */
    private record Asked(CellState state, ItemStack offered, int slide, int step) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Asked asked && asked.state == state && asked.slide == slide && asked.step == step && ItemStack.matches(asked.offered, offered);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(state);
        }
    }

    private final Ahead<CellTrial.Plan> plans = new Ahead<>(CellState.NONE.trial());
    private int held = -1;
    private double share;
    private CellState shown, shownFrom;
    private int shownStep = -1, shownSlide = -1;
    private ItemStack pictured = ItemStack.EMPTY;
    private int[] picture;
    private int refusals = -1;

    public CellScreen(CellMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 试算

    private int step() {
        return held < 0 ? 0 : held == CellState.CURRENT ? CellState.tap(share) : (int) Math.round(share * 100);
    }

    /** 画的是哪个样子：手捏着推子就是拖到那里的样子，不然就是此刻。 */
    private CellState shown() {
        CellState state = menu.cell();
        int step = step();
        if (shownFrom != state || shownStep != step || shownSlide != held) {
            shown = held < 0 ? state : state.tried(held, share);
            shownFrom = state;
            shownStep = step;
            shownSlide = held;
        }
        return shown;
    }

    private CellTrial.Plan plan() {
        CellState state = shown();
        ItemStack offered = candidate();
        boolean changes = state.with(offered) != state;
        return plans.ask(new Asked(menu.cell(), changes ? offered.copyWithCount(1) : ItemStack.EMPTY, held, step()), () -> (changes ? state.with(offered) : state).trial());
    }

    // ---- 画面

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CellState state = shown();
        CellTrial.Plan plan = plan();
        SeriesCellGroup group = state.group();
        boolean molten = state.cell().molten(), live = state.ratio() > 0 && group.runs();
        boolean frozen = molten && state.kelvin() < state.cell().process().operatingK();
        double strength = state.cell().strength(state.liquor());
        List<CellScene.Slide> slides = new ArrayList<>();
        double tap = state.rating() / (CellBlockEntity.RATINGS.length - 1.0);
        slides.add(new CellScene.Slide(tap, tap, new double[0], held == CellState.CURRENT));
        slides.add(new CellScene.Slide(state.heatShare(state.kelvin()), state.heatShare(plan.last().kelvin()), new double[] {state.heatShare(molten ? state.cell().process().operatingK() : com.trtr.process.Solutions.BOILING_K)},
                held == CellState.HEAT));
        double mark = state.strengthMark();
        slides.add(new CellScene.Slide(state.strengthShare(strength), state.strengthShare(plan.last().strength()), mark <= 0 ? new double[0] : new double[] {mark}, held == CellState.STRENGTH));
        slides.add(new CellScene.Slide(state.platesShare(), state.platesLater(plan), state.platesMarks(), held == CellState.PLATES));
        CellState.Plates plates = state.plates();
        double deposit = state.cell().deposit().totalMoles();
        double cathode = plates == CellState.Plates.MERCURY ? state.platesShare() : Math.min(1, deposit / 50); // drawn full at five ingots' worth
        if (!ItemStack.isSameItemSameComponents(pictured, state.work())) {
            pictured = state.work();
            picture = pictured.isEmpty() ? null : ItemPictures.of(pictured);
        }
        CellScene.paint(canvas, t, new CellScene.View(kind(state.kind()), live, state.cells(), group.stackVolts(), state.cell().decompositionVolts() * state.cells(), plan.last().volts(), state.colour(), state.level(),
                state.kelvin(), molten, frozen, plates == CellState.Plates.ANODE ? state.platesShare() : 1, cathode, Math.min(1, state.cell().slime().totalMoles() / 5),
                held < 0 && live ? state.amperes() / CellBlockEntity.RATINGS[CellBlockEntity.RATINGS.length - 1] : live ? group.cellAmperes(state.ratio()) / CellBlockEntity.RATINGS[CellBlockEntity.RATINGS.length - 1] : 0,
                plan.end() == End.STARVED && plan.seconds() <= 1, picture, state.cell().plated() / com.trtr.process.Plating.COAT_MOL, slides, plan.end(), (double) plan.seconds() / CellTrial.HORIZON));
    }

    private static CellScene.Kind kind(CellBlockEntity.Kind kind) {
        return switch (kind) {
            case COPPER_REFINING -> CellScene.Kind.COPPER;
            case ZINC_WINNING -> CellScene.Kind.ZINC;
            case WATER -> CellScene.Kind.WATER;
            case DIAPHRAGM -> CellScene.Kind.DIAPHRAGM;
            case MERCURY -> CellScene.Kind.MERCURY;
            case DOWNS -> CellScene.Kind.SODIUM;
            case MAGNESIUM -> CellScene.Kind.MAGNESIUM;
            case HALL_HEROULT -> CellScene.Kind.ALUMINIUM;
            case PLATING -> CellScene.Kind.PLATING;
        };
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        CellState state = shown();
        CellTrial.Plan plan = plan();
        fitted(graphics, Component.literal(state.cells() + "/" + state.ideal()), CellScene.BUS_X + 9, CellScene.BUS_Y + CellScene.BUS_H - 9, 30, .5, 0xFFFFE9B0);
        fitted(graphics, Component.literal(Math.round(state.rated()) + " A"), CellScene.slideX(0) - 3, CellScene.DESK_Y + CellScene.DESK_H - 9, 22, .5, 0xFFFFE9B0);
        if (plan.perMinute() > 0) {
            fitted(graphics, say("rate", String.format(Locale.ROOT, plan.perMinute() < 10 ? "%.2f" : "%.0f", plan.perMinute())), CellScene.RESULT_X + 36, CellScene.RESULT_Y + 11, 50, 1, 0xFFFFF5DA);
        }
        double got = state.cell().deposit().totalMoles() + state.cell().caustic();
        if (got >= .05) graphics.drawString(font, String.format(Locale.ROOT, got < 10 ? "%.1f" : "%.0f", got), CellScene.TANK_X + 16, CellScene.TANK_Y + 122, 0xFFFFF5DA, true);
    }

    // ---- 部件和说明

    @Override
    protected int next() {
        if (menu.cell() == CellState.NONE) return -1;
        return switch (plan().end()) {
            case NOT_READY -> CellMenu.TANK;
            case TOO_MANY_VOLTS, COLD -> CellState.CURRENT;
            default -> -1;
        };
    }

    @Override
    protected List<Part> parts() {
        CellState state = shown();
        CellTrial.Plan plan = plan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(CellMenu.BUS, CellScene.BUS_X, CellScene.BUS_Y, CellScene.BUS_W, CellScene.BUS_H, say("bus")).noting(busNote(state)));
        Part tank = new Part(CellMenu.TANK, CellScene.TANK_X + 6, 24, CellScene.TANK_W - 12, 120, say("tank." + state.kind().name().toLowerCase(Locale.ROOT)));
        parts.add(tank.noting(tankNote(state)).taking(stack -> state.with(stack) != state || !state.cell().molten() && state.level() >= 0 && CellMenu.pours(stack)));
        String[] names = {"current", "heat", "strength", "plates." + state.plates().name().toLowerCase(Locale.ROOT)};
        for (int i = 0; i < names.length; i++) {
            parts.add(new Part(i, CellScene.slideX(i) - 2, CellScene.DESK_Y + 5, 20, CellScene.DESK_H - 8, say(names[i])).noting(slideNote(state, plan, i, names[i])));
        }
        parts.add(new Part(CellMenu.RESULT, CellScene.RESULT_X, CellScene.RESULT_Y, CellScene.RESULT_W, CellScene.RESULT_H, say("result")).noting(resultNote(state, plan)));
        return parts;
    }

    private static Component[] busNote(CellState state) {
        List<Component> lines = new ArrayList<>();
        SeriesCellGroup group = state.group();
        lines.add(say(group.runs() ? "bus.row" : "bus.over", state.cells(), state.ideal()));
        if (state.ratio() <= 0) lines.add(say("bus.dead"));
        else if (state.ratio() < .99) lines.add(say("bus.short"));
        lines.add(say("bus.colours"));
        if (group.runs() && state.cells() < state.ideal()) lines.add(say("bus.waste"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] tankNote(CellState state) {
        List<Component> lines = new ArrayList<>();
        String kind = state.kind().name().toLowerCase(Locale.ROOT);
        if (!state.cell().molten() && state.level() < 0) lines.add(say("tank.no_vessel"));
        else if (!state.cell().ready(state.liquor())) lines.add(say("tank.lacks." + kind));
        else if (state.cell().molten() && state.kelvin() < state.cell().process().operatingK()) lines.add(say("tank.frozen"));
        lines.add(say("tank.take"));
        lines.add(say(state.cell().molten() ? "tank.feed.molten" : "tank.feed.wet"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] slideNote(CellState state, CellTrial.Plan plan, int slide, String name) {
        List<Component> lines = new ArrayList<>();
        switch (slide) {
            case CellState.CURRENT -> {
                if (!state.current().getString().isEmpty()) lines.add(say("current.meter", state.current()));
                lines.add(say("current.note"));
            }
            case CellState.HEAT -> {
                lines.add(say("heat.now", state.heat()));
                lines.add(say(state.cell().molten() ? "heat.molten" : plan.boiled() ? "heat.boils" : "heat.wet"));
                lines.add(say("try"));
            }
            case CellState.STRENGTH -> {
                lines.add(say("strength." + state.kind().name().toLowerCase(Locale.ROOT)));
                lines.add(say(state.cell().molten() ? "strength.molten" : "strength.wet"));
                lines.add(say("try"));
            }
            default -> {
                lines.add(say(name + ".note"));
                if (state.plates() != CellState.Plates.COAT) lines.add(say("try"));
            }
        }
        return lines.toArray(Component[]::new);
    }

    private static Component[] resultNote(CellState state, CellTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        String end = plan.end().name().toLowerCase(Locale.ROOT);
        if (plan.seconds() > 1 && plan.end() != End.GOES_ON) lines.add(say("end.after", TrialWords.time(plan.seconds())));
        lines.add(say(plan.end() == End.SPENT || plan.end() == End.NOT_READY ? "end." + end + "." + (state.cell().molten() ? "molten" : "wet") : "end." + end));
        if (plan.boiled()) lines.add(say("end.boils"));
        lines.add(say("result.note"));
        return lines.toArray(Component[]::new);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.cell." + key, args);
    }

    // ---- 手

    private boolean slides(int part) {
        return part >= 0 && part <= CellState.PLATES && !(part == CellState.PLATES && menu.cell().plates() == CellState.Plates.COAT);
    }

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        if (slides(part.id())) {
            held = part.id();
            drag(part, button, x, y);
            return true;
        }
        if (part.id() != CellMenu.TANK) return false;
        ItemStack carried = menu.getCarried();
        if (!carried.isEmpty() && !part.accepts().test(carried)) bounce(carried, CellScene.TANK_X + CellScene.TANK_W / 2, 50);
        else send(CellMenu.TANK, button, 0);
        return false;
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        share = CellScene.slideAt(y);
        if (held == CellState.CURRENT) share = CellState.tap(share) / (CellBlockEntity.RATINGS.length - 1.0);
        repaint();
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        if (held == CellState.CURRENT && CellState.tap(share) != menu.cell().rating()) send(CellState.CURRENT, 0, CellState.tap(share));
        held = -1;
        repaint();
    }

    /** 电流也能拿滚轮一档一档换。 */
    @Override
    protected boolean wheel(Part part, double amount) {
        if (part.id() != CellState.CURRENT) return false;
        int next = Math.clamp(menu.cell().rating() + (amount > 0 ? 1 : -1), 0, CellBlockEntity.RATINGS.length - 1);
        if (next != menu.cell().rating()) send(CellState.CURRENT, 0, next);
        return true;
    }
}
