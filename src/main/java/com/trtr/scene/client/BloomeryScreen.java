package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.bloomery.BloomeryBlockEntity;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryTrial;
import com.trtr.process.FurnaceModel;
import com.trtr.process.ShaftFurnace;
import com.trtr.scene.BloomeryMenu;
import com.trtr.scene.BloomeryScene;
import com.trtr.scene.BloomeryState;
import com.trtr.scene.CrucibleMenu;
import com.trtr.scene.CrucibleScene.Blower;
import com.trtr.scene.SceneCanvas;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** 块炼炉的界面：画面见 {@link BloomeryScene}，试算见 {@link BloomeryTrial}，动作见 {@link BloomeryMenu}。 */
public final class BloomeryScreen extends SceneScreen<BloomeryMenu> {
    private static final int REPLAN_MILLIS = 250, ECHO = 250;

    /** 试算的是哪一炉：状态，加上还没放下去的几份料。 */
    private record Planned(BloomeryState state, ItemStack offered, int pieces) {}

    private final BellowsView[] bags = {new BellowsView(), new BellowsView(), new BellowsView()};
    private BloomeryTrial.Plan plan;
    private Planned planned;
    private long plannedAt, pumpedAt;
    private double shownK = Double.NaN, paintedAt;
    private int pumping = -1, refusals = -1;

    public BloomeryScreen(BloomeryMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 试算

    /** 拿着、指着的料会码成几份；放不下、不是炉料是 0。 */
    private int offered() {
        return Math.min(candidate().getCount(), BloomeryMenu.fits(menu.bloomery(), candidate()));
    }

    private BloomeryTrial.Plan plan() {
        BloomeryState state = menu.bloomery();
        int pieces = offered();
        ItemStack offered = pieces == 0 ? ItemStack.EMPTY : candidate();
        long now = Util.getMillis();
        boolean same = plan != null && planned.state == state && planned.pieces == pieces && ItemStack.isSameItemSameComponents(planned.offered, offered);
        if (!same && (plan == null || now - plannedAt >= REPLAN_MILLIS)) {
            plan = (pieces == 0 ? state : state.with(Compositions.of(offered), BloomeryModule.reducibility(offered), pieces)).trial();
            planned = new Planned(state, offered.copy(), pieces);
            plannedAt = now;
        }
        return plan;
    }

    // ---- 画面

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        BloomeryState state = menu.bloomery();
        BloomeryTrial.Plan plan = plan();
        double target = state.kelvin();
        shownK = Double.isNaN(shownK) || t < paintedAt ? target : shownK + (target - shownK) * Math.min(1, (t - paintedAt) * 3);
        paintedAt = t;
        ShaftFurnace shaft = state.shaft();
        List<BloomeryScene.Layer> layers = new ArrayList<>();
        for (int i = 0; i < shaft.layerCount(); i++) layers.add(look(shaft.layers().get(i), BloomeryRules.shaftK(shownK, i)));
        int offered = offered();
        boolean onTop = true;
        BloomeryScene.Layer ghost = null;
        if (offered > 0) {
            ShaftFurnace more = state.with(Compositions.of(candidate()), BloomeryModule.reducibility(candidate()), offered).shaft();
            onTop = more.layerCount() > shaft.layerCount();
            ghost = look(more.layers().getLast(), 293);
        }
        List<BloomeryScene.Bellow> bellows = new ArrayList<>();
        long now = Util.getMillis();
        for (int i = 0; i < state.bellows().size() && i < bags.length; i++) {
            BlockState block = bellows(i);
            if (block != null) bellows.add(new BloomeryScene.Bellow(BellowsView.blower(block), bags[i].sunk(block, now)));
        }
        boolean heating = plan.state() == BloomeryTrial.State.HEATING || plan.state() == BloomeryTrial.State.EMPTY, lit = state.furnace().isLit();
        boolean press = lit && !heating && shaft.activeBellows() == 0 && !state.doorOpen() && shaft.layerCount() > 0;
        BloomeryScene.paint(canvas, t, new BloomeryScene.View(shownK, lit, state.height(), layers, shaft.fallen(), ghost, onTop, plan.charcoal(),
                shaft.slagLevel(), shaft.bloomIronMol(), plan.ironMol(), plan.state() == BloomeryTrial.State.COLD ? BloomeryRules.Outcome.COLD : plan.outcome(), state.doorOpen(),
                shaft.slagLevel() >= BloomeryTrial.TAP_AT && state.kelvin() >= BloomeryRules.SLAG_FREEZE_K, plan.taps(), bellows, press,
                plan.state() == BloomeryTrial.State.DONE ? new double[0] : new double[] {heating ? BloomeryRules.HOT_THROUGH_K : BloomeryTrial.SLAG_RUNS_K},
                shaft.layerCount() == 0 ? 0 : plan.peakK()));
    }

