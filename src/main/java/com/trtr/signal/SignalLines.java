package com.trtr.signal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.grid.GridModule;
import com.trtr.grid.LineData;
import com.trtr.process.CurrentLoop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * 一个世界里全部的仪表线（docs/052）。线和两头的接线端都记在这里，不靠区块：铜线不会因为没人看着就断开，
 * 那一头停在什么数上，这一头就收到什么数。
 *
 * <p>一路线就是一个圈，电源在收信号的那台表里，变送器像一只自动调节的电阻，把电流掐在该送的毫安数上。
 * 于是线上每一格有两样可量：两根芯之间的电压，和芯里的电流。线断在哪里、短在哪里、是不是那一头的表死了，
 * 都从这两个数推得出来，这里不另外告诉谁。
 */
public final class SignalLines extends SavedData {
    private static final String NAME = "trtr_signal_lines";
    public static final Factory<SignalLines> FACTORY = new Factory<>(SignalLines::new, SignalLines::load);
    private static final TicketType<ChunkPos> TICKET = TicketType.create("trtr_signal_line", Comparator.comparingLong(ChunkPos::toLong), 100);
    private static final int TICKET_RADIUS = 3;

    /** 一格线里头怎么样。从外面看不出来。 */
    public enum Fault { SOUND, /** 芯子断了。 */ OPEN, /** 两根芯碰在一起。 */ SHORT }

    /** 接线端在圈里当什么。 */
    public enum Role {
        /** 收信号的表：供 24 V，串一只 250 欧。 */
        RECEIVER,
        /** 受信号指挥的机构：只串一只 250 欧，不供电。 */
        LOAD,
        /** 两线制变送器：自己不带电源，把电流掐在 milliamps 上。 */
        SENDER,
        /** 调节器的输出：自己带着电源送 milliamps。 */
        DRIVER,
        /** 触点：milliamps 大于零就是合着。 */
        CONTACT
    }

    /** @param live 里面有没有电；变送器和触点不看它 */
    public record Terminal(Role role, double milliamps, boolean live) {
        public static Terminal receiver(boolean live) {
            return new Terminal(Role.RECEIVER, 0, live);
        }

        public static Terminal load() {
            return new Terminal(Role.LOAD, 0, false);
        }

        public static Terminal sender(double milliamps) {
            return new Terminal(Role.SENDER, milliamps, true);
        }

        public static Terminal driver(double milliamps, boolean live) {
            return new Terminal(Role.DRIVER, milliamps, live);
        }

        public static Terminal contact(boolean closed) {
            return new Terminal(Role.CONTACT, closed ? 1 : 0, true);
        }

        private double ohms() {
            return role == Role.RECEIVER || role == Role.LOAD ? CurrentLoop.RECEIVER_OHMS : 0;
        }
    }

    /** 听触点的表：对面一合一松，当场就知道。 */
    public interface Listener {
        void contact(Direction side, boolean closed, long time);
    }

    /** 一个端子：哪一格的哪一面。 */
    public record Face(BlockPos pos, Direction side) {
        private BlockPos outside() {
            return pos.relative(side);
        }

        private Face opposite() {
            return new Face(outside(), side.getOpposite());
        }
    }

    /** 表笔搭在线上量到的。 */
    public record Probe(double volts, double milliamps) {
        static final Probe DEAD = new Probe(0, 0);
    }

    private record Cell(DyeColor colour, Fault fault) {}

    private final Map<BlockPos, Cell> cells = new HashMap<>();
    private final Map<BlockPos, Map<Direction, Terminal>> terminals = new HashMap<>();

    // ---- the lines found so far; thrown away wherever something was laid, cut or attached
    private final Map<BlockPos, Line> lineAt = new HashMap<>();
    private final Map<Face, Line> lineOf = new HashMap<>();

    private ServerLevel level;

    public static SignalLines get(ServerLevel level) {
        SignalLines lines = level.getDataStorage().computeIfAbsent(FACTORY, NAME);
        lines.level = level;
        return lines;
    }

    // ---- 放线、拆线、坏线

    void lay(BlockPos pos, DyeColor colour) {
        pos = pos.immutable();
        cells.put(pos, new Cell(colour, Fault.SOUND));
        changed(pos);
    }

