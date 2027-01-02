package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.ironworks.IronworksModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.ArcBath;
import com.trtr.process.ConverterBath;
import com.trtr.process.ElectricHeat;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.LadleTrial;
import com.trtr.process.OpenHearthBath;
import com.trtr.process.PuddleBath;
import com.trtr.process.Refining;
import com.trtr.process.SteelCasting;
import com.trtr.process.SteelTrial;
import com.trtr.process.SteelTrial.Moment;
import com.trtr.process.SteelTrial.Stage;
import com.trtr.process.Steelmaking;
import com.trtr.scene.BathMenu;
import com.trtr.scene.BathScene;
import com.trtr.scene.BathScene.Kind;
import com.trtr.scene.BathState;
import com.trtr.scene.SceneCanvas;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 炼钢炉的界面，四种炉子共用：画面见 {@link BathScene}，试算见 {@link SteelTrial} 和 {@link LadleTrial}，动作见 {@link BathMenu}。 */
public final class BathScreen extends SceneScreen<BathMenu> {
    private static final int GRIP_MILLIS = 600;
    private static final SteelTrial.Plan NOTHING = new SteelTrial.Plan(List.of(BathState.NONE.bath().now()), 1, true);

    /** 推的是哪一炉：状态，加上拿着的那一摞。 */
    private record Asked(BathState state, ItemStack offered) {
        @Override
        public boolean equals(Object other) {
            return other instanceof Asked asked && asked.state == state && ItemStack.matches(asked.offered, offered);
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(state);
        }
    }

    private record Fuelled(BathState state, FurnaceFuel fuel, double carbon) {}

    private final Ahead<SteelTrial.Plan> plans = new Ahead<>(NOTHING);
    private final Ahead<Integer> fuels = new Ahead<>(0);
    private SteelTrial.Plan charted;
    private List<BathScene.Point> curve = List.of();
    private boolean refining;
    private Moment poured;
    private BathState pouredFrom;
    private LadleTrial.Plan ladle;
    /** 挑定的含碳：炼到它就该出钢。没挑过是 NaN；后面那个是碳到了以后再过几秒。 */
    private double target = Double.NaN, beyond;
    private long counted;
    private double shownK = Double.NaN, paintedAt, grip = Double.NaN;
    private boolean stirring, dragging;
    private long grippedAt;
    private int refusals = -1, told = -1;
    private boolean wasDue;

