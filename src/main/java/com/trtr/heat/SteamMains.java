package com.trtr.heat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.fluid.Atmosphere;
import com.trtr.knowledge.Cues;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Quantity;
import com.trtr.process.PipeFlow;
import com.trtr.process.PipeHeat;
import com.trtr.process.SensoryCues;
import com.trtr.process.Solutions;
import com.trtr.process.Steam;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Upkeep;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * 汽管连成的网（docs/059）。每秒解一遍：各处几个大气压、每一台送出多少、拿走多少（{@link Steam#solve}），管壁散的热和暖气片要的热
 * 都从汽里出，凝下来的水顺着管子往低处淌，积在最低的那几格里。那里装了疏水器，水就放走；没装，水越积越高，汽推着水撞管子，
 * 咣咣地响，路越来越窄，最后堵死。
 *
 * <p>认管网的做法和液体那边一样：一格一格找，岔口、接着设备的地方是节点，中间的串成一段；有人动过汽管就重认。
 */
public final class SteamMains {
    /** 乏汽管里的压力到这里为止：蒸汽机的乏汽阀、减压阀都压在它下面。低压采暖一向用半个大气压上下。 */
    public static final double SPENT_ATM = 1.5;
    /** 隔这么久重认一遍：区块加载、设备换了都不会来报信。 */
    private static final int SURVEY_TICKS = 200;
    /** 低处的管子积水到这个份上，汽就卷得起浪、撞得响。 */
    private static final double BANGS = 0.25;
    /** 满到这里，水从管壁顶到管壁，汽过不去。 */
    private static final double BLOCKED = 0.98;
    private static final double BEND_DIAMETERS = PipeFlow.BEND_DIAMETERS, VALVE_DIAMETERS = PipeFlow.valveDiameters(1);

    private static int layout;

    /** 汽管、阀或者接在上面的设备变了。 */
    public static void changed() {
        layout++;
    }

    // ---- 认管网

    private record Stretch(int from, int to, List<Integer> cells, double fittings) {}

    /** 一处低洼：那几格管子，和积在里面的水。 */
    private static final class Pool {
        final List<BlockPos> cells = new ArrayList<>();
        double water, room;

        double full() {
            return Math.min(1, water / room);
        }
    }

    /** 接着一台设备的地方。 */
    private record Tap(BlockPos at, int cell) {}

    private static final class Main {
        boolean live;
        PipeFlow.Bore bore;
        final List<BlockPos> cells = new ArrayList<>();
        final List<List<Integer>> near = new ArrayList<>();
        final List<Tap> taps = new ArrayList<>();
        final List<Stretch> stretches = new ArrayList<>();
        final List<Pool> pools = new ArrayList<>();
        /** 每一格归哪个节点读压力、水淌到哪处低洼、是不是低洼本身、每热 1 K 散几瓦。 */
        int[] node, pool;
        boolean[] low;
        double[] leak;
        int nodes;
        double[] atm = new double[0];
        long until, stepped = Long.MIN_VALUE / 2;
        @Nullable
        BlockPos leader;
    }

    private static final class Known {
        int layout = -1;
        final Map<BlockPos, Main> mains = new HashMap<>();
        /** 挨着乏汽管、自己决定收多少的设备（缸、柴垛、散热管）：上次平均每热 1 K 收几瓦。 */
        final Map<BlockPos, Double> appetite = new HashMap<>();
    }

    private static final Map<ServerLevel, Known> KNOWN = new WeakHashMap<>();

    /** cell 这一格汽管或阀所在的网；不是汽管返回 null。 */
    @Nullable
    private static Main main(ServerLevel level, BlockPos cell) {
        Known known = KNOWN.computeIfAbsent(level, key -> new Known());
        if (known.layout != layout) {
            known.mains.clear();
            known.layout = layout;
        }
        long now = level.getGameTime();
        Main main = known.mains.get(cell);
        if (main == null || now >= main.until || now < main.until - SURVEY_TICKS) {
            Main old = main;
            main = survey(level, cell.immutable());
            if (main == null) return null;
            main.until = now + SURVEY_TICKS;
            if (old != null && old.nodes == main.nodes) main.atm = old.atm;
            if (old != null) {
                main.leader = old.leader;
                main.stepped = old.stepped;
            }
            for (BlockPos each : main.cells) known.mains.put(each, main);
        }
        return main;
    }

    @Nullable
    private static Boolean kind(Level level, BlockPos cell) {
        BlockState state = level.getBlockState(cell);
        if (state.getBlock() instanceof SteamPipeBlock pipe) return pipe.live();
        if (!(state.getBlock() instanceof SteamValveBlock)) return null;
        for (Direction side : Direction.values()) {
            BlockPos next = cell.relative(side);
            if (level.isLoaded(next) && level.getBlockState(next).getBlock() instanceof SteamPipeBlock pipe) return pipe.live();
        }
        return null;
    }

    @Nullable
    private static Main survey(ServerLevel level, BlockPos start) {
        Boolean live = kind(level, start);
        if (live == null) return null;
        Main main = new Main();
        main.live = live;
        Map<BlockPos, Integer> index = new HashMap<>();
        Map<BlockPos, Integer> tapped = new HashMap<>();
        index.put(start, 0);
        main.cells.add(start);
        for (int i = 0; i < main.cells.size(); i++) {
            BlockPos cell = main.cells.get(i);
            List<Integer> near = new ArrayList<>();
            main.near.add(near);
            if (level.getBlockState(cell).getBlock() instanceof SteamPipeBlock pipe) main.bore = pipe.bore();
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (!level.isLoaded(next)) continue;
                BlockState state = level.getBlockState(next);
                if (state.getBlock() instanceof SteamPipeBlock pipe ? pipe.live() == live : state.getBlock() instanceof SteamValveBlock) {
                    near.add(index.computeIfAbsent(next, key -> {
                        main.cells.add(key);
                        return main.cells.size() - 1;
                    }));
                } else if (SteamPipeBlock.joins(level, next, state, side, live)) {
                    tapped.putIfAbsent(next, i); // a device two cells touch is still one device
                }
            }
        }
        if (main.bore == null) return null;
        tapped.forEach((at, cell) -> main.taps.add(new Tap(at, cell)));
        contract(level, main);
        puddles(level, main, index);
        return main;
    }

    private static void contract(ServerLevel level, Main main) {
        int count = main.cells.size();
        int[] own = new int[count];
        Arrays.fill(own, -1);
        for (Tap tap : main.taps) own[tap.cell] = 0;
        for (int i = 0; i < count; i++) if (main.near.get(i).size() != 2) own[i] = 0;
        boolean none = Arrays.stream(own).allMatch(each -> each < 0);
        if (none) own[0] = 0;
        for (int i = 0; i < count; i++) if (own[i] == 0) own[i] = main.nodes++;
        main.node = own.clone();
        for (int i = 0; i < count; i++) {
            if (own[i] < 0) continue;
            for (int first : main.near.get(i)) {
                List<Integer> cells = new ArrayList<>(List.of(i));
                double fittings = 0;
                int previous = i, at = first;
                while (own[at] < 0) {
                    cells.add(at);
                    int out = main.near.get(at).get(0) == previous ? main.near.get(at).get(1) : main.near.get(at).get(0);
                    BlockPos a = main.cells.get(previous), b = main.cells.get(at), c = main.cells.get(out);
                    if (!c.subtract(b).equals(b.subtract(a))) fittings += BEND_DIAMETERS * main.bore.diameter();
                    previous = at;
                    at = out;
                }
                cells.add(at);
                if (own[at] < own[i] || at == i) continue; // walked from the other end, or a loop with nothing on it
                if (at != i) main.stretches.add(new Stretch(own[i], own[at], cells, fittings));
                for (int k = 1; k < cells.size() - 1; k++) main.node[cells.get(k)] = k * 2 < cells.size() ? own[i] : own[at];
            }
        }
        main.leak = new double[count];
        for (int i = 0; i < count; i++) {
            BlockState state = level.getBlockState(main.cells.get(i));
            main.leak[i] = PipeHeat.wallWattsPerK(main.bore.diameter(), state.hasProperty(SteamPipeBlock.LAGGED) && state.getValue(SteamPipeBlock.LAGGED));
        }
    }

    /** 水往低处淌：同一高度连着的管子是一层，下面还接着管子的就漏到下一层，漏不下去的那一层就是低洼。 */
    private static void puddles(ServerLevel level, Main main, Map<BlockPos, Integer> index) {
        int count = main.cells.size();
        int[] layer = new int[count];
        Arrays.fill(layer, -1);
        List<Integer> below = new ArrayList<>(); // a cell of the layer underneath, or -1
        List<List<Integer>> layers = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (layer[i] >= 0) continue;
            int mine = layers.size();
            List<Integer> members = new ArrayList<>();
            int down = -1;
            ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(i));
            layer[i] = mine;
            while (!queue.isEmpty()) {
                int at = queue.poll();
                members.add(at);
                for (int next : main.near.get(at)) {
                    int step = main.cells.get(next).getY() - main.cells.get(at).getY();
                    if (step < 0 && down < 0) down = next;
                    if (step != 0 || layer[next] >= 0) continue;
                    layer[next] = mine;
                    queue.add(next);
                }
            }
            layers.add(members);
            below.add(down);
        }
        Map<Integer, Integer> pools = new HashMap<>();
        main.pool = new int[count];
        main.low = new boolean[count];
        double cell = Math.PI / 4 * main.bore.diameter() * main.bore.diameter() * 1e6; // a metre of it, mB
        Water water = Water.of(level);
        for (int i = 0; i < count; i++) {
            int bottom = layer[i];
            while (below.get(bottom) >= 0) bottom = layer[below.get(bottom)];
            Integer pool = pools.get(bottom);
            if (pool == null) {
                pool = main.pools.size();
                pools.put(bottom, pool);
                Pool made = new Pool();
                for (int each : layers.get(bottom)) made.cells.add(main.cells.get(each));
                made.room = made.cells.size() * cell;
                made.water = water.gather(made.cells);
                water.put(made.cells.getFirst(), made.water);
                main.pools.add(made);
            }
            main.pool[i] = pool;
            main.low[i] = bottom == layer[i];
        }
    }

    // ---- 一秒

    /**
     * 接在汽管上的设备每秒叫一次。一张网每秒只走一步：第一个来叫的算领头，别的叫了不算；领头的没了，下一个接上。
     */
    public static void second(ServerLevel level, SteamPort port) {
        Set<Main> mine = new HashSet<>();
        for (Direction side : Direction.values()) {
            BlockPos next = port.getBlockPos().relative(side);
            if (!level.isLoaded(next)) continue;
            Boolean live = kind(level, next);
            if (live == null || !port.joins(live, side)) continue;
            Main main = main(level, next);
            if (main != null) mine.add(main);
        }
        for (Main main : mine) {
            boolean led = main.leader != null && !main.leader.equals(port.getBlockPos()) && level.getGameTime() - main.stepped <= 25;
            if (led) continue;
            main.leader = port.getBlockPos().immutable();
            main.stepped = level.getGameTime();
            if (main.cells.stream().allMatch(level::isLoaded)) step(level, main);
            else changed(); // part of it has gone to sleep: see what is left
        }
    }

    private static void step(ServerLevel level, Main main) {
        List<Steam.Feed> feeds = new ArrayList<>();
        List<SteamPort> feeders = new ArrayList<>();
        List<Steam.Load> loads = new ArrayList<>();
        List<Tap> takers = new ArrayList<>();
        Known known = KNOWN.get(level);
        for (Tap tap : main.taps) {
            BlockEntity entity = level.isLoaded(tap.at) ? level.getBlockEntity(tap.at) : null;
            int node = main.node[tap.cell];
            if (entity instanceof SteamPort port) {
                SteamPort.Supply supply = port.supplies(main.live);
                if (supply != null) {
                    feeds.add(new Steam.Feed(node, supply.atm(), Math.max(0, supply.joules())));
                    feeders.add(port);
                }
                SteamPort.Demand demand = port.demands(main.live);
                if (demand != null) {
                    loads.add(new Steam.Load(node, demand.atm(), Math.max(0, demand.joules()), demand.wattsPerK(), demand.coldK()));
                    takers.add(tap);
                }
            } else if (!main.live && entity instanceof WasteHeat.Taker) {
                loads.add(new Steam.Load(node, 0, Double.MAX_VALUE, known.appetite.getOrDefault(tap.at, 50.0), Atmosphere.ambientK(level, tap.at)));
                takers.add(tap);
            }
        }
        double[] walls = new double[main.nodes];
        int[] somewhere = new int[main.nodes];
        for (int i = 0; i < main.leak.length; i++) {
            walls[main.node[i]] += main.leak[i];
            somewhere[main.node[i]] = i;
        }
        for (int i = 0; i < main.nodes; i++) {
            loads.add(new Steam.Load(i, 0, Double.MAX_VALUE, walls[i], Atmosphere.ambientK(level, main.cells.get(somewhere[i]))));
        }
        List<Steam.Pipe> pipes = new ArrayList<>();
        for (Stretch stretch : main.stretches) pipes.add(new Steam.Pipe(stretch.from, stretch.to, resistance(level, main, stretch)));
        Steam.Flow flow = Steam.solve(main.nodes, pipes, feeds, loads);
        main.atm = flow.atm();

        double used = 0;
        double[] condensed = new double[main.nodes]; // on the walls, joules
        for (int i = 0; i < loads.size(); i++) {
            double watts = flow.taken()[i], atm = flow.atm()[loads.get(i).node()];
            if (i >= takers.size()) {
                condensed[loads.get(i).node()] = watts;
                used += watts;
                continue;
            }
            Tap tap = takers.get(i);
            BlockEntity entity = level.getBlockEntity(tap.at);
            if (entity instanceof SteamPort port) {
                port.delivered(main.live, watts, atm);
                used += watts;
                if (port.drains()) main.pools.get(main.pool[tap.cell]).water += watts / Solutions.VAPORISATION_J_PER_MB;
            } else if (entity instanceof WasteHeat.Taker taker) {
                double kelvin = Steam.saturationK(atm), cold = loads.get(i).coldK();
                double took = watts <= 0 ? 0 : taker.takeHeat(watts, kelvin);
                used += took;
                main.pools.get(main.pool[tap.cell]).water += took / Solutions.VAPORISATION_J_PER_MB;
                // Offered a little more than it took last time, so that one that grows hungrier is found out.
                if (watts > 0) known.appetite.put(tap.at, Math.max(20, 1.3 * took / Math.max(1, kelvin - cold)));
            }
        }
        double fed = Arrays.stream(flow.fed()).sum();
        for (int i = 0; i < feeders.size(); i++) {
            feeders.get(i).supplied(main.live, fed <= 0 ? 0 : flow.fed()[i] * used / fed, flow.atm()[feeds.get(i).node()]);
        }
        for (int i = 0; i < main.leak.length; i++) {
            double share = condensed[main.node[i]] * main.leak[i] / walls[main.node[i]];
            main.pools.get(main.pool[i]).water += share / Solutions.VAPORISATION_J_PER_MB;
        }
        drain(level, main, used);
    }

    /** 疏水器放水；水积高了，汽推着它撞。 */
    private static void drain(ServerLevel level, Main main, double moving) {
        for (Tap tap : main.taps) {
            if (!main.low[tap.cell] || !level.isLoaded(tap.at) || !(level.getBlockEntity(tap.at) instanceof SteamPort port)) continue;
            Pool pool = main.pools.get(main.pool[tap.cell]);
            double taken = Math.min(pool.water, port.drainRoom());
            if (taken <= 0) continue;
            pool.water -= taken;
            port.drained(taken, main.atm[main.node[tap.cell]]);
        }
        Water water = Water.of(level);
        for (Pool pool : main.pools) {
            water.put(pool.cells.getFirst(), pool.water);
            if (pool.full() > BANGS && moving > 0 && level.random.nextInt(4) == 0) {
                BlockPos at = pool.cells.get(level.random.nextInt(pool.cells.size()));
                Cues.sound(level, at, SensoryCues.Sound.HAMMER);
                // Every blow opens the joints a hair: a spit of water and a wisp of steam.
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.7, at.getZ() + 0.5, 3, 0.35, 0.1, 0.35, 0.02);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.DRIPPING_WATER, at.getX() + 0.5, at.getY() + 0.25, at.getZ() + 0.5, 5, 0.35, 0.02, 0.35, 0);
            }
        }
    }

    private static double resistance(ServerLevel level, Main main, Stretch stretch) {
        double metres = stretch.fittings;
        for (int k = 0; k < stretch.cells.size(); k++) {
            int cell = stretch.cells.get(k);
            double own = k == 0 || k == stretch.cells.size() - 1 ? 0.5 : 1;
            BlockState state = level.getBlockState(main.cells.get(cell));
            if (state.getBlock() instanceof SteamValveBlock) {
                if (!state.getValue(SteamValveBlock.OPEN)) return Double.POSITIVE_INFINITY;
                own += VALVE_DIAMETERS * main.bore.diameter() * own;
            }
            if (main.low[cell]) {
                double clear = 1 - main.pools.get(main.pool[cell]).full();
                if (clear <= 1 - BLOCKED) return Double.POSITIVE_INFINITY; // a slug of water from wall to wall
                own /= clear * clear * clear;
            }
            metres += own;
        }
        return main.bore.resistance(metres);
    }

    // ---- 看得见、量得到的

    /** 这一格里几个大气压（绝对压力）；里面没有汽是 0。 */
    public static double atm(ServerLevel level, BlockPos cell) {
        Main main = main(level, cell);
        if (main == null || main.atm.length == 0 || level.getGameTime() - main.stepped > 40) return 0;
        return main.atm[main.node[main.cells.indexOf(cell)]];
    }

    /** 这一格积水积了几成；水会淌走的地方是 0。 */
    public static double water(ServerLevel level, BlockPos cell) {
        Main main = main(level, cell);
        int index = main == null ? -1 : main.cells.indexOf(cell);
        return index < 0 || !main.low[index] ? 0 : main.pools.get(main.pool[index]).full();
    }

    /** 往 cell 那处低洼里灌水，灌到 share 成：测试、摆拍里不用等一个钟头的凝水。 */
    public static void flood(ServerLevel level, BlockPos cell, double share) {
        Main main = main(level, cell);
        if (main == null) return;
        Pool pool = main.pools.get(main.pool[main.cells.indexOf(cell)]);
        pool.water = share * pool.room;
        Water.of(level).put(pool.cells.getFirst(), pool.water);
    }

    /** 连着 cell 的整张网里积着多少凝水，mB。 */
    public static double condensate(ServerLevel level, BlockPos cell) {
        Main main = main(level, cell);
        return main == null ? 0 : main.pools.stream().mapToDouble(pool -> pool.water).sum();
    }

    /** port 接着的汽管，它那一头的低处积了水：说给检修牌听（{@link com.trtr.upkeep.Serviced}）。没有是 null。 */
    @Nullable
    public static Fault flooded(SteamPort port) {
        if (!(port.getLevel() instanceof ServerLevel level)) return null;
        for (Direction side : Direction.values()) {
            BlockPos next = port.getBlockPos().relative(side);
            Boolean live = level.isLoaded(next) ? kind(level, next) : null;
            if (live == null || !port.joins(live, side)) continue;
            Main main = main(level, next);
            if (main == null) continue;
            Pool pool = main.pools.get(main.pool[main.cells.indexOf(next)]);
            if (pool.full() <= BANGS) continue;
            BlockPos at = pool.cells.getFirst();
            boolean blocked = pool.full() >= BLOCKED;
            return new Fault(at, level.getBlockState(at).getBlock().getName(), blocked ? "steam.blocked" : "steam.wet", "trap",
                    blocked ? Fault.Urgency.STOPPED : Fault.Urgency.BAD, Fault.First.NOTHING, List.of(Upkeep.just(HeatModule.STEAM_TRAP.asItem(), 1)), 500, null);
        }
        return null;
    }

    static Component status(ServerLevel level, BlockPos cell) {
        double atm = atm(level, cell), full = water(level, cell);
        Boolean live = kind(level, cell);
        MutableComponent line = atm < 0.05 ? Component.translatable("message.trtr.steam_pipe.cold")
                : Component.translatable("message.trtr.steam_pipe.hot", Senses.atmText(level, atm - 1, Boolean.TRUE.equals(live) ? 15 : SPENT_ATM - 1));
        if (full >= BLOCKED) line.append(Component.translatable("message.trtr.steam_pipe.blocked"));
        else if (full > BANGS) line.append(Component.translatable("message.trtr.steam_pipe.wet"));
        return line;
    }

    static double measure(Level level, BlockPos pos, Quantity quantity) {
        if (!(level instanceof ServerLevel server) || quantity != Quantity.PRESSURE && quantity != Quantity.TEMPERATURE || kind(level, pos) == null) return Double.NaN;
        double atm = atm(server, pos);
        if (quantity == Quantity.PRESSURE) return atm <= 0 ? 0 : Quantity.ATM_KPA * (atm - 1);
        return atm <= 0 ? Atmosphere.ambientK(level, pos) : Steam.saturationK(atm);
    }

    // ---- 管里的水

    /** pos 那格管子拆了：里面的水淌进挨着的汽管；没有就洒了。 */
    static void broken(ServerLevel level, BlockPos pos) {
        Water water = Water.of(level);
        double held = water.gather(List.of(pos));
        if (held <= 0) return;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next) && level.getBlockState(next).getBlock() instanceof SteamPipeBlock) {
                water.put(next, held + water.gather(List.of(next)));
                return;
            }
        }
    }

    /** 汽管没有方块实体；低处积的水记在世界数据里，一处低洼记一个数。 */
    private static final class Water extends SavedData {
        private final Long2DoubleOpenHashMap held = new Long2DoubleOpenHashMap();

        static Water of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Water::new, Water::load, null), "trtr_steam_mains");
        }

        /** 这几格里记着的水，取出来。 */
        double gather(List<BlockPos> cells) {
            double sum = 0;
            for (BlockPos cell : cells) sum += held.remove(cell.asLong());
            if (sum > 0) setDirty();
            return sum;
        }

        void put(BlockPos cell, double milliBuckets) {
            if (milliBuckets <= 1e-9 ? held.remove(cell.asLong()) == 0 : held.put(cell.asLong(), milliBuckets) == milliBuckets) return;
            setDirty();
        }

        private static Water load(CompoundTag tag, HolderLookup.Provider registries) {
            Water water = new Water();
            CompoundTag cells = tag.getCompound("water");
            for (String key : cells.getAllKeys()) water.held.put(Long.parseLong(key), cells.getDouble(key));
            return water;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            CompoundTag cells = new CompoundTag();
            held.long2DoubleEntrySet().forEach(each -> cells.putDouble(Long.toString(each.getLongKey()), each.getDoubleValue()));
            tag.put("water", cells);
            return tag;
        }
    }

    private SteamMains() {}
}
