package com.trtr.semiconductor;

import static com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_TETRACHLORIDE;
import static com.trtr.semiconductor.SemiconductorSubstances.TRICHLOROSILANE;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.LiquidPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 精馏柱：玻璃釜，上面一节节叠着填玻璃圈的柱子。粗的三氯氢硅或四氯化锗倒进釜里，电热套烧着，
 * 蒸气在柱里和压回来的液体对流，一节抵几块塔板，沸点挨着的也分得开。收中间八成，装进试剂瓶；
 * 头馏和釜底各留一成，沿管道放回去重来。回流比越大越干净，也越慢。
 */
public class RectifyingColumnBlockEntity extends LabBlockEntity implements LiquidPort {
    public static final double WATTS = 5000;
    public static final double POT_MB = 4000;
    private static final int BOTTLES = 16;
    /** 汽化热，J/mol：三氯氢硅 26.6 kJ，四氯化锗 33.9 kJ（NIST）。 */
    private static final double SILANE_HEAT = 26_600;
    private static final double GERMANE_HEAT = 33_900;

    private Mixture pot = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
    private double charged;
    private double drawn;
    private double receiver;
    private int bottles;
    private int reflux = 2;
    private final List<ItemStack> filled = new ArrayList<>();

    public RectifyingColumnBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.RECTIFYING_COLUMN_ENTITY.get(), pos, state);
    }

    /** 只有氯化物、一滴水也没有：有水就水解成一团胶。 */
    static boolean dryChlorides(Solution liquid) {
        return liquid.waterMb() <= 0 && liquid.suspended().isEmpty() && !liquid.solutes().isEmpty()
                && liquid.solutes().components().stream().allMatch(substance -> substance == TRICHLOROSILANE || substance == GERMANIUM_TETRACHLORIDE
                || substance == SemiconductorSubstances.SILICON_TETRACHLORIDE);
    }

    /** 釜里要蒸的是哪一种；都没有返回 null。 */
    public Substance product() {
        double silane = pot.amountOf(TRICHLOROSILANE);
        double germane = pot.amountOf(GERMANIUM_TETRACHLORIDE);
        return silane <= 1e-6 && germane <= 1e-6 ? null : silane >= germane ? TRICHLOROSILANE : GERMANIUM_TETRACHLORIDE;
    }

    public static double bottleMol(Substance product) {
        return product == TRICHLOROSILANE ? Lab.SILANE_BOTTLE_MOL : Lab.GERMANE_BOTTLE_MOL;
    }

    public int sections() {
        int count = 0;
        while (level != null && count < Chlorosilanes.MAX_SECTIONS
                && level.getBlockState(worldPosition.above(count + 1)).is(SemiconductorModule.COLUMN_SECTION.get())) {
            count++;
        }
        return count;
    }

    /** 这一釜还能收多少主馏分。 */
    public double heartLeft() {
        Substance product = product();
        return product == null ? 0 : Math.min(pot.amountOf(product), Chlorosilanes.HEART * charged - drawn);
    }

    private boolean distilling() {
        return heartLeft() > 1e-6 && (bottles > 0 || receiver > 0) && sections() > 0 && filled.size() < 4;
    }

    @Override
    protected double watts() {
        return distilling() ? WATTS : 0;
    }

    @Override
    protected boolean fitted() {
        return !pot.isEmpty();
    }

    public static Trace crude(Substance product) {
        return product == GERMANIUM_TETRACHLORIDE ? Chlorosilanes.CRUDE_GERMANE : Chlorosilanes.CRUDE_SILANE;
    }

    public static double heatPerMol(Substance product) {
        return product == TRICHLOROSILANE ? SILANE_HEAT : GERMANE_HEAT;
    }

    /** 收到的主馏分做成晶体以后，每立方厘米里会有多少杂质。 */
    public Trace quality() {
        Substance product = product();
        if (product == null) return Trace.NONE;
        return Chlorosilanes.distilled(crude(product), product.boilK(), sections(), Chlorosilanes.REFLUX[reflux]);
    }

    @Override
    public void stepSecond() {
        Substance product = product();
        double boiling = product == null ? com.trtr.fluid.Atmosphere.ambientK(level, worldPosition) : Chlorosilanes.boilK(pot);
        heat(boiling);
        if (product != null && powered() && temperature >= boiling - 1) {
            double mol = Math.min(heartLeft(), Chlorosilanes.collected(WATTS * ratio, heatPerMol(product), Chlorosilanes.REFLUX[reflux]));
            double bottle = bottleMol(product);
            if (receiver <= 0 && bottles > 0) {
                bottles--;
                receiver = 1e-9;
            }
            mol = Math.min(mol, bottle - receiver);
            if (receiver > 0) {
                receiver += mol;
                drawn += mol;
                Trace made = quality();
                pot = pot.plus(product, -mol);
                if (receiver >= bottle - 1e-6) {
                    receiver = 0;
                    ItemStack out = new ItemStack(product == TRICHLOROSILANE ? SemiconductorModule.TRICHLOROSILANE_BOTTLE.get()
                            : SemiconductorModule.GERMANIUM_TETRACHLORIDE_BOTTLE.get());
                    out.set(SemiconductorModule.TRACE.get(), made);
                    stow(filled, out);
                    SemiconductorModule.milestone(this, "semiconductor/fractionated");
                }
            }
        }
        FluidTransport.push(this);
    }

    @Override
    protected boolean takes(ItemStack held) {
        return held.is(SemiconductorModule.REAGENT_BOTTLE.get()) || isContainer(held);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!one.is(SemiconductorModule.REAGENT_BOTTLE.get()) || bottles >= BOTTLES) return false;
        if (!simulate) {
            bottles++;
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        return unstow(filled, max, simulate);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!isContainer(held)) {
            super.use(player, hand, held);
            return;
        }
        Solution content = held(held);
        if (content.isEmpty()) {
            Solution taken = drain(FluidItems.capacity(held));
            if (!taken.isEmpty()) afterScooping(player, hand, held, taken);
        } else if (!dryChlorides(content)) {
            player.displayClientMessage(Component.translatable("message.trtr.column_refuses"), true);
            return;
        } else {
            afterPouring(player, hand, held, content, fill(content));
        }
        player.displayClientMessage(status(), true);
    }

    public Mixture pot() {
        return pot;
    }

    public int reflux() {
        return reflux;
    }

    public int bottles() {
        return bottles;
    }

    /** 正接着的那一瓶满了几成；没在接是 0。 */
    public double receiving() {
        Substance product = product();
        return product == null ? 0 : receiver / bottleMol(product);
    }

    public List<ItemStack> filled() {
        return filled;
    }

    public double powerRatio() {
        return ratio;
    }

    /** 取走接满的瓶子；没有返回 false。 */
    public boolean collect(Player player) {
        if (filled.isEmpty()) return false;
        giveAll(player, filled);
        setChanged();
        return true;
    }

    @Override
    public void useEmpty(Player player) {
        if (com.trtr.scene.RectifyMenu.open(player, this)) return;
        if (!filled.isEmpty()) giveAll(player, filled);
        super.useEmpty(player);
    }

    @Override
    protected boolean touch(Player player, BlockHitResult hit) {
        if (!player.isShiftKeyDown()) return false;
        reflux = (reflux + 1) % Chlorosilanes.REFLUX.length;
        player.displayClientMessage(status(), true);
        return true;
    }

    public void setReflux(int index) {
        reflux = Math.floorMod(index, Chlorosilanes.REFLUX.length);
        setChanged();
    }

    // —— 液口：粗料进；主馏分收完了，剩下的头尾才放 ——

    @Override
    public double freeMb() {
        return Math.max(0, POT_MB - Oils.volumeMb(pot));
    }

    @Override
    public double fill(Solution incoming) {
        double volume = incoming.volumeMb();
        double taken = dryChlorides(incoming) ? Math.min(volume, freeMb()) : 0;
        if (taken <= 1e-6) return 0;
        Mixture part = incoming.solutes().scaled(taken / volume);
        pot = pot.plusAll(part);
        Substance product = product();
        if (product != null) charged += part.amountOf(product);
        setChanged();
        return taken;
    }

    @Override
    public double outflowMb() {
        return heartLeft() > 1e-6 ? 0 : Oils.volumeMb(pot);
    }

    @Override
    public Solution peek(double milliBuckets) {
        return Oils.of(pot).portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = peek(milliBuckets);
        double volume = Oils.volumeMb(pot);
        double left = volume <= 1e-6 ? 0 : 1 - taken.volumeMb() / volume;
        pot = left <= 1e-6 ? Mixture.empty(com.trtr.chem.Heat.AMBIENT_K) : pot.scaled(left);
        charged = pot.isEmpty() ? 0 : charged * left;
        drawn = pot.isEmpty() ? 0 : drawn * left;
        setChanged();
        return taken;
    }

    @Override
    public Component status() {
        var text = Component.translatable("message.trtr.rectifying_column", sections(), Chlorosilanes.REFLUX[reflux], Math.round(Oils.volumeMb(pot)),
                furnaceDial(), bottles);
        if (sections() == 0) return text.append(" · ").append(Component.translatable("message.trtr.column_too_short"));
        if (product() != null && heartLeft() <= 1e-6) return text.append(" · ").append(Component.translatable("message.trtr.column_tails"));
        if (product() != null && bottles == 0 && receiver <= 0) return text.append(" · ").append(Component.translatable("message.trtr.column_no_bottle"));
        return top(text, pot);
    }

    @Override
    public void dropContents() {
        filled.forEach(this::drop);
        if (bottles > 0) drop(new ItemStack(SemiconductorModule.REAGENT_BOTTLE.get(), bottles));
        spillChlorides(pot.totalMoles());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("pot", com.trtr.component.MixtureNbt.write(pot));
        tag.putDouble("charged", charged);
        tag.putDouble("drawn", drawn);
        tag.putDouble("receiver", receiver);
        tag.putInt("bottles", bottles);
        tag.putInt("reflux", reflux);
        saveStacks(tag, "filled", filled, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pot = com.trtr.component.MixtureNbt.read(tag.getCompound("pot"));
        charged = tag.getDouble("charged");
        drawn = tag.getDouble("drawn");
        receiver = tag.getDouble("receiver");
        bottles = tag.getInt("bottles");
        reflux = Math.floorMod(tag.getInt("reflux"), Chlorosilanes.REFLUX.length);
        loadStacks(tag, "filled", filled, registries);
    }
}
