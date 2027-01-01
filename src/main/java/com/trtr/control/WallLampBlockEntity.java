package com.trtr.control;

import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 信号灯：屏后那条线上的触点合着就亮，屏后直接来红石也一样。红灯、黄灯是报警灯，第一个亮的闪，按一下算看过；
 * 绿的、蓝的、白的只说通没通。没有电就不亮，可是报没报过警还记着，来电接着亮。
 */
public class WallLampBlockEntity extends WallPanelBlockEntity implements Watched, Alarm.Holder, SignalLines.Listener {
    /** 六瓦的指示灯泡。 */
    private static final double WATTS = 6;

    private final Alarm alarm = new Alarm();
    private boolean closed, powered;

    public WallLampBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.WALL_LAMP_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return closed ? WATTS : 1;
    }

    @Override
    public Alarm alarm() {
        return alarm;
    }

    /** 线那头的触点此刻合着。 */
    public boolean closed() {
        return closed;
    }

    /** 它此刻是不是首发。 */
    public boolean first() {
        return alarm.state() == Alarm.State.FIRST;
    }

    @Override
    public boolean contact() {
        return true;
    }

    @Override
    public byte shows() {
        return (byte) (!powered ? -1 : closed ? 100 : 0);
    }

    private WallBlock.Tint tint() {
        return getBlockState().getValue(WallBlock.TINT);
    }

    @Override
    public void contact(Direction side, boolean closed, long time) {
        if (side == facing().getOpposite()) turned(closed, time);
    }

    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (level != null && !wired()) turned(level.getSignal(measuredPos(), facing().getOpposite()) > 0, level.getGameTime());
    }

    /** 线那头的触点自己有电池，灯的电源断了照样记得住它动过。 */
    private void turned(boolean now, long time) {
        if (now == closed) return;
        closed = now;
        setChanged();
        if (tint().alarms()) alarm.set(level, worldPosition, now, time);
        alarmChanged();
    }

    @Override
    protected void second(boolean powered) {
        super.second(powered);
        this.powered = powered;
        turned(wired() ? milliamps() > CurrentLoop.DEAD_MA : level.getSignal(measuredPos(), facing().getOpposite()) > 0, level.getGameTime());
        alarmChanged();
    }

    @Override
    protected SignalLines.Terminal input(boolean powered) {
        return SignalLines.Terminal.receiver(true);
    }

    @Override
    public void alarmChanged() {
        if (level == null) return;
        Alarm.Look look = !powered ? Alarm.Look.DARK : tint().alarms() ? alarm.look() : closed ? Alarm.Look.LIT : Alarm.Look.DARK;
        if (getBlockState().getValue(WallBlock.LOOK) != look) level.setBlock(worldPosition, getBlockState().setValue(WallBlock.LOOK, look), Block.UPDATE_ALL);
        setChanged();
    }

    /** 按一下灯：整面屏都算看过。没什么要看的就说说它自己。 */
    @Override
    protected void press(Player player, double u, double v) {
        Component state = Component.translatable("message.trtr.wall.lamp." + (!powered ? "dead" : closed ? "closed" : "open"));
        boolean first = first();
        if (Alarm.acknowledge(level, worldPosition)) state = Component.translatable(first ? "message.trtr.wall.acknowledged_first" : "message.trtr.wall.acknowledged");
        player.displayClientMessage(plate().copy().append(" · ").append(state), true);
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.getItem() instanceof DyeItem dye && WallBlock.Tint.of(dye.getDyeColor()) != null || super.wants(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!(held.getItem() instanceof DyeItem dye)) {
            super.use(player, hand, held);
            return;
        }
        WallBlock.Tint tint = WallBlock.Tint.of(dye.getDyeColor());
        if (tint == null || tint == tint()) return;
        held.consume(1, player);
        level.setBlock(worldPosition, getBlockState().setValue(WallBlock.TINT, tint), Block.UPDATE_ALL);
        alarm.set(level, worldPosition, tint.alarms() && closed, level.getGameTime());
        alarmChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        alarm.save(tag);
        tag.putBoolean("closed", closed);
        tag.putBoolean("powered", powered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.getBoolean("seen")) return;
        alarm.load(tag);
        closed = tag.getBoolean("closed");
        powered = tag.getBoolean("powered");
    }
}
