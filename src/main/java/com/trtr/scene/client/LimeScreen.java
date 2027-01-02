package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.component.FurnaceNbt;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KilnWares;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.lime.LimePieces;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceTrial;
import com.trtr.process.LimeRules;
import com.trtr.process.LimeTrial;
import com.trtr.process.WareFiring;
import com.trtr.scene.CrucibleMenu;
import com.trtr.scene.CrucibleScene.Blower;
import com.trtr.scene.LimeMenu;
import com.trtr.scene.LimeScene;
import com.trtr.scene.LimeState;
import com.trtr.scene.SceneCanvas;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** 石灰竖窑的界面：画面见 {@link LimeScene}，试算见 {@link LimeTrial}（料柱）和 {@link FurnaceTrial}（架子），动作见 {@link LimeMenu}。 */
public final class LimeScreen extends SceneScreen<LimeMenu> {
    private static final int ECHO = 250;
    private static final FurnaceTrial.Plan NOTHING = new FurnaceTrial.Plan(new double[0], FurnaceTrial.State.IDLE, FurnaceFuel.CHARCOAL, 0, new FurnaceTrial.Outcome(false, 0, 0, 0, false), 0);

    private final LimeTrial<ItemStack> burden = LimePieces.trial(), masonry = LimePieces.trial();
    private final WareFiring<ItemStack> firing = new WareFiring<>(KilnWares.RULES);
    private final Ahead<LimeTrial.Plan> plans = new Ahead<>(new LimeTrial.Plan(0, 0, 0, true));
    private final Ahead<FurnaceTrial.Plan> shelves = new Ahead<>(NOTHING);
    private final Ahead<LimeTrial.Thrift> thrifts = new Ahead<>(new LimeTrial.Thrift(0, 0));
    private final BellowsView bag = new BellowsView();
    private final List<ItemStack> pictured = new ArrayList<>();
    private final List<int[]> pictures = new ArrayList<>();
    private double[] shownK = {};
    private double paintedAt;
    private long pumpedAt;
    private boolean pumping;
    private int refusals = -1;

