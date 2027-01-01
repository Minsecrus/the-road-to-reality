package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KilnWares;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.KilnTrial;
import com.trtr.scene.KilnMenu;
import com.trtr.scene.KilnScene;
import com.trtr.scene.KilnScene.Look;
import com.trtr.scene.KilnScene.Shape;
import com.trtr.scene.KilnState;
import com.trtr.scene.SceneCanvas;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 陶窑的界面：画面见 {@link KilnScene}，试算见 {@link KilnTrial}，动作见 {@link KilnMenu}。 */
public final class KilnScreen extends SceneScreen<KilnMenu> {
    /** 试算最密隔这么久重来一遍；窑里没变、手上没换东西就不重来。 */
    private static final int REPLAN_MILLIS = 250;
    /** 松开风门以后，最多等这么久让世界里的闸板跟上；接着红石的跟不上，把手就弹回去。 */
    private static final int GRIP_MILLIS = 600;

    private final KilnTrial<ItemStack> trial = KilnState.trial();
    private KilnTrial.Plan plan;
    private Planned planned;
    private long plannedAt;

    private record Planned(KilnState state, FurnaceFuel fuel, int moreChimney) {}

    private KilnState drawn;
    private KilnTrial.Plan drawnPlan;
    private List<KilnScene.Ware> wares = List.of();
    private double shownK = Double.NaN, paintedAt;
    private int grip = KilnScene.NO_DAMPER, warned = -1;
    private boolean gripping;
    private long grippedAt, turnedAt;

