package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.component.Compositions;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.lime.LimeModule;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastFurnaceRules.State;
import com.trtr.process.BlastTrial;
import com.trtr.scene.BlastMenu;
import com.trtr.scene.BlastScene;
import com.trtr.scene.BlastState;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 高炉的界面：画面见 {@link BlastScene}，试算见 {@link BlastTrial}，动作见 {@link BlastMenu}。 */
public final class BlastScreen extends SceneScreen<BlastMenu> {
    /** 炉缸满到这个份上，就该放了。 */
    private static final double DUE = .75;

    private record Planned(BlastState state, ItemStack offered, boolean carried) {}

    private BlastTrial.Plan plan;
    private List<Burden> shown = List.of();
    private Planned planned;
    private int refusals = -1;

    public BlastScreen(BlastMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 试算

    /** 手边的那一种；没有就是空的。 */
    private ItemStack own(int kind) {
        ItemStack candidate = candidate();
        if (BlastFurnaceBlockEntity.chargeKind(candidate) == kind) return candidate;
        for (Slot slot : menu.slots) if (BlastFurnaceBlockEntity.chargeKind(slot.getItem()) == kind) return slot.getItem();
        return ItemStack.EMPTY;
    }

    /** 拿着就是整摞，只是指着的是 Shift 一下会送进去的那几件。 */
    private BlastTrial.Plan plan() {
        BlastState state = menu.blast();
        ItemStack candidate = candidate();
        int kind = BlastFurnaceBlockEntity.chargeKind(candidate);
        boolean carried = !menu.getCarried().isEmpty();
        if (plan == null || planned.state != state || planned.carried != carried || !ItemStack.matches(planned.offered, candidate)) {
            var coke = BlastMenu.coke(own(1));
            var flux = BlastMenu.flux(own(2));
            BlastTrial.Plan now = state.trial(state.column(), coke, flux);
            shown = state.column();
            if (kind >= 0) {
                int pieces = carried ? candidate.getCount() : Math.min(candidate.getCount(), Math.max(1, kind == 1 ? now.coke() : kind == 2 ? now.flux() : 1));
                shown = state.with(Compositions.of(candidate), kind, pieces);
                now = state.trial(shown, coke, flux);
            }
            plan = now;
            planned = new Planned(state, candidate.copy(), carried);
        }
        return plan;
    }

    // ---- 画面

    private static BlastScene.Layer look(Burden batch, State state) {
        double full = BlastFurnaceBlockEntity.LAYER_MOL;
        return new BlastScene.Layer(batch.ore().totalMoles() / full, batch.coke().totalMoles() / full, batch.flux().totalMoles() / full, state);
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        BlastState state = menu.blast();
        BlastTrial.Plan plan = plan();
        int present = state.column().size();
        List<BlastScene.Layer> layers = new ArrayList<>();
        for (int i = 0; i < present; i++) {
            // The batch under the one being added is judged as it stands now; the one on top as it will be.
            layers.add(look(state.column().get(i), i < plan.layers().size() ? plan.layers().get(i).state() : State.IDLE));
        }
        boolean more = shown.size() > present || present > 0 && shown.getLast() != state.column().getLast();
        double pig = Double.NaN;
        for (BlastTrial.Layer layer : plan.layers()) {
            if (layer.ironMol() <= 1e-9) continue;
            pig = layer.silicon();
            break;
        }
        double iron = state.ironMol() / BlastFurnaceBlockEntity.HEARTH_IRON_MOL, slag = state.slagMol() / BlastFurnaceBlockEntity.HEARTH_SLAG_MOL;
        double reach = plan.top() == null || plan.top().hearthK() < 800 ? 0 : plan.top().hearthK();
        BlastScene.paint(canvas, t, new BlastScene.View(state.height(), state.lit(), state.frozen(), state.warming(), state.hearthK(), state.ratio(), state.blastK(), state.tuyeres(),
                state.bell(), state.tapHole(), state.notch(), layers, iron, slag, state.basicity(), state.flare(), iron >= DUE, slag >= DUE,
                more ? look(shown.getLast(), State.IDLE) : null, shown.size() > present, pig, new double[] {BlastFurnaceRules.PIG_MELT_K}, reach));
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        BlastState state = menu.blast();
        BlastTrial.Plan plan = plan();
        // What the batch on top still lacks hangs beside the bell, as the thing itself and how many.
        int x = BlastScene.MIDDLE + 40;
        if (plan.coke() > 0) x = lacking(graphics, own(1).isEmpty() ? new ItemStack(IronworksModule.COKE.get()) : own(1), plan.coke(), x);
        if (plan.flux() > 0) lacking(graphics, own(2).isEmpty() ? new ItemStack(LimeModule.LIMESTONE_ITEM.get()) : own(2), plan.flux(), x);
        int ingots = (int) Math.round(plan.ironMol() / BlastFurnaceRules.INGOT_FE_MOL), held = (int) (state.ironMol() / BlastFurnaceRules.INGOT_FE_MOL);
        if (ingots > 0) count(graphics, ingots, BlastScene.PANEL_X + BlastScene.PANEL_W - 4, BlastScene.PIG_Y + BlastScene.PANEL_H - 3, false);
        if (held > 0) count(graphics, held, BlastScene.MIDDLE - 12, BlastScene.BED, false);
        if (state.highK() > 0) {
            String reading = state.lowK() == state.highK() ? state.lowK() + " K" : state.lowK() + "–" + state.highK() + " K";
            graphics.drawString(font, reading, BlastScene.SCALE_X + 4 - font.width(reading) / 2, BlastScene.SCALE_BOTTOM + 3, 0xFFFFF5DA, true);
        }
    }

    private int lacking(GuiGraphics graphics, ItemStack what, int number, int x) {
        ghost(graphics, what, x, 2);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200); // over the icon
        count(graphics, number, x + 20, 20, true);
        graphics.pose().popPose();
        return x + 24;
    }