    public BathScreen(BathMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 试算

    private SteelTrial.Plan plan() {
        BathState state = menu.bath();
        ItemStack offered = candidate();
        BathState more = state.with(offered, time());
        return plans.ask(new Asked(state, more == state ? ItemStack.EMPTY : offered.copy()), () -> SteelTrial.plan(more.bath()));
    }

    /** 世界时间：拿着的料还有多热，按它算。 */
    private long time() {
        return minecraft == null || minecraft.level == null ? 0 : minecraft.level.getGameTime();
    }

    /** 还缺几件燃料才炼得到挑定的那一点；添满了也不够是 −1。 */
    private int missing() {
        BathState state = menu.bath();
        if (state.grate() == null) return 0;
        FurnaceFuel offered = FurnaceBlockEntity.fuelOf(candidate()), fuel = offered != null ? offered : mostly(state.furnace());
        double carbon = Double.isNaN(target) ? state.kind() == Kind.PUDDLING ? Steelmaking.PUDDLED_CARBON_PERCENT + .01 : MILD : Math.max(target, .03);
        int missing = fuels.ask(new Fuelled(state, fuel, carbon), () -> SteelTrial.missing(state.bath(), fuel, carbon));
        if (missing != told) {
            told = missing;
            send(BathMenu.NEED, 0, Math.max(0, missing));
        }
        return missing;
    }

    private static FurnaceFuel mostly(FurnaceModel furnace) {
        return furnace.fuelBed().keySet().stream().max(java.util.Comparator.comparingDouble(FurnaceFuel::flameK)).orElse(furnace.burning() != null ? furnace.burning() : FurnaceFuel.COAL);
    }

    /** 平炉里没挑过时先停在这里：软钢的含碳，%。再往下炼只是多烧焦炭。 */
    private static final double MILD = .25;

    /** 竖线停在第几点；一直倒不出来是 −1。没挑过时先停在最常要的那一点：碳烧完，平炉是软钢，电弧炉是够热了。 */
    private int cursor(SteelTrial.Plan plan) {
        List<Moment> moments = plan.moments();
        int first = plan.firstPour();
        if (first < 0) return -1;
        if (Double.isNaN(target)) {
            for (int i = first; i < moments.size(); i++) {
                Moment each = moments.get(i);
                if (menu.bath().kind() == Kind.OPEN_HEARTH && each.carbon() <= MILD) return i;
                if (menu.bath().kind() == Kind.ARC && refines(plan)) break;
                if (each.stage() == Stage.DONE && (menu.bath().kind() != Kind.ARC || each.kelvin() - each.freezingK() > 60)) return i;
            }
            for (int i = first; i < moments.size(); i++) if (moments.get(i).stage() == Stage.OVERBLOWN) return i; // refining: until the oxygen has nothing better to burn than iron, or the slag has taken what it will
            return moments.size() - 1;
        }
        for (int i = first; i < moments.size(); i++) if (moments.get(i).carbon() <= target + 1e-6) return Math.min(moments.size() - 1, i + (int) Math.round(beyond / plan.step()));
        return moments.size() - 1;
    }

    /** 含碳已经到了挑定的那一点，只等再过几秒的：炉子在干活，就一秒一秒数下去。 */
    private void countDown(BathState state, SteelTrial.Plan plan) {
        long now = time();
        if (beyond > 0 && state.working() && now > counted && plan.at(0).carbon() <= target + 1e-6 && plan.at(0).pours()) beyond = Math.max(0, beyond - (now - counted) / 20.0);
        counted = now;
    }

    /** 这一炉里有一段是钢水在精炼，不是炼矿。 */
    private static boolean refines(SteelTrial.Plan plan) {
        return plan.moments().stream().anyMatch(each -> each.ironMol() > 1 && Refining.isSteel(each.steel().plusAll(each.slag()), each.kelvin()));
    }

    private void aim(int index, SteelTrial.Plan plan) {
        Moment at = plan.at(Math.max(index, Math.max(0, plan.firstPour())));
        target = at.carbon();
        int reached = 0;
        while (reached < index && plan.at(reached).carbon() > target + 1e-6) reached++;
        beyond = Math.max(0, (index - Math.max(reached, plan.firstPour())) * plan.step());
    }

    private LadleTrial.Plan ladle(Moment at) {
        BathState state = menu.bath();
        if (at != poured || state != pouredFrom) {
            poured = at;
            pouredFrom = state;
            ladle = state.ladle(at);
        }
        return ladle;
    }

    // ---- 画面

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        BathState state = menu.bath();
        SteelTrial.Plan plan = plan();
        Moment now = state.bath().now();
        double want = now.kelvin();
        shownK = Double.isNaN(shownK) || t < paintedAt ? want : shownK + (want - shownK) * Math.min(1, (t - paintedAt) * 3);
        paintedAt = t;
        if (charted != plan) {
            charted = plan;
            refining = state.kind() == Kind.ARC && refines(plan);
            curve = plan.moments().stream().map(each -> new BathScene.Point(each.carbon(), each.kelvin() - each.freezingK(), each.stage(), each.pours(), refining ? refined(each) : null)).toList();
        }
        countDown(state, plan);
        int cursor = cursor(plan);
        boolean due = due(state, plan, cursor);
        if (due && !wasDue) bump(BathMenu.TAP);
        wasDue = due;
        int missing = missing();
        FurnaceModel furnace = state.furnace();
        BathScene.Rig rig = new BathScene.Rig(state.kind() == Kind.CONVERTER ? state.working() : furnace.isLit() || state.kind() == Kind.ARC && state.working(), state.working(),
                state.grate() == null ? 0 : furnace.fuelCount(), Math.max(0, missing), state.stoves(), (double) state.electrode() / ElectricHeat.ELECTRODE_SECONDS, setting(state), state.on(), state.lining(), state.lagged(), lance(state));
        BathScene.paint(canvas, t, new BathScene.View(state.kind(), pool(state, now), rig, curve, cursor, due, cursor < 0 ? null : poured(plan.at(cursor))));
    }

    private static BathScene.Refined refined(Moment at) {
        Refining.Reading now = at.reading();
        return new BathScene.Refined(now.slag(), now.phosphorus(), IronProperties.COLD_SHORT_PERCENT, now.sulfur(), IronProperties.hotShortPercent(now.manganese()), at.kept());
    }

