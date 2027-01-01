package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 控制棒传动：架在一列棒孔的顶上，硼钢棒挂在电磁离合器下面。离合器要电，也要一路信号准它提；
 * 哪一样断了，棒自己掉到底。准了以后听控制台的；没有控制台管它，就慢慢提到信号说的高度。
 *
 * <p>信号是仪表线上的 4～20 mA：4 是全插，20 是全提起，手操器、调节器、可编程控制器都送得出来。线断了、短了就没有读数，
 * 棒跟着掉下去：这套东西坏了也得往安全那边倒。没接仪表线就看红石，十五格是全提起。
 */
public class RodDriveBlockEntity extends ElectricBlockEntity implements com.trtr.electric.Insulated {
    public enum Kind { ROD_DRIVE }

    public static final double WATTS = 60;
    /** 每秒提起、放下、掉落全长的几成。 */
    static final double RAISE = 0.004, LOWER = 0.02, FALL = 0.5;
    private static final int LISTEN_TICKS = 60;

    private double withdrawn;
    private boolean permitted;
    private long commandedAt = Long.MIN_VALUE / 2;
    private double command;

    public RodDriveBlockEntity(BlockPos pos, BlockState state) {
        super(ReactorModule.ROD_DRIVE_ENTITY.get(), pos, state);
    }

    @Override
    public double demandWatts() {
        return WATTS;
    }

    /** 提起几成，0 全插。 */
    public double withdrawn() {
        return withdrawn;
    }

    /** 有电、有信号。 */
    public boolean permitted() {
        return permitted;
    }

    /** 下面连着几格棒孔。 */
    public int reach() {
        int reach = 0;
        while (reach < PileConsoleBlockEntity.MAX_SPAN && level.getBlockState(worldPosition.below(reach + 1)).is(ReactorModule.ROD_CHANNEL.get())) reach++;
        return reach;
    }

    public double insertedBlocks() {
        return (1 - withdrawn) * reach();
    }

    /** 信号说提到几成；0 是不准提。 */
    private double told() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return 0;
        SignalLines lines = SignalLines.get(server);
        Direction facing = getBlockState().getValue(RodDriveBlock.FACING);
        for (Direction side : new Direction[] {Direction.UP, facing}) {
            lines.set(worldPosition, side, SignalLines.Terminal.load());
            if (!lines.feeds(worldPosition, side)) continue;
            double now = lines.milliamps(worldPosition, side);
            return CurrentLoop.reads(now) ? CurrentLoop.fraction(now) : 0;
        }
        return level.getBestNeighborSignal(worldPosition) / 15.0;
    }

    /** 控制台每秒说一次要它动多少（正提负放）。 */
    void order(double change) {
        command = change;
        commandedAt = level.getGameTime();
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        double goal = told();
        boolean now = ratio > 0.5 && result.demand() > 0 && goal > 0;
        if (permitted && !now && withdrawn > 0) level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 0.6F);
        permitted = now;
        double change = !now ? -FALL : level.getGameTime() - commandedAt < LISTEN_TICKS ? command
                : Math.max(-LOWER, Math.min(RAISE, goal - withdrawn));
        double next = Math.max(0, Math.min(now ? goal : 1, withdrawn + change));
        if (next != withdrawn) {
            withdrawn = next;
            setChanged();
        }
    }

    @Override
    public Component status() {
        return Component.translatable(reach() == 0 ? "message.trtr.rod_drive.no_channel" : permitted ? "message.trtr.rod_drive"
                : "message.trtr.rod_drive.dropped", Math.round(withdrawn * 100), reach());
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.refresh(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("withdrawn", withdrawn);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        withdrawn = Math.max(0, Math.min(1, tag.getDouble("withdrawn")));
    }
}