    // ---- 部件和说明

    @Override
    protected List<Part> parts() {
        BlastState state = menu.blast();
        BlastTrial.Plan plan = plan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        List<Part> parts = new ArrayList<>();
        boolean frozen = state.frozen() && !state.lit();
        parts.add(new Part(BlastMenu.COLUMN, BlastScene.MIDDLE - 38, 0, 76, BlastScene.BOSH - 4, say("column")).noting(columnNote(state, plan))
                .taking(stack -> room(state, stack)));
        parts.add(new Part(BlastMenu.HEARTH, BlastScene.MIDDLE - 31, BlastScene.BOSH - 2, 62, 42, say(frozen ? "hearth.frozen" : "hearth")).noting(hearthNote(state, plan))
                .taking(stack -> FirewoodStackBlock.isTorch(stack) && !state.lit() && !state.frozen() && !state.column().isEmpty()));
        parts.add(new Part(BlastMenu.BLAST, 14, 34, 104, 76, say("blast")).noting(blastNote(state)));
        if (state.tapHole()) parts.add(new Part(BlastMenu.TAP, 74, 128, 56, 20, say("tap")).noting(tapNote(state, plan)));
        if (state.notch()) parts.add(new Part(BlastMenu.NOTCH, 195, 116, 58, 32, say("notch")).noting(slagNote(state, plan)));
        parts.add(new Part(BlastMenu.SCALE, 259, 5, 28, 138, say("scale", TrialWords.glow(state.hearthK()))).noting(say("scale.note")));
        parts.add(new Part(BlastMenu.PIG, BlastScene.PANEL_X, BlastScene.PIG_Y, BlastScene.PANEL_W, BlastScene.PANEL_H, say("pig")).noting(pigNote(plan)));
        parts.add(new Part(BlastMenu.THREAD, BlastScene.PANEL_X, BlastScene.THREAD_Y, BlastScene.PANEL_W, BlastScene.PANEL_H, say("thread")).noting(
                say("thread." + (Double.isNaN(state.basicity()) ? "none" : state.basicity() < .8 ? "glassy" : state.basicity() <= 1.3 ? "runny" : "stony"))));
        return parts;
    }

    private static boolean room(BlastState state, ItemStack stack) {
        int kind = BlastFurnaceBlockEntity.chargeKind(stack);
        return kind >= 0 && state.bell() && state.columnMol() + Compositions.of(stack).totalMoles() <= state.capacityMol() + 1e-6;
    }

    private static Component[] columnNote(BlastState state, BlastTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        if (!state.bell()) lines.add(say("column.no_bell"));
        else if (!state.bellNear()) lines.add(say("column.far"));
        if (state.column().isEmpty()) lines.add(say("column.empty"));
        if (plan.coke() > 0) lines.add(say("column.coke", plan.coke()));
        if (plan.flux() > 0) lines.add(say("column.flux", plan.flux()));
        if (plan.tooBasic()) lines.add(say("column.basic"));
        int cold = (int) plan.layers().stream().filter(layer -> layer.state() == State.COLD).count();
        if (cold > 0 && plan.coke() == 0) lines.add(say("column.cold", cold));
        if (lines.isEmpty()) lines.add(say("column.good"));
        lines.add(say("column.how"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] hearthNote(BlastState state, BlastTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        lines.add(say("state." + state.state()));
        if (!state.floorNear()) lines.add(say("hearth.far"));
        if (!state.lit() && !state.frozen()) lines.add(say("hearth.light"));
        return lines.toArray(Component[]::new);
    }

    private static Component[] blastNote(BlastState state) {
        if (state.tuyeres() == 0) return new Component[] {say("blast.no_tuyere")};
        if (state.ratio() <= 0) return new Component[] {say("blast.none")};
        return new Component[] {say(state.blastK() > 400 ? "blast.hot" : "blast.cold"), say("blast.damper")};
    }

    private static Component[] tapNote(BlastState state, BlastTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        lines.add(state.refusal().getString().isEmpty() ? say("tap.ready") : state.refusal());
        if (plan.ironFull() >= 0 && state.ratio() > 0) lines.add(say("tap.when", TrialWords.time(plan.ironFull())));
        return lines.toArray(Component[]::new);
    }

    private static Component[] slagNote(BlastState state, BlastTrial.Plan plan) {
        List<Component> lines = new ArrayList<>(List.of(say("notch.note")));
        if (plan.slagFull() >= 0 && state.ratio() > 0) lines.add(say("notch.when", TrialWords.time(plan.slagFull())));
        return lines.toArray(Component[]::new);
    }

    private static Component[] pigNote(BlastTrial.Plan plan) {
        for (BlastTrial.Layer layer : plan.layers()) {
            if (layer.ironMol() > 1e-9) return new Component[] {say(layer.silicon() >= BlastFurnaceRules.GREY_SILICON ? "pig.grey" : "pig.white")};
        }
        return new Component[] {say("pig.none")};
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.blast." + key, args);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        switch (part.id()) {
            case BlastMenu.SCALE, BlastMenu.PIG, BlastMenu.THREAD, BlastMenu.BLAST -> { }
            case BlastMenu.COLUMN -> {
                if (held.isEmpty()) return false;
                if (part.accepts().test(held)) send(part.id(), button, 0); else bounce(held, BlastScene.MIDDLE, 12);
            }
            default -> send(part.id(), button, 0);
        }
        return false;
    }
}