    /** 矿走到哪一步看颜色：铁锈红是还没动的赤铁矿，发黑是夺走了一部分氧，见灰亮是成了金属。 */
    private static BloomeryScene.Layer look(ShaftFurnace.Layer layer, double kelvin) {
        Mixture solids = layer.solids();
        double metal = BloomeryRules.metallicIronMol(solids), all = metal + BloomeryRules.oreIronMol(solids);
        double black = all <= 1e-9 ? 0 : (solids.amountOf(IronChemistry.WUSTITE) + 3 * solids.amountOf(TRTRSubstances.MAGNETITE)) / all;
        return new BloomeryScene.Layer(layer.fuel(), layer.ore(), layer.flux(), kelvin, all <= 1e-9 ? 0 : metal / all, Math.min(1, black));
    }

    private BlockState bellows(int index) {
        var at = menu.bloomery().bellows().get(index);
        if (at.isEmpty() || minecraft == null || minecraft.level == null) return null;
        // Where it stands comes from the server; this world may not have it yet, or no longer.
        BlockState block = minecraft.level.getBlockState(at.get());
        return block.getBlock() instanceof com.trtr.block.Bellows ? block : null;
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        BloomeryState state = menu.bloomery();
        BloomeryTrial.Plan plan = plan();
        int top = (int) (BloomeryScene.FLOOR - BloomeryScene.LAYER * state.shaft().layerCount());
        if (plan.charcoal() > 0 && offered() == 0) count(graphics, plan.charcoal(), BloomeryScene.RIGHT - 2, top - 2, true);
        int ingots = ingots(plan);
        if (ingots > 0) count(graphics, ingots, BloomeryScene.PROMISE_X + BloomeryScene.PROMISE_W - 4, BloomeryScene.PROMISE_Y + BloomeryScene.PROMISE_H - 3, false);
        if (state.highK() > 0) {
            String reading = state.lowK() == state.highK() ? state.lowK() + " K" : state.lowK() + "–" + state.highK() + " K";
            graphics.drawString(font, reading, BloomeryScene.SCALE_X + 4 - font.width(reading) / 2, BloomeryScene.SCALE_BOTTOM + 3, 0xFFFFF5DA, true);
        }
    }

    private static int ingots(BloomeryTrial.Plan plan) {
        double iron = plan.state() == BloomeryTrial.State.CAST ? plan.castMol() : plan.ironMol();
        return (int) Math.round(iron / BlastFurnaceRules.INGOT_FE_MOL);
    }

    // ---- 部件和说明

    @Override
    protected int next() {
        BloomeryState state = menu.bloomery();
        if (state.shaft().hasBloom()) return state.doorOpen() ? BloomeryMenu.HEARTH : BloomeryMenu.DOOR;
        if (state.shaft().choked()) return BloomeryMenu.NOTCH;
        if (state.shaft().burdenCarbonMol() <= 0) return BloomeryMenu.COLUMN;
        if (state.bellows().stream().allMatch(java.util.Optional::isEmpty)) return BloomeryMenu.BELLOWS;
        return plan().charcoal() > 0 ? BloomeryMenu.COLUMN : state.furnace().isLit() ? -1 : BloomeryMenu.HEARTH;
    }

