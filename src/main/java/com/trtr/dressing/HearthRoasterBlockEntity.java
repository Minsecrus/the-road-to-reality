package com.trtr.dressing;

import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Roasting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 多膛炉（docs/019 焙烧：M4，尾气够浓可制酸）。机械负载 500 W（耙臂），只收含硫化物的碎矿、精矿、尾矿：
 * 矿靠自己的硫烧着，不要燃料；20 秒一份，全部烧透（闪锌矿、毒砂也烧得动）。烟气（SO2 和升华的砒霜）交给
 * {@link Atmosphere#release}：炉顶接着烟道就先在烟道里沉下砒霜，再沿气管进铅室或转化器；什么都没接就散在炉子周围。
 */
public class HearthRoasterBlockEntity extends MechanicalBlockEntity implements IItemHandler {
    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    private double progress;
    private double sulfurDioxide;

    public HearthRoasterBlockEntity(BlockPos pos, BlockState state) {
        super(DressingModule.HEARTH_ROASTER_ENTITY.get(), pos, state);
    }

    public ItemStack input() { return input; }
    public ItemStack output() { return output; }
    /** 累计放出的 SO2，mol。 */
    public double sulfurDioxide() { return sulfurDioxide; }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    public static boolean accepts(ItemStack stack) {
        return Grains.isMaterial(stack) && Roasting.selfBurning(Compositions.of(stack));
    }

    /** 这一件料的焙砂；不收返回 null。 */
    public static ItemStack calcine(ItemStack stack) {
        if (!accepts(stack)) return null;
        ItemStack fired = stack.copyWithCount(1);
        fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(Roasting.hearth(Compositions.of(stack)).calcine()));
        return fired;
    }

    private boolean canWork() {
        if (input.isEmpty()) return false;
        ItemStack fired = calcine(input);
        return fired != null && (output.isEmpty() || (ItemStack.isSameItemSameComponents(output, fired)
                && output.getCount() < output.getMaxStackSize()));
    }

    /** 耙臂一分钟才转一两圈，接慢轴。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return canWork() ? Roasting.HEARTH_WATTS : 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && canWork();
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !canWork()) return;
        double[] step = MechanicalPower.advance(progress, ratio, Roasting.HEARTH_SECONDS);
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            Mixture gas = Roasting.hearth(Compositions.of(input)).gas();
            ItemStack fired = calcine(input);
            input.shrink(1);
            if (output.isEmpty()) output = fired; else output.grow(1);
            sulfurDioxide += gas.amountOf(com.trtr.chem.TRTRSubstances.SULFUR_DIOXIDE);
            if (level instanceof ServerLevel server && !gas.isEmpty()) Atmosphere.release(server, worldPosition, gas);
        }
        if (input.isEmpty()) input = ItemStack.EMPTY;
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return accepts(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        ItemStack rest = insertItem(0, held, false);
        if (rest.getCount() == held.getCount()) {
            player.displayClientMessage(Component.translatable("message.trtr.processor_full"), true);
        } else {
            held.setCount(rest.getCount());
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (!output.isEmpty()) {
            KnappingMenu.give(player, output);
            output = ItemStack.EMPTY;
            setChanged();
            return;
        }
        player.displayClientMessage(Component.translatable("message.trtr.hearth_roaster", input.getCount(),
                String.format(java.util.Locale.ROOT, "%.0f", sulfurDioxide)).append(" · ").append(status()), true);
    }

    @Override
    public void dropContents() {
        drop(input);
        drop(output);
    }

    // —— IItemHandler：0 进料，1 焙砂 ——

    @Override
    public int getSlots() {
        return 2;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? input : output;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot != 0 || stack.isEmpty() || !accepts(stack)) return stack;
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, stack)) return stack;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - input.getCount());
        if (moved <= 0) return stack;
        if (!simulate) {
            if (input.isEmpty()) input = stack.copyWithCount(moved); else input.grow(moved);
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot != 1 || output.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int moved = Math.min(amount, output.getCount());
        ItemStack taken = output.copyWithCount(moved);
        if (!simulate) {
            output.shrink(moved);
            if (output.isEmpty()) output = ItemStack.EMPTY;
            setChanged();
        }
        return taken;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && accepts(stack);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!output.isEmpty()) tag.put("output", output.save(registries));
        tag.putDouble("progress", progress);
        tag.putDouble("so2", sulfurDioxide);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = DressingMachineBlockEntity.read(tag, "input", registries);
        output = DressingMachineBlockEntity.read(tag, "output", registries);
        progress = tag.getDouble("progress");
        sulfurDioxide = tag.getDouble("so2");
    }
}