    /** 挑定的那一刻到了，而且真的倒得出来（转炉停了风、电弧炉拉了闸再倒也不迟）。 */
    private static boolean due(BathState state, SteelTrial.Plan plan, int cursor) {
        Moment now = plan.at(0);
        return cursor == 0 && now.pours() && now.stage() != Stage.EMPTY && (state.kind() != Kind.ARC || now.stage() != Stage.SOLID);
    }

    /** 吹进池子的气里氧占几成。 */
    private static double lance(BathState state) {
        return state.bath() instanceof SteelTrial.Arc arc && !arc.blown().isEmpty() && ArcBath.steel(arc.furnace()) ? arc.blown().amountOf(com.trtr.chem.TRTRSubstances.OXYGEN) / arc.blown().totalMoles() : 0;
    }

    private BathScene.Pool pool(BathState state, Moment now) {
        double room = switch (state.bath()) {
            case SteelTrial.Converter converter -> ConverterBath.CAPACITY_FE_MOL;
            case SteelTrial.Puddling puddling -> PuddleBath.CAPACITY_FE_MOL;
            case SteelTrial.OpenHearth hearth -> OpenHearthBath.CAPACITY_FE_MOL;
            default -> ElectricHeat.ARC_CAPACITY_MOL;
        };
        double iron = state.bath() instanceof SteelTrial.Converter converter ? Steelmaking.ironMol(converter.inside().bath()) + converter.inside().coldIronMol()
                : state.bath() instanceof SteelTrial.Arc arc ? arc.furnace().contents().totalMoles() : now.ironMol();
        double solid = state.bath() instanceof SteelTrial.Converter converter ? converter.inside().coldIronMol() / Math.max(1e-9, iron)
                : now.stage() == Stage.SOLID ? Math.clamp((1750 - now.kelvin()) / 900, .25, 1) : 0;
        double metal = now.steel().totalMass(), slag = metal <= 0 ? 0 : Math.min(1, 4 * now.slag().totalMass() / metal);
        return new BathScene.Pool(now.stage(), state.kind() == Kind.CONVERTER ? now.kelvin() : shownK, now.carbon(), Math.clamp(iron / room, 0, 1), slag, solid,
                state.bath() instanceof SteelTrial.Arc arc && ArcBath.steel(arc.furnace()) ? now.reading().slag() : null);
    }

    private BathScene.Poured poured(Moment at) {
        LadleTrial.Plan plan = ladle(at);
        BathState state = menu.bath();
        return new BathScene.Poured(state.ladle(), plan.melt() / com.trtr.process.Thermite.LADLE_CAPACITY_MOL, plan.melt() <= 0 ? 0 : plan.stuck() / plan.melt(), plan.kelvin(), plan.runs(), plan.casts(),
                state.caster() == null ? 0 : state.caster().guides(), plan.strand(), plan.bars(), plan.heads(), bend(at), torn(at), state.kind() == Kind.PUDDLING ? balls(at) : 0);
    }

    private static int balls(Moment at) {
        return Math.max(1, (int) Math.ceil(at.ironMol() / Steelmaking.PUDDLE_BALL_FE_MOL - 1e-9));
    }

    /**
     * 折弯试样弯到几成：含碳每高零点一少弯二十度，软钢对折，一上下就断；磷让冷的钢发脆（{@link IronProperties#coldShortFactor}）。
     * 只为画给人看，直线是取的样子，不进别的账。
     */
    private static double bend(Moment at) {
        return Math.clamp(1.1 - at.carbon() * 1.1, 0, 1) * IronProperties.coldShortFactor(at.phosphorus());
    }

    private static boolean torn(Moment at) {
        return at.oxide() > Steelmaking.OVERBLOWN_OXIDE_PERCENT || IronProperties.hotShortness(at.sulfur(), IronProperties.metalWeightPercent(at.steel(), Element.MN)) > .1;
    }

