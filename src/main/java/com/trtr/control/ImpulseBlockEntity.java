package com.trtr.control;

import java.util.ArrayList;
import java.util.List;

import com.trtr.process.Impulses;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 发讯器（docs/052）：发条带着一只触点，用一通一断把读数送出去（{@link Impulses}）。两种走法：合多久是读数，或者合几下是几份。
 * 触点接得上仪表线，也接得上红石、电报机和无线电发射机，所以比电流信号走得远，也比它老三十年。
 */
public class ImpulseBlockEntity extends MountedBlockEntity {
    private boolean counting;
    /** 这一周期从哪一刻起，合到哪一刻为止。 */
    private long started = -1, until;
    /** 计数：还欠着几份没发出去。 */
    private double owed;
    private boolean closed;

    public ImpulseBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.IMPULSE_SENDER_ENTITY.get(), pos, state);
    }

    public boolean counting() {
        return counting;
    }

    public void setCounting(boolean counting) {
        this.counting = counting && !Double.isNaN(Channel.perSecond(channel.quantity()));
        started = -1;
        owed = 0;
        setChanged();
    }

    public boolean closed() {
        return closed;
    }

    @Override
    void tick(long time) {
        if (counting) count(time);
        else time(time);
    }

    @Override
    protected void begin() {
        report(SignalLines.Terminal.contact(closed));
    }

    private void time(long now) {
        if (started < 0 || now - started >= Impulses.CYCLE || now < started) {
            started = now;
            double reading = channel.now(level, measuredPos(), measuredSide());
            until = Double.isNaN(reading) ? now : now + Impulses.closedTicks((reading - channel.dial().low()) / channel.dial().span());
            setChanged();
        }
        close(now < until);
    }

    /** 满刻度时每秒一下。来得太快触点跟不上，欠着的记在齿轮上，慢慢补，一下也不丢。 */
    private void count(long now) {
        if (started < 0 || now - started >= 20 || now < started) {
            double reading = channel.now(level, measuredPos(), measuredSide());
            if (started >= 0 && !Double.isNaN(reading)) owed += Math.max(0, reading) / channel.dial().high();
            started = now;
            report(SignalLines.Terminal.contact(closed));
            setChanged();
        }
        if (now < until && until - now <= Impulses.PULSE) return;
        if (closed) {
            until = now + Impulses.PULSE;
            close(false);
        } else if (owed >= 1) {
            owed--;
            until = now + Impulses.PULSE;
            close(true);
        }
    }

    private void close(boolean now) {
        if (now != closed || Math.floorMod(level.getGameTime(), 20) == 0) report(SignalLines.Terminal.contact(now));
        if (now == closed) return;
        closed = now;
        level.setBlock(worldPosition, getBlockState().setValue(MountedBlock.POWERED, now), Block.UPDATE_ALL);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.12F, now ? 1.9F : 1.6F);
        setChanged();
    }

    @Override
    public void act(ServerPlayer player, ControlPayloads.Action action) {
        if (action.what() == ControlPayloads.FEED) setCounting(!counting);
        super.act(player, action);
        if (counting && Double.isNaN(Channel.perSecond(channel.quantity()))) setCounting(false);
    }

    @Override
    protected List<ControlPayloads.Knob> knobs() {
        List<ControlPayloads.Knob> knobs = new ArrayList<>(scaleKnobs());
        knobs.add(new ControlPayloads.Knob(ControlPayloads.FEED, "impulse", Component.translatable(counting ? "menu.trtr.control.feed.count" : "menu.trtr.control.feed.duration")));
        return knobs;
    }

    @Override
    protected void lines(List<Component> lines) {
        double reading = channel.now(level, measuredPos(), measuredSide());
        lines.add(Double.isNaN(reading) ? Component.translatable("message.trtr.control.no_reading", channel.label())
                : Component.translatable("message.trtr.transmitter.pointing", channel.label(), channel.show(reading)));
        lines.add(counting ? Component.translatable("message.trtr.impulse.each", weight(channel))
                : Component.translatable("message.trtr.impulse.cycle", Impulses.CYCLE / 20));
        if (counting && owed > 3) lines.add(Component.translatable("message.trtr.impulse.behind", (int) owed));
        lines.add(Component.translatable("message.trtr.transmitter.scale", channel.span()));
    }

    /** 一下算多少：满刻度时每秒一下。 */
    static Component weight(Channel channel) {
        double each = channel.dial().high() * Channel.perSecond(channel.quantity());
        return Component.literal(ControlModule.plain(each) + " " + Channel.totalUnit(channel.quantity()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("counting", counting);
        tag.putLong("started", started);
        tag.putLong("until", until);
        tag.putDouble("owed", owed);
        tag.putBoolean("closed", closed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        counting = tag.getBoolean("counting");
        started = tag.contains("started") ? tag.getLong("started") : -1;
        until = tag.getLong("until");
        owed = tag.getDouble("owed");
        closed = tag.getBoolean("closed");
    }
}
