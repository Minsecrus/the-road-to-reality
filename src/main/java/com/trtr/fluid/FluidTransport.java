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
 * 水头高过管子承得住的（{@link PipeBlock#maxHead}）也一样：最吃不住的那一段爆开。
 */
public final class FluidTransport {
    /** 一次寻路最多走过的管段数。 */
    public static final int MAX_NODES = 256;
    /** 泵的额定流量 mB/秒。 */
    public static final double PUMP_MB = 100;

    /** 一只阀全开时过得去多少：和它两头的铸铁管一样粗。只在开了一部分、两头又没有管子可比的时候用得着。 */
    public static final double VALVE_MB = 300;

    /** bore 是沿途最细的一段，opening 是沿途关得最小的那只阀开了几成。 */
    private record Node(BlockPos pos, Node parent, double bore, double opening, PumpBlockEntity pump, Direction only) {
        /** 过得去多少：按最细的一段，再按阀的开度打折。线性阀芯，开一半就过一半。 */
        double rate() {
            return opening >= 1 ? bore : opening * (bore == Double.MAX_VALUE ? VALVE_MB : bore);
        }
    }

    private record Route(LiquidPort destination, Node last) {}

    /**
     * 从这个端点（容器，或别的模块实现了 {@link LiquidPort} 的设备）往外送一秒的量。返回实际送出的 mB。
     * 够得着的去处按从低到高排，先灌最低的；它不认这种液体（{@link LiquidPort#fill} 返回 0）或者装不完这一秒的量，
     * 剩下的接着送给下一个——一秒里送出的总量不超过各条路上最细那一段的流量。
     */
    public static double push(LiquidPort source) {
        Level level = source.getLevel();
        if (level == null || source.outflowMb() < 1e-6) {
            return 0;
        }
        double sent = 0;
        for (Route route : find(level, source)) {
            LiquidPort destination = route.destination();
            double amount = Math.min(route.last().rate() - sent, Math.min(source.outflowMb(), destination.freeMb()));
            if (amount <= 1e-6) {
                continue;
            }
            if (burst(level, route, source.getBlockPos().getY())) {
                source.drain(amount);
                return sent + amount;
            }
            Solution portion = source.peek(amount);
            for (Node node = route.last(); node != null; node = node.parent()) {
                if (level.getBlockState(node.pos()).getBlock() instanceof PipeBlock pipe
                        && MaterialCompatibility.rating(pipe.material(), portion) == MaterialCompatibility.Rating.FAIL) {
                    level.destroyBlock(node.pos(), false);
                    source.drain(amount);
                    return sent + amount;
                }
            }
            double accepted = destination.fill(portion);
            if (accepted <= 1e-9) {
                continue;
            }
            source.drain(accepted);
            sent += accepted;
            meter(level, route, accepted);
            if (route.last().pump() != null) {
                route.last().pump().noteHead(lift(level, source.getBlockPos(), destination.getBlockPos()));
            }
        }
        return sent;
    }

    /** 泵要提多高：看得见的高差，加上往上游送时河本身升高的那一份。 */
    private static int lift(Level level, BlockPos from, BlockPos to) {
        return (int) Math.ceil(com.trtr.water.Waters.lift(level, from, to) - 1e-6);
    }

    /**
     * 泵把从天然水里抽上来的水送进出水口那边的管道或容器，返回送出的 mB（{@link PumpBlockEntity}）。
     * 泵在这条路上就是动力，去处不论高低。
     */
    static double pushFrom(PumpBlockEntity pump, Solution water) {
        Level level = pump.getLevel();
        Outlet outlet = new Outlet(pump, water);
        double left = Math.min(water.volumeMb(), PUMP_MB * pump.activeRatio());
        double sent = 0;
        for (Route route : outlets(level, pump, outlet)) {
            double amount = Math.min(left, Math.min(route.last().rate() - sent, route.destination().freeMb()));
            if (amount <= 1e-6) continue;
            if (burst(level, route, pump.getBlockPos().getY())) return sent + amount;
            double accepted = route.destination().fill(water.portion(amount));
            if (accepted <= 1e-9) continue;
            pump.noteHead(lift(level, pump.getBlockPos(), route.destination().getBlockPos()));
            sent += accepted;
            left -= accepted;
            meter(level, route, accepted);
        }
        return sent;
    }

    /** 沿途的阀各记下过了多少：流量就在那里量。 */
    private static void meter(Level level, Route route, double milliBuckets) {
        for (Node node = route.last(); node != null; node = node.parent()) {
            if (level.getBlockEntity(node.pos()) instanceof ValveBlockEntity valve) valve.passed(milliBuckets);
        }
    }

    /**
     * 沿途有没有管子承不住水头；有就炸开超得最多的那一段。一段管子受的水头是它上面还有多少格水：
     * 泵前面（或没有泵）从源的液面算起，泵后面从那半条路上最高的一点算起，因为那一整根水柱都压在下面的管子上。
     */
    private static boolean burst(Level level, Route route, int sourceY) {
        int lifted = Math.max(sourceY, route.destination().getBlockPos().getY());
        for (Node node = route.last(); node != null && node.pump() != null; node = node.parent()) {
            lifted = Math.max(lifted, node.pos().getY());
        }
        Node worst = null;
        int worstOver = 0;
        int worstHead = 0;
        for (Node node = route.last(); node != null; node = node.parent()) {
            if (!(level.getBlockState(node.pos()).getBlock() instanceof PipeBlock pipe)) continue;
            int head = (node.pump() != null ? lifted : sourceY) - node.pos().getY();
            if (head > pipe.maxHead() && head - pipe.maxHead() > worstOver) {
                worst = node;
                worstOver = head - pipe.maxHead();
                worstHead = head;
            }
        }
        if (worst == null) return false;
        PipeBlock pipe = (PipeBlock) level.getBlockState(worst.pos()).getBlock();
        level.destroyBlock(worst.pos(), false);
        level.playSound(null, worst.pos(), net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.7F);
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, worst.pos().getX() + 0.5, worst.pos().getY() + 0.5,
                    worst.pos().getZ() + 0.5, 40, 0.4, 0.4, 0.4, 0.2);
            tellNearby(server, worst.pos(), net.minecraft.network.chat.Component.translatable("message.trtr.pipe_burst", pipe.getName(),
                    pipe.maxHead(), worstHead));
        }
        return true;
    }

    /** 管子坏了：告诉附近的人为什么。 */
    static void tellNearby(net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.network.chat.Component why) {
        for (var player : level.players()) {
            if (player.blockPosition().closerThan(pos, 24)) player.displayClientMessage(why, true);
        }
    }

    /** 出水口那边有没有收得下水的去处：没有就不去动那格水源。 */
    static boolean accepts(PumpBlockEntity pump, Solution water) {
        return !outlets(pump.getLevel(), pump, new Outlet(pump, water)).isEmpty();
    }

    private record Outlet(PumpBlockEntity pump, Solution water) implements LiquidPort {
        @Override public Level getLevel() { return pump.getLevel(); }
        @Override public BlockPos getBlockPos() { return pump.getBlockPos(); }
        @Override public double freeMb() { return 0; }
        @Override public double fill(Solution incoming) { return 0; }
    }

    private static List<Route> outlets(Level level, PumpBlockEntity pump, Outlet source) {
        Direction facing = pump.getBlockState().getValue(PumpBlock.FACING);
        BlockPos origin = pump.getBlockPos();
        Node start = new Node(origin, null, PUMP_MB * pump.activeRatio(), 1, pump, facing);
        Deque<Node> queue = new ArrayDeque<>();
        Map<BlockPos, Node> seen = new HashMap<>();
        List<Route> routes = new ArrayList<>();
        seen.put(origin, start);
        queue.add(start);
        while (!queue.isEmpty() && seen.size() <= MAX_NODES) {
            Node node = queue.poll();
            for (Direction direction : Direction.values()) {
                if (node.only() == null || node.only() == direction) {
                    enter(level, source, node.pos(), direction, node, queue, seen, routes);
                }
            }
        }
        routes.sort(java.util.Comparator.comparingInt(route -> route.destination().getBlockPos().getY()));
        return routes;
    }

    private static List<Route> find(Level level, LiquidPort source) {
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
        // 稳定排序：同样高的去处保持寻路时先到的在前（与只取最低一个时的结果一致）。
        routes.sort(java.util.Comparator.comparingInt(route -> route.destination().getBlockPos().getY()));
        return routes;
    }

    private static boolean isTrough(BlockState state) {
        return state.getBlock() instanceof PipeBlock pipe && pipe.gravityOnly();
    }

    private static void enter(Level level, LiquidPort source, BlockPos from, Direction direction, Node node,
            Deque<Node> queue, Map<BlockPos, Node> seen, List<Route> routes) {
        BlockPos pos = from.relative(direction);
        if (seen.containsKey(pos) || pos.equals(source.getBlockPos())) {
            return;
        }
        if (!com.trtr.steel.Threading.joined(level, from, pos)) return; // threads of two shops: not screwed together
        BlockState state = level.getBlockState(pos);
        if (direction == Direction.UP && (isTrough(state) || (node != null && isTrough(level.getBlockState(from))))) {
            return;
        }
        double bore = node == null ? Double.MAX_VALUE : node.bore();
        double opening = node == null ? 1 : node.opening();
        PumpBlockEntity pump = node == null ? null : node.pump();
        Node next = null;
        if (state.getBlock() instanceof PipeBlock pipe) {
            next = new Node(pos, node, Math.min(bore, pipe.flowMb()), opening, pump, null);
        } else if (state.getBlock() instanceof ValveBlock) {
            double open = ValveBlock.opening(level, pos, state);
            if (open > 0) {
                next = new Node(pos, node, bore, Math.min(opening, open), pump, null);
            }
        } else if (state.getBlock() instanceof PumpBlock) {
            if (state.getValue(PumpBlock.FACING) == direction && level.getBlockEntity(pos) instanceof PumpBlockEntity entity
                    && entity.activeRatio() > 0) {
                next = new Node(pos, node, Math.min(bore, PUMP_MB * entity.activeRatio()), opening, entity, direction);
            }
        } else if (node != null && level.getBlockEntity(pos) instanceof LiquidPort destination) {
            int drop = source.getBlockPos().getY() - pos.getY();
            boolean downhill = drop > 0 || (drop == 0 && source.feedsLevel());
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
