package com.trtr.grid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.component.Composition;
import com.trtr.electric.ElectricLink;
import com.trtr.electric.ElectricNetwork;
import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import com.trtr.process.PowerLines;
import com.trtr.settler.Watches;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/**
 * 一个世界里全部的架空线（docs/041）。支架和线都记在这里，不靠区块：线路中间几十个区块没加载，电照样过去，
 * 而且不花什么——一根电杆只是电网图上一个没有电阻的节点。
 *
 * <p>两头的电厂和工厂却要真的运转，见 {@link #keepLoaded}。
 */
public final class LineData extends SavedData {
    private static final String NAME = "trtr_power_lines";
    public static final Factory<LineData> FACTORY = new Factory<>(LineData::new, LineData::load);
    /** 到期自己失效：线路旁边没人看着了，几秒后两头也停下。 */
    private static final TicketType<ChunkPos> TICKET = TicketType.create("trtr_power_line", Comparator.comparingLong(ChunkPos::toLong), 100);
    /** 终端周围 3×3 区块照常运转。 */
    private static final int TICKET_RADIUS = 3;

    private ServerLevel level;
    private final Map<BlockPos, LineSupport> supports = new LinkedHashMap<>();

    public static LineData get(ServerLevel level) {
        LineData data = level.getDataStorage().computeIfAbsent(FACTORY, NAME);
        data.level = level;
        return data;
    }

    public ServerLevel level() {
        return level;
    }

    public LineSupport support(BlockPos pos) {
        return supports.get(pos);
    }

    public Collection<LineSupport> supports() {
        return supports.values();
    }

    /** 每档线一次。 */
    public List<LineSpan> spans() {
        List<LineSpan> spans = new ArrayList<>();
        for (LineSupport support : supports.values()) {
            for (LineSpan span : support.spans) if (span.a == support) spans.add(span);
        }
        return spans;
    }

    // ---- in the electric graph

    private NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph() {
        return ElectricNetwork.TYPE.graph(level);
    }

    /** 世界载入时：全部支架一次加入电网图。 */
    void joinAll() {
        supports.values().forEach(this::join);
    }

    private boolean join(LineSupport support) {
        return graph().add(support.pos, support, support.links()) == NetworkGraph.AddResult.ADDED;
    }

    boolean ensureJoined(LineSupport support) {
        return graph().node(support.pos) == support || join(support);
    }

    /** 旁边的方块变了：接着谁和图里记的不一样就重新加入。 */
    void refresh(LineSupport support) {
        if (graph().node(support.pos) != support || !ElectricNetwork.sameLinks(level, support.pos, support.links())) join(support);
        setDirty();
    }

    // ---- supports

    /** 这个位置的支架；第一次见到就登记。种类换了（拆了木杆立铁塔）按新的算。 */
    LineSupport register(BlockPos pos, SupportKind kind, int turn, int layers) {
        LineSupport support = supports.get(pos);
        if (support != null && support.kind == kind) return support;
        if (support != null) remove(support);
        support = new LineSupport(this, pos, kind, turn, layers);
        supports.put(support.pos, support);
        join(support);
        setDirty();
        return support;
    }

    /** 支架没了。它接着的线由调用的人先收走。 */
    void remove(LineSupport support) {
        for (LineSpan span : List.copyOf(support.spans)) takeDown(span);
        supports.remove(support.pos);
        if (graph().node(support.pos) == support) graph().remove(support.pos);
        setDirty();
    }

    /** 方块不在了、却没人来销账的（区块重新生成过）：去掉。 */
    void prune() {
        for (LineSupport support : List.copyOf(supports.values())) {
            if (level.isLoaded(support.pos) && !(level.getBlockState(support.pos).getBlock() instanceof SupportBlock)) remove(support);
        }
    }

    void setLayers(LineSupport support, int layers) {
        support.layers = Math.clamp(layers, 0, support.kind.maxLayers);
        changed(support);
    }

    /** 这座支架的样子变了：方块状态跟上，所有看得到它的线重画。 */
    private void changed(LineSupport support) {
        setDirty();
        show(support);
        for (LineSpan span : support.spans) sync(span.other(support));
    }

    void show(LineSupport support) {
        if (!level.isLoaded(support.pos)) return;
        BlockState state = level.getBlockState(support.pos);
        if (state.getBlock() instanceof SupportBlock block) {
            BlockState now = block.shown(state, support.turn, support.layers);
            if (now != state) level.setBlock(support.pos, now, Block.UPDATE_CLIENTS);
        }
        sync(support);
    }

    private void sync(LineSupport support) {
        if (!level.isLoaded(support.pos)) return;
        BlockState state = level.getBlockState(support.pos);
        level.sendBlockUpdated(support.pos, state, state, Block.UPDATE_CLIENTS);
    }

    void sync(LineSpan span) {
        setDirty();
        sync(span.a);
        sync(span.b);
    }

    // ---- spans

    LineSpan string(LineSupport from, LineSupport to, Composition metal) {
        LineSpan span = new LineSpan(from, to, metal);
        from.spans.add(span);
        to.spans.add(span);
        face(from);
        face(to);
        connect(span);
        changed(from);
        changed(to);
        return span;
    }

