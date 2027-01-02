package com.trtr.dressing;

import com.trtr.crafting.KnappingMenu;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.Dressing;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 电磁选机（docs/019 磁选：磁性矿物留 95%，其余留 5%）。收含磁性矿物的矿料，2 秒一份：
 * 磁性产物成精矿，非磁性产物保持原来的物品（从锡精矿里除铁时，要的正是非磁性那一份）。
 *
 * 废金属也收（steel.Scrap）：整件地分，吸得牢的进磁性那一边，铜、锡、铝、不锈钢从另一边出来。一堆混着的废料用漏斗喂进来，
 * 左手边的箱子收吸住的，右手边的收吸不住的，铜就进不了平炉。
 *
 * 电磁铁是 500 W 的用电器（{@link ElectricNode}）：挨着导线时由电网收编，每秒由 {@link #settled} 得到供电比例。
 * 红石信号不能代替电；电网不再来结算（导线拆了）就断电。
 */
public class MagneticSeparatorBlockEntity extends BlockEntity implements IItemHandler, com.trtr.electric.Insulated, com.trtr.upkeep.Serviced {
    private final com.trtr.electric.DeviceInsulation skin = new com.trtr.electric.DeviceInsulation(com.trtr.process.Insulation.Kind.WINDING);

    @Override
    public com.trtr.electric.DeviceInsulation skin() {
        return skin;
    }

    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        return skin.due(this, true);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        skin.placed(input.get(com.trtr.electric.ElectricModule.INSULATION_STATE.get()));
    }

    public static final double WATTS = 500;
    public static final double SECONDS_PER_PORTION = 2;

    private ItemStack input = ItemStack.EMPTY;
    private ItemStack magnetic = ItemStack.EMPTY;
    private ItemStack rest = ItemStack.EMPTY;
    private double progress;
    private double electricRatio;
    private long settledAt = Long.MIN_VALUE;
    /** 超过这么久没有结算就算断电。 */
    private static final int SUPPLY_TIMEOUT_TICKS = 40;

    public MagneticSeparatorBlockEntity(BlockPos pos, BlockState state) {
        super(DressingModule.MAGNETIC_SEPARATOR_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, MagneticSeparatorBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), 20) == 0) {
            long sample = com.trtr.integration.StepProbe.enter();
            entity.stepSecond();
            com.trtr.integration.StepProbe.exit(entity, sample);
        }
    }

    public ItemStack input() {
        return input;
    }

    /** 磁性产物。 */
    public ItemStack output() {
        return magnetic;
    }

    public boolean accepts(ItemStack stack) {
        return Grains.isMaterial(stack) ? Dressing.hasMagnetic(com.trtr.component.Compositions.of(stack)) : !com.trtr.steel.Scrap.metal(stack).isEmpty();
    }

    /** 可用的励磁比例，只认电网给的。 */
    public double power() {
        boolean fresh = level != null && settledAt != Long.MIN_VALUE && level.getGameTime() - settledAt <= SUPPLY_TIMEOUT_TICKS;
        return fresh ? electricRatio : 0;
    }

    private ItemStack[] products() {
        if (input.isEmpty()) return null;
        if (!Grains.isMaterial(input)) {
            boolean held = com.trtr.process.Residuals.pull(com.trtr.steel.Scrap.metal(input)) == com.trtr.process.Residuals.Pull.STRONG;
            ItemStack one = input.copyWithCount(1);
            return held ? new ItemStack[] {one, ItemStack.EMPTY} : new ItemStack[] {ItemStack.EMPTY, one};
        }
        Dressing.Feed feed = Grains.feed(input);
        Dressing.Split split = Dressing.magnetic(feed, Dressing.Magnet.ELECTROMAGNET);
        return new ItemStack[] {Grains.concentrate(split.concentrate(), feed.grain()),
                Grains.product(input.getItem(), split.tailings(), feed.grain())};
    }

    private static boolean fits(ItemStack slot, ItemStack result) {
        return result.isEmpty() || slot.isEmpty() || (ItemStack.isSameItemSameComponents(slot, result)
                && slot.getCount() + result.getCount() <= slot.getMaxStackSize());
    }

    private boolean canWork() {
        ItemStack[] products = products();
        return products != null && fits(magnetic, products[0]) && fits(rest, products[1]);
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (level == null || level.isClientSide()) return;
        double power = power();
        com.trtr.block.RunningState.show(this, power > 0); // the magnet is on
        if (power <= 0 || !canWork()) {
            return;
        }
        progress += power;
        while (progress >= SECONDS_PER_PORTION - 1e-9 && canWork()) {
            progress -= SECONDS_PER_PORTION;
            ItemStack[] products = products();
            input.shrink(1);
            if (input.isEmpty()) input = ItemStack.EMPTY;
            magnetic = merge(magnetic, products[0]);
            rest = merge(rest, products[1]);
            if (!Grains.isMaterial(magnetic) && !Grains.isMaterial(rest)) sort();
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.2F, 1.4F);
        setChanged();
    }

    /** 废金属从两边滚出来：面对机器，左边是吸住的，右边是吸不住的。没放箱子的留在机器里等人取。 */
    private void sort() {
        net.minecraft.core.Direction facing = getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
        magnetic = push(facing.getClockWise(), magnetic);
        rest = push(facing.getCounterClockWise(), rest);
    }

    private ItemStack push(net.minecraft.core.Direction side, ItemStack stack) {
        BlockPos next = worldPosition.relative(side);
        IItemHandler box = stack.isEmpty() || !level.isLoaded(next) ? null
                : level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, next, side.getOpposite());
        return box == null ? stack : net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(box, stack, false);
    }

    private static ItemStack merge(ItemStack slot, ItemStack result) {
        if (result.isEmpty()) return slot;
        if (slot.isEmpty()) return result;
        slot.grow(result.getCount());
        return slot;
    }

    public void feed(Player player, ItemStack held) {
        ItemStack left = insertItem(0, held, false);
        if (left.getCount() == held.getCount()) {
            player.displayClientMessage(Component.translatable("message.trtr.processor_full"), true);
        } else {
            held.setCount(left.getCount());
        }
    }

    public void takeOut(Player player) {
        if (!magnetic.isEmpty() || !rest.isEmpty()) {
            if (!magnetic.isEmpty()) KnappingMenu.give(player, magnetic);
            if (!rest.isEmpty()) KnappingMenu.give(player, rest);
            magnetic = ItemStack.EMPTY;
            rest = ItemStack.EMPTY;
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            progress = 0;
        } else {
            player.displayClientMessage(Component.translatable(
                    power() > 0 ? "message.trtr.magnet_on" : "message.trtr.magnet_off"), true);
            return;
        }
        setChanged();
    }

    public void dropContents() {
        if (level == null) return;
        for (ItemStack stack : new ItemStack[] {input, magnetic, rest}) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
        input = ItemStack.EMPTY;
        magnetic = ItemStack.EMPTY;
        rest = ItemStack.EMPTY;
    }

    // —— ElectricNode ——

    @Override
    public double demandWatts() {
        return canWork() ? WATTS : 0;
    }

    @Override
    public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
        electricRatio = Math.max(0, Math.min(1, ratio));
        settledAt = level == null ? Long.MIN_VALUE : level.getGameTime();
        if (level != null && result != null) skin.settled(level, worldPosition, result, demandWatts() > 0 ? ratio : 0);
    }

    // —— IItemHandler：0 进料，1 磁性产物，2 非磁性产物 ——

    @Override
    public int getSlots() {
        return 3;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? input : slot == 1 ? magnetic : rest;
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
        ItemStack from = slot == 1 ? magnetic : slot == 2 ? rest : ItemStack.EMPTY;
        if (from.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int moved = Math.min(amount, from.getCount());
        ItemStack taken = from.copyWithCount(moved);
        if (!simulate) {
            from.shrink(moved);
            if (slot == 1 && magnetic.isEmpty()) magnetic = ItemStack.EMPTY;
            if (slot == 2 && rest.isEmpty()) rest = ItemStack.EMPTY;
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
        if (!magnetic.isEmpty()) tag.put("magnetic", magnetic.save(registries));
        if (!rest.isEmpty()) tag.put("rest", rest.save(registries));
        tag.putDouble("progress", progress);
        skin.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = DressingMachineBlockEntity.read(tag, "input", registries);
        magnetic = DressingMachineBlockEntity.read(tag, "magnetic", registries);
        rest = DressingMachineBlockEntity.read(tag, "rest", registries);
        progress = tag.getDouble("progress");
        skin.load(tag);
    }
}
