package com.trtr.fluid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.chem.Solution;
import com.trtr.measure.Quantity;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.PipeFlow;
import com.trtr.process.PipeFlow.Bore;
import com.trtr.process.WaterScale;
import com.trtr.water.Waters;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 管道里的流动（docs/058 管路）。每个源头（容器、带液口的设备、管口）每秒把自己够得着的管网解一遍：
 * 液面到各个进水口的落差推着水走，管越长越细、弯越多、阀关得越小，过得越少；支管按阻力分，不是谁低先给谁。
 * 算法在 {@link PipeFlow}，这里只管把方块认成一张网、把水送过去。
 *
 * <ul>
 * <li>泵转多快就推多少，要多大劲看它把水推得多高、路上损失多少（{@link PumpBlockEntity}）。吸得太高，泵里的水化成汽，出水变少直到没有。</li>
 * <li>管子可以翻过比液面高的地方，只要不高出 {@link PipeFlow#SIPHON} 格：那是虹吸。木槽敞着口，只能往下和往平处走。</li>
 * <li>水头高过管子承得住的（{@link PipeBlock#maxHead}），最吃不住的那一段爆开；管材被液体蚀穿的，那一段坏掉。洒出来的归环境管。</li>
 * <li>管道里不存液体，沿途不混合。几个源头挤一根管，各自过得都少。</li>
 * </ul>
 */
public final class FluidTransport {
    /** 泵按额定转速转时的排量，mB/秒：曲柄带的单缸活塞泵，合现实每秒一升半。 */
    public static final double PUMP_MB = 100;
    /** 一个源头最多认这么多格管子，再远的当作没接上。 */
    private static final int MAX_CELLS = 8192;
    private static final int CACHE_TICKS = 100;
    private static final double EPS = 1e-6;

    /** 管、阀、泵有任何改动就加一：缓存的管网作废。 */
    private static volatile int layout;

    static void changed(net.minecraft.world.level.LevelReader level) {
        if (!level.isClientSide()) layout++;
    }

    // ---- 认管网

    private enum Kind { PIPE, VALVE, PUMP, DEVICE }

    private static final class Cell {
        final BlockPos pos;
        final Kind kind;
        final Bore bore;
        final boolean trough;
        final Direction facing;
        /** 真的海拔：方块的 y，加上这一带的河画低了的那一份（{@link Waters#datum}）。 */
        final double z;
        /** 相邻的格子和方向。源头是 {@link #SOURCE}，去处是 −2、−3…… */
        final List<int[]> near = new ArrayList<>();

        Cell(BlockPos pos, double z, Kind kind, Bore bore, boolean trough, Direction facing) {
            this.pos = pos;
            this.z = z;
            this.kind = kind;
            this.bore = bore;
            this.trough = trough;
            this.facing = facing;
        }
    }

    private static final int SOURCE = -1;
    private static final Bore VALVE_BORE = new Bore(0.08, 100);

    /** 两个节点之间的一串管子。泵把它分成前后两截。 */
    private static final class Run {
        int from, to;
        double before, after;
        /** 阻力每秒都要重新问的：阀，和串在中间的设备。 */
        final List<Integer> valvesBefore = new ArrayList<>(), valvesAfter = new ArrayList<>();
        final List<Integer> cells = new ArrayList<>();
        final List<Integer> pumps = new ArrayList<>();
        /** 泵和木槽只许一个方向：1 是从 from 到 to，−1 反过来，0 都行。 */
        int way;
        boolean blocked;
    }

    private static final class Work {
        final List<Cell> cells = new ArrayList<>();
        final List<BlockPos> sinks = new ArrayList<>();
        /** 各个去处不肯收这种液体，再过这么多回才去问。 */
        final List<Integer> refused = new ArrayList<>();
        /** 管子里还记着上次送的那一份。 */
        boolean sending;
        final Map<Long, Double> datums = new HashMap<>();
        final List<Run> runs = new ArrayList<>();
        /** 有串在中间的设备。 */
        boolean devices;
        /** 有泵把水送出去、绕一圈又回到源头。 */
        boolean circuit;
        /** 节点：0 是源头，1… 是各个去处，再后面是岔口。 */
        int nodes;
        /** 不经过泵就通得到源头的节点：那里的管子关上阀也顶着整个落差。 */
        boolean[] gravity;
        int layout;
        long until;
    }

    /** 这一格所在区块的地面要加上多少才是真的海拔。一张网里每个区块只问一次。 */
    private static double datum(Level level, Work work, BlockPos pos) {
        return level instanceof ServerLevel server
                ? work.datums.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(pos), key -> Waters.datum(server, pos)) : 0;
    }

    private record Key(BlockPos who, Direction only) {}

    private static final Map<Level, Map<Key, Work>> WORKS = new WeakHashMap<>();

    private static Work work(Level level, BlockPos source, BlockPos who, Direction only) {
        Map<Key, Work> known = WORKS.computeIfAbsent(level, key -> new HashMap<>());
        long now = level.getGameTime();
        Key key = new Key(who, only);
        Work work = known.get(key);
        if (work == null || work.layout != layout || now >= work.until || now < work.until - CACHE_TICKS) {
            if (work != null) forget(level, work, who);
            if (known.size() > 4096) known.values().removeIf(each -> now >= each.until);
            work = survey(level, source.immutable(), only);
            work.layout = layout;
            work.until = now + CACHE_TICKS;
            known.put(key, work);
        }
        return work;
    }

    private static Work survey(Level level, BlockPos source, Direction only) {
        Work work = new Work();
        Map<BlockPos, Integer> index = new HashMap<>();
        Deque<Integer> queue = new ArrayDeque<>();
        List<int[]> starts = new ArrayList<>();
        for (Direction side : Direction.values()) {
            if (only != null && side != only) continue;
            int entered = enter(level, work, index, queue, source, SOURCE, null, side);
            if (entered >= 0) {
                starts.add(new int[] {entered, side.ordinal()});
                work.cells.get(entered).near.add(new int[] {SOURCE, side.getOpposite().ordinal()});
            }
        }
        while (!queue.isEmpty() && work.cells.size() < MAX_CELLS) {
            int at = queue.poll();
            Cell cell = work.cells.get(at);
            for (Direction side : Direction.values()) {
                if (cell.kind == Kind.PUMP && side != cell.facing || cell.kind == Kind.DEVICE && !opens(level, cell.pos, side)) continue;
                int next = enter(level, work, index, queue, source, at, cell, side);
                if (next == SOURCE || next == NOTHING) continue;
                link(work, at, next, side);
            }
        }
        contract(work, starts);
        return work;
    }

    private static final int NOTHING = Integer.MIN_VALUE;

    private static boolean opens(Level level, BlockPos pos, Direction side) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof InlineDevice.Housing housing && housing.opens(state, side);
    }

    private static void link(Work work, int a, int b, Direction side) {
        Cell cell = work.cells.get(a);
        for (int[] known : cell.near) if (known[0] == b && known[1] == side.ordinal()) return;
        cell.near.add(new int[] {b, side.ordinal()});
        if (b >= 0) work.cells.get(b).near.add(new int[] {a, side.getOpposite().ordinal()});
    }

    /** 从 from 往 side 走一步碰到什么：一格管路的编号、一个去处（−2 往下）、源头，或者什么也没有。 */
    private static int enter(Level level, Work work, Map<BlockPos, Integer> index, Deque<Integer> queue, BlockPos source, int from, Cell cell, Direction side) {
        BlockPos pos = (cell == null ? source : cell.pos).relative(side);
        if (pos.equals(source)) return SOURCE;
        if (!level.isLoaded(pos)) return NOTHING;
        if (cell != null && !com.trtr.steel.Threading.joined(level, cell.pos, pos)) return NOTHING; // threads of two shops: not screwed together
        BlockState state = level.getBlockState(pos);
        boolean trough = state.getBlock() instanceof PipeBlock pipe && pipe.gravityOnly();
        if (side == Direction.UP && (trough || cell != null && cell.trough)) return NOTHING;
        Cell next;
        double z = pos.getY() + datum(level, work, pos);
        if (state.getBlock() instanceof PipeBlock pipe) {
            next = new Cell(pos, z, Kind.PIPE, pipe.bore(), trough, null);
        } else if (state.getBlock() instanceof ValveBlock) {
            next = new Cell(pos, z, Kind.VALVE, null, false, null);
        } else if (state.getBlock() instanceof PumpBlock) {
            if (state.getValue(PumpBlock.FACING) != side) return NOTHING;
            next = new Cell(pos, z, Kind.PUMP, null, false, side);
        } else if (state.getBlock() instanceof InlineDevice.Housing housing) {
            if (!housing.opens(state, side.getOpposite()) || !(level.getBlockEntity(pos) instanceof InlineDevice device)) return NOTHING;
            next = new Cell(pos, z, Kind.DEVICE, device.bore(), false, null);
            work.devices = true;
        } else if (from != SOURCE && level.getBlockEntity(pos) instanceof LiquidPort) {
            int sink = work.sinks.indexOf(pos);
            if (sink < 0) {
                sink = work.sinks.size();
                work.sinks.add(pos);
                work.refused.add(0);
            }
            return -2 - sink;
        } else {
            return NOTHING;
        }
        Integer known = index.get(pos);
        if (known != null) return known;
        work.cells.add(next);
        index.put(pos, work.cells.size() - 1);
        queue.add(work.cells.size() - 1);
        return work.cells.size() - 1;
    }

    /** 把一格一格的管子收成几段：岔口和两头是节点，中间的串成一段。走到死头的不要。 */
    private static void contract(Work work, List<int[]> starts) {
        int[] node = new int[work.cells.size()];
        java.util.Arrays.fill(node, -1);
        work.nodes = 1 + work.sinks.size();
        for (int i = 0; i < node.length; i++) {
            if (work.cells.get(i).near.size() > 2) node[i] = work.nodes++;
        }
        java.util.Set<Long> walked = new java.util.HashSet<>();
        for (int[] start : starts) walk(work, node, walked, 0, null, start[0], start[1]);
        for (int i = 0; i < node.length; i++) {
            if (node[i] < 0) continue;
            for (int[] next : work.cells.get(i).near) walk(work, node, walked, node[i], i, next[0], next[1]);
        }
        for (Run run : work.runs) work.circuit |= run.to == 0 || run.from == 0 && run.to > work.sinks.size();
        work.gravity = new boolean[work.nodes];
        work.gravity[0] = true;
        for (boolean more = true; more;) {
            more = false;
            for (Run run : work.runs) {
                if (!run.pumps.isEmpty() || work.gravity[run.from] == work.gravity[run.to]) continue;
                work.gravity[run.from] = work.gravity[run.to] = true;
                more = true;
            }
        }
    }

    private static void walk(Work work, int[] node, java.util.Set<Long> walked, int from, Integer hub, int first, int direction) {
        if (first == SOURCE) return; // walked from the other end
        Run run = new Run();
        run.from = from;
        double[] length = new double[1];
        int previous = hub == null ? SOURCE : hub;
        int at = first;
        int heading = direction;
        if (hub != null) {
            Cell fork = work.cells.get(hub);
            if (!walked.add((long) hub << 3 | direction)) return;
            run.before += forkLoss(fork);
            run.cells.add(hub);
        }
        Bore last = hub == null ? null : work.cells.get(hub).bore;
        while (true) {
            Direction side = Direction.values()[heading];
            if (at <= -2) {
                run.to = -1 - at;
                break;
            }
            Cell cell = work.cells.get(at);
            boolean sloping = side.getAxis() == Direction.Axis.Y && (cell.trough || previous >= 0 && work.cells.get(previous).trough);
            if (sloping) run.way = side == Direction.DOWN ? 1 : -1;
            if (node[at] >= 0) {
                run.to = node[at];
                add(run, forkLoss(cell));
                run.cells.add(at);
                walked.add((long) at << 3 | side.getOpposite().ordinal());
                break;
            }
            run.cells.add(at);
            int[] out = null;
            for (int[] next : cell.near) if (next[0] != previous || next[1] != side.getOpposite().ordinal()) out = next;
            if (out == null || cell.near.size() < 2) return; // a dead end
            switch (cell.kind) {
                case PIPE -> {
                    add(run, cell.bore.resistance(1) + (out[1] == heading ? 0 : cell.bore.fitting(PipeFlow.BEND_DIAMETERS)));
                    last = cell.bore;
                }
                case VALVE, DEVICE -> (run.pumps.isEmpty() ? run.valvesBefore : run.valvesAfter).add(at);
                case PUMP -> {
                    run.pumps.add(at);
                    run.way = cell.facing == side ? 1 : -1;
                }
            }
            previous = at;
            at = out[0];
            heading = out[1];
            if (at == SOURCE) {
                if (from != 0 || run.way <= 0 || run.pumps.isEmpty()) return; // straight back to where it came from, or walked from the other end
                run.to = 0; // a circuit: the pump sends it round and home again
                work.runs.add(run);
                return;
            }
        }
        if (run.to == run.from) return;
        if (run.way < 0) turn(run);
        work.runs.add(run);
    }

    private static double forkLoss(Cell fork) {
        Bore bore = fork.bore == null ? VALVE_BORE : fork.bore;
        return bore.resistance(0.5) + bore.fitting(PipeFlow.TEE_DIAMETERS / 2);
    }

    private static void add(Run run, double resistance) {
        if (run.pumps.isEmpty()) run.before += resistance; else run.after += resistance;
    }

    private static void turn(Run run) {
        int end = run.from;
        run.from = run.to;
        run.to = end;
        double half = run.before;
        run.before = run.after;
        run.after = half;
        if (run.pumps.isEmpty()) {
            run.before += run.after;
            run.after = 0;
        } else {
            List<Integer> valves = new ArrayList<>(run.valvesBefore);
            run.valvesBefore.clear();
            run.valvesBefore.addAll(run.valvesAfter);
            run.valvesAfter.clear();
            run.valvesAfter.addAll(valves);
        }
        java.util.Collections.reverse(run.cells);
        java.util.Collections.reverse(run.pumps);
        run.way = 1;
    }

    // ---- 各处走着多少水

    /** 一个源头上次送的那一份，在一格管子里过了多少、水顶着多高的水头（比管子高出几格）。 */
    private record Passing(long at, double milliBuckets, double head) {}

    /** 管子 → 源头 → 它的那一份。一格管子里走着的是各个源头的和。 */
    private static final Map<Level, Long2ObjectOpenHashMap<Map<Long, Passing>>> TRAFFIC = new WeakHashMap<>();
    /** 源头一秒送一次；隔了这么久还没再送，那一份就停了。 */
    private static final int PASSES_TICKS = 25;

    /** 除 source 以外的源头，正在从这一格走多少。 */
    private static double carried(Level level, BlockPos pos, BlockPos source) {
        var traffic = TRAFFIC.get(level);
        Map<Long, Passing> here = traffic == null ? null : traffic.get(pos.asLong());
        if (here == null) return 0;
        double sum = 0;
        for (Map.Entry<Long, Passing> each : here.entrySet()) {
            if (each.getKey() != source.asLong() && fresh(level, each.getValue())) sum += each.getValue().milliBuckets;
        }
        return sum;
    }

    private static boolean fresh(Level level, Passing passing) {
        long now = level.getGameTime();
        return passing.at <= now && passing.at > now - PASSES_TICKS;
    }

    private static void record(Level level, BlockPos pos, BlockPos source, double milliBuckets, double head) {
        var traffic = TRAFFIC.computeIfAbsent(level, key -> new Long2ObjectOpenHashMap<>());
        if (traffic.size() > 65536) traffic.values().removeIf(here -> here.values().stream().noneMatch(each -> fresh(level, each)));
        traffic.computeIfAbsent(pos.asLong(), key -> new HashMap<>(2)).put(source.asLong(), new Passing(level.getGameTime(), milliBuckets, head));
    }

    /** source 上次送的那一份过完了。 */
    private static void forget(Level level, Work work, BlockPos source) {
        var traffic = TRAFFIC.get(level);
        if (traffic == null || !work.sending) return;
        work.sending = false;
        for (Cell cell : work.cells) {
            Map<Long, Passing> here = traffic.get(cell.pos.asLong());
            if (here == null) continue;
            here.remove(source.asLong());
            if (here.isEmpty()) traffic.remove(cell.pos.asLong());
        }
    }

    /** 管路上一格的测点：流量和压力（{@link com.trtr.measure.Measures}）；没有水在走，压力就是静水头：连着的最高的那片液面压下来多少。 */
    static double measure(Level level, BlockPos pos, Quantity quantity) {
        if (level.isClientSide() || quantity != Quantity.FLOW && quantity != Quantity.PRESSURE
                || !(level.getBlockState(pos).getBlock() instanceof PipeBlock || level.getBlockState(pos).getBlock() instanceof ValveBlock)) return Double.NaN;
        var traffic = TRAFFIC.get(level);
        Map<Long, Passing> here = traffic == null ? Map.of() : traffic.getOrDefault(pos.asLong(), Map.of());
        double flow = 0;
        double head = 0;
        for (Passing each : here.values()) {
            if (!fresh(level, each)) continue;
            flow += each.milliBuckets;
            head = Math.max(head, each.head);
        }
        if (quantity == Quantity.FLOW) return WaterScale.litresPerSecond(flow);
        return WaterScale.WEIGHT * (flow > EPS ? head : standing(level, pos)) / 1000;
    }

    /** 水停着的时候 pos 这一格顶着多高的水头：顺着管子找得到的、放得出水的液面里最高的。隔着关死的阀和泵的不算。 */
    private static double standing(Level level, BlockPos pos) {
        Work heights = new Work();
        double here = pos.getY() + datum(level, heights, pos);
        double most = 0;
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        seen.add(pos);
        queue.add(pos);
        while (!queue.isEmpty() && seen.size() < MAX_CELLS) {
            BlockPos cell = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (!level.isLoaded(next) || !seen.add(next)) continue;
                BlockState state = level.getBlockState(next);
                if (state.getBlock() instanceof PipeBlock pipe ? !pipe.gravityOnly() : state.getBlock() instanceof ValveBlock && ValveBlock.opening(level, next, state) > 0) {
                    queue.add(next);
                } else if (level.getBlockEntity(next) instanceof LiquidPort port && port.outflowMb() > EPS) {
                    most = Math.max(most, port.headY() + datum(level, heights, next) - here);
                }
            }
        }
        return most;
    }

    // ---- 送

    /**
     * 从这个端点往外送一秒的量，返回实际送出的 mB。去处不认这种液体（{@link LiquidPort#fill} 返回 0）就当它那一头堵着，重新分。
     */
    public static double push(LiquidPort source) {
        return push(source, null);
    }

    /** 只从 only 那一面出去。 */
    static double push(LiquidPort source, Direction only) {
        Level level = source.getLevel();
        if (level == null) return 0;
        BlockPos who = source instanceof OpenWater water ? water.who() : source.getBlockPos();
        Work work = work(level, source.getBlockPos(), who, only);
        forget(level, work, who);
        if (source.outflowMb() < EPS) return 0;
        LiquidPort[] sinks = new LiquidPort[work.sinks.size()];
        int open = 0;
        for (int i = 0; i < sinks.length; i++) {
            if (work.refused.get(i) > 0) {
                work.refused.set(i, work.refused.get(i) - 1);
            } else if (level.getBlockEntity(work.sinks.get(i)) instanceof LiquidPort port && port.freeMb() > EPS) {
                sinks[i] = port;
                open++;
            }
        }
        if (work.circuit) open++;
        for (; open > 0; open--) {
            double sent = send(level, source, who, work, sinks);
            if (sent >= 0) return sent;
        }
        return 0;
    }

    private static double valves(Level level, Work work, Run run, List<Integer> valves) {
        double resistance = 0;
        for (int each : valves) {
            BlockPos pos = work.cells.get(each).pos;
            if (work.cells.get(each).kind == Kind.DEVICE) {
                double metres = level.getBlockEntity(pos) instanceof InlineDevice device ? device.metres() : Double.POSITIVE_INFINITY;
                if (Double.isInfinite(metres)) return -1;
                resistance += work.cells.get(each).bore.resistance(metres);
                continue;
            }
            double opening = ValveBlock.opening(level, pos, level.getBlockState(pos));
            if (opening <= 0) return -1;
            Bore bore = VALVE_BORE;
            for (int cell : run.cells) if (work.cells.get(cell).bore != null) bore = work.cells.get(cell).bore;
            resistance += bore.fitting(PipeFlow.valveDiameters(opening));
        }
        return resistance;
    }

    /** 解一遍、送一遍。有去处不肯收，就把它划掉返回 −1，由 {@link #push} 再来。 */
    private static double send(Level level, LiquidPort source, BlockPos who, Work work, LiquidPort[] sinks) {
        double sourceHead = source.headY() + datum(level, work, source.getBlockPos());
        int count = work.runs.size();
        double[] full = new double[count]; // what the pumps of a run would push, or NaN
        double[] before = new double[count];
        double[] after = new double[count];
        double[] sucking = new double[count];
        boolean[] shut = new boolean[count];
        for (int i = 0; i < count; i++) {
            Run run = work.runs.get(i);
            double first = valves(level, work, run, run.valvesBefore);
            double second = valves(level, work, run, run.valvesAfter);
            shut[i] = first < 0 || second < 0 || isShut(run.from, sinks) || isShut(run.to, sinks);
            before[i] = run.before + Math.max(0, first);
            after[i] = run.after + Math.max(0, second);
            full[i] = Double.NaN;
            sucking[i] = 1;
            for (int pump : run.pumps) {
                BlockPos at = work.cells.get(pump).pos;
                // What another source is putting through it, it cannot take as well.
                double rated = level.getBlockEntity(at) instanceof PumpBlockEntity entity ? PUMP_MB * entity.activeRatio() - carried(level, at, who) : 0;
                full[i] = Double.isNaN(full[i]) ? rated : Math.min(full[i], rated);
                shut[i] |= rated <= EPS;
            }
        }
        double warmth = source.peek(1).temperatureK();
        double vapour = PipeFlow.vapourHead(Math.max(273, warmth));
        PipeFlow.Net net = null;
        int[][] parts = new int[count][];
        int[] node = new int[work.nodes];
        for (int round = 0; round < 12; round++) {
            net = new PipeFlow.Net();
            node[0] = net.fixed(sourceHead);
            for (int i = 0; i < sinks.length; i++) {
                node[1 + i] = sinks[i] == null ? -1 : net.fixed(sinks[i].inletY() + datum(level, work, work.sinks.get(i)));
            }
            for (int i = 1 + sinks.length; i < work.nodes; i++) node[i] = net.joint();
            for (int i = 0; i < count; i++) {
                parts[i] = null;
                if (shut[i]) continue;
                Run run = work.runs.get(i);
                double carried = 0;
                for (int cell : run.cells) carried += carried(level, work.cells.get(cell).pos, who) / run.cells.size();
                // A vessel it only runs into; the source it may come back to, if a pump drives it round.
                boolean oneWay = run.way != 0 || run.to >= 1 && run.to <= sinks.length;
                boolean backwards = run.way == 0 && run.from >= 1 && run.from <= sinks.length;
                int from = node[backwards ? run.to : run.from];
                int to = node[backwards ? run.from : run.to];
                if (run.pumps.isEmpty()) {
                    parts[i] = new int[] {net.pipe(from, to, before[i], carried, oneWay || backwards), from, to, backwards ? -1 : 1};
                } else {
                    int inlet = before[i] > 0 ? net.joint() : from;
                    int outlet = after[i] > 0 ? net.joint() : to;
                    if (inlet != from) net.pipe(from, inlet, before[i], carried, true);
                    int pump = net.pump(inlet, outlet, full[i] * sucking[i]);
                    if (outlet != to) net.pipe(outlet, to, after[i], carried, true);
                    parts[i] = new int[] {pump, inlet, outlet, 1};
                }
            }
            net.solve();
            boolean again = false;
            for (int i = 0; i < count; i++) {
                if (parts[i] == null || Math.abs(net.flow(parts[i][0])) < EPS) continue;
                Run run = work.runs.get(i);
                if (!run.pumps.isEmpty()) {
                    Cell pump = work.cells.get(run.pumps.getFirst());
                    double spare = PipeFlow.airHead(pump.pos.getY() - level.getSeaLevel()) - vapour + net.head(parts[i][1]) - pump.z - 0.5;
                    double share = PipeFlow.suction(spare);
                    if (Math.abs(share - sucking[i]) > 0.02) {
                        sucking[i] = round < 4 ? share : (share + sucking[i]) / 2;
                        if (sucking[i] < 0.02) {
                            shut[i] = true;
                            dry(level, work, run);
                        }
                        again = true;
                    }
                } else if (work.gravity[run.from] && overTheTop(level, work, run, net, parts[i])) {
                    shut[i] = true;
                    again = true;
                }
            }
            if (!again) break;
        }
        return deliver(level, source, who, work, sinks, net, parts, sourceHead, sucking);
    }

    private static boolean isShut(int node, LiquidPort[] sinks) {
        return node >= 1 && node <= sinks.length && sinks[node - 1] == null;
    }

    /** 自流的管子翻过的地方比那里的水头高出太多，水柱就断了。 */
    private static boolean overTheTop(Level level, Work work, Run run, PipeFlow.Net net, int[] part) {
        for (int k = 0; k < run.cells.size(); k++) {
            Cell cell = work.cells.get(run.cells.get(k));
            // An open trough has the air on it: no water stands in it above its own level.
            if (along(net, part, k, run.cells.size()) < cell.z - (cell.trough ? 0 : PipeFlow.SIPHON) * PipeFlow.airHead(cell.pos.getY() - level.getSeaLevel()) / PipeFlow.ATMOSPHERE) return true;
        }
        return false;
    }

    /** 一段里第 k 格的水头：两头之间按长短摊。 */
    private static double along(PipeFlow.Net net, int[] part, int k, int size) {
        double share = (k + 0.5) / size;
        if (part[3] < 0) share = 1 - share;
        return net.head(part[1]) + share * (net.head(part[2]) - net.head(part[1]));
    }

    private static void dry(Level level, Work work, Run run) {
        for (int pump : run.pumps) {
            if (level.getBlockEntity(work.cells.get(pump).pos) instanceof PumpBlockEntity entity) entity.worked(0, 0, 0, 0);
        }
    }

    private static double deliver(Level level, LiquidPort source, BlockPos who, Work work, LiquidPort[] sinks, PipeFlow.Net net, int[][] parts, double sourceHead, double[] sucking) {
        double[] wanted = new double[sinks.length];
        double total = 0;
        double home = 0; // what comes back to where it started
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == null) continue;
            Run run = work.runs.get(i);
            double flow = net.flow(parts[i][0]) * parts[i][3];
            if (run.to >= 1 && run.to <= sinks.length && flow > 0) wanted[run.to - 1] += flow;
            if (run.from >= 1 && run.from <= sinks.length && flow < 0) wanted[run.from - 1] -= flow;
            if (run.to == 0 && flow > 0) home += flow;
            if (run.from == 0 && flow < 0) home -= flow;
        }
        total += home;
        for (int i = 0; i < sinks.length; i++) {
            if (sinks[i] != null) wanted[i] = Math.min(wanted[i], sinks[i].freeMb());
            total += wanted[i];
        }
        if (total < EPS) return 0;
        double share = Math.min(1, source.outflowMb() / total);
        double moving = total * share;

        // The pipe that cannot bear it goes first, then the pipe this liquor eats.
        Cell worst = null;
        double over = 0, worstHead = 0;
        Map<MaterialCompatibility.Material, Cell> walls = new HashMap<>();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == null || Math.abs(net.flow(parts[i][0])) < EPS) continue;
            Run run = work.runs.get(i);
            boolean beyond = run.pumps.isEmpty() && !work.gravity[run.from];
            double lifted = pushed(work, run, net, parts[i]);
            for (int k = 0; k < run.cells.size(); k++) {
                Cell cell = work.cells.get(run.cells.get(k));
                if (!run.pumps.isEmpty() && cell.pos.equals(work.cells.get(run.pumps.getLast()).pos)) beyond = true;
                Block block = level.getBlockState(cell.pos).getBlock();
                if (!(block instanceof PipeBlock) && !(block instanceof ValveBlock)) continue;
                if (block instanceof PipeBlock pipe) walls.putIfAbsent(pipe.material(), cell);
                int holds = maxHead(level, cell.pos, block);
                double head = (beyond ? run.pumps.isEmpty() ? along(net, parts[i], k, run.cells.size()) : lifted : sourceHead) - cell.z;
                if (head > holds && head - holds > over) {
                    over = head - holds;
                    worst = cell;
                    worstHead = head;
                }
            }
        }
        if (worst != null) {
            burst(level, worst.pos, worstHead);
            spill(level, worst.pos, source.drain(moving));
            return moving;
        }
        Solution sample = source.peek(Math.min(moving, 1000));
        for (Map.Entry<MaterialCompatibility.Material, Cell> wall : walls.entrySet()) {
            if (MaterialCompatibility.rating(wall.getKey(), sample) == MaterialCompatibility.Rating.FAIL) {
                level.destroyBlock(wall.getValue().pos, false);
                spill(level, wall.getValue().pos, source.drain(moving));
                return moving;
            }
        }

        Journey journey = cooling == null && !work.devices ? null : travel(level, source, work, sinks.length, net, parts, share);
        double sent = 0;
        for (int i = 0; i < sinks.length; i++) {
            double amount = wanted[i] * share;
            if (amount < EPS) continue;
            Solution arriving = journey == null ? source.peek(amount) : journey.at(i + 1, amount);
            double accepted = sinks[i].fill(arriving);
            if (accepted <= 1e-9) {
                sinks[i] = null;
                work.refused.set(i, 2);
                if (sent <= 0) return -1; // that end is as good as shut: share it out again
                continue;
            }
            source.drain(accepted);
            sent += accepted;
        }
        if (home * share > EPS) {
            Solution back = journey == null ? source.peek(home * share) : journey.at(0, home * share);
            source.drain(home * share);
            source.fill(back);
            sent += home * share;
        }
        double part = sent / total;
        work.sending = true;
        if (journey != null) for (Stop stop : journey.stops) stop.device.passed(stop.before.scaled(part / share), stop.after.scaled(part / share));
        for (int i = 0; i < parts.length; i++) {
            if (parts[i] == null) continue;
            Run run = work.runs.get(i);
            double flow = Math.abs(net.flow(parts[i][0])) * part;
            double lifted = pushed(work, run, net, parts[i]);
            boolean beyond = false;
            for (int k = 0; k < run.cells.size(); k++) {
                Cell cell = work.cells.get(run.cells.get(k));
                BlockPos pos = cell.pos;
                if (!run.pumps.isEmpty() && pos.equals(work.cells.get(run.pumps.getLast()).pos)) beyond = true;
                double head = run.pumps.isEmpty() ? along(net, parts[i], k, run.cells.size()) : beyond ? lifted : net.head(parts[i][1]);
                record(level, pos, who, flow, head - cell.z);
                if (cell.kind == Kind.VALVE && level.getBlockEntity(pos) instanceof ValveBlockEntity valve) valve.passed(flow);
            }
            for (int pump : run.pumps) {
                if (level.getBlockEntity(work.cells.get(pump).pos) instanceof PumpBlockEntity entity) {
                    entity.worked((lifted - net.head(parts[i][1])) / run.pumps.size(), net.head(parts[i][1]) - work.cells.get(pump).z, flow, sucking[i]);
                }
            }
        }
        return sent;
    }

    // ---- 一路上变凉、换热、滤掉

    /**
     * 管子往外散的热（热的管家）：这一段不分岔的管子，液体按先后走过 pipes，出发时 departK，每秒过 milliBuckets，
     * 返回到头时几度。没有登记就不散热。
     */
    @FunctionalInterface
    public interface Cooling {
        double arrives(Level level, List<BlockPos> pipes, double departK, double milliBuckets);
    }

    private static Cooling cooling;

    public static void registerCooling(Cooling registered) {
        cooling = registered;
    }

    /** 经过了哪台设备，进去、出来各是什么样。 */
    private record Stop(InlineDevice device, Solution before, Solution after) {}

    /** 各处（0 是回到源头的，1… 是各个去处，再后面是岔口）到了什么液体。 */
    private static final class Journey {
        final Solution[] arrived;
        final List<Stop> stops = new ArrayList<>();

        Journey(int nodes) {
            arrived = new Solution[nodes];
        }

        void arrive(int node, Solution liquid) {
            arrived[node] = arrived[node] == null ? liquid : arrived[node].plus(liquid);
        }

        /** 到了 node 的液体，取 amount 那么多的一份。 */
        Solution at(int node, double amount) {
            Solution whole = arrived[node];
            return whole == null || whole.volumeMb() <= EPS ? Solution.EMPTY : whole.scaled(amount / whole.volumeMb());
        }
    }

    /** 让这一秒的液体顺着各段走一遍：上游的先走，岔口处先混匀再分。 */
    private static Journey travel(Level level, LiquidPort source, Work work, int sinks, PipeFlow.Net net, int[][] parts, double share) {
        Journey journey = new Journey(work.nodes);
        int count = parts.length;
        double[] flows = new double[count];
        int[] waiting = new int[work.nodes];
        double[] leaving = new double[work.nodes];
        List<Integer> left = new ArrayList<>();
        java.util.Set<Integer> forks = new java.util.HashSet<>();
        for (int i = 0; i < count; i++) {
            if (parts[i] == null) continue;
            flows[i] = net.flow(parts[i][0]) * parts[i][3] * share;
            if (Math.abs(flows[i]) < EPS) continue;
            left.add(i);
            Run run = work.runs.get(i);
            waiting[flows[i] > 0 ? run.to : run.from]++;
            leaving[flows[i] > 0 ? run.from : run.to] += Math.abs(flows[i]);
        }
        waiting[0] = 0; // it starts here
        while (!left.isEmpty()) {
            int next = -1;
            for (int i : left) {
                Run run = work.runs.get(i);
                if (waiting[flows[i] > 0 ? run.from : run.to] == 0) {
                    next = i;
                    break;
                }
            }
            boolean eddy = next < 0; // a pump stirring its own corner of the net: nothing comes first, so it goes in as it left the source
            if (eddy) next = left.getFirst();
            left.remove((Integer) next);
            Run run = work.runs.get(next);
            boolean forward = flows[next] > 0;
            double flow = Math.abs(flows[next]);
            int from = forward ? run.from : run.to;
            int to = forward ? run.to : run.from;
            Solution liquid = from == 0 || eddy || journey.arrived[from] == null ? source.peek(flow) : journey.arrived[from].scaled(flow / leaving[from]);
            List<BlockPos> stretch = new ArrayList<>();
            for (int k = 0; k < run.cells.size(); k++) {
                Cell cell = work.cells.get(run.cells.get(forward ? k : run.cells.size() - 1 - k));
                if (cell.kind == Kind.DEVICE) {
                    liquid = cool(level, stretch, liquid, flow);
                    if (level.getBlockEntity(cell.pos) instanceof InlineDevice device) {
                        Solution after = device.through(liquid);
                        journey.stops.add(new Stop(device, liquid, after));
                        liquid = after;
                    }
                } else if (cell.kind != Kind.PUMP && !(k == run.cells.size() - 1 && to > sinks) && !(k == 0 && from > sinks && !forks.add(from))) {
                    stretch.add(cell.pos); // a fork belongs to the first run that leaves it
                }
            }
            liquid = cool(level, stretch, liquid, flow);
            journey.arrive(to, liquid);
            if (to != 0) waiting[to]--;
        }
        return journey;
    }

    private static Solution cool(Level level, List<BlockPos> stretch, Solution liquid, double flow) {
        if (cooling == null || stretch.isEmpty() || liquid.isEmpty()) return liquid;
        double arrives = cooling.arrives(level, List.copyOf(stretch), liquid.temperatureK(), flow);
        stretch.clear();
        return liquid.atTemperature(arrives);
    }

    /** 泵出口顶到多高：后面那截要的水头，翻过高处的还得先到顶。 */
    private static double pushed(Work work, Run run, PipeFlow.Net net, int[] part) {
        if (run.pumps.isEmpty()) return 0;
        double head = net.head(part[2]);
        boolean beyond = false;
        for (int cell : run.cells) {
            if (beyond) head = Math.max(head, work.cells.get(cell).z);
            beyond |= cell == run.pumps.getLast();
        }
        return head;
    }

    // ---- 坏了

    private static void spill(Level level, BlockPos pos, Solution lost) {
        if (level instanceof ServerLevel server && !lost.isEmpty()) com.trtr.environment.Pollution.spill(server, pos, lost);
    }

    private static int maxHead(Level level, BlockPos pos, Block block) {
        return block instanceof PipeBlock pipe ? pipe.maxHead() : ValveBlock.maxHead(level, pos);
    }

    private static void burst(Level level, BlockPos pos, double head) {
        Block broken = level.getBlockState(pos).getBlock();
        int held = maxHead(level, pos, broken);
        level.destroyBlock(pos, false);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.GENERIC_SPLASH, net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.7F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40, 0.4, 0.4, 0.4, 0.2);
            tellNearby(server, pos, net.minecraft.network.chat.Component.translatable("message.trtr.pipe_burst", broken.getName(), held, (int) Math.ceil(head)));
        }
    }

    /** 管子坏了：告诉附近的人为什么。 */
    static void tellNearby(ServerLevel level, BlockPos pos, net.minecraft.network.chat.Component why) {
        for (var player : level.players()) {
            if (player.blockPosition().closerThan(pos, 24)) player.displayClientMessage(why, true);
        }
    }

    private FluidTransport() {}
}