    public LimeScreen(LimeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 试算

    private LimeTrial.Plan plan() {
        LimeState state = menu.lime();
        return plans.ask(state, () -> state.column(burden));
    }

    private record Shelf(LimeState state, FurnaceFuel fuel) {}

    private FurnaceTrial.Plan shelfPlan() {
        LimeState state = menu.lime();
        FurnaceFuel offered = FurnaceBlockEntity.fuelOf(candidate()), fuel = offered != null ? offered : state.fuel();
        return shelves.ask(new Shelf(state, fuel), () -> state.shelf(firing, fuel));
    }

    /** 省不省炭只看窑砌成什么样，和天冷天热、里头装着什么无关。 */
    private LimeTrial.Thrift thrift() {
        LimeState state = menu.lime();
        CompoundTag kiln = FurnaceNbt.write(state.params());
        kiln.remove("ambient");
        kiln.remove("air");
        return state.capacity() == 0 ? new LimeTrial.Thrift(0, 0) : thrifts.ask(kiln, () -> masonry.thrift(state.capacity(), state.params()));
    }

    /** 还缺几份：料柱里有石头就按料柱算。 */
    private int missing() {
        return menu.lime().column().stones() > 0 ? plan().missing() : shelfPlan().missing();
    }

    // ---- 画面

    private BlockState bellows() {
        return BellowsView.at(minecraft == null ? null : minecraft.level, menu.lime().bellows().orElse(null));
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        LimeState state = menu.lime();
        FurnaceTrial.Plan shelf = shelfPlan();
        LimeTrial.Thrift thrift = thrift();
        double[] target = state.tierK();
        double step = Math.min(1, (t - paintedAt) * 3);
        if (shownK.length != target.length || t < paintedAt) shownK = target;
        for (int tier = 0; tier < target.length; tier++) shownK[tier] += (target[tier] - shownK[tier]) * step;
        paintedAt = t;

        List<LimeScene.Piece> column = new ArrayList<>();
        for (int i = 0; i < state.column().size(); i++) column.add(new LimeScene.Piece(kind(state.column().pieces().get(i)), state.column().baked(i)));
        ItemStack candidate = candidate();
        int offered = hoveredPart() >= 0 && hoveredPart() < LimeMenu.COLUMN ? 0 : state.wanted(candidate), ghostSlot = offered > 0 ? -1 : ghostSlot(state, candidate);
        List<LimeScene.Kind> ghosts = offered == 0 ? List.of() : java.util.Collections.nCopies(offered, kind(candidate));
        FurnaceModel furnace = state.furnace();
        int wood = furnace.fuelCount(FurnaceFuel.FIREWOOD) + furnace.fuelCount(FurnaceFuel.GREEN_FIREWOOD);
        boolean stones = state.column().stones() > 0, lit = furnace.isLit() && furnace.burning() != null;
        BlockState bellows = bellows();
        LimeScene.paint(canvas, t, new LimeScene.View(shownK, lit, state.capacity() > 0, column, ghosts, state.going() && state.column().size() < state.capacity(), wares(state),
                ghostSlot < 0 ? null : ItemPictures.of(candidate), ghostSlot, wood, furnace.fuelCount() - wood, missing(),
                state.ash() + furnace.burntCount(FurnaceFuel.FIREWOOD) / (double) LimeRules.FIREWOOD_PER_ASH, state.drawn().stream().mapToInt(ItemStack::getCount).sum(),
                stones ? new double[] {LimeTrial.CALCINES_K} : shelf.needs(), state.fuelled() ? state.params().targetK(stones ? FurnaceFuel.CHARCOAL : shelf.fuel(), false) : 0,
                thrift.once(), thrift.going(), state.going() && column.size() * 2 >= state.capacity(), bellows == null ? null : BellowsView.blower(bellows), bag.sunk(bellows, Util.getMillis())));
    }

    private static LimeScene.Kind kind(ItemStack piece) {
        return LimePieces.RULES.fuel(piece) != null ? LimeScene.Kind.COAL : piece.is(LimeModule.MARLY_LIMESTONE_ITEM.get()) ? LimeScene.Kind.MARL
                : LimePieces.RULES.stone(piece) ? LimeScene.Kind.STONE : LimeScene.Kind.LIME;
    }

    private static boolean ware(ItemStack stack) {
        return !stack.isEmpty() && FurnaceBlockEntity.fuelOf(stack) == null && (LimePieces.RULES.stone(stack) || KilnRecipes.accepts(stack));
    }

    /** 拿着、指着的坯会新占哪一格；放不下、只是往同类里添是 −1。 */
    private int ghostSlot(LimeState state, ItemStack candidate) {
        if (!ware(candidate)) return -1;
        int hovered = hoveredPart();
        if (!menu.getCarried().isEmpty() && hovered >= 0 && hovered < state.shelf().size()) return state.shelf().get(hovered).isEmpty() ? hovered : -1;
        for (int slot = 0; slot < state.shelf().size(); slot++) {
            if (state.shelf().get(slot).isEmpty()) return slot;
            if (menu.getCarried().isEmpty() && ItemStack.isSameItemSameComponents(state.shelf().get(slot), candidate)) return -1;
        }
        return -1;
    }

    /** 架子上画什么；物品没换就不重画它的图标。 */
    private List<LimeScene.Ware> wares(LimeState state) {
        List<LimeScene.Ware> out = new ArrayList<>();
        for (int slot = 0; slot < state.shelf().size(); slot++) {
            ItemStack stack = state.shelf().get(slot);
            if (slot == pictured.size()) {
                pictured.add(ItemStack.EMPTY);
                pictures.add(null);
            }
            if (!ItemStack.isSameItemSameComponents(pictured.get(slot), stack)) {
                pictured.set(slot, stack);
                pictures.set(slot, stack.isEmpty() ? null : ItemPictures.of(stack));
            }
            out.add(stack.isEmpty() ? null : new LimeScene.Ware(pictures.get(slot), state.baked(slot)));
        }
        return out;
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        LimeState state = menu.lime();
        boolean mouth = state.capacity() > 0;
        for (int slot = 0; slot < state.shelf().size(); slot++) {
            int pieces = state.shelf().get(slot).getCount();
            int[] at = LimeScene.slot(slot, state.shelf().size(), state.tiers(), mouth);
            if (pieces > 1) count(graphics, pieces, at[0] + (at[2] + 16) / 2 + 1, at[1] + at[3] - 1, false);
        }
        int missing = missing(), bed = state.furnace().fuelCount();
        if (missing > 0) count(graphics, missing, 194, 128, true); else if (bed > 0) count(graphics, bed, 184, 144, false);
        int lime = state.drawn().stream().mapToInt(ItemStack::getCount).sum();
        if (lime > 0) count(graphics, lime, LimeScene.LIME_X + LimeScene.LIME_W - 2, LimeScene.LIME_Y + LimeScene.LIME_H - 2, false);
        if (state.ash() > 1) count(graphics, state.ash(), 212, 143, false);
        if (mouth) {
            LimeTrial.Thrift thrift = thrift();
            number(graphics, thrift.once(), LimeScene.pileX(0), 0xFFD9B889);
            number(graphics, thrift.going(), LimeScene.pileX(1), 0xFFFFE19A);
        }
        if (state.highK() > 0) {
            String reading = state.lowK() == state.highK() ? state.lowK() + " K" : state.lowK() + "–" + state.highK() + " K";
            graphics.drawString(font, reading, LimeScene.SCALE_X + 4 - font.width(reading) / 2, LimeScene.SCALE_BOTTOM - 105, 0xFFFFF5DA, true);
        }
    }

    private void number(GuiGraphics graphics, double charcoal, int x, int colour) {
        if (charcoal > 0) fitted(graphics, Component.literal(one(charcoal)), x, LimeScene.BOARD_Y + 5, 17, .5, colour);
    }

    private static String one(double number) {
        return String.format(Locale.ROOT, "%.1f", number);
    }

    // ---- 部件和说明

    @Override
    protected int next() {
        LimeState state = menu.lime();
        boolean empty = state.column().pieces().isEmpty() && state.shelf().stream().allMatch(ItemStack::isEmpty);
        if (!state.drawn().isEmpty() && empty) return LimeMenu.LIME;
        if (empty) return state.capacity() > 0 ? LimeMenu.COLUMN : 0;
        return state.furnace().isLit() ? -1 : state.column().stones() > 0 && !state.fuelled() ? LimeMenu.COLUMN : LimeMenu.FIRE;
    }

    @Override
    protected List<Part> parts() {
        LimeState state = menu.lime();
        LimeTrial.Plan plan = plan();
        FurnaceTrial.Plan shelf = shelfPlan();
        if (menu.refusals() != refusals) {
            if (refusals >= 0) bump(menu.refused());
            refusals = menu.refusals();
        }
        boolean lit = state.furnace().isLit(), mouth = state.capacity() > 0, stones = state.column().stones() > 0;
        List<Part> parts = new ArrayList<>();
        for (int slot = 0; slot < state.shelf().size(); slot++) {
            ItemStack present = state.shelf().get(slot);
            int[] at = LimeScene.slot(slot, state.shelf().size(), state.tiers(), mouth);
            parts.add(new Part(slot, at[0], at[1], at[2], at[3], say("slot")).holding(present).noting(slotNote(state, shelf, slot))
                    .taking(stack -> ware(stack) && (present.isEmpty() || ItemStack.isSameItemSameComponents(present, stack) && present.getCount() < 16)));
        }
        int top = LimeScene.mouthY(Math.max(1, state.tiers()));
        if (mouth) {
            parts.add(new Part(LimeMenu.COLUMN, LimeScene.MIDDLE - 1, top - 8, LimeScene.RIGHT - LimeScene.MIDDLE + 2, LimeScene.FLOOR - top + 8, say("column"))
                    .noting(columnNote(state, plan)).taking(stack -> LimePieces.RULES.takes(stack) && state.column().size() < state.capacity()));
            LimeTrial.Thrift thrift = thrift();
            parts.add(new Part(LimeMenu.BOARD, LimeScene.BOARD_X, LimeScene.BOARD_Y, LimeScene.BOARD_W, LimeScene.BOARD_H, say("board")).noting(
                    thrift.once() > 0 ? say("board.once", one(thrift.once())) : say("board.never"), thrift.going() > 0 ? say("board.going", one(thrift.going())) : say("board.never"), say("board.why")));
        }
        boolean hungry = state.furnace().fuelCount() < state.params().fuelCapacity();
        List<Component> fire = new ArrayList<>();
        if (!stones && shelf.state() != FurnaceTrial.State.IDLE) fire.add(shelfNote(state, shelf));
        else if (stones) fire.add(columnNote(state, plan)[0]);
        else fire.add(say("fire.idle"));
        if (!lit && state.fuelled()) fire.add(say("fire.torch"));
        parts.add(new Part(LimeMenu.FIRE, 104, 116, 92, 30, say(lit ? "fire.stoke" : "fire")).noting(fire.toArray(Component[]::new))
                .taking(stack -> FurnaceBlockEntity.fuelOf(stack) != null ? hungry : FirewoodStackBlock.isTorch(stack) ? !lit && state.fuelled()
                        : stack.is(LifeModule.SALT.get()) && state.kelvin() >= LimeRules.Glaze.SALT.maturingK()));
        if (state.ash() > 0) parts.add(new Part(LimeMenu.ASH, 186, 124, 28, 22, say("ash")).noting(say("ash.note")));
        if (!state.drawn().isEmpty()) {
            parts.add(new Part(LimeMenu.LIME, LimeScene.LIME_X, LimeScene.LIME_Y, LimeScene.LIME_W, LimeScene.LIME_H, say("lime")).holding(state.drawn().getFirst()).noting(say("lime.note")));
        }
        if (bellows() != null) {
            parts.add(new Part(LimeMenu.BELLOWS, LimeScene.BELLOWS_X, LimeScene.BELLOWS_Y, 46, 42, say("bellows")).noting(
                    say(BellowsView.blower(bellows()) == Blower.SHAFT ? "bellows.shaft" : "bellows.hand"), say("bellows.note")));
        }
        parts.add(new Part(LimeMenu.SCALE, 257, 5, 28, 101, say("scale", TrialWords.glow(state.kelvin()))).noting(stones ? say("scale.lime") : say("scale.ware"), say("scale.tiers")));
        return parts;
    }

    private static Component[] columnNote(LimeState state, LimeTrial.Plan plan) {
        List<Component> lines = new ArrayList<>();
        if (state.column().stones() == 0) lines.add(say("column.empty"));
        else if (!plan.through()) lines.add(say("column.cold"));
        else if (plan.missing() > 0) lines.add(say("column.short", plan.missing(), TrialWords.time(plan.seconds())));
        else lines.add(say(state.furnace().isLit() ? "column.burning" : "column.ready", TrialWords.time(plan.seconds())));
        if (state.going()) lines.add(say("column.keep"));
        lines.add(say("column.how"));
        return lines.toArray(Component[]::new);
    }

    private Component shelfNote(LimeState state, FurnaceTrial.Plan plan) {
        List<Component> hotter = new ArrayList<>(List.of(say("hotter.bellows"), say("hotter.taller")));
        if (plan.fuel().wood()) hotter.addFirst(say("hotter.charcoal"));
        return TrialWords.of(plan, null, hotter, List.of(say("cooler.less")));
    }

    private Component[] slotNote(LimeState state, FurnaceTrial.Plan plan, int slot) {
        ItemStack stack = state.shelf().get(slot);
        if (stack.isEmpty()) return new Component[0];
        if (com.trtr.lime.KilnHearthBlockEntity.finished(stack)) return new Component[] {say("slot.done")};
        if (LimePieces.RULES.stone(stack) && state.capacity() > 0) return new Component[] {shelfNote(state, plan), say("slot.stone")};
        return new Component[] {shelfNote(state, plan)};
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("scene.trtr.lime_kiln." + key, args);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        switch (part.id()) {
            case LimeMenu.SCALE, LimeMenu.BOARD -> { }
            case LimeMenu.BELLOWS -> {
                pumping = true;
                pump();
                return true;
            }
            case LimeMenu.COLUMN -> {
                LimeState state = menu.lime();
                if (!held.isEmpty() && (button == 1 ? !part.accepts().test(held) : state.wanted(held) == 0)) bounce(held, (LimeScene.MIDDLE + LimeScene.RIGHT) / 2, LimeScene.mouthY(state.tiers()));
                else send(part.id(), button, 0);
            }
            default -> send(part.id(), button, 0);
        }
        return false;
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        pumping = false;
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (pumping && menu.lime().furnace().blastSeconds() <= FurnaceModel.BLAST_PER_PUMP) pump();
    }

    private void pump() {
        long now = Util.getMillis();
        if (now - pumpedAt < ECHO || !CrucibleMenu.pressable(bellows())) return;
        pumpedAt = now;
        send(LimeMenu.BELLOWS, 0, 0);
        if (!menu.lime().furnace().isLit()) { // the blast has no fire to feed
            bump(LimeMenu.FIRE);
            pumping = false;
        }
    }
}