    /** 推子画在哪里：手还捏着、世界里没跟上时照手的位置画。 */
    private double setting(BathState state) {
        if (!dragging && (Math.abs(state.setK() - grip) < 1 || Util.getMillis() - grippedAt > GRIP_MILLIS)) grip = Double.NaN;
        return Double.isNaN(grip) ? state.setK() : grip;
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        BathState state = menu.bath();
        SteelTrial.Plan plan = plan();
        int cursor = cursor(plan), fuel = state.grate() == null ? 0 : state.furnace().fuelCount(), missing = missing();
        int[] grate = BathScene.grate();
        if (missing > 0) count(graphics, missing, grate[0] + grate[2], grate[1] + 12, true); else if (fuel > 0) count(graphics, fuel, grate[0] + grate[2], grate[1] + 42, false);
        if (cursor >= 0) {
            LadleTrial.Plan after = ladle(plan.at(cursor));
            int right = BathScene.DEST_X + BathScene.DEST_W - 7;
            if (state.kind() == Kind.PUDDLING) count(graphics, balls(plan.at(cursor)), right, 95, false);
            else if (after.casts() < 0 && after.bars() > 0) count(graphics, after.bars(), right, 97, false);
            int stuck = after.leaks() ? 0 : (int) Math.round(after.stuck() / Steelmaking.INGOT_FE_MOL);
            if (after.casts() >= 0 && stuck > 0) graphics.drawString(font, String.valueOf(stuck), BathScene.DEST_X + 9, BathScene.ladleY(true) + 35, 0xFFCFE8FF, true);
            if (cursor > 0) {
                int seconds = cursor * plan.step(), x = (int) BathScene.pointX(cursor, plan.moments().size());
                String text = seconds / 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
                int at = x + 5 + font.width(text) > BathScene.LANE_X + BathScene.LANE_W ? x - 3 - font.width(text) : x + 5;
                graphics.drawString(font, text, at, BathScene.CHART_Y + 5, 0xFFFFF5DA, true);
            }
        }
        if (state.highK() > 0) {
            Component now = degrees(state.lowK(), state.highK());
            if (state.kind() == Kind.ARC) reading(graphics, now, BathScene.DIAL_X + 4, BathScene.DIAL_TOP - 4);
            else graphics.drawString(font, now, 212 - font.width(now), 92, 0xFFFFF5DA, true); // these have no scale to read it off
        }
    }

    // ---- 部件和说明

    @Override
    protected int next() {
        BathState state = menu.bath();
        Stage stage = state.bath().now().stage();
        if (state == BathState.NONE) return -1;
        if (stage == Stage.EMPTY || state.kind() == Kind.ARC && state.electrode() <= 0) return BathMenu.POOL;
        if (stage == Stage.FROZEN || wasDue && state.pours()) return BathMenu.TAP;
        if (state.grate() != null && (missing() > 0 || !state.furnace().isLit())) return BathMenu.GRATE;
        if (state.kind() == Kind.ARC && (!state.on() || wasDue)) return BathMenu.LEVER;
        return state.kind() == Kind.PUDDLING && !state.working() && stage != Stage.SOLID ? BathMenu.POOL : -1;
    }

    @Override
    protected List<Part> parts() {
        BathState state = menu.bath();
        SteelTrial.Plan plan = plan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        int cursor = cursor(plan);
        Moment now = state.bath().now();
        List<Part> parts = new ArrayList<>();
        int[] at = BathScene.pool(state.kind());
        parts.add(new Part(BathMenu.POOL, at[0], at[1], at[2], at[3], say("pool." + name(state.kind()))).noting(poolNote(state, now)).taking(stack -> takes(state, stack)));
        if (state.grate() != null) {
            int[] grate = BathScene.grate();
            boolean lit = state.furnace().isLit(), hungry = state.furnace().fuelCount() < state.grate().fuelCapacity();
            int missing = missing();
            List<Component> fire = new ArrayList<>();
            if (now.stage() == Stage.EMPTY) fire.add(say("grate.idle"));
            else fire.add(missing > 0 ? say("grate.short", missing) : missing < 0 ? say(state.kind() == Kind.OPEN_HEARTH && state.stoves() < 2 ? "grate.stoves" : "grate.never") : say("grate.enough"));
            if (!lit && state.furnace().fuelCount() > 0) fire.add(say("grate.torch"));
            parts.add(new Part(BathMenu.GRATE, grate[0], grate[1], grate[2], grate[3], say(lit ? "grate.stoke" : "grate")).noting(fire.toArray(Component[]::new))
                    .taking(stack -> FurnaceBlockEntity.fuelOf(stack) != null ? hungry : FirewoodStackBlock.isTorch(stack) && !lit && state.furnace().fuelCount() > 0));
        }
        if (state.kind() == Kind.OPEN_HEARTH) parts.add(new Part(BathMenu.STOVES, state.stoves() > 0 ? 176 : 24, 90, 34, 13, say("stoves")).noting(say(state.stoves() > 1 ? "stoves.good" : "stoves.lacking")));
        int[] tap = BathScene.tap(state.kind());
        parts.add(new Part(BathMenu.TAP, tap[0], tap[1], tap[2], tap[3], say("tap." + name(state.kind()))).noting(tapNote(state, now)));
        if (state.kind() == Kind.ARC) {
            parts.add(new Part(BathMenu.DIAL, 12, 6, 34, 72, say("dial")).noting(say("dial.note"), say("dial.boil")));
            parts.add(new Part(BathMenu.LEVER, BathScene.LEVER_X, 80, 30, 20, say(state.on() ? "lever.on" : "lever.off")).noting(state.electrode() <= 0 ? say("lever.electrode") : say("lever.arcs", ArcBath.arcs(state.electrode()), Math.round(ArcBath.ratedWatts(state.electrode()) / 1000)), say("lever.note")));
        }
        if (cursor >= 0) {
            LadleTrial.Plan after = ladle(plan.at(cursor));
            parts.add(new Part(BathMenu.LADLE, BathScene.DEST_X + 4, 7, state.kind() == Kind.PUDDLING ? 100 : 58, 91, say(state.kind() == Kind.PUDDLING ? "after.balls" : "after")).noting(afterNote(state, after)));
            parts.add(new Part(BathMenu.TEST, BathScene.DEST_X + 61, 36, 40, 26, say("test")).noting(testNote(plan.at(cursor))));
        }
        parts.add(new Part(BathMenu.CHART, BathScene.CHART_X, BathScene.CHART_Y - 2, BathScene.CHART_W, BathScene.CHART_H + 2, say("chart")).noting(chartNote(state, plan, cursor)));
        return parts;
    }

