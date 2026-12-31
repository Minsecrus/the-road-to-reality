package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fluid.ItemPort;
import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 切片机：一排绷紧的钢片带着碳化硅浆来回锯，把晶体切成薄片，再压在转盘上用细浆磨平。
 * 锯掉的比留下的还多；表面碎了一层，要去酸里腐蚀掉。
 */
public class WaferSawBlockEntity extends MechanicalBlockEntity implements ItemPort.Device {
    public static final double WATTS = 400;
    private static final double SECONDS_PER_CELL = 8;
    /** 一段切几片。硅棒一段 1.5 cm，真能切十几片；取四片，免得一根棒铺满一箱子。 */
    public static final int WAFERS_PER_CELL = 4;
    private static final double GRIT_PER_CELL = 0.05;
    private static final double GRIT_CAPACITY = 5;

    private ItemStack bar = ItemStack.EMPTY;
    private int cut;
    private double grit;
    private double progress;
    private final List<ItemStack> out = new ArrayList<>();

    public WaferSawBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.WAFER_SAW_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return !bar.isEmpty() && grit >= GRIT_PER_CELL && out.size() < 32 ? WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && demandWatts() > 0;
    }

    @Override
    protected void work(double ratio) {
        Crystal crystal = bar.get(Samples.CRYSTAL.get());
        if (crystal == null || ratio <= 0 || demandWatts() <= 0) return;
        progress += ratio / SECONDS_PER_CELL;
        if (progress < 1) return;
        progress -= 1;
        grit = Math.max(0, grit - GRIT_PER_CELL);
        ItemStack wafers = SemiconductorModule.wafer(Wafer.sawn(crystal, cut));
        wafers.setCount(WAFERS_PER_CELL);
        LabBlockEntity.stow(out, wafers);
        if (++cut >= crystal.length()) {
            bar = ItemStack.EMPTY;
            cut = 0;
        }
        level.playSound(null, worldPosition, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.BLOCKS, 0.4F, 1.5F);
        setChanged();
    }

    /** 干一秒的活（测试用：不接轴）。 */
    public void saw(double ratio) {
        work(ratio);
    }

    private static double gritIn(ItemStack stack) {
        Mixture mixture = Compositions.of(stack);
        double amount = mixture.amountOf(LateChemSubstances.SILICON_CARBIDE);
        return amount >= 0.9 * mixture.totalMoles() ? amount : 0;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.has(Samples.CRYSTAL.get()) || gritIn(held) > 0;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        double added = gritIn(one);
        if (added > 0) {
            if (grit >= GRIT_CAPACITY) return false;
            if (!simulate) grit += added;
        } else {
            if (!one.has(Samples.CRYSTAL.get()) || !bar.isEmpty()) return false;
            if (!simulate) bar = one.copyWithCount(1);
        }
        if (!simulate) setChanged();
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (out.isEmpty() || max <= 0) return ItemStack.EMPTY;
        ItemStack first = out.getFirst();
        if (simulate) return first.copyWithCount(Math.min(max, first.getCount()));
        ItemStack taken = first.split(max);
        if (first.isEmpty()) out.removeFirst();
        setChanged();
        return taken;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        while (!held.isEmpty() && insertItem(held, false)) held.consume(1, player);
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!out.isEmpty()) {
            out.forEach(stack -> com.trtr.crafting.KnappingMenu.give(player, stack.copy()));
            out.clear();
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        Crystal crystal = bar.get(Samples.CRYSTAL.get());
        int left = crystal == null ? 0 : crystal.length() - cut;
        var text = Component.translatable("message.trtr.wafer_saw", left, String.format(java.util.Locale.ROOT, "%.1f", grit));
        if (crystal != null && grit < GRIT_PER_CELL) text.append(" · ").append(Component.translatable("message.trtr.wafer_saw_dry"));
        return text.append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        out.forEach(this::drop);
        Crystal crystal = bar.get(Samples.CRYSTAL.get());
        if (crystal != null) drop(SemiconductorModule.stack(crystal.part(cut, crystal.length())));
        if (grit >= 0.01) drop(com.trtr.fluid.FluidItems.crystals(Mixture.of(com.trtr.chem.Heat.AMBIENT_K, LateChemSubstances.SILICON_CARBIDE, grit)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!bar.isEmpty()) tag.put("bar", bar.save(registries));
        tag.putInt("cut", cut);
        tag.putDouble("grit", grit);
        tag.putDouble("progress", progress);
        LabBlockEntity.saveStacks(tag, "out", out, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bar = tag.contains("bar") ? ItemStack.parseOptional(registries, tag.getCompound("bar")) : ItemStack.EMPTY;
        cut = tag.getInt("cut");
        grit = tag.getDouble("grit");
        progress = tag.getDouble("progress");
        LabBlockEntity.loadStacks(tag, "out", out, registries);
    }
}
