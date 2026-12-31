package com.trtr.electric;

import java.util.ArrayList;
import java.util.List;

import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 并网：两台交流发电机要接到一起，频率得一样，还得正好同拍。合上去以后它们互相拖着，再也不会走散。
 * 差着拍子合闸等于短路：熔断器全跳，后来的那台被甩出来。
 *
 * <p>早期电厂在开关两边跨接两只灯，看它们一明一暗，全暗的那一刻合闸（{@link SynchroscopeBlockEntity}）。
 */
public final class Synchronism {
    public static final double RATED_HERTZ = 50;
    /** 合得上的相位差，周：三十多度以内。 */
    public static final double PHASE_WINDOW = 0.1;
    /** 合得上的频率差，Hz。 */
    public static final double HERTZ_WINDOW = 0.3;

    /** 网上的一台交流发电机。 */
    public interface Machine {
        BlockPos pos();

        /** 转起来了，发得出电。 */
        boolean turning();

        double hertz();

        /** 此刻走到一周的哪里，0～1。 */
        double phase();

        /** 跟着谁走：同一组的首领的位置；还没并过网的返回 null。 */
        BlockPos leader();

        /** 入组：从此按首领的拍子走。 */
        void follow(Machine leader);

        /** 两台由同一根轴带着，本来就同拍。 */
        boolean sameShaft(Machine other);

        /** 差着拍子合了闸。 */
        void thrownOut();

        /** 真正转着的那台：隔着变压器送过来的，是对面网上的发电机。 */
        default Machine root() {
            return this;
        }
    }

    /** 相位差，周，折到 −0.5～0.5。 */
    public static double difference(double a, double b) {
        double gap = a - b;
        return gap - Math.rint(gap);
    }

    public static boolean inStep(Machine a, Machine b) {
        Machine first = a.root(), second = b.root();
        return first.pos().equals(second.pos()) || first.sameShaft(second) || Math.abs(a.hertz() - b.hertz()) <= HERTZ_WINDOW
                && Math.abs(difference(a.phase(), b.phase())) <= PHASE_WINDOW;
    }

    static List<Machine> machines(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, Iterable<BlockPos> keys) {
        List<Machine> machines = new ArrayList<>();
        for (BlockPos key : keys) {
            if (graph.node(key) instanceof Machine machine && machine.turning()) machines.add(machine);
        }
        return machines;
    }

    /** 每次结算后看一眼：网上有没有不是一组的发电机。返回有没有合错闸。 */
    static boolean check(Level level, NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, List<BlockPos> keys) {
        List<Machine> machines = machines(graph, keys);
        if (machines.isEmpty()) return false;
        // The leader is the one the others already follow; a part that was cut off elects its own.
        Machine leader = machines.stream().filter(machine -> machine.pos().equals(machine.leader())).findFirst().orElse(null);
        if (leader == null) {
            leader = machines.getFirst();
            BlockPos lost = leader.leader();
            for (Machine machine : machines) {
                if (lost != null && lost.equals(machine.leader())) machine.follow(leader);
            }
            leader.follow(leader);
        }
        boolean clash = false;
        for (Machine machine : machines) {
            if (leader.pos().equals(machine.leader())) {
                machine.follow(leader);
            } else if (inStep(machine, leader)) {
                Machine joining = machine.root(), running = leader.root();
                if (!joining.pos().equals(running.pos()) && !joining.sameShaft(running)) {
                    com.trtr.integration.ProgressLinks.near(level, machine.pos(), "electric/in_step");
                }
                machine.follow(leader);
            } else {
                machine.thrownOut();
                clash = true;
            }
        }
        return clash;
    }

    private Synchronism() {}
}
