package com.trtr.electric;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import com.trtr.process.Conductors;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 出了事该谁断开（docs/018 电）。过载时热先攒够的先断，它一断，串在同一条路上的别的就没电流了，不跟着断；
 * 短路时从短路的地方往电源那边找，碰到的第一只断开，上一级要大出一截才站得住。别的支路照常有电。
 */
public final class Faults {
    /** 为什么断的。 */
    public enum Cause {
        OVERLOAD, SHORT,
        /** 两种合不来的电碰在一起。 */
        CLASH, HAND,
        /** 红石、按钮或者别的继电器叫它断。 */
        REMOTE,
        /** 漏到地里去的电流过了整定。 */
        LEAKAGE,
        /** 频率、电压掉下来了，轮到它先让出来。 */
        SHED
    }

    /**
     * 保护装置掉下来的那块牌子：为什么、什么时候、当时多大电流。真的继电器就有这么一块，动过了牌子就翻出来，要人去复归。
     *
     * @param amperes 断开前流过的电流，A；说不上来是 NaN
     * @param clock   世界的钟
     */
    public record Flag(Cause cause, double amperes, long clock) {
        @Nullable
        public static Flag load(CompoundTag tag) {
            if (!tag.contains("flag")) return null;
            CompoundTag flag = tag.getCompound("flag");
            for (Cause cause : Cause.values()) {
                if (cause.name().equalsIgnoreCase(flag.getString("cause"))) return new Flag(cause, flag.contains("amperes") ? flag.getDouble("amperes") : Double.NaN, flag.getLong("clock"));
            }
            return null;
        }

        public void save(CompoundTag tag) {
            CompoundTag flag = new CompoundTag();
            flag.putString("cause", cause.name().toLowerCase(Locale.ROOT));
            if (!Double.isNaN(amperes)) flag.putDouble("amperes", amperes);
            flag.putLong("clock", clock);
            tag.put("flag", flag);
        }

        public MutableComponent text() {
            MutableComponent why = Component.translatable("message.trtr.flag." + cause.name().toLowerCase(Locale.ROOT));
            if (!Double.isNaN(amperes) && (cause == Cause.OVERLOAD || cause == Cause.LEAKAGE)) why.append(" ").append(String.format(Locale.ROOT, amperes < 10 ? "%.2f A" : "%.0f A", amperes));
            return Component.translatable("message.trtr.flag", com.trtr.measure.Stamps.clock(clock), why);
        }
    }

    // ---- 过载

    /** 这一秒里热够了的，按先后断开。 */
    static void overload(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, List<BlockPos> keys, boolean clash) {
        record Hot(BlockPos pos, ElectricNetwork.Protective device, double opens) {}
        List<Hot> hot = new ArrayList<>();
        for (BlockPos key : keys) {
            if (!(graph.node(key) instanceof ElectricNetwork.Protective device)) continue;
            if (device.overCurrent()) hot.add(new Hot(key, device, device.opensAt()));
            // Two supplies that do not go together blow every fuse between them.
            else if (clash && device.isFuse()) device.trip(Cause.CLASH);
        }
        if (hot.isEmpty()) return;
        hot.sort(Comparator.comparingDouble(Hot::opens).thenComparing(each -> !each.device.isFuse()));
        List<Hot> open = new ArrayList<>();
        for (Hot next : hot) {
            boolean relieved = false;
            for (Hot before : open) {
                // Two fuses that melt within one arc of each other both go; a wire needs the current to last.
                boolean late = !next.device.isFuse() || next.opens - before.opens > Conductors.CLEARING;
                if (late && inSeries(graph, next.pos, before.pos)) {
                    relieved = true;
                    break;
                }
            }
            if (!relieved) open.add(next);
        }
        open.forEach(each -> each.device.trip(Cause.OVERLOAD));
    }

    /** 两处在同一条路上：少了一处，另一处就没电流。 */
    private static boolean inSeries(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, BlockPos a, BlockPos b) {
        return !fed(graph, a, Set.of(b)) || !fed(graph, b, Set.of(a));
    }

    private static boolean fed(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, BlockPos from, Set<BlockPos> without) {
        return !spread(graph, List.of(from), without, pos -> false, pos -> source(graph.node(pos)), true).isEmpty();
    }

    /** 这会儿往网上送得出电的。 */
    private static boolean source(ElectricNode node) {
        if (node.battery() != null) return node.battery().storedJoules() > 0;
        if (node instanceof ElectricNode.Generator machine && machine.shaftWatts() > 0) return true;
        return node.generationWatts() > 0 || node.supply() != null && node.supply().alternating();
    }