    private static String name(Kind kind) {
        return kind.name().toLowerCase(java.util.Locale.ROOT);
    }

    private boolean takes(BathState state, ItemStack stack) {
        if (stack.is(IronworksModule.SAMPLING_SPOON.get())) return !(state.bath() instanceof SteelTrial.Arc arc) || ArcBath.steel(arc.furnace());
        return state.kind() == Kind.PUDDLING && stack.is(IronworksModule.RABBLE.get()) || state.with(stack, time()) != state;
    }

    private static Component[] poolNote(BathState state, Moment now) {
        List<Component> lines = new ArrayList<>();
        if (state.bath() instanceof SteelTrial.Arc arc && ArcBath.steel(arc.furnace())) {
            lines.add(say("refine." + now.stage().name().toLowerCase(java.util.Locale.ROOT)));
            lines.add(say("slag." + now.reading().slag().key()));
            lines.add(say("pool.how.steel"));
            return lines.toArray(Component[]::new);
        }
        String kind = name(state.kind());
        lines.add(say("stage." + (now.stage() == Stage.CARBON || now.stage() == Stage.SOLID ? now.stage().name().toLowerCase(java.util.Locale.ROOT) + "." + kind : now.stage().name().toLowerCase(java.util.Locale.ROOT))));
        if (state.kind() == Kind.CONVERTER) {
            if (!state.working() && now.stage() != Stage.EMPTY && now.stage() != Stage.FROZEN) lines.add(say("converter.no_blast"));
            if (state.lining() < .25) lines.add(say("converter.lining"));
        }
        lines.add(say("pool.how." + kind));
        if (state.kind() != Kind.ARC) lines.add(say("pool.spoon"));
        else lines.add(say(state.lagged() <= 0 ? "pool.bare" : "pool.lagged", Math.round(6 * state.lagged())));
        return lines.toArray(Component[]::new);
    }

    private static Component[] tapNote(BathState state, Moment now) {
        if (now.stage() == Stage.FROZEN) return new Component[] {say("tap.frozen")};
        if (state.pours()) return new Component[] {say("tap.now", grade(now))};
        return new Component[] {say(now.stage() == Stage.EMPTY ? "tap.empty" : "tap.not_yet." + name(state.kind()))};
    }

    private static Component[] afterNote(BathState state, LadleTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        if (state.kind() == Kind.PUDDLING) return new Component[] {say("after.balls.note")};
        if (!state.ladle()) {
            lines.add(say("after.no_ladle." + name(state.kind())));
            lines.add(say("after.bars", plan.bars(), plan.heads()));
            return lines.toArray(Component[]::new);
        }
        if (plan.runs() == 0) lines.add(say("after.sets_at_once"));
        else lines.add(say("after.runs", TrialWords.time(plan.runs())));
        if (plan.left() > 1) lines.add(say("after.spills"));
        if (plan.casts() < 0) {
            lines.add(say("after.bars", plan.bars(), plan.heads()));
            lines.add(say("after.hand"));
        } else if (plan.strand() == SteelCasting.Strand.THIN) {
            lines.add(say("after.thin"));
        } else if (plan.strand() == SteelCasting.Strand.LIQUID) {
            lines.add(say("after.liquid"));
        } else {
            int stuck = (int) Math.round(plan.stuck() / Steelmaking.INGOT_FE_MOL);
            lines.add(stuck > 0 ? say("after.stuck", TrialWords.time(plan.casts()), stuck) : say("after.casts", TrialWords.time(plan.casts())));
            if (plan.strand() == SteelCasting.Strand.BULGING) lines.add(say("after.bulging"));
        }
        return lines.toArray(Component[]::new);
    }

