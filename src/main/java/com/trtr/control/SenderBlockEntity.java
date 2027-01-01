package com.trtr.control;

import java.util.List;
import java.util.Locale;

import com.trtr.knowledge.InstrumentItem;
import com.trtr.measure.Gauge;
import com.trtr.measure.Measures;
import com.trtr.process.CurrentLoop;
import com.trtr.signal.SignalLines;
import com.trtr.signal.TestLeadsItem;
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
 * 变送器（docs/052）：把量到的数变成 4～20 mA 送上仪表线。它没有自己的电源，电从收信号的那台表来。
 *
 * <p>它会出三种毛病，线上看着各不一样。放久了零点慢慢走偏，电流照样好看，数却不对，要拿手上的仪器去对；
 * 量程选小了，里头的测头会被撑坏，电流顶到 21.6 mA 不下来；那里没有东西可量，电流停在 3.5 mA。
 * 线断了是另一回事：一点电流也没有。
 */
public class SenderBlockEntity extends MountedBlockEntity implements TestLeadsItem.Trimmed {
    /** 过了量程一倍还撑着，这么多秒测头就坏了。压力表的弹簧管、毫伏表的游丝都受不了长时间打表。 */
    private static final int STRAIN_SECONDS = 20;
    /** 一天里零点走多少（满刻度的比例，标准差）。早年电子管、晶体管的变送器一个月走满刻度的百分之一，这里按十天算一个月。 */
    private static final double DRIFT_PER_DAY = 0.01 / Math.sqrt(10);

    private double zero;
    private long driftedAt = -1;
    private boolean broken;
    private int strained;
    private double reading = Double.NaN;

    public SenderBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.TRANSMITTER_ENTITY.get(), pos, state);
    }

    @Override
    void tick(long time) {
        if (Math.floorMod(time + worldPosition.asLong(), 20) == 0) second();
    }

    @Override
    protected void begin() {
        second();
    }

    /** 走一秒。 */
    public void second() {
        if (level == null) return;
        drift();
        Gauge dial = channel.dial();
        double truth = Measures.truth(level, measuredPos(), channel.quantity(), measuredSide());
        strained = !Double.isNaN(truth) && truth > dial.high() + dial.span() ? strained + 1 : 0;
        if (strained >= STRAIN_SECONDS && !broken) {
            broken = true;
            level.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.5F, 1.4F);
        }
        reading = channel.second(level, measuredPos(), measuredSide());
        report(SignalLines.Terminal.sender(milliamps()));
        setChanged();
    }

    private void drift() {
        long day = level.getGameTime() / 24_000;
        if (driftedAt >= 0 && day > driftedAt) zero += DRIFT_PER_DAY * Math.sqrt(day - driftedAt) * level.getRandom().nextGaussian();
        driftedAt = day;
    }

    /** 此刻把电流掐在多少。 */
    public double milliamps() {
        if (broken) return CurrentLoop.BROKEN_ELEMENT_MA;
        if (Double.isNaN(reading)) return CurrentLoop.NOTHING_MA;
        return CurrentLoop.milliamps((reading - channel.dial().low()) / channel.dial().span() + zero);
    }

    public boolean broken() {
        return broken;
    }

    /** 零点差多少，满刻度的比例。 */
    public double zero() {
        return zero;
    }

    /** 游戏测试用：让它偏这么多。 */
    public void setZero(double zero) {
        this.zero = zero;
        setChanged();
    }

    // ---- 手

    /** 手上同一种量的仪器来对零点；测头坏了拿一只黄铜件换。 */
    @Override
    boolean wants(ItemStack held) {
        return held.is(SPARE.get()) || InstrumentItem.measures(held, channel.quantity());
    }

    private static final java.util.function.Supplier<net.minecraft.world.item.Item> SPARE = com.trtr.leadsilver.LeadSilverModule.BRASS_FITTING;

    @Override
    void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(SPARE.get())) {
            if (!broken) {
                player.displayClientMessage(Component.translatable("message.trtr.transmitter.element_good"), true);
                return;
            }
            held.consume(1, player);
            broken = false;
            strained = 0;
            level.playSound(null, worldPosition, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 0.6F, 1.3F);
            player.displayClientMessage(Component.translatable("message.trtr.transmitter.element_new"), true);
            setChanged();
            return;
        }
        double truth = Measures.truth(level, measuredPos(), channel.quantity(), measuredSide());
        Gauge.Reading mine = InstrumentItem.compare(held, channel.quantity(), truth, level.getRandom());
        if (mine.state() != Gauge.State.READS || broken) {
            player.displayClientMessage(Component.translatable("message.trtr.transmitter.cannot_compare"), true);
            return;
        }
        // The hand instrument is the standard now, its own error included.
        Gauge dial = channel.dial();
        String before = Gauge.write(dial.rounded(truth + zero * dial.span()), dial.step());
        zero = (mine.value() - truth) / dial.span();
        setChanged();
        player.displayClientMessage(Component.translatable("message.trtr.transmitter.compared", Gauge.write(mine.value(), mine.step()), before, channel.quantity().unit), true);
    }

    /** 表笔对零：把测头和设备隔开、放到零点上，拧调零螺丝到 4.00 mA。刻度不从零开始的（炉温）没有现成的零点，要拿温度计来对。 */
    @Override
    public Component trim(Player player) {
        if (channel.dial().low() != 0) return Component.translatable("message.trtr.transmitter.no_zero", channel.label());
        String was = String.format(Locale.ROOT, "%.2f", CurrentLoop.ZERO_MA + (CurrentLoop.FULL_MA - CurrentLoop.ZERO_MA) * zero);
        zero = 0;
        setChanged();
        return Component.translatable("message.trtr.transmitter.trimmed", was);
    }

    @Override
    protected void face(CompoundTag tag) {
        tag.putString("kind", "current");
        Panel.put(tag, "needle", Double.isNaN(reading) ? Double.NaN : fraction(reading) + zero);
        tag.putDouble("milliamps", Math.round(probe().milliamps() * 10) / 10.0);
        tag.putBoolean("broken", broken);
    }

    @Override
    protected void lines(List<Component> lines) {
        lines.add(broken ? Component.translatable("message.trtr.transmitter.broken")
                : Double.isNaN(reading) ? Component.translatable("message.trtr.control.no_reading", channel.label())
                : Component.translatable("message.trtr.transmitter.pointing", channel.label(), channel.show(channel.dial().rounded(reading + zero * channel.dial().span()))));
        SignalLines.Probe line = probe();
        lines.add(line.volts() < CurrentLoop.SENDER_VOLTS && line.milliamps() < 1 ? Component.translatable("message.trtr.transmitter.no_supply")
                : Component.translatable("message.trtr.transmitter.sending", String.format(Locale.ROOT, "%.1f", line.milliamps())));
        lines.add(Component.translatable("message.trtr.transmitter.scale", channel.span()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("zero", zero);
        tag.putLong("drifted", driftedAt);
        tag.putBoolean("broken", broken);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        zero = tag.getDouble("zero");
        driftedAt = tag.contains("drifted") ? tag.getLong("drifted") : -1;
        broken = tag.getBoolean("broken");
    }
}