    public KilnScreen(KilnMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 试算

    private KilnTrial.Plan plan() {
        KilnState state = menu.kiln();
        ItemStack candidate = candidate();
        FurnaceFuel offered = SmallFurnaceBlockEntity.smallFuelOf(candidate);
        Planned wanted = new Planned(state, offered != null ? offered : state.fuel(), chimneyBlock(candidate) && state.chimney() < Heat.MAX_CHIMNEY ? 1 : 0);
        long now = Util.getMillis();
        if (plan == null || !samePlan(wanted) && now - plannedAt >= REPLAN_MILLIS) {
            plan = state.plan(trial, wanted.fuel, wanted.moreChimney);
            planned = wanted;
            plannedAt = now;
        }
        return plan;
    }

    private boolean samePlan(Planned wanted) {
        return planned.state == wanted.state && planned.fuel == wanted.fuel && planned.moreChimney == wanted.moreChimney;
    }

    private static boolean chimneyBlock(ItemStack stack) {
        return stack.getItem() instanceof BlockItem block && block.getBlock().defaultBlockState().is(KilnBlockEntity.CHIMNEY);
    }

    // ---- 画面

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        KilnState state = menu.kiln();
        KilnTrial.Plan plan = plan();
        double target = state.fire().temperatureK();
        // The kiln steps once a second; the picture glides from one step to the next.
        shownK = Double.isNaN(shownK) || t < paintedAt ? target : shownK + (target - shownK) * Math.min(1, (t - paintedAt) * 3);
        paintedAt = t;
        looks(state, plan);
        boolean burning = state.fire().lit() && state.fire().burning() != null;
        boolean charcoal = state.fire().burning() == FurnaceFuel.CHARCOAL;
        int setting = setting(state);
        Look ghost = null;
        int ghostSlot = ghostSlot(state);
        if (ghostSlot >= 0) ghost = look(candidate());
        List<KilnScene.Ware> shown = new ArrayList<>();
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            KilnScene.Ware ware = wares.get(slot);
            boolean warn = ware != null && state.cracks(slot) && (state.armed() == slot || hoveredPart() == slot && menu.getCarried().isEmpty());
            shown.add(!warn ? ware : new KilnScene.Ware(ware.now(), ware.next(), ware.baked(), ware.count(), true));
        }
        boolean idle = plan.state() == KilnTrial.State.IDLE;
        KilnScene.paint(canvas, new KilnScene.View(shownK, burning, charcoal || state.air() > 1, count(state, FurnaceFuel.FIREWOOD), count(state, FurnaceFuel.CHARCOAL),
                state.ash(), state.chimney(), state.air(), setting, shown, ghost, ghostSlot, state.shards(), plan.missing(),
                plan.fuel() == FurnaceFuel.FIREWOOD, plan.needs(), idle && !state.fire().fuelled() ? 0 : plan.outcome().peakK(),
                state.chimney() < Heat.MAX_CHIMNEY && (planned.moreChimney > 0 || plan.state() == KilnTrial.State.TOO_COOL && !plan.airless())), t);
        // Shut in with no air, or too hot for this load: the handle shows that it is the thing to move.
        boolean wrongAir = plan.airless() || plan.state() == KilnTrial.State.TOO_HOT;
        if (setting != KilnScene.NO_DAMPER && (gripping || hoveredPart() == KilnMenu.VENT || wrongAir)) KilnScene.damperArrows(canvas, setting);
    }

    private static int count(KilnState state, FurnaceFuel fuel) {
        return state.fire().bed().getOrDefault(fuel, 0);
    }

    /** 画风门时用的档位：手还捏着、世界里还没跟上时，先照手的位置画。 */
    private int setting(KilnState state) {
        if (!gripping && (state.damper() == grip || Util.getMillis() - grippedAt > GRIP_MILLIS)) grip = KilnScene.NO_DAMPER;
        return state.damper() == KilnScene.NO_DAMPER || grip == KilnScene.NO_DAMPER ? state.damper() : grip;
    }

    /** 拿着、指着的坯料会新占哪一格；只是往同类里添，或者放不下，都是 −1。 */
    private int ghostSlot(KilnState state) {
        ItemStack candidate = candidate();
        if (!ware(candidate)) return -1;
        boolean carried = !menu.getCarried().isEmpty();
        if (carried && hoveredPart() >= 0 && hoveredPart() < KilnBlockEntity.SLOTS) return state.load().get(hoveredPart()).isEmpty() ? hoveredPart() : -1;
        int empty = -1;
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack present = state.load().get(slot);
            if (present.isEmpty()) empty = empty < 0 ? slot : empty;
            else if (!carried && KilnBlockEntity.roomFor(present, candidate) >= candidate.getCount()) return -1;
        }
        return empty;
    }

    private static boolean ware(ItemStack stack) {
        return !stack.isEmpty() && SmallFurnaceBlockEntity.smallFuelOf(stack) == null && KilnRecipes.accepts(stack);
    }

    /** 四格各画成什么样；状态或者试算变了才重做。 */
    private void looks(KilnState state, KilnTrial.Plan plan) {
        if (drawn == state && drawnPlan == plan) return;
        drawn = state;
        drawnPlan = plan;
        List<KilnScene.Ware> fresh = new ArrayList<>();
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack stack = state.load().get(slot);
            // The plan may still be for the second before; a slot that holds the same thing has the same goal.
            KilnTrial.Goal goal = ItemStack.isSameItemSameComponents(planned.state.load().get(slot), stack) ? plan.goals().get(slot) : null;
            if (stack.isEmpty()) {
                fresh.add(null);
                continue;
            }
            ItemStack fired = goal == null ? null : KilnRecipes.result(stack, Math.max(goal.needK(), state.fire().temperatureK()));
            Look next = goal == null ? null : look(fired == null ? stack : fired);
            fresh.add(new KilnScene.Ware(look(stack), next, state.soaked()[slot] / (double) KilnWares.RULES.soakSeconds(stack), stack.getCount(), false));
        }
        wares = fresh;
    }

    private static Look look(ItemStack stack) {
        if (stack.is(BronzeModule.RAW_JAR.get())) return Look.raw(Shape.JAR);
        if (stack.is(BronzeModule.JAR.get())) return Look.fired(Shape.JAR);
        if (stack.is(TRTRItems.RAW_CRUCIBLE.get())) return Look.raw(Shape.CRUCIBLE);
        if (stack.is(TRTRItems.CRUCIBLE.get())) return Look.fired(Shape.CRUCIBLE);
        if (stack.is(Items.CLAY_BALL)) return Look.raw(Shape.BRICKS);
        if (stack.is(Items.BRICK)) return Look.fired(Shape.BRICKS);
        TRTRItems.CastShape raw = TRTRItems.CastShape.ofRawMold(stack), mold = TRTRItems.CastShape.ofMold(stack);
        Shape cavity = raw == null && mold == null ? null : switch (raw != null ? raw : mold) {
            case SWORD -> Shape.MOLD_SWORD;
            case AXE -> Shape.MOLD_AXE;
            case INGOT -> Shape.MOLD_INGOT;
            default -> null;
        };
        if (cavity != null) return raw != null ? Look.raw(cavity) : Look.fired(cavity);
        return Look.picture(ItemPictures.of(stack));
    }

    /** 件数和读数：能数的就数，没有仪器就没有温度。 */
    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        KilnState state = menu.kiln();
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            int pieces = state.load().get(slot).getCount();
            if (pieces > 1) count(graphics, pieces, slotX(slot) + KilnScene.SLOT_W - 2, slotY(slot) + KilnScene.SLOT_H - 1, false);
        }
        int bed = state.fire().fuelCount();
        if (plan().missing() > 0) count(graphics, plan().missing(), 196, 124, true);
        else if (bed > 0) count(graphics, bed, 187, 142, false);
        if (state.highK() > 0) {
            String reading = state.lowK() == state.highK() ? state.lowK() + " K" : state.lowK() + "–" + state.highK() + " K";
            graphics.drawString(font, reading, KilnScene.SCALE_X + 4 - font.width(reading) / 2, KilnScene.SCALE_BOTTOM + 3, 0xFFFFF5DA, true);
        }
    }

    private static int slotX(int slot) {
        return KilnScene.SLOT_X + slot % 2 * KilnScene.SLOT_DX;
    }

    private static int slotY(int slot) {
        return KilnScene.SLOT_Y + slot / 2 * KilnScene.SLOT_DY;
    }

    // ---- 部件和说明

    @Override
    protected List<Part> parts() {
        KilnState state = menu.kiln();
        KilnTrial.Plan plan = plan();
        if (state.armed() != warned) {
            warned = state.armed();
            if (warned >= 0) bump(warned);
        }
        List<Part> parts = new ArrayList<>();
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack present = state.load().get(slot);
            parts.add(new Part(slot, slotX(slot), slotY(slot), KilnScene.SLOT_W, KilnScene.SLOT_H, say("slot")).holding(present)
                    .noting(present.isEmpty() ? new Component[0] : new Component[] {slotNote(state, plan, slot)})
                    .taking(stack -> ware(stack) && KilnBlockEntity.roomFor(present, stack) > 0));
        }
        boolean full = state.fire().fuelCount() >= SmallFurnaceBlockEntity.FUEL_CAPACITY;
        parts.add(new Part(KilnMenu.FIRE, 110, 104, 78, 38, state.fire().lit() ? say("fire.stoke") : plan.missing() > 0 ? say("fire.add", name(plan.fuel()))
                : state.fire().fuelled() ? say("fire.light") : say("fire")).noting(note(state, plan))
                .taking(stack -> SmallFurnaceBlockEntity.smallFuelOf(stack) != null ? !full : FirewoodStackBlock.isTorch(stack) && !state.fire().lit() && state.fire().fuelled()));
        int ash = (int) state.ash();
        parts.add(new Part(KilnMenu.ASH, 189, 114, 27, 28, say("ash")).noting(ash > 0 ? say("ash.ready", ash) : say("ash.short", SmallFurnaceBlockEntity.FIREWOOD_PER_ASH)));
        boolean fitted = state.damper() != KilnScene.NO_DAMPER;
        parts.add(new Part(KilnMenu.VENT, 288, 7, 44, 106, fitted ? say("vent", say("vent." + state.damper())) : say("vent.none"))
                .noting(say(fitted ? "vent.note" : "vent.none.note")));
        Component glow = glow(state.fire().temperatureK());
        List<Component> about = new ArrayList<>(List.of(say("scale.now", glow)));
        if (plan.state() != KilnTrial.State.IDLE) about.add(note(state, plan));
        parts.add(new Part(KilnMenu.SCALE, 259, 5, 24, 138, say("scale", glow)).noting(about.toArray(Component[]::new)));
        parts.add(new Part(KilnMenu.CHIMNEY, 12, 5, 42, 93, say("chimney", state.chimney())).noting(say("chimney.note", Heat.MAX_CHIMNEY)));
        return parts;
    }

    private static Component slotNote(KilnState state, KilnTrial.Plan plan, int slot) {
        ItemStack stack = state.load().get(slot);
        KilnTrial.Goal goal = plan.goals().get(slot);
        if (goal != null) {
            if (goal.airless()) return say("slot.airless");
            int soaked = state.soaked()[slot];
            return soaked > 0 ? say("slot.soaking", 100 * soaked / KilnWares.RULES.soakSeconds(stack)) : goal.endless() ? say("slot.endless") : say("slot.raw");
        }
        if (state.cracks(slot)) return say("slot.cracks");
        return say(state.fire().temperatureK() > KilnBlockEntity.FINE_CLAY_SHOCK_K ? "slot.hot" : "slot.ready");
    }

    /** 这一窑怎么样了，还差什么：试算的结果说成话。 */
    private static Component note(KilnState state, KilnTrial.Plan plan) {
        KilnTrial.Outcome outcome = plan.outcome();
        return switch (plan.state()) {
            case IDLE -> state.load().stream().allMatch(ItemStack::isEmpty) ? say("empty")
                    : plan.coolNow() > 0 && state.bricks() ? say("done.cooling", time(plan.coolNow())) : say("done");
            case READY -> plan.endless() ? say("ready.endless", time(outcome.firedAfter()))
                    : state.bricks() ? say("ready.bricks", time(outcome.firedAfter()), time(outcome.coolAfter())) : say("ready", time(outcome.firedAfter()));
            case SHORT -> say("short", plan.missing(), name(plan.fuel()), time(outcome.firedAfter()));
            case TOO_COOL -> plan.airless() ? say("airless") : say("too_cool", glow(outcome.peakK()), name(plan.fuel()), cures(state, plan));
            case TOO_HOT -> say("too_hot", glow(outcome.peakK()), glow(plan.needs()[0]), coolers(state, plan));
            case BEYOND -> say("beyond", glow(outcome.peakK()));
        };
    }

    /** 还能试的几样：只列这座窑此刻还没用上的。 */
    private static Component cures(KilnState state, KilnTrial.Plan plan) {
        List<Component> cures = new ArrayList<>();
        if (plan.fuel() != FurnaceFuel.CHARCOAL) cures.add(say("cure.charcoal"));
        if (state.damper() != KilnScene.NO_DAMPER && state.damper() < KilnScene.WIDE_OPEN) cures.add(say("cure.open"));
        if (state.chimney() < Heat.MAX_CHIMNEY) cures.add(say("cure.chimney"));
        if (state.damper() == KilnScene.NO_DAMPER && cures.isEmpty()) cures.add(say("cure.damper"));
        return either(cures);
    }

    /** 烧过了头能试的几样。 */
    private static Component coolers(KilnState state, KilnTrial.Plan plan) {
        List<Component> cures = new ArrayList<>();
        if (plan.fuel() != FurnaceFuel.FIREWOOD) cures.add(say("cure.firewood"));
        if (state.damper() != 0) cures.add(say(state.damper() == KilnScene.NO_DAMPER ? "cure.damper_shut" : "cure.shut"));
        if (state.chimney() > 0) cures.add(say("cure.lower"));
        return either(cures);
    }

    private static Component either(List<Component> cures) {
        MutableComponent line = Component.empty();
        for (int i = 0; i < cures.size(); i++) {
            if (i > 0) line.append(say(i == cures.size() - 1 ? "cure.or" : "cure.comma"));
            line.append(cures.get(i));
        }
        return line;
    }

    private static Component glow(double kelvin) {
        return Component.translatable("fire.trtr." + Heat.FireColor.of(kelvin).key());
    }

    private static Component name(FurnaceFuel fuel) {
        return fuel == FurnaceFuel.CHARCOAL ? Items.CHARCOAL.getDescription() : TRTRItems.FIREWOOD.get().getDescription();
    }

    private static Component time(int seconds) {
        int minutes = seconds / 60, rest = seconds % 60;
        return minutes == 0 ? say("seconds", Math.max(1, rest)) : rest == 0 ? say("minutes", minutes) : say("minutes_seconds", minutes, rest);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("screen.trtr.kiln." + key, args);
    }

    // ---- 动手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        KilnState state = menu.kiln();
        ItemStack held = menu.getCarried();
        if (part.id() == KilnMenu.VENT) {
            if (state.damper() == KilnScene.NO_DAMPER) return false;
            gripping = true;
            drag(part, button, x, y);
            return true;
        }
        if (part.id() == KilnMenu.SCALE || part.id() == KilnMenu.CHIMNEY) return false;
        if (part.id() == KilnMenu.ASH && state.ash() < 1) return false;
        if (part.id() == KilnMenu.FIRE && SmallFurnaceBlockEntity.smallFuelOf(held) == null && (held.isEmpty() || FirewoodStackBlock.isTorch(held))) {
            if (state.fire().lit()) return false;
            if (!state.fire().fuelled() || !menu.carries(FirewoodStackBlock::isTorch)) {
                bump(KilnMenu.FIRE);
                return false;
            }
        } else if (part.id() != KilnMenu.ASH && !held.isEmpty() && !part.accepts().test(held)) {
            bounce(held, part.x() + part.w() / 2, part.y() + part.h() / 2);
            return false;
        }
        return super.press(part, button, x, y);
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        if (part.id() == KilnMenu.VENT) turn(KilnScene.settingAt(y));
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        gripping = false;
        grippedAt = Util.getMillis();
    }

    @Override
    protected boolean wheel(Part part, double amount) {
        KilnState state = menu.kiln();
        if (part.id() != KilnMenu.VENT || state.damper() == KilnScene.NO_DAMPER) return false;
        turn(Math.clamp(setting(state) + (int) Math.signum(amount), 0, KilnScene.WIDE_OPEN));
        grippedAt = Util.getMillis();
        return true;
    }

    /** 把风门摆到这一档。有几扇时改的是关得最小的那扇，它开大了别的又成了最小的，所以还差着就接着发。 */
    private void turn(int setting) {
        long now = Util.getMillis();
        boolean moved = setting != grip;
        grip = setting;
        if (menu.kiln().damper() == setting || !moved && now - turnedAt < REPLAN_MILLIS) return;
        turnedAt = now;
        send(KilnMenu.VENT, 0, setting);
    }
}
