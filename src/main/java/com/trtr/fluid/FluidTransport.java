package com.trtr.fluid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.chem.Solution;
import com.trtr.process.MaterialCompatibility;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 管道里的流动（docs/018「容器与管道」）。不做压力求解，只判断能不能流、每秒最多多少：
 * 每个容器每秒沿相连的管道找一个去处。自流只流向更低的容器；经过运转的泵则不论高低。
 * 流量取沿途最细的一段；管道里不存液体，沿途不混合。阀门关着就不通，木槽不能往上走。
 * 管材被所送液体蚀穿（耐蚀表的 ✗）时，那一段管子坏掉，这一秒的液体洒掉。
 */
public final class FluidTransport {
    /** 一次寻路最多走过的管段数。 */
    public static final int MAX_NODES = 256;
    /** 泵的额定流量 mB/秒。 */
    public static final double PUMP_MB = 100;

    private record Node(BlockPos pos, Node parent, double rate, PumpBlockEntity pump, Direction only) {}

    private record Route(VesselBlockEntity destination, Node last) {}

    /** 从这个容器往外送一秒的量。返回实际送出的 mB。 */
    public static double push(VesselBlockEntity source) {
        Level level = source.getLevel();
        if (level == null || source.volumeMb() < 1e-6) {
            return 0;
        }
        Route route = find(level, source);
        if (route == null) {
            return 0;
        }
        VesselBlockEntity destination = route.destination();
        double amount = Math.min(route.last().rate(), Math.min(source.volumeMb(), destination.freeMb()));
        if (amount <= 1e-6) {
            return 0;
        }
        Solution portion = source.peek(amount);
        for (Node node = route.last(); node != null; node = node.parent()) {
            if (level.getBlockState(node.pos()).getBlock() instanceof PipeBlock pipe
                    && MaterialCompatibility.rating(pipe.material(), portion) == MaterialCompatibility.Rating.FAIL) {
                level.destroyBlock(node.pos(), false);
                source.drain(amount);
                return amount;
            }
        }
        double accepted = destination.fill(portion);
        source.drain(accepted);
        if (route.last().pump() != null) {
            route.last().pump().noteHead(destination.getBlockPos().getY() - source.getBlockPos().getY());
        }
        return accepted;
    }

    private static Route find(Level level, VesselBlockEntity source) {
        BlockPos origin = source.getBlockPos();
        Deque<Node> queue = new ArrayDeque<>();
        Map<BlockPos, Node> seen = new HashMap<>();
        List<Route> routes = new ArrayList<>();
        for (Direction direction : Direction.values()) {
            enter(level, source, origin, direction, null, queue, seen, routes);
        }
        while (!queue.isEmpty() && seen.size() <= MAX_NODES) {
            Node node = queue.poll();
            for (Direction direction : Direction.values()) {
                if (node.only() == null || node.only() == direction) {
                    enter(level, source, node.pos(), direction, node, queue, seen, routes);
                }
            }
        }
        Route best = null;
        for (Route route : routes) {
            if (best == null || route.destination().getBlockPos().getY() < best.destination().getBlockPos().getY()) {
                best = route;
            }
        }
        return best;
    }

    private static boolean isTrough(BlockState state) {
        return state.getBlock() instanceof PipeBlock pipe && pipe.gravityOnly();
    }

    private static void enter(Level level, VesselBlockEntity source, BlockPos from, Direction direction, Node node,
            Deque<Node> queue, Map<BlockPos, Node> seen, List<Route> routes) {
        BlockPos pos = from.relative(direction);
        if (seen.containsKey(pos) || pos.equals(source.getBlockPos())) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (direction == Direction.UP && (isTrough(state) || (node != null && isTrough(level.getBlockState(from))))) {
            return;
        }
        double rate = node == null ? Double.MAX_VALUE : node.rate();
        PumpBlockEntity pump = node == null ? null : node.pump();
        Node next = null;
        if (state.getBlock() instanceof PipeBlock pipe) {
            next = new Node(pos, node, Math.min(rate, pipe.flowMb()), pump, null);
        } else if (state.getBlock() instanceof ValveBlock) {
            if (state.getValue(ValveBlock.OPEN)) {
                next = new Node(pos, node, rate, pump, null);
            }
        } else if (state.getBlock() instanceof PumpBlock) {
            if (state.getValue(PumpBlock.FACING) == direction && level.getBlockEntity(pos) instanceof PumpBlockEntity entity
                    && entity.activeRatio() > 0) {
                next = new Node(pos, node, Math.min(rate, PUMP_MB * entity.activeRatio()), entity, direction);
            }
        } else if (node != null && level.getBlockEntity(pos) instanceof VesselBlockEntity destination) {
            boolean downhill = pos.getY() < source.getBlockPos().getY();
            if ((downhill || pump != null) && destination.freeMb() > 1e-6) {
                routes.add(new Route(destination, node));
            }
            return;
        }
        if (next != null) {
            seen.put(pos, next);
            queue.add(next);
        }
    }

    private FluidTransport() {}
}