    void take(BlockPos pos) {
        if (cells.remove(pos) != null) changed(pos);
    }

    /** 这一格里头坏了。已经断了的不会再短路。 */
    public void spoil(BlockPos pos, Fault fault) {
        Cell cell = cells.get(pos);
        if (cell == null || cell.fault == fault || cell.fault == Fault.OPEN) return;
        cells.put(pos.immutable(), new Cell(cell.colour, fault));
        changed(pos);
    }

    /** 这一格里头到底怎么样（测试用；玩家要拿表笔去量）。 */
    public Fault fault(BlockPos pos) {
        Cell cell = cells.get(pos);
        return cell == null ? Fault.SOUND : cell.fault;
    }

    private void changed(BlockPos pos) {
        forget(lineAt.get(pos));
        for (Direction side : Direction.values()) {
            forget(lineAt.get(pos.relative(side)));
            forget(lineOf.get(new Face(pos, side)));
            forget(lineOf.get(new Face(pos.relative(side), side.getOpposite())));
        }
        setDirty();
    }

    private void forget(@Nullable Line line) {
        if (line == null) return;
        line.cells.keySet().forEach(pos -> lineAt.remove(pos, line));
        line.faces.forEach(face -> lineOf.remove(face, line));
    }

    // ---- 接线端

    /** 设备的这一面此刻在圈里干什么。每秒报一次；没变就什么也不做。 */
    public void set(BlockPos pos, Direction side, Terminal terminal) {
        Map<Direction, Terminal> here = terminals.computeIfAbsent(pos.immutable(), key -> new EnumMap<>(Direction.class));
        Terminal before = here.put(side, terminal);
        if (terminal.equals(before)) return;
        Face face = new Face(pos.immutable(), side);
        if (before == null || before.role != terminal.role) changed(pos);
        setDirty();
        boolean was = before != null && before.role == Role.CONTACT && before.milliamps > 0;
        if (terminal.role == Role.CONTACT && was != terminal.milliamps > 0) ring(face, terminal.milliamps > 0);
    }

    /** 设备没了，或者这一面不再是端子。 */
    public void detach(BlockPos pos) {
        if (terminals.remove(pos) != null) changed(pos);
    }

    public void detach(BlockPos pos, Direction side) {
        Map<Direction, Terminal> here = terminals.get(pos);
        if (here == null || here.remove(side) == null) return;
        if (here.isEmpty()) terminals.remove(pos);
        changed(pos);
    }

    private void ring(Face from, boolean closed) {
        for (Face face : line(from).faces) {
            if (face.equals(from) || !level.isLoaded(face.pos) || !(level.getBlockEntity(face.pos) instanceof Listener listener)) continue;
            // What cannot draw a current through the contact does not hear it either.
            if (!closed || milliamps(face.pos, face.side) > CurrentLoop.DEAD_MA) listener.contact(face.side, closed, level.getGameTime());
        }
    }

    @Nullable
    private Terminal terminal(Face face) {
        Map<Direction, Terminal> here = terminals.get(face.pos);
        return here == null ? null : here.get(face.side);
    }

    // ---- 量

    /** 这个端子里此刻走着多少毫安。 */
    public double milliamps(BlockPos pos, Direction side) {
        Face face = new Face(pos.immutable(), side);
        Line line = line(face);
        Loop loop = line.solve();
        return loop.reaches(line.distance(loop.origin, face)) ? loop.milliamps : 0;
    }

    /** 表笔搭在这一格线上。 */
    public Probe probe(BlockPos pos) {
        Cell cell = cells.get(pos);
        if (cell == null || cell.fault == Fault.OPEN) return Probe.DEAD;
        Line line = line(pos);
        Loop loop = line.solve();
        if (loop.origin == null) return Probe.DEAD;
        int at = line.distances(loop.origin).getOrDefault(pos, 0);
        return new Probe(loop.volts(at), loop.reaches(at) && line.carrying(loop).contains(pos) ? loop.milliamps : 0);
    }

    /** 表笔搭在端子上。 */
    public Probe probe(BlockPos pos, Direction side) {
        Face face = new Face(pos.immutable(), side);
        Line line = line(face);
        Loop loop = line.solve();
        if (loop.origin == null) return Probe.DEAD;
        int at = line.distance(loop.origin, face);
        return new Probe(loop.volts(at), loop.reaches(at) ? loop.milliamps : 0);
    }

