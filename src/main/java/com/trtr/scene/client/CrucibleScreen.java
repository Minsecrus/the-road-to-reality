package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.TRTRItems;
import com.trtr.block.Bellows;
import com.trtr.block.BellowsBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CastingDies;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Crucible;
import com.trtr.process.CrucibleTrial;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.ProductForm;
import com.trtr.scene.CrucibleMenu;
import com.trtr.scene.CrucibleScene;
import com.trtr.scene.CrucibleScene.Die;
import com.trtr.scene.CrucibleScene.Kind;
import com.trtr.scene.CrucibleScene.Stuff;
import com.trtr.scene.Pal;
import com.trtr.scene.SceneCanvas;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 坩埚炉界面的客户端一半（docs/056 炉前看什么、点火前能算）。照着菜单读回来的那座炉子画，试算也在它上面跑。 */
public final class CrucibleScreen extends SceneScreen<CrucibleMenu> {
    private static final String KEY = "scene.trtr.crucible.";
    /** 铜液流进范、添炭后的火光、被弹开时木炭的虚影、浇不满的那只范各亮多久，毫秒。 */
    private static final long STREAM = 900, FLARE = 700, ASKED = 900, FLASH = 1400;
    /** 按下去到看见皮囊动起来之间，不重复发。 */
    private static final long ECHO = 250;
    /** 试算最多隔这么久重跑一次。 */
    private static final long REPLAN = 350;
    /** 一份寻常的精矿：连它都装不进，就算装满了。 */
    private static final Mixture ONE_MORE = OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM));
    /** 没有颜色可认的石头和铁的氧化物，都算脉石。 */
    private static final Set<Substance> GANGUE = Set.of(TRTRSubstances.SILICA, TRTRSubstances.CALCIUM_SILICATE, TRTRSubstances.CALCIUM_OXIDE,
            TRTRSubstances.CALCIUM_CARBONATE, TRTRSubstances.HEMATITE, TRTRSubstances.MAGNETITE, TRTRSubstances.KAOLINITE,
            TRTRSubstances.METAKAOLIN, TRTRSubstances.MULLITE);
    private static final double QUARTZ_CM3 = TRTRSubstances.SILICA.molarMass() / TRTRSubstances.SILICA.density();

    private CrucibleTrial.Plan plan;
    private CrucibleTrial.Yield yield = new CrucibleTrial.Yield(0, 0);
    private int planned = -1, seen = -1, fuel, refusals;
    private final int[] setting = new int[CastingDies.COUNT];
    private final long[] pouredAt = new long[CastingDies.COUNT];
    private long plannedAt, pumpedAt, bagAt, flareAt, askedAt, flashedAt;
    private Bellows.Bag bag = Bellows.Bag.FULL;
    private int flashed = -1;
    private boolean pumping;

    public CrucibleScreen(CrucibleMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private CrucibleFurnaceBlockEntity furnace() {
        return menu.furnace();
    }

    /** 新状态到了：看看刚发生了什么，该动的动一下；试算隔一会儿才重跑。 */
    private void sync() {
        long now = Util.getMillis();
        if (seen != menu.version()) {
            boolean first = seen < 0;
            seen = menu.version();
            FurnaceModel model = furnace().furnace();
            if (!first && model.fuelCount() > fuel) flareAt = now;
            fuel = model.fuelCount();
            for (int i = 0; i < setting.length; i++) {
                int left = furnace().dies().get(i).setting();
                if (!first && left > setting[i]) pouredAt[i] = now;
                setting[i] = left;
            }
            if (!first && menu.refusals() != refusals) {
                bump(menu.refusedPart());
                flashed = menu.refusedDie();
                flashedAt = now;
                if (menu.refusedPart() == CrucibleMenu.POT && flashed < 0) askedAt = now;
            }
            refusals = menu.refusals();
        }
        if (plan == null || planned != seen && now - plannedAt >= REPLAN) {
            planned = seen;
            plannedAt = now;
            plan = CrucibleTrial.plan(furnace().furnace(), CrucibleMenu.params(furnace()));
            yield = furnace().cracked() ? new CrucibleTrial.Yield(0, 0) : CrucibleTrial.yield(furnace().furnace());
        }
    }

    // ---- 画

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        sync();
        CrucibleScene.paint(canvas, t, view());
    }

    private CrucibleScene.View view() {
        long now = Util.getMillis();
        CrucibleFurnaceBlockEntity furnace = furnace();
        FurnaceModel model = furnace.furnace();
        Crucible crucible = furnace.crucible();
        double kelvin = furnace.temperature();
        boolean molten = crucible.molten(kelvin) && !furnace.cracked();
        int room = molten || crucible.isEmpty() ? 0 : pieces(Crucible.reductantRoom(crucible.contents()));
        CrucibleScene.Pot pot = new CrucibleScene.Pot(menu.lidOpen(), furnace.cracked(), furnace.heatsLeft(),
                crucible.contents().totalMoles() / Crucible.CAPACITY_MOL, charge(crucible), crucible.slag().totalMoles(),
                crucible.metal().totalMoles(), crucible.melted(), molten, five(crucible.metal()),
                !crucible.isEmpty() && !crucible.fits(ONE_MORE), room, now - askedAt < ASKED);
        CrucibleScene.Hearth hearth = new CrucibleScene.Hearth(furnace.isLit(), model.blastSeconds() > 0,
                model.fuelCount(FurnaceFuel.CHARCOAL) + (model.burning() == FurnaceFuel.CHARCOAL ? 1 : 0),
                model.fuelCount(FurnaceFuel.FIREWOOD) + (model.burning() == FurnaceFuel.FIREWOOD ? 1 : 0),
                plan.fuelShort(), plan.fuel() == FurnaceFuel.FIREWOOD,
                model.litCount(FurnaceFuel.FIREWOOD) / (double) SmallFurnaceBlockEntity.FIREWOOD_PER_ASH, Math.max(0, 1 - (now - flareAt) / (double) FLARE));
        List<Die> dies = new ArrayList<>();
        for (int i = 0; i < CastingDies.COUNT; i++) dies.add(die(i, now));
        BlockState bellows = menu.bellows();
        return new CrucibleScene.View(kelvin, pot, hearth, blower(bellows), sunk(bellows, now), wantsBlast() && blower(bellows) != CrucibleScene.Blower.SHAFT,
                model.blastSeconds() > 0 ? plan.blownK() : plan.stillK(), plan.needK(), dies);
    }

    private static CrucibleScene.Blower blower(@Nullable BlockState bellows) {
        return bellows == null ? CrucibleScene.Blower.NONE : !(bellows.getBlock() instanceof BellowsBlock) ? CrucibleScene.Blower.SHAFT
                : bellows.getValue(BellowsBlock.TREADLE) ? CrucibleScene.Blower.TREADLE : CrucibleScene.Blower.HAND;
    }

    /** 皮囊瘪了几成：跟着世界里那只风箱的方块状态走，谁在压都一样；每一步之间按它停留的时长补间。 */
    private double sunk(@Nullable BlockState bellows, long now) {
        if (bellows == null) return 0;
        Bellows.Bag at = bellows.getValue(Bellows.BAG);
        if (at != bag) {
            bag = at;
            bagAt = now;
        }
        double through = Math.clamp((now - bagAt) / (50.0 * Math.max(1, ((Bellows) bellows.getBlock()).beat(bellows, at))), 0, 1);
        return switch (at) {
            case FULL -> 0;
            case SINKING -> through;
            case FLAT -> 1;
            case FILLING -> 1 - through;
        };
    }

    /** 火已经烧到光烧炭的头了，还够不着：该压风箱了。 */
    private boolean wantsBlast() {
        return plan.blast() && !plan.molten() && plan.charcoal() == 0 && plan.fuelShort() == 0 && furnace().isLit() && furnace().blastSeconds() == 0
                && furnace().temperature() > plan.stillK() - 60;
    }

    private static int pieces(double mol) {
        return (int) Math.round(mol / CharcoalHeap.CHARCOAL_PIECE_MOL);
    }

    private static List<Stuff> charge(Crucible crucible) {
        List<Stuff> out = new ArrayList<>();
        Mixture metal = crucible.metal();
        for (Map.Entry<Substance, Double> entry : crucible.contents().asMap().entrySet()) {
            Substance what = entry.getKey();
            double mol = entry.getValue();
            if (metal.contains(what)) continue;
            if (what.equals(TRTRSubstances.CARBON)) out.add(new Stuff(Kind.CARBON, Pal.COAL, mol * 1.1));
            else if (what.equals(TRTRSubstances.MALACHITE)) out.add(new Stuff(Kind.ORE, Pal.MALACHITE, mol * 3));
            else if (what.equals(TRTRSubstances.COPPER_OXIDE) || what.equals(TRTRSubstances.CUPROUS_OXIDE)) out.add(new Stuff(Kind.BLACK, Pal.BLACK_ORE, mol * 1.6));
            else if (GANGUE.contains(what)) out.add(new Stuff(Kind.GANGUE, Pal.GANGUE, mol));
            else { // by volume, one lump to as much as a mole of quartz takes up
                double volume = Double.isNaN(what.density()) ? 1.6 : what.molarMass() / what.density() / QUARTZ_CM3;
                out.add(new Stuff(Kind.ORE, CrucibleScene.four(what.colorTint()), mol * Math.max(1.6, volume)));
            }
        }
        return out;
    }

    private static int[] five(Mixture metal) {
        int tint = ProductForm.tintOfMetal(metal);
        return metal.isEmpty() || tint == TRTRSubstances.COPPER.colorTint() ? Pal.COPPER : CrucibleScene.five(tint);
    }

    private Die die(int index, long now) {
        CastingDies.Die die = furnace().dies().get(index);
        ItemStack mold = die.mold(), offered = menu.getCarried();
        boolean aimed = hoveredPart() == CrucibleMenu.DIE + index;
        boolean ghost = die.shape() == null && aimed && TRTRItems.CastShape.ofMold(offered) != null;
        TRTRItems.CastShape shape = ghost ? TRTRItems.CastShape.ofMold(offered) : die.shape();
        if (shape == null) return Die.EMPTY;
        boolean preview = die.casting().isEmpty() && (aimed || flashed == index && now - flashedAt < FLASH || TRTRItems.CastShape.ofMold(candidate()) == shape);
        ItemStack worn = ghost ? offered : mold;
        Mixture cast = Compositions.of(die.casting());
        int[] metal = die.casting().isEmpty() ? null : cast.isEmpty() ? CrucibleScene.five(0xe0ac45) : five(cast); // the one casting without a composition is the vanilla bell
        return new Die(shape.key(), !mold.isEmpty(), ghost, worn.isDamageableItem() ? worn.getDamageValue() / (double) worn.getMaxDamage() : 0,
                metal, die.setting() / (double) CastingDies.SETTING_SECONDS, now - pouredAt[index] < STREAM, preview,
                Math.min(1, yield.sure() / shape.metalMol()), Math.min(1, yield.most() / shape.metalMol()), yield.exact());
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        if (plan == null) return;
        if (menu.lidOpen() && plan.charcoal() > 0) { // 料里缺的还原炭，和火膛里缺的燃料分开两处
            ghost(graphics, new ItemStack(Items.CHARCOAL), 103, 12);
            count(graphics, plan.charcoal(), 122, 32, true);
        }
        int held = furnace().fuelCount();
        if (plan.fuelShort() > 0) count(graphics, plan.fuelShort(), 209, 106, true);
        else if (held > 1) count(graphics, held, 209, 136, false);
    }

    // ---- 部位

    @Override
    protected List<Part> parts() {
        sync();
        CrucibleFurnaceBlockEntity furnace = furnace();
        boolean open = menu.lidOpen();
        List<Part> parts = new ArrayList<>();
        CrucibleScene.Blower blower = blower(menu.bellows());
        if (blower != CrucibleScene.Blower.NONE) {
            parts.add(new Part(CrucibleMenu.BELLOWS, 12, 30, 112, 108, title("bellows")).noting(text("bellows." + blower.name().toLowerCase(java.util.Locale.ROOT))));
        }
        parts.add(new Part(CrucibleMenu.LID, 128, 0, 100, open ? 34 : 76, title("lid")).noting(text(open ? "lid.open" : "lid.shut"))
                .taking(stack -> !open && !furnace.cracked() && (CrucibleFurnaceBlockEntity.chargeable(stack) || stack.getItem() instanceof ShovelItem)));
        if (open) parts.add(new Part(CrucibleMenu.POT, 124, 35, 108, 50, title("pot")).noting(potNote()).taking(this::goesIn));
        parts.add(new Part(CrucibleMenu.COALS, 140, 90, 70, 48, title("hearth")).noting(hearthNote())
                .taking(stack -> SmallFurnaceBlockEntity.smallFuelOf(stack) != null && furnace.fuelCount() < SmallFurnaceBlockEntity.FUEL_CAPACITY
                        || FirewoodStackBlock.isTorch(stack) && !furnace.isLit() && furnace.fuelCount() > 0));
        if (furnace.furnace().litCount(FurnaceFuel.FIREWOOD) > 0) {
            parts.add(new Part(CrucibleMenu.ASH, 210, 130, 29, 18, title("ash")).noting(furnace.ash() > 0 ? text("ash.ready", furnace.ash()) : text("ash.little")));
        }
        Component[] notes = potNote();
        Component[] now = new Component[notes.length + 1];
        now[0] = text("scale.now", menu.fireText());
        System.arraycopy(notes, 0, now, 1, notes.length);
        parts.add(new Part(CrucibleMenu.SCALE, 237, 5, 23, 139, title("scale")).noting(now));
        for (int i = 0; i < CastingDies.COUNT; i++) parts.add(diePart(i));
        return parts;
    }

    private Part diePart(int index) {
        CastingDies.Die die = furnace().dies().get(index);
        Part part = new Part(CrucibleMenu.DIE + index, CrucibleScene.dieX() - 1, CrucibleScene.dieY(index), CrucibleScene.DIE_W + 2, CrucibleScene.DIE_H + 2, title("die"))
                .taking(stack -> die.casting().isEmpty() && TRTRItems.CastShape.ofMold(stack) != null);
        if (!die.casting().isEmpty()) return part.holding(die.casting()).noting(text(die.setting() > 0 ? "cast.setting" : "cast.ready"));
        if (die.mold().isEmpty()) return part.noting(text("die.note"));
        double need = die.shape().metalMol();
        Component enough = yield.most() < .01 * need ? text("die.nothing") : yield.sure() >= need - 1e-9 ? text("die.enough")
                : yield.most() >= need ? text("die.likely")
                : yield.exact() ? text("die.part", percent(yield.sure() / need)) : text("die.between", percent(yield.sure() / need), percent(yield.most() / need));
        return part.holding(die.mold()).noting(text("die.takes", Math.round(need / Compositions.INGOT_MOL)), enough,
                text("die.left", die.mold().getMaxDamage() - die.mold().getDamageValue()), text("die.hands"));
    }

    private static int percent(double share) {
        return (int) Math.floor(share * 100 + 1e-6);
    }

    private static Component title(String part) {
        return Component.translatable(KEY + part);
    }

    private static Component text(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    /** 这一件此刻进不进得了坩埚。 */
    private boolean goesIn(ItemStack stack) {
        CrucibleFurnaceBlockEntity furnace = furnace();
        if (furnace.cracked()) return stack.is(TRTRItems.CRUCIBLE.get());
        if (stack.getItem() instanceof ShovelItem) return !furnace.crucible().isEmpty();
        return CrucibleFurnaceBlockEntity.chargeable(stack) && furnace.wouldCharge(stack);
    }

    private Component[] potNote() {
        CrucibleFurnaceBlockEntity furnace = furnace();
        Crucible crucible = furnace.crucible();
        List<Component> lines = new ArrayList<>();
        if (furnace.cracked()) return new Component[] {text("pot.cracked")};
        if (crucible.isEmpty()) lines.add(text("pot.empty"));
        else if (plan.molten()) lines.add(CrucibleFurnaceBlockEntity.moltenText(crucible.metal(), crucible.pourable() / Compositions.INGOT_MOL));
        else {
            boolean raw = crucible.contents().contains(TRTRSubstances.MALACHITE), full = !crucible.fits(ONE_MORE);
            if (plan.charcoal() > 0) {
                lines.add(text(raw ? "pot.raw" : crucible.metal().totalMoles() > 1 ? "pot.partly" : "pot.black", plan.charcoal()));
                if (full) lines.add(text("pot.room"));
            } else if (yield.most() <= 0) lines.add(text("pot.no_metal"));
            else if (plan.fuelShort() > 0) lines.add(fuelShort());
            else if (plan.blownK() < plan.needK()) lines.add(text("pot.too_hot"));
            else if (crucible.melted() > .5) lines.add(text("pot.set"));
            else if (!furnace.isLit()) lines.add(text("pot.ready"));
            else lines.add(text(wantsBlast() ? "pot.blow" : "pot.wait"));
        }
        if (furnace.heatsLeft() <= 5) lines.add(Component.translatable("message.trtr.crucible_worn", furnace.heatsLeft()));
        return lines.toArray(Component[]::new);
    }

    private Component fuelShort() {
        return text(plan.fuel() == FurnaceFuel.FIREWOOD ? "hearth.short_wood" : "hearth.short_coal", plan.fuelShort());
    }

    private Component[] hearthNote() {
        List<Component> lines = new ArrayList<>();
        lines.add(furnace().isLit() ? text("hearth.lit", furnace().fuelCount()) : furnace().fuelCount() > 0 ? text("hearth.unlit") : text("hearth.bare"));
        if (plan.fuelShort() > 0) lines.add(fuelShort());
        return lines.toArray(Component[]::new);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        CrucibleFurnaceBlockEntity furnace = furnace();
        switch (part.id()) {
            case CrucibleMenu.BELLOWS -> {
                pumping = true;
                pump();
                return true;
            }
            case CrucibleMenu.SCALE -> { }
            case CrucibleMenu.POT -> {
                if (held.isEmpty()) return false;
                if (!furnace.cracked() && CrucibleFurnaceBlockEntity.chargeable(held) && !furnace.wouldCharge(held)) {
                    hopOff(held);
                } else {
                    send(part.id(), button, 0);
                }
            }
            case CrucibleMenu.COALS -> {
                if (SmallFurnaceBlockEntity.smallFuelOf(held) != null && furnace.fuelCount() >= SmallFurnaceBlockEntity.FUEL_CAPACITY) {
                    bounce(held, 168, 124);
                    bump(CrucibleMenu.COALS);
                } else {
                    send(part.id(), button, 0);
                }
            }
            default -> send(part.id(), button, 0);
        }
        return false;
    }

    /** 落在料堆上又弹开；剩下的地方是留给木炭的，就让缺的那几块木炭亮起来。 */
    private void hopOff(ItemStack stack) {
        bounce(stack, 168, 50);
        bump(CrucibleMenu.POT);
        if (furnace().charcoalWantedFor(stack) > 0) askedAt = Util.getMillis();
    }

    /** Shift 点格子里的矿，锅里放不下，也看得见它弹开。木炭不算：坩埚不要的木炭进火膛。 */
    @Override
    protected void slotClicked(@Nullable Slot slot, int index, int button, ClickType type) {
        ItemStack stack = slot == null ? ItemStack.EMPTY : slot.getItem();
        if (type == ClickType.QUICK_MOVE && menu.lidOpen() && !furnace().cracked() && SmallFurnaceBlockEntity.smallFuelOf(stack) == null
                && CrucibleFurnaceBlockEntity.chargeable(stack) && !furnace().wouldCharge(stack)) {
            hopOff(stack);
            return;
        }
        super.slotClicked(slot, index, button, type);
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        pumping = false;
    }

    /** 按住就接着压：皮囊回起来、上一口风快用完了再压下一下。 */
    @Override
    protected void containerTick() {
        super.containerTick();
        if (pumping && furnace().blastSeconds() <= FurnaceModel.BLAST_PER_PUMP) pump();
    }

    private void pump() {
        long now = Util.getMillis();
        if (now - pumpedAt < ECHO || !CrucibleMenu.pressable(menu.bellows())) return;
        pumpedAt = now;
        send(CrucibleMenu.BELLOWS, 0, 0);
        if (!furnace().isLit()) { // the blast has no fire to feed
            bump(CrucibleMenu.COALS);
            pumping = false;
        }
    }
}
