package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 掩模对准机：玻璃版压在涂了胶的硅片上，显微镜下对准，汞灯的紫外光照一下，见光的胶变硬，冲洗后剩下图形
 * （感光蚀刻在印刷厂用了一百年，1957 年 Lathrop 和 Nall 把它搬上了锗片和硅片）。
 * 版上落一粒灰，一批片子的同一处都坏，所以这台机器要放在洁净室里：它自己不滤风。
 *
 * <p>拿一块接好线的电路板对着装了掩模的机器右键，就按它重刻这套掩模。
 */
public class MaskAlignerBlockEntity extends LabBlockEntity {
    public static final double WATTS = 400;
    private static final int SECONDS = 3;
    private static final int MAX_WAFERS = 16;

    private ItemStack mask = ItemStack.EMPTY;
    private ItemStack wafers = ItemStack.EMPTY;
    private final List<ItemStack> out = new ArrayList<>();
    private int seconds;

    public MaskAlignerBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.MASK_ALIGNER_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return !wafers.isEmpty() && !mask.isEmpty() ? WATTS : 0;
    }

    @Override
    protected boolean fitted() {
        return !wafers.isEmpty();
    }

    private Optional<ChipDesign> design() {
        return Optional.ofNullable(mask.get(SemiconductorModule.DESIGN.get()));
    }

    @Override
    public void stepSecond() {
        if (!powered() || ratio < 0.5 || out.size() >= 8) return;
        if (++seconds < SECONDS) return;
        seconds = 0;
        Wafer wafer = Samples.wafer(wafers);
        ItemStack done = wafers.copy();
        Samples.put(done, Planar.exposed(wafer, design()).dusted(CleanAir.fallout(CleanAir.particles(level, worldPosition))));
        stow(out, done);
        wafers = ItemStack.EMPTY;
        sound(net.minecraft.sounds.SoundEvents.SPYGLASS_USE, 1.2F);
        SemiconductorModule.milestone(this, "semiconductor/photolithography");
        setChanged();
    }

    @Override
    protected boolean takes(ItemStack held) {
        return held.has(Samples.WAFER.get()) || held.is(SemiconductorModule.PHOTOMASK.get()) || ChipDesign.read(held) != null;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (one.is(SemiconductorModule.PHOTOMASK.get())) {
            if (!mask.isEmpty()) return false;
            if (!simulate) mask = one.copyWithCount(1);
        } else {
            Wafer wafer = Samples.wafer(one);
            if (wafer == null || wafer.work().resist() != 1 || wafers.getCount() >= MAX_WAFERS
                    || !wafers.isEmpty() && !ItemStack.isSameItemSameComponents(wafers, one)) return false;
            if (!simulate) {
                if (wafers.isEmpty()) wafers = one.copyWithCount(1);
                else wafers.grow(1);
            }
        }
        if (!simulate) setChanged();
        return true;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        ChipDesign design = ChipDesign.read(held);
        if (design == null) {
            super.use(player, hand, held);
            return;
        }
        String refusal = mask.isEmpty() ? "no_mask" : design.refusal();
        if (refusal != null) {
            player.displayClientMessage(Component.translatable("message.trtr.chip_refusal." + refusal), true);
            return;
        }
        mask.set(SemiconductorModule.DESIGN.get(), design);
        sound(net.minecraft.sounds.SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 1.0F);
        player.displayClientMessage(Component.translatable("message.trtr.mask_cut", design.name()), true);
        setChanged();
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        return unstow(out, max, simulate);
    }

    @Override
    public void useEmpty(Player player) {
        if (!out.isEmpty()) {
            giveAll(player, out);
        } else if (player.isShiftKeyDown()) {
            give(player, wafers);
            give(player, mask);
            wafers = ItemStack.EMPTY;
            mask = ItemStack.EMPTY;
        }
        super.useEmpty(player);
    }

    @Override
    public Component status() {
        var text = Component.translatable("message.trtr.mask_aligner", wafers.getCount(),
                CleanAir.feetClass(CleanAir.particles(level, worldPosition)));
        if (mask.isEmpty()) return text.append(" · ").append(Component.translatable("message.trtr.chip_refusal.no_mask"));
        return text.append(" · ").append(design().<Component>map(design -> Component.literal(design.name()))
                .orElse(Component.translatable("message.trtr.mask_transistor")));
    }

    @Override
    public void dropContents() {
        drop(mask);
        drop(wafers);
        out.forEach(this::drop);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        writeStack(tag, "mask", mask, registries);
        writeStack(tag, "wafers", wafers, registries);
        saveStacks(tag, "out", out, registries);
        tag.putInt("seconds", seconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mask = readStack(tag, "mask", registries);
        wafers = readStack(tag, "wafers", registries);
        loadStacks(tag, "out", out, registries);
        seconds = tag.getInt("seconds");
    }
}
