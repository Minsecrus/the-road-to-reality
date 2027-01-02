package com.trtr.furnacegear;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.DryCells;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.network.ElectricSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 电磁开关：线圈一通电就吸动铁芯，拨贴着它的重机器（{@link Commanded}）的操纵杆。红石接通线圈，电从电网来，
 * 没接电网就用盒里那节干电池。出力气的是机器自己的轴，线圈只要几十瓦。信号不断，每秒拨一次；机器还没干完就不理它。
 */
public class SolenoidBlockEntity extends ElectricBlockEntity implements DryCells.Holder, com.trtr.electric.Insulated {
    public enum Kind { SOLENOID }

    public static final double WATTS = 20;

    private boolean pulled;
    private ItemStack cell = ItemStack.EMPTY;
    private double owed;

    public SolenoidBlockEntity(BlockPos pos, BlockState state) {
        super(FurnaceGearModule.SOLENOID_ENTITY.get(), pos, state);
    }

    private boolean signalled() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    @Override
    public double demandWatts() {
        return signalled() ? WATTS : 0;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        boolean pull = signalled();
        if (pull && (ratio <= 0 || result.demand() <= 0)) pull = DryCells.draw(this, WATTS) > 0;
        if (pull != pulled) {
            pulled = pull;
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.4F, pull ? 1.2F : 0.9F);
        }
        if (!pull) return;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof Commanded machine) machine.command();
        }
    }

    private boolean attached() {
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof Commanded) return true;
        }
        return false;
    }

    @Override
    public ItemStack cell() {
        return cell;
    }

    @Override
    public void setCell(ItemStack cell) {
        this.cell = cell;
        setChanged();
    }

    @Override
    public double owed() {
        return owed;
    }

    @Override
    public void setOwed(double joules) {
        owed = joules;
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(ElectricModule.DRY_CELL.get());
    }

    /** 拿干电池右键：装上，旧的退回来。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        ItemStack old = cell;
        setCell(held.copyWithCount(1));
        held.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        player.displayClientMessage(Component.translatable("message.trtr.dry_cell.fitted", DryCells.percent(cell)), true);
    }

    @Override
    public void dropContents() {
        if (level != null) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), cell);
        cell = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("cell", cell.saveOptional(registries));
        tag.putDouble("owed", owed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cell = ItemStack.parseOptional(registries, tag.getCompound("cell"));
        owed = tag.getDouble("owed");
    }

    /** 右键看它缺什么：机器、信号还是电。蹲下取出电池。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !cell.isEmpty()) {
            KnappingMenu.give(player, cell);
            setCell(ItemStack.EMPTY);
            return;
        }
        player.displayClientMessage(Component.translatable("message.trtr.solenoid." + (!attached() ? "no_machine"
                : !signalled() ? "waiting" : pulled ? "pulled" : "no_current"))
                .append(cell.isEmpty() ? Component.empty() : Component.translatable("message.trtr.dry_cell.left", DryCells.percent(cell))), true);
    }
}
