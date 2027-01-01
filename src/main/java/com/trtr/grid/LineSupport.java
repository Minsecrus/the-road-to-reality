package com.trtr.grid;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.electric.ElectricLink;
import com.trtr.electric.ElectricNetwork;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.process.PowerLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/**
 * 一座支架，记在 {@link LineData} 里，不在方块实体里：区块没加载它也在电网图上，线照样通。
 * 支架自己没有电阻；一档线的电阻、温升在 {@link LineSpan} 上，过载由支架代它报给电网。
 */
public final class LineSupport implements ElectricNode, ElectricNetwork.Protective {
    private final LineData data;
    public final BlockPos pos;
    public final SupportKind kind;
    int turn, layers;
    /** 除了架空线还挨着别的电气方块：线路在这里进厂出厂，见 {@link LineData#keepLoaded}。 */
    boolean terminal;
    final List<LineSpan> spans = new ArrayList<>();
    private double volts, amperes;
    private long settledAt = Long.MIN_VALUE / 2;
    long quietUntil;

    LineSupport(LineData data, BlockPos pos, SupportKind kind, int turn, int layers) {
        this.data = data;
        this.pos = pos.immutable();
        this.kind = kind;
        this.turn = turn;
        this.layers = Math.clamp(layers, 0, kind.maxLayers);
    }

    LineData data() {
        return data;
    }

    public LineEnd end() {
        return new LineEnd(pos, kind, turn, layers);
    }

    public List<LineSpan> spans() {
        return spans;
    }

    public int layers() {
        return layers;
    }

    public boolean earthed() {
        return spans.stream().anyMatch(LineSpan::earthed);
    }

    /** 线上此刻的电压，V；没电是 0。 */
    public double volts() {
        return data.level().getGameTime() - settledAt <= 40 ? volts : 0;
    }

    public double amperes() {
        return volts() > 0 ? amperes : 0;
    }

    /** 除了挨着的，还连着架得好好的那几档线的另一头。 */
    Map<BlockPos, ElectricLink> links() {
        ServerLevel level = data.level();
        Map<BlockPos, ElectricLink> links = level.isLoaded(pos) ? ElectricNetwork.links(level, pos, true) : new HashMap<>();
        if (level.isLoaded(pos)) {
            boolean whole = true;
            for (Direction side : Direction.Plane.HORIZONTAL) whole &= level.isLoaded(pos.relative(side));
            terminal = !links.isEmpty() || terminal && !whole;
        }
        for (LineSpan span : spans) if (span.isUp()) links.put(span.other(this).pos, span);
        return links;
    }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return true;
    }

    @Override
    public boolean alwaysAwake() {
        return true;
    }

    @Override
    public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
        // An alternating supply that is there but not drawn on is live all the same; a dynamo says nothing about whether it turns.
        volts = result.live() ? result.supply().volts() : 0;
        this.amperes = amperes;
        settledAt = data.level().getGameTime();
        for (LineSpan span : spans) {
            if (span.a == this) span.second();
        }
    }

    @Override
    public boolean isFuse() {
        return false;
    }

    @Override
    public boolean overCurrent() {
        for (LineSpan span : spans) if (span.a == this && span.parting()) return true;
        return false;
    }

    @Override
    public double opensAt() {
        double first = 1;
        for (LineSpan span : spans) if (span.a == this && span.parting()) first = Math.min(first, com.trtr.process.Conductors.opensAt(span.heat, span.amperes(), com.trtr.process.Conductors.WIRE_AMPACITY, com.trtr.process.Conductors.WIRE_HEAT));
        return first;
    }

    @Override
    public void trip(com.trtr.electric.Faults.Cause cause) {
        for (LineSpan span : List.copyOf(spans)) if (span.a == this && span.parting()) data.burnThrough(span);
    }

    CompoundTag save() {
        CompoundTag tag = end().write();
        tag.putBoolean("terminal", terminal);
        return tag;
    }

    static LineSupport load(LineData data, CompoundTag tag) {
        LineEnd end = LineEnd.read(tag);
        LineSupport support = new LineSupport(data, end.pos(), end.kind(), end.turn(), end.layers());
        support.terminal = tag.getBoolean("terminal");
        return support;
    }
}
