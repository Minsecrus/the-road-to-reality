package com.trtr.electric;

import java.util.List;

import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 同步灯：两只灯跨接在左右两条线之间。两边差着拍子，灯两端就有电压；一明一暗的快慢是频率差，全暗就是同拍。
 * 它自己不把两边连起来。
 */
public class SynchroscopeBlockEntity extends BlockEntity {
    private static final int LOOK_TICKS = 4;

    public SynchroscopeBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.SYNCHROSCOPE_ENTITY.get(), pos, state);
    }

    private Synchronism.Machine machine(Direction side) {
        NetworkGraph.Component<BlockPos> component = line(side);
        if (component == null) return null;
        var machines = Synchronism.machines(ElectricNetwork.TYPE.graph(level), component.nodes());
        return machines.isEmpty() ? null : machines.getFirst().root();
    }

    private NetworkGraph.Component<BlockPos> line(Direction side) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        BlockPos line = worldPosition.relative(side);
        return graph.contains(line) ? graph.component(line) : null;
    }

    /** 左右两台等着并网的发电机；有一边没有，或者两边已经连着，是空的。 */
    public List<Synchronism.Machine> pair() {
        Synchronism.Machine a = machine(left()), b = machine(left().getOpposite());
        return a == null || b == null || a.pos().equals(b.pos()) ? List.of() : List.of(a, b);
    }

    /** 隔开左右两条线的那只拉开的闸刀；附近没有返回 null。 */
    public BlockPos openSwitch() {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        NetworkGraph.Component<BlockPos> a = line(left()), b = line(left().getOpposite());
        if (a == null || b == null || a == b) return null;
        for (BlockPos pos : BlockPos.betweenClosed(worldPosition.offset(-2, -1, -2), worldPosition.offset(2, 1, 2))) {
            if (!(level.getBlockEntity(pos) instanceof ConductorBlockEntity knife) || knife.kind() != ConductorBlockEntity.Kind.SWITCH || !knife.isOpen()) continue;
            boolean toA = false, toB = false;
            for (Direction side : Direction.values()) {
                BlockPos next = pos.relative(side);
                if (!graph.contains(next)) continue;
                toA |= graph.component(next) == a;
                toB |= graph.component(next) == b;
            }
            if (toA && toB) return pos.immutable();
        }
        return null;
    }

    /** 引线从哪两面伸出来。 */
    boolean leadsTo(Direction side) {
        return side.getAxis() == left().getAxis();
    }

    private Direction left() {
        return getBlockState().getValue(ElectricBlock.FACING).getClockWise();
    }

    static void tick(Level level, BlockPos pos, BlockState state, SynchroscopeBlockEntity lamps) {
        if (level.getGameTime() % LOOK_TICKS != 0) return;
        Synchronism.Machine a = lamps.machine(lamps.left()), b = lamps.machine(lamps.left().getOpposite());
        // Both lines dead: dark. One alive: the lamps burn through the other side's coils, steady and dim.
        double volts = a == null && b == null ? 0 : a == null || b == null ? 0.4 : Math.abs(Math.sin(Math.PI * Synchronism.difference(a.phase(), b.phase())));
        int light = (int) Math.round(15 * volts);
        if (state.getValue(LampBlock.LEVEL) != light) level.setBlock(pos, state.setValue(LampBlock.LEVEL, light), 3);
    }

    Component reading() {
        Synchronism.Machine a = machine(left()), b = machine(left().getOpposite());
        if (a == null || b == null) return Component.translatable("message.trtr.synchroscope.one_side");
        if (a.pos().equals(b.pos())) return Component.translatable("message.trtr.synchroscope.joined");
        return Component.translatable("message.trtr.synchroscope", hertz(a), hertz(b),
                Component.translatable(Synchronism.inStep(a, b) ? "message.trtr.synchroscope.now" : "message.trtr.synchroscope.wait"));
    }

    private static String hertz(Synchronism.Machine machine) {
        return String.format(java.util.Locale.ROOT, "%.2f", machine.hertz());
    }
}