    /** 从几处往外走，碰到 stop 的不再过去，绕开 without；返回符合 wanted 的，first 是找到一个就够。 */
    private static List<BlockPos> spread(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, List<BlockPos> from, Set<BlockPos> without,
            Predicate<BlockPos> stop, Predicate<BlockPos> wanted, boolean first) {
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(without);
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos pos : from) if (seen.add(pos)) queue.add(pos);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (wanted.test(pos)) {
                found.add(pos);
                if (first) return found;
            }
            if (stop.test(pos) && !from.contains(pos)) continue;
            for (BlockPos next : graph.links(pos).keySet()) if (seen.add(next)) queue.add(next);
        }
        return found;
    }

    /** 断开 switchAt 这只开关就没有电的设备：绕开它，从 sides 两头出发，够不着电源的那一头。两头都有电源是空的。 */
    public static List<BlockPos> beyond(Level level, BlockPos switchAt, List<BlockPos> sides) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        List<BlockPos> cut = new ArrayList<>();
        for (BlockPos side : sides) {
            if (graph.node(side) != null && !fed(graph, side, Set.of(switchAt))) cut.addAll(spread(graph, List.of(side), Set.of(switchAt), pos -> false, pos -> graph.node(pos).demandWatts() > 0, false));
        }
        return cut;
    }

    /** 网上此刻有电没有。 */
    static boolean live(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, NetworkGraph.Component<BlockPos> component) {
        for (BlockPos pos : component.nodes()) if (source(graph.node(pos))) return true;
        return false;
    }

    // ---- 短路

    /** 在 at 这里短了路。返回切断了没有：短路点和电源之间一只保护也没有，就切不断。 */
    public static boolean shortCircuit(Level level, BlockPos at) {
        return shortCircuit(level, List.of(at), at, 6);
    }

    /** @param across 还能再过几台变压器；两边各是一张网，这边一只保护也没有就到那边去找 */
    private static boolean shortCircuit(Level level, List<BlockPos> dead, BlockPos at, int across) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        if (!graph.contains(at)) return true;
        Predicate<BlockPos> fuse = pos -> graph.node(pos) instanceof ElectricNetwork.Protective device && device.isFuse();
        Set<BlockPos> region = new HashSet<>();
        List<BlockPos> first = new ArrayList<>(), feeding = new ArrayList<>();
        spread(graph, dead, Set.of(), fuse, pos -> {
            if (fuse.test(pos) && !dead.contains(pos)) first.add(pos);
            else {
                region.add(pos);
                if (source(graph.node(pos))) feeding.add(pos);
            }
            return false;
        }, false);
        boolean cleared = true;
        Set<BlockPos> open = new HashSet<>();
        for (BlockPos pos : first) if (fed(graph, pos, region)) climb(graph, pos, region, fuse, open);
        for (BlockPos source : feeding) {
            BlockPos far = graph.node(source) instanceof TransformerCoilBlockEntity coil ? coil.farSide() : null;
            cleared &= far != null && across > 0 && shortCircuit(level, List.of(far), far, across - 1);
            // Nothing between the short and the machine: its own field is turned against it and what magnetism the iron kept is gone.
            if (far == null && level.getBlockEntity(source) instanceof DynamoBlockEntity machine) machine.demagnetise();
        }
        for (BlockPos pos : open) if (graph.node(pos) instanceof ElectricNetwork.Protective device) device.trip(Cause.SHORT);
        return cleared;
    }

    /** 断开这一只；再往电源那边的，大不出一截的分不清，跟着断。 */
    private static void climb(NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph, BlockPos pos, Set<BlockPos> below, Predicate<BlockPos> fuse, Set<BlockPos> open) {
        if (!open.add(pos)) return;
        double mine = ((ElectricNetwork.Protective) graph.node(pos)).letsThrough();
        Set<BlockPos> under = new HashSet<>(below);
        List<BlockPos> above = new ArrayList<>();
        spread(graph, List.of(pos), below, fuse, next -> {
            if (!next.equals(pos) && fuse.test(next)) above.add(next); else under.add(next);
            return false;
        }, false);
        for (BlockPos next : above) {
            if (!Conductors.graded(((ElectricNetwork.Protective) graph.node(next)).letsThrough(), mine) && fed(graph, next, under)) climb(graph, next, under, fuse, open);
        }
    }

    private Faults() {}
}