    /** 两处在不在同一路好线上；返回隔着几格，不通返回 -1。 */
    public int continuity(BlockPos from, BlockPos to) {
        if (!cells.containsKey(from) || !cells.containsKey(to)) return -1;
        Line line = line(from);
        if (!line.cells.containsKey(to)) return -1;
        return line.walk(from).getOrDefault(to, -1);
    }

    /** 从这一格走得通的整段线，挨着问的那一格在前。 */
    public List<BlockPos> run(BlockPos pos) {
        return cells.containsKey(pos) ? List.copyOf(line(pos).walk(pos).keySet()) : List.of();
    }

    /** 同一路线上别的端子。 */
    public List<Face> others(BlockPos pos, Direction side) {
        Face self = new Face(pos.immutable(), side);
        return line(self).faces.stream().filter(face -> !face.equals(self)).toList();
    }

    @Nullable
    public Role role(Face face) {
        Terminal terminal = terminal(face);
        return terminal == null ? null : terminal.role;
    }

    /** 这一面接出去有没有线。 */
    public boolean feeds(BlockPos pos, Direction side) {
        return cells.containsKey(pos.relative(side));
    }

    // ---- 一路线

    private Line line(BlockPos cell) {
        Line line = lineAt.get(cell);
        return line != null ? line : trace(cell, null);
    }

    private Line line(Face face) {
        Line line = lineOf.get(face);
        return line != null ? line : trace(face.outside(), face);
    }

