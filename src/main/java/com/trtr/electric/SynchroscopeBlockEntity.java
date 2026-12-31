package com.trtr.electric;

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
        BlockPos line = worldPosition.relative(side);
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        NetworkGraph.Component<BlockPos> component = graph.contains(line) ? graph.component(line) : null;
        if (component == null) return null;
        var machines = Synchronism.machines(graph, component.nodes());
        return machines.isEmpty() ? null : machines.getFirst().root();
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