    @Override
    protected List<Part> parts() {
        BloomeryState state = menu.bloomery();
        BloomeryTrial.Plan plan = plan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        List<Part> parts = new ArrayList<>();
        int mouth = BloomeryScene.mouthY(state.height());
        parts.add(new Part(BloomeryMenu.COLUMN, BloomeryScene.LEFT - 1, mouth - 8, BloomeryScene.RIGHT - BloomeryScene.LEFT + 2, BloomeryScene.FLOOR - mouth + 6, say("column"))
                .noting(columnNote(state, plan)).taking(stack -> BloomeryMenu.fits(state, stack) > 0));
        boolean bloom = state.shaft().hasBloom(), lit = state.furnace().isLit();
        Part hearth = new Part(BloomeryMenu.HEARTH, BloomeryScene.LEFT - 1, BloomeryScene.FLOOR, BloomeryScene.RIGHT - BloomeryScene.LEFT + 2, 28, say("hearth"))
                .noting(hearthNote(state, plan)).taking(stack -> FirewoodStackBlock.isTorch(stack) && !lit && state.shaft().burdenCarbonMol() > 0
                        || state.doorOpen() && (bloom && BloomeryMenu.freeTongs(stack) || BloomeryBlockEntity.isPoker(stack)));
        parts.add(bloom && state.doorOpen() ? hearth.holding(new ItemStack(ForgeModule.IRON_BLOOM.get())) : hearth);
        int shown = 0;
        for (int i = 0; i < state.bellows().size() && i < bags.length; i++) {
            if (state.bellows().get(i).isEmpty()) continue;
            boolean first = shown == 0;
            Blower blower = BellowsView.blower(bellows(i));
            parts.add(new Part(BloomeryMenu.BELLOWS + i, first ? 12 : BloomeryScene.spareX(shown), first ? 50 : BloomeryScene.SPARE_Y, first ? 104 : BloomeryScene.SPARE_W,
                    first ? 92 : BloomeryScene.SPARE_H, say("bellows")).noting(say("bellows." + (blower == Blower.SHAFT ? "shaft" : "hand")), blastNote(plan)));
            shown++;
        }
        if (shown == 0) parts.add(new Part(BloomeryMenu.BELLOWS, 12, 50, 104, 92, say("bellows.none")).noting(say(state.bellows().isEmpty() ? "bellows.no_tuyere" : "bellows.none.note")));
        if (state.door()) parts.add(new Part(BloomeryMenu.DOOR, 206, 95, state.doorOpen() ? 56 : 26, 29, say(state.doorOpen() ? "door.open" : "door")).noting(say(state.doorOpen() ? "door.open.note" : "door.note")));
        List<Component> slag = new ArrayList<>(List.of(say(state.shaft().choked() ? "notch.choked" : "notch.note")));
        if (plan.firstTap() >= 0) slag.add(say("notch.when", TrialWords.time(plan.firstTap()), plan.taps()));
        parts.add(new Part(BloomeryMenu.NOTCH, 205, 125, 58, 21, say("notch")).noting(slag.toArray(Component[]::new)).taking(BloomeryBlockEntity::isPoker));
        parts.add(new Part(BloomeryMenu.SCALE, 259, 5, 28, 115, say("scale", TrialWords.glow(state.kelvin()))).noting(
                say(plan.state() == BloomeryTrial.State.HEATING ? "scale.through" : "scale.runs"), say("scale.reach", TrialWords.glow(plan.peakK()))));
        parts.add(new Part(BloomeryMenu.PROMISE, BloomeryScene.PROMISE_X, BloomeryScene.PROMISE_Y, BloomeryScene.PROMISE_W, BloomeryScene.PROMISE_H, say("promise"))
                .noting(promiseNote(plan)));
        return parts;
    }