    private void connect(LineSpan span) {
        if (ensureJoined(span.a) && ensureJoined(span.b)) graph().connect(span.a.pos, span.b.pos, span);
    }

    /** 横担转过来对着线。 */
    private static void face(LineSupport support) {
        if (!support.kind.tall()) return;
        List<Vec3> ways = new ArrayList<>();
        for (LineSpan span : support.spans) {
            BlockPos gap = span.other(support).pos.subtract(support.pos);
            ways.add(new Vec3(gap.getX(), 0, gap.getZ()));
        }
        if (!ways.isEmpty()) support.turn = LineEnd.turnFor(ways.get(0), ways.size() > 1 ? ways.get(1) : null);
    }

    void takeDown(LineSpan span) {
        graph().disconnect(span.a.pos, span.b.pos);
        span.a.spans.remove(span);
        span.b.spans.remove(span);
        changed(span.a);
        changed(span.b);
    }

    private long partedAt = -1;

    /** 过载：一串线电流一样大，一起热到头，但头一档一断电流就没了，别的留着。 */
    void burnThrough(LineSpan span) {
        if (partedAt == level.getGameTime()) return;
        partedAt = level.getGameTime();
        fall(span, LineSpan.Down.OVERLOAD);
    }

    /** 线断了，掉在地上。落地就是短路，先让保护它的断路器、熔断器跳开。 */
    public void fall(LineSpan span, LineSpan.Down cause) {
        if (!span.isUp()) return;
        LineHazards.shortCircuit(level, span.a);
        span.down = cause;
        span.iceMm = 0;
        span.heat = 0;
        span.shownIce = 0;
        span.shownHeat = 0;
        span.warned = false;
        graph().disconnect(span.a.pos, span.b.pos);
        sync(span);
        LineHazards.fallen(level, span);
    }

    void raise(LineSpan span) {
        span.down = LineSpan.Down.UP;
        connect(span);
        sync(span);
    }

    // ---- far ends

    /** 这个区块自己有人守着：旁边有玩家，有人值班，或者被强制加载。 */
    public static boolean attended(ServerLevel level, ChunkPos at) {
        if (level.getForcedChunks().contains(at.toLong()) || Watches.watched(level, at.toLong())) return true;
        int near = Math.max(2, level.getServer().getPlayerList().getSimulationDistance());
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator() && player.chunkPosition().getChessboardDistance(at) <= near) return true;
        }
        return false;
    }

    /**
     * 线路某处有玩家，有人值班，或者那里被强制加载，整条线的终端就都保持加载：三百格外的电厂照常发电，对面的工厂照常开工。
     * 不问线上有没有电：停了的电厂也要先运转起来才发得出电。
     * 从有人的支架出发沿着架得好好的线走，终端旁边另一条线路的支架也算走得到（变电站）。每次从头算，
     * 所以两头不会互相撑着永远不停。
     */
    void keepLoaded() {
        if (supports.isEmpty() || !level.getGameRules().getBoolean(GridModule.RULE_KEEP_LOADED)) return;
        Map<Long, List<LineSupport>> chunks = new HashMap<>();
        for (LineSupport support : supports.values()) {
            chunks.computeIfAbsent(ChunkPos.asLong(support.pos), key -> new ArrayList<>()).add(support);
        }
        Set<LineSupport> reached = new HashSet<>();
        ArrayDeque<LineSupport> queue = new ArrayDeque<>();
        for (var chunk : chunks.entrySet()) {
            if (attended(level, new ChunkPos(chunk.getKey()))) queue.addAll(chunk.getValue());
        }
        reached.addAll(queue);
        while (!queue.isEmpty()) {
            LineSupport support = queue.poll();
            List<LineSupport> next = new ArrayList<>();
            for (LineSpan span : support.spans) if (span.isUp()) next.add(span.other(support));
            if (support.terminal) {
                ChunkPos at = new ChunkPos(support.pos);
                level.getChunkSource().addRegionTicket(TICKET, at, TICKET_RADIUS, at);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        for (LineSupport other : chunks.getOrDefault(ChunkPos.asLong(at.x + dx, at.z + dz), List.of())) {
                            if (other.terminal) next.add(other);
                        }
                    }
                }
            }
            for (LineSupport other : next) if (reached.add(other)) queue.add(other);
        }
    }

    // ---- saving

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag ends = new ListTag();
        supports.values().forEach(support -> ends.add(support.save()));
        tag.put("supports", ends);
        ListTag lines = new ListTag();
        spans().forEach(span -> lines.add(span.save()));
        tag.put("spans", lines);
        return tag;
    }

    private static LineData load(CompoundTag tag, HolderLookup.Provider registries) {
        LineData data = new LineData();
        for (Tag each : tag.getList("supports", Tag.TAG_COMPOUND)) {
            LineSupport support = LineSupport.load(data, (CompoundTag) each);
            data.supports.put(support.pos, support);
        }
        for (Tag each : tag.getList("spans", Tag.TAG_COMPOUND)) {
            LineSpan span = LineSpan.load(data, (CompoundTag) each);
            if (span == null) continue;
            span.a.spans.add(span);
            span.b.spans.add(span);
        }
        return data;
    }
}