    private static Component grade(Moment at) {
        return say("grade." + BathScene.grade(at.carbon()));
    }

    private static Component[] testNote(Moment at) {
        List<Component> lines = new ArrayList<>(List.of(grade(at)));
        if (at.oxide() > Steelmaking.OVERBLOWN_OXIDE_PERCENT) lines.add(say("test.burnt"));
        else if (torn(at)) lines.add(say("test.hot_short"));
        if (IronProperties.coldShortFactor(at.phosphorus()) < .9) lines.add(say("test.cold_short"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] chartNote(BathState state, SteelTrial.Plan plan, int cursor) {
        List<Component> lines = new ArrayList<>();
        if (plan.at(0).stage() == Stage.EMPTY) return new Component[] {say("chart.empty")};
        boolean freezes = plan.moments().getLast().stage() == Stage.FROZEN;
        if (freezes) lines.add(say("chart.freezes", TrialWords.time(Math.max(1, plan.seconds()))));
        else if (cursor < 0) lines.add(say("chart.never." + name(state.kind())));
        else lines.add(cursor == 0 ? say("chart.now", grade(plan.at(0))) : say("chart.at", TrialWords.time(cursor * plan.step()), grade(plan.at(cursor))));
        if (refines(plan)) {
            Moment from = plan.at(0), at = plan.at(Math.max(0, cursor));
            if (at.phosphorus() > from.phosphorus() * 1.15 + .003) lines.add(say("chart.phosphorus"));
            long burnt = Math.round(10 * (from.kept() - at.kept()));
            if (burnt > 0) lines.add(say("chart.burns", burnt));
        }
        lines.add(say(refines(plan) ? "chart.refining" : "chart.lines"));
        lines.add(say("chart.how"));
        return lines.toArray(Component[]::new);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.steel_bath." + key, args);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        BathState state = menu.bath();
        switch (part.id()) {
            case BathMenu.LADLE, BathMenu.TEST, BathMenu.STOVES -> { }
            case BathMenu.CHART -> {
                drag(part, button, x, y);
                return true;
            }
            case BathMenu.DIAL -> {
                dragging = true;
                drag(part, button, x, y);
                return true;
            }
            case BathMenu.POOL -> {
                if (state.kind() == Kind.PUDDLING && (held.isEmpty() || held.is(IronworksModule.RABBLE.get()))) {
                    stirring = true;
                    send(BathMenu.POOL, button, 0);
                    return true;
                }
                if (held.isEmpty()) return false;
                int[] at = BathScene.pool(state.kind());
                if (part.accepts().test(held)) send(part.id(), button, 0); else bounce(held, at[0] + at[2] / 2, at[1] + 6);
            }
            default -> send(part.id(), button, 0);
        }
        return false;
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        if (part.id() == BathMenu.CHART) {
            SteelTrial.Plan plan = plan();
            if (plan.firstPour() >= 0) aim(BathScene.pointAt(x, plan.moments().size()), plan);
        } else if (part.id() == BathMenu.DIAL) {
            grip = ElectricHeat.clampArc(BathScene.dialK(y));
            grippedAt = Util.getMillis();
        }
        repaint();
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        stirring = false;
        if (dragging) send(BathMenu.DIAL, 0, (int) Math.round(grip));
        dragging = false;
    }

    /** 按住就一直搅：上一下快管不住了再搅下一下。 */
    @Override
    protected void containerTick() {
        super.containerTick();
        if (stirring && !menu.bath().working()) {
            if (menu.bath().bath() instanceof SteelTrial.Puddling puddling && (puddling.inside().progress() >= 1 || !puddling.inside().fluid(puddling.furnace().temperature()))) stirring = false;
            else if (minecraft != null && minecraft.level != null && minecraft.level.getGameTime() % 5 == 0) send(BathMenu.POOL, 0, 0);
        }
    }
}