    private Line trace(BlockPos start, @Nullable Face from) {
        Line line = new Line();
        if (from != null) line.faces.add(from);
        if (sound(start)) {
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start.immutable());
            line.cells.put(start.immutable(), cells.get(start));
            while (!queue.isEmpty()) {
                BlockPos pos = queue.poll();
                Cell cell = line.cells.get(pos);
                for (Direction side : Direction.values()) {
                    BlockPos next = pos.relative(side);
                    Face face = new Face(next, side.getOpposite());
                    if (present(face)) line.faces.add(face);
                    if (!sound(next) || cells.get(next).colour != cell.colour || line.cells.containsKey(next)) continue;
                    line.cells.put(next, cells.get(next));
                    queue.add(next);
                }
            }
        } else if (from != null && present(from.opposite())) {
            line.faces.add(from.opposite()); // bolted straight onto the other instrument
        }
        line.cells.forEach((pos, cell) -> {
            lineAt.put(pos, line);
            if (cell.fault == Fault.SHORT) line.shorts.add(pos);
        });
        line.faces.forEach(face -> lineOf.put(face, line));
        return line;
    }

    /** 那里真有一个端子。方块已经不在了的顺手销账。 */
    private boolean present(Face face) {
        if (terminal(face) == null) return false;
        if (!level.isLoaded(face.pos) || level.getBlockState(face.pos).getBlock() instanceof SignalPort) return true;
        terminals.remove(face.pos);
        setDirty();
        return false;
    }

    /** 有一格好线在那里。方块已经不在了（世界编辑一类绕过了方块的通知）就顺手销账。 */
    private boolean sound(BlockPos pos) {
        Cell cell = cells.get(pos);
        if (cell == null || cell.fault == Fault.OPEN) return false;
        if (!level.isLoaded(pos)) return true;
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof SignalWireBlock) return true;
        cells.remove(pos);
        setDirty();
        return false;
    }

    /** 此刻圈里的样子。origin 是带电源的那一头；shorted 是离它最近的短路点有几格，没有是无穷远。 */
    private record Loop(@Nullable Face origin, double milliamps, double supply, double loads, boolean driven, int length, double shorted) {
        private static final Loop DEAD = new Loop(null, 0, 0, 0, false, 0, Double.POSITIVE_INFINITY);

        boolean reaches(int distance) {
            return distance <= shorted;
        }

        /** 离电源 at 格的地方，两根芯之间的电压。 */
        double volts(int at) {
            if (at > shorted) return 0;
            double amperes = milliamps / 1000;
            if (shorted < Double.POSITIVE_INFINITY) return amperes * CurrentLoop.WIRE_OHMS * (shorted - at);
            if (milliamps <= 0) return supply;
            return Math.max(0, driven ? amperes * (loads + CurrentLoop.WIRE_OHMS * (length - at)) : supply - amperes * (loads + CurrentLoop.WIRE_OHMS * at));
        }
    }

    private final class Line {
        private final Map<BlockPos, Cell> cells = new LinkedHashMap<>();
        private final Set<Face> faces = new LinkedHashSet<>();
        private final List<BlockPos> shorts = new ArrayList<>();
        private Face measured;
        private Map<BlockPos, Integer> distances = Map.of();
        private Loop walked;
        private Set<BlockPos> carrying = Set.of();

        /** 从一格出发，沿线到各格有几格远。 */
        private Map<BlockPos, Integer> walk(BlockPos start) {
            Map<BlockPos, Integer> found = new LinkedHashMap<>();
            if (!cells.containsKey(start)) return found;
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            found.put(start, 1);
            while (!queue.isEmpty()) {
                BlockPos pos = queue.poll();
                for (Direction side : Direction.values()) {
                    BlockPos next = pos.relative(side);
                    Cell cell = cells.get(next);
                    if (cell == null || cell.colour != cells.get(pos).colour || found.containsKey(next)) continue;
                    found.put(next, found.get(pos) + 1);
                    queue.add(next);
                }
            }
            return found;
        }

        private Map<BlockPos, Integer> distances(Face origin) {
            if (!origin.equals(measured)) {
                distances = walk(origin.outside());
                measured = origin;
            }
            return distances;
        }

        private int distance(@Nullable Face origin, Face face) {
            return origin == null || origin.equals(face) ? 0 : distances(origin).getOrDefault(face.outside(), 0);
        }

        private Loop solve() {
            Face origin = null;
            Terminal power = null;
            double loads = 0, wanted = 0, kept = 0, contact = 0;
            boolean closed = false;
            for (Face face : faces) {
                Terminal terminal = terminal(face);
                if (terminal == null) continue;
                loads += terminal.ohms();
                if (terminal.role == Role.SENDER || terminal.role == Role.DRIVER && terminal.live) wanted += terminal.milliamps;
                if (terminal.role == Role.SENDER) kept = CurrentLoop.SENDER_VOLTS;
                if (terminal.role == Role.CONTACT && terminal.milliamps > 0) closed = true;
                boolean feeds = terminal.live && (terminal.role == Role.DRIVER || terminal.role == Role.RECEIVER);
                if (feeds && (power == null || power.role == Role.RECEIVER && terminal.role == Role.DRIVER)) {
                    origin = face;
                    power = terminal;
                }
            }
            if (origin == null) return Loop.DEAD;
            boolean driven = power.role == Role.DRIVER;
            int length = 0;
            double shorted = Double.POSITIVE_INFINITY;
            for (Face face : faces) length = Math.max(length, distance(origin, face));
            for (BlockPos touching : shorts) shorted = Math.min(shorted, distances(origin).getOrDefault(touching, Integer.MAX_VALUE));
            if (shorted < Double.POSITIVE_INFINITY) {
                // The core is touched together: the supply pushes what its own resistor lets through, a driver what it was told to.
                double through = driven ? wanted : 1000 * CurrentLoop.SUPPLY_VOLTS / (CurrentLoop.RECEIVER_OHMS + shorted * CurrentLoop.WIRE_OHMS);
                return new Loop(origin, through, CurrentLoop.SUPPLY_VOLTS, CurrentLoop.RECEIVER_OHMS, driven, length, shorted);
            }
            if (driven && loads <= 0) wanted = 0; // nothing at the far end to take it
            double ohms = loads + length * CurrentLoop.WIRE_OHMS;
            if (closed) {
                contact = 1000 * CurrentLoop.SUPPLY_VOLTS / (ohms + CurrentLoop.CONTACT_OHMS);
            }
            double amps = CurrentLoop.reaches(wanted + contact, CurrentLoop.SUPPLY_VOLTS, kept, ohms);
            return new Loop(origin, amps, CurrentLoop.SUPPLY_VOLTS, loads, driven, length, shorted);
        }

        /** 真有电流走过的那些格：死胡同一样的岔线上有电压，没有电流。 */
        private Set<BlockPos> carrying(Loop loop) {
            if (loop.equals(walked)) return carrying;
            walked = loop;
            carrying = new HashSet<>();
            Map<BlockPos, Integer> steps = distances(loop.origin);
            List<BlockPos> ends = new ArrayList<>();
            if (loop.shorted < Double.POSITIVE_INFINITY) {
                steps.forEach((pos, at) -> {
                    if (at == (int) loop.shorted && cells.get(pos).fault == Fault.SHORT) ends.add(pos);
                });
            } else {
                faces.forEach(face -> {
                    if (!face.equals(loop.origin)) ends.add(face.outside());
                });
            }
            for (BlockPos end : ends) {
                BlockPos pos = steps.containsKey(end) ? end : null;
                while (pos != null && carrying.add(pos)) {
                    BlockPos back = null;
                    for (Direction side : Direction.values()) {
                        BlockPos next = pos.relative(side);
                        if (steps.getOrDefault(next, Integer.MAX_VALUE) == steps.get(pos) - 1 && cells.get(next).colour == cells.get(pos).colour) back = next;
                    }
                    pos = back;
                }
            }
            return carrying;
        }
    }

    // ---- 远处的那一头

    /** 有人守着一头，另一头的设备也照常运转：表要的是此刻的数。和架空线一个规矩（{@link LineData}），归同一条游戏规则管。 */
    void keepLoaded() {
        if (terminals.isEmpty() || !level.getGameRules().getBoolean(GridModule.RULE_KEEP_LOADED)) return;
        Map<Long, Boolean> attended = new HashMap<>();
        Set<ChunkPos> wanted = new HashSet<>();
        for (var entry : terminals.entrySet()) {
            ChunkPos here = new ChunkPos(entry.getKey());
            if (!attended.computeIfAbsent(here.toLong(), key -> LineData.attended(level, here))) continue;
            for (Direction side : entry.getValue().keySet()) {
                for (Face face : line(new Face(entry.getKey(), side)).faces) wanted.add(new ChunkPos(face.pos));
            }
        }
        for (ChunkPos at : wanted) {
            if (!attended.getOrDefault(at.toLong(), false)) level.getChunkSource().addRegionTicket(TICKET, at, TICKET_RADIUS, at);
        }
    }

    // ---- 存档

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] places = new long[cells.size()];
        byte[] kinds = new byte[cells.size()];
        int k = 0;
        for (Map.Entry<BlockPos, Cell> entry : cells.entrySet()) {
            places[k] = entry.getKey().asLong();
            kinds[k++] = (byte) (entry.getValue().colour.ordinal() * Fault.values().length + entry.getValue().fault.ordinal());
        }
        tag.putLongArray("wires", places);
        tag.putByteArray("kinds", kinds);
        ListTag ends = new ListTag();
        terminals.forEach((pos, sides) -> sides.forEach((side, terminal) -> {
            CompoundTag end = new CompoundTag();
            end.putLong("pos", pos.asLong());
            end.putByte("side", (byte) side.get3DDataValue());
            end.putString("role", terminal.role.name());
            end.putDouble("ma", terminal.milliamps);
            end.putBoolean("live", terminal.live);
            ends.add(end);
        }));
        tag.put("terminals", ends);
        return tag;
    }

    private static SignalLines load(CompoundTag tag, HolderLookup.Provider registries) {
        SignalLines lines = new SignalLines();
        long[] places = tag.getLongArray("wires");
        byte[] kinds = tag.getByteArray("kinds");
        int faults = Fault.values().length;
        for (int k = 0; k < Math.min(places.length, kinds.length); k++) {
            lines.cells.put(BlockPos.of(places[k]), new Cell(DyeColor.byId(kinds[k] / faults), Fault.values()[Math.floorMod(kinds[k], faults)]));
        }
        for (Tag each : tag.getList("terminals", Tag.TAG_COMPOUND)) {
            CompoundTag end = (CompoundTag) each;
            lines.terminals.computeIfAbsent(BlockPos.of(end.getLong("pos")), key -> new EnumMap<>(Direction.class))
                    .put(Direction.from3DDataValue(end.getByte("side")), new Terminal(Role.valueOf(end.getString("role")), end.getDouble("ma"), end.getBoolean("live")));
        }
        return lines;
    }
}