    private static Component[] columnNote(BloomeryState state, BloomeryTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        switch (plan.state()) {
            case EMPTY -> lines.add(say("column.empty"));
            case HEATING -> lines.add(plan.charcoal() > 0 ? say("column.warm_short", plan.charcoal()) : say("column.warm", TrialWords.time(plan.seconds())));
            case DONE -> lines.add(say("column.done"));
            case COLD -> lines.add(say(state.kelvin() < BloomeryRules.HOT_THROUGH_K ? "column.cold_start" : "column.cold"));
            case CAST -> lines.add(say("column.cast"));
            default -> lines.add(say("column.good", TrialWords.time(plan.seconds())));
        }
        if (plan.charcoal() > 0 && plan.state() != BloomeryTrial.State.HEATING) lines.add(say("column.short", plan.charcoal()));
        if (plan.chilled() > 0 && plan.state() == BloomeryTrial.State.GOOD) lines.add(say("column.chilled", plan.chilled()));
        lines.add(say("column.how"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] hearthNote(BloomeryState state, BloomeryTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        boolean bloom = state.shaft().hasBloom(), lit = state.furnace().isLit();
        if (bloom && state.doorOpen()) lines.add(say(Workpieces.tooHotToTouch(state.kelvin()) ? "hearth.tongs" : "hearth.bare_hand"));
        else if (bloom && plan.state() == BloomeryTrial.State.DONE) lines.add(say("column.done"));
        if (!lit && state.shaft().burdenCarbonMol() > 0) lines.add(say("hearth.light"));
        if (state.doorOpen()) lines.add(say("hearth.rake"));
        if (lines.isEmpty()) lines.add(say(lit ? "hearth.lit" : "column.empty"));
        return lines.toArray(Component[]::new);
    }

    private static Component blastNote(BloomeryTrial.Plan plan) {
        return switch (plan.state()) {
            case GOOD, COLD, CAST, SHORT -> say("bellows.falls", TrialWords.time(plan.seconds()));
            default -> say("bellows.warms");
        };
    }

    private static Component[] promiseNote(BloomeryTrial.Plan plan) {
        if (plan.state() == BloomeryTrial.State.EMPTY || plan.state() == BloomeryTrial.State.HEATING) return new Component[] {say("promise.none")};
        String key = plan.state() == BloomeryTrial.State.COLD ? "cold" : switch (plan.outcome()) {
            case WROUGHT -> "wrought";
            case STEELY -> "steely";
            case CAST_IRON -> "cast";
            default -> "cold";
        };
        int ingots = ingots(plan);
        return ingots > 0 && !key.equals("cold") ? new Component[] {say("promise." + key), say("promise.iron", ingots)} : new Component[] {say("promise." + key)};
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.bloomery." + key, args);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        if (part.id() >= BloomeryMenu.BELLOWS) {
            if (menu.bloomery().blowers() == 0) return false;
            pumping = part.id() - BloomeryMenu.BELLOWS;
            pump();
            return true;
        }
        switch (part.id()) {
            case BloomeryMenu.SCALE, BloomeryMenu.PROMISE -> { }
            case BloomeryMenu.COLUMN -> {
                if (held.isEmpty()) return false;
                if (part.accepts().test(held)) send(part.id(), button, 0);
                else bounce(held, (BloomeryScene.LEFT + BloomeryScene.RIGHT) / 2, BloomeryScene.mouthY(menu.bloomery().height()));
            }
            default -> send(part.id(), button, 0);
        }
        return false;
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        pumping = -1;
    }

    /** 按住就接着压：上一口风快用完了再压下一下。 */
    @Override
    protected void containerTick() {
        super.containerTick();
        if (pumping >= 0 && menu.bloomery().furnace().blastSeconds() <= FurnaceModel.BLAST_PER_PUMP) pump();
    }

    private void pump() {
        long now = Util.getMillis();
        BlockState bellows = pumping < menu.bloomery().bellows().size() ? bellows(pumping) : null;
        if (now - pumpedAt < ECHO || !CrucibleMenu.pressable(bellows)) return;
        pumpedAt = now;
        send(BloomeryMenu.BELLOWS + pumping, 0, 0);
        if (!menu.bloomery().furnace().isLit()) { // the blast has no fire to feed
            bump(BloomeryMenu.HEARTH);
            pumping = -1;
        }
    }
}
