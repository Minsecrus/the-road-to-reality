package com.trtr.haulage;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.trtr.signal.SignalLines;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 单线区间（docs/018 铁路）：两座路签架之间的一段轨道，一次只放一列车进去。
 *
 * <ul>
 * <li>一个区间只有一根<b>路签</b>。它挂在哪一头，哪一头的车才能拿着它进去；车尾出了区间，路签挂到出来的那一头。
 * 所以路签会在另一头：这头的车得等对面有车把它带回来。英国十九世纪六十年代起的单线就是这样走的。</li>
 * <li>两座架子用仪表线接通，就是 Tyer 1878 年的电气路签机：区间空着，哪一头都取得出，取出一根，两头都锁住。</li>
 * <li>空不空看的是车，不是车头：挂着的最后一辆也出来了才算空；丢在里面的、别人停在里面的一辆也算。</li>
 * </ul>
 * 没有路签闯进去的，两头的铃一直响到它出来。区间记在存档里，中间没加载也不会忘。
 */
public final class Sections extends SavedData {
    private static final String NAME = "trtr_rail_sections";
    private static final Factory<Sections> FACTORY = new Factory<>(Sections::new, Sections::load);
    /** 顺着轨道找另一座架子，最多走这么多格：只为轨道绕成一圈时停得下来。 */
    private static final int LONGEST = 100_000;
    /** 拿了路签这么久还没进去，就是改了主意：先挂回去，真要走时再拿。 */
    private static final int CHANGED_ITS_MIND = 1200;

    /** 区间的一头：架子在哪儿，守着哪一格轨，朝哪一头是进去。 */
    public record End(BlockPos post, BlockPos rail, Direction inward) {}

    /** 等在一头的一列车。 */
    public record Waiting(Component name, int end, long since) {}

    public static final class Section {
        private final End[] ends = new End[2];
        private final LongOpenHashSet rails = new LongOpenHashSet();
        /** 拿着路签的那列车；没有是 null。 */
        @Nullable
        private UUID holder;
        private Component holderName = Component.empty();
        private long since;
        /** 它的哪些车进去过：都出来了才算空。 */
        private final Set<UUID> stock = new HashSet<>();
        private boolean entered;
        /** 它从哪一头出来了，可是还有车丢在里面：路签等那些车也走了才挂上去。还没出来是 -1。 */
        private int leaving = -1;
        /** 路签挂在哪一头；在车上是 -1。 */
        private int staffAt;
        /** 没拿路签就进去的，和上一次是谁、哪一刻。 */
        @Nullable
        private UUID intruder;
        private Component intruderName = Component.empty();
        private long intrudedAt = -1;
        private final Map<UUID, Waiting> waiting = new LinkedHashMap<>();

        private long looked = -1;
        @Nullable
        private AbstractMinecart stray;
        @Nullable
        private AABB reach;

        /** 圈住整段轨道的盒子。 */
        private AABB reach() {
            if (reach != null) return reach;
            BlockPos.MutableBlockPos low = ends[0].rail.mutable(), high = ends[0].rail.mutable();
            for (long each : rails) {
                BlockPos rail = BlockPos.of(each);
                low.set(Math.min(low.getX(), rail.getX()), Math.min(low.getY(), rail.getY()), Math.min(low.getZ(), rail.getZ()));
                high.set(Math.max(high.getX(), rail.getX()), Math.max(high.getY(), rail.getY()), Math.max(high.getZ(), rail.getZ()));
            }
            return reach = AABB.encapsulatingFullBlocks(low, high).inflate(1);
        }

        public End end(int index) {
            return ends[index];
        }

        public int length() {
            return rails.size();
        }

        public boolean occupied() {
            return holder != null || intruder != null;
        }

        private int nearer(Entity entity) {
            BlockPos at = entity.blockPosition();
            return at.distSqr(ends[0].rail) <= at.distSqr(ends[1].rail) ? 0 : 1;
        }

        private boolean in(Entity entity) {
            return entity instanceof AbstractMinecart cart && rails.contains(cart.getCurrentRailPosition().asLong());
        }
    }

    private final List<Section> sections = new ArrayList<>();
    /** 守着的轨 → 区间和哪一头；架子 → 区间。 */
    private final Map<Long, List<Gate>> gates = new HashMap<>();
    private final Map<BlockPos, Gate> posts = new HashMap<>();

    private record Gate(Section section, int end) {}

    /** 停在区间里、谁也没替它要过路签的车。没有是 null。只看得见加载着的那几段。 */
    @Nullable
    private static AbstractMinecart stray(ServerLevel level, Section section) {
        if (level.getGameTime() == section.looked) return section.stray;
        section.looked = level.getGameTime();
        section.stray = null;
        for (AbstractMinecart cart : level.getEntitiesOfClass(AbstractMinecart.class, section.reach(), section::in)) {
            section.stray = cart;
            break;
        }
        return section.stray;
    }

    public static Sections get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public boolean isEmpty() {
        return sections.isEmpty();
    }

    /** 这座架子管的区间；没接通是 null。 */
    @Nullable
    public Section of(BlockPos post) {
        Gate gate = posts.get(post);
        return gate == null ? null : gate.section;
    }

    public int endOf(BlockPos post) {
        return posts.get(post).end;
    }

    // ---- 接通、拆掉

    /** 架子守着的那格轨：挨着它的、最近的一格。没有返回 null。 */
    @Nullable
    private static BlockPos beside(ServerLevel level, BlockPos post) {
        return BlockPos.betweenClosedStream(post.offset(-2, -1, -2), post.offset(2, 1, 2)).map(BlockPos::immutable)
                .filter(pos -> Track.shape(level, pos) != null).min(java.util.Comparator.comparingDouble(pos -> pos.distSqr(post))).orElse(null);
    }

    /** 把两座架子接成一个区间。成了返回 null，否则是原因。沿途没加载的区块读进来一次：是玩家要它接的。 */
    @Nullable
    public Component link(ServerLevel level, BlockPos first, BlockPos second) {
        BlockPos from = beside(level, first), to = beside(level, second);
        if (from == null || to == null) return Component.translatable("message.trtr.token.no_rail");
        for (Direction heading : Track.exits(Track.shape(level, from))) {
            LongArrayList run = new LongArrayList();
            Track.Step step = new Track.Step(from, heading);
            while (step != null && !step.rail().equals(to) && run.size() < LONGEST) {
                run.add(step.rail().asLong());
                step = Track.next(level, step, true);
                if (step != null && step.rail().equals(from)) step = null; // round in a circle without meeting it
            }
            if (step == null || !step.rail().equals(to) || from.equals(to)) continue;
            unlink(level, first);
            unlink(level, second);
            Section section = new Section();
            section.ends[0] = new End(first.immutable(), from, heading);
            section.ends[1] = new End(second.immutable(), to, step.heading().getOpposite());
            // The rails beside the posts themselves are outside: a train waits standing on them.
            for (int i = 1; i < run.size(); i++) section.rails.add(run.getLong(i));
            sections.add(section);
            index(section);
            show(level, section);
            setDirty();
            return null;
        }
        return Component.translatable("message.trtr.token.no_track");
    }

    public void unlink(ServerLevel level, BlockPos post) {
        Gate gate = posts.get(post);
        if (gate == null) return;
        sections.remove(gate.section);
        posts.clear();
        gates.clear();
        sections.forEach(this::index);
        show(level, gate.section.ends[1 - gate.end].post, false, false);
        setDirty();
    }

    private void index(Section section) {
        for (int end = 0; end < 2; end++) {
            posts.put(section.ends[end].post, new Gate(section, end));
            gates.computeIfAbsent(section.ends[end].rail.asLong(), key -> new ArrayList<>()).add(new Gate(section, end));
        }
    }

    // ---- 进出

    /** 两座架子之间有没有通着的仪表线。 */
    public static boolean wired(ServerLevel level, Section section) {
        BlockPos other = section.ends[1].post;
        for (Direction side : Direction.values()) {
            for (SignalLines.Face face : SignalLines.get(level).others(section.ends[0].post, side)) if (face.pos().equals(other)) return true;
        }
        return false;
    }

    /** 从 end 这一头此刻进不进得去。 */
    public static boolean clear(ServerLevel level, Section section, int end) {
        return !section.occupied() && (section.staffAt == end || wired(level, section)) && stray(level, section) == null;
    }

    /**
     * 顺着 from 往前看 distance 格：每碰到一座守着这个方向的架子，就替 train 要路签。要得到就拿上，继续往前看；要不到，返回离那格还有几格。
     * 一路都进得去返回 -1。asking 为假只看不拿。
     */
    double ahead(ServerLevel level, UUID train, Component name, Track.Step from, double distance, boolean asking) {
        Track.Step step = from;
        for (int blocks = 0; step != null && blocks <= distance; blocks++) {
            for (Gate gate : gates.getOrDefault(step.rail().asLong(), List.of())) {
                Section section = gate.section;
                if (section.ends[gate.end].inward != step.heading() || train.equals(section.holder)) continue;
                if (!clear(level, section, gate.end)) {
                    section.waiting.putIfAbsent(train, new Waiting(name, gate.end, level.getGameTime()));
                    return blocks;
                }
                if (!asking) continue;
                section.waiting.remove(train);
                section.holder = train;
                section.holderName = name;
                section.since = level.getGameTime();
                section.entered = false;
                section.leaving = -1;
                section.stock.clear();
                section.staffAt = -1;
                show(level, section);
                setDirty();
            }
            step = Track.next(level, step, false);
        }
        return -1;
    }

    /** 每秒看一遍这列车在哪些区间里：进去了的记上，没路签的拉响铃，全都出来了的把路签挂上。返回它闯进去的那个区间，没有是 null。 */
    @Nullable
    Section moved(ServerLevel level, AbstractMinecart engine, Component name, List<AbstractMinecart> carts) {
        Section trespassing = null;
        UUID train = engine.getUUID();
        for (Section section : sections) {
            boolean inside = section.in(engine);
            for (AbstractMinecart cart : carts) inside |= section.in(cart);
            if (train.equals(section.holder)) {
                if (inside) {
                    section.entered = true;
                    section.leaving = -1;
                    section.stock.add(train);
                    carts.forEach(cart -> section.stock.add(cart.getUUID()));
                } else if (section.entered || level.getGameTime() - section.since > CHANGED_ITS_MIND) {
                    section.leaving = section.nearer(engine);
                    hangUp(level, section);
                }
                setDirty();
            } else if (inside) {
                if (!train.equals(section.intruder)) {
                    section.intruder = train;
                    section.intruderName = name;
                    section.intrudedAt = level.getGameTime();
                    show(level, section);
                    setDirty();
                }
                trespassing = section;
            } else if (train.equals(section.intruder)) {
                section.intruder = null;
                show(level, section);
                setDirty();
            }
        }
        return trespassing;
    }

    /** 车都出来了，就把路签挂在出来的那一头。 */
    private void hangUp(ServerLevel level, Section section) {
        if (section.holder == null || section.leaving < 0 || left(level, section)) return;
        section.staffAt = section.leaving;
        section.leaving = -1;
        section.holder = null;
        section.stock.clear();
        show(level, section);
        setDirty();
    }

    /** 它带进去的车里，还有没有丢在区间里的。找不着的那辆，只要区间还有没加载的地方，就当它还在里面。 */
    private static boolean left(ServerLevel level, Section section) {
        for (UUID id : section.stock) {
            Entity cart = level.getEntity(id);
            if (cart != null ? section.in(cart) : !wholeLoaded(level, section)) return true;
        }
        return false;
    }

    private static boolean wholeLoaded(ServerLevel level, Section section) {
        long chunk = Long.MIN_VALUE;
        for (long rail : section.rails) {
            long here = net.minecraft.world.level.ChunkPos.asLong(BlockPos.getX(rail) >> 4, BlockPos.getZ(rail) >> 4);
            if (here == chunk) continue;
            chunk = here;
            if (!level.areEntitiesLoaded(chunk)) return false;
        }
        return true;
    }

    /** 列车没了（拆了、毁了）：路签挂回近的那一头。丢在里面的车还在，就还算占着。 */
    void gone(ServerLevel level, AbstractMinecart engine) {
        for (Section section : sections) {
            section.waiting.remove(engine.getUUID());
            if (engine.getUUID().equals(section.intruder)) section.intruder = null;
            if (engine.getUUID().equals(section.holder)) {
                section.stock.remove(engine.getUUID());
                section.leaving = section.nearer(engine);
                hangUp(level, section);
            }
            show(level, section);
        }
        setDirty();
    }

    /** 每秒一次：闯进去的还没出来，两头的铃接着响；等的车走了就不再算它等着。 */
    void second(ServerLevel level) {
        for (Section section : sections) {
            section.waiting.keySet().removeIf(id -> id.equals(section.holder) || level.getEntity(id) == null && areaLoaded(level, section));
            hangUp(level, section);
            if (section.intruder != null) for (End end : section.ends) ring(level, end.post);
        }
    }

    private static boolean areaLoaded(ServerLevel level, Section section) {
        return level.isLoaded(section.ends[0].rail) && level.isLoaded(section.ends[1].rail);
    }

    private static void ring(ServerLevel level, BlockPos post) {
        if (level.isLoaded(post)) level.playSound(null, post, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.5F, 1.4F);
    }

    // ---- 看得见的

    private static void show(ServerLevel level, Section section) {
        for (int end = 0; end < 2; end++) {
            show(level, section.ends[end].post, clear(level, section, end), section.staffAt == end || section.staffAt >= 0 && !section.occupied() && wired(level, section));
        }
    }

    private static void show(ServerLevel level, BlockPos post, boolean clear, boolean staff) {
        if (!level.isLoaded(post)) return;
        BlockState state = level.getBlockState(post);
        if (!(state.getBlock() instanceof TokenPostBlock)) return;
        BlockState now = state.setValue(TokenPostBlock.CLEAR, clear).setValue(TokenPostBlock.STAFF, staff);
        if (now != state) {
            level.setBlock(post, now, 3);
            level.playSound(null, post, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, 0.8F);
        }
    }

    /** 架子加载进来、线接上断掉以后，照此刻的样子摆一遍。 */
    void refresh(ServerLevel level, BlockPos post) {
        Gate gate = posts.get(post);
        if (gate == null) show(level, post, false, false);
        else show(level, gate.section);
    }

    /** 站在这座架子前看得到的，一行一样。 */
    public List<Component> tell(ServerLevel level, BlockPos post) {
        Gate gate = posts.get(post);
        if (gate == null) return List.of(Component.translatable("message.trtr.token.loose"));
        Section section = gate.section;
        long now = level.getGameTime();
        List<Component> lines = new ArrayList<>();
        AbstractMinecart stray = section.occupied() ? null : stray(level, section);
        if (stray != null) {
            BlockPos at = stray.blockPosition();
            lines.add(Component.translatable("message.trtr.token.stray", stray.getDisplayName(), at.getX(), at.getY(), at.getZ()));
        }
        String key = section.intruder != null ? "intruded" : section.holder != null ? section.leaving >= 0 ? "left_behind" : section.entered ? "taken" : "claimed"
                : wired(level, section) ? "open_wired" : section.staffAt == gate.end ? "open" : "far_end";
        lines.add(Component.translatable("message.trtr.token." + key, section.length(), section.holderName, (now - section.since) / 20));
        if (section.intruder != null) {
            lines.add(Component.translatable(section.holder != null ? "message.trtr.token.danger" : "message.trtr.token.trespasser", section.intruderName, section.holderName));
        } else if (section.intrudedAt >= 0) {
            lines.add(Component.translatable("message.trtr.token.last", section.intruderName, (now - section.intrudedAt) / 1200));
        }
        for (Waiting train : section.waiting.values()) {
            lines.add(Component.translatable(train.end == gate.end ? "message.trtr.token.waits_here" : "message.trtr.token.waits_there", train.name, (now - train.since) / 20));
        }
        return lines;
    }

    // ---- 存档

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Section section : sections) {
            CompoundTag each = new CompoundTag();
            for (int end = 0; end < 2; end++) {
                each.putLong("post" + end, section.ends[end].post.asLong());
                each.putLong("rail" + end, section.ends[end].rail.asLong());
                each.putInt("inward" + end, section.ends[end].inward.get3DDataValue());
            }
            each.putLongArray("rails", section.rails.toLongArray());
            if (section.holder != null) each.putUUID("holder", section.holder);
            each.putString("holder_name", Component.Serializer.toJson(section.holderName, registries));
            each.putLong("since", section.since);
            each.putBoolean("entered", section.entered);
            each.putInt("leaving", section.leaving);
            ListTag stock = new ListTag();
            section.stock.forEach(id -> stock.add(net.minecraft.nbt.NbtUtils.createUUID(id)));
            each.put("stock", stock);
            each.putInt("staff", section.staffAt);
            if (section.intruder != null) each.putUUID("intruder", section.intruder);
            each.putString("intruder_name", Component.Serializer.toJson(section.intruderName, registries));
            each.putLong("intruded_at", section.intrudedAt);
            list.add(each);
        }
        tag.put("sections", list);
        return tag;
    }

    private static Sections load(CompoundTag tag, HolderLookup.Provider registries) {
        Sections all = new Sections();
        for (Tag entry : tag.getList("sections", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            Section section = new Section();
            for (int end = 0; end < 2; end++) {
                section.ends[end] = new End(BlockPos.of(each.getLong("post" + end)), BlockPos.of(each.getLong("rail" + end)), Direction.from3DDataValue(each.getInt("inward" + end)));
            }
            for (long rail : each.getLongArray("rails")) section.rails.add(rail);
            section.holder = each.hasUUID("holder") ? each.getUUID("holder") : null;
            section.holderName = name(each.getString("holder_name"), registries);
            section.since = each.getLong("since");
            section.entered = each.getBoolean("entered");
            section.leaving = each.contains("leaving") ? each.getInt("leaving") : -1;
            for (Tag id : each.getList("stock", Tag.TAG_INT_ARRAY)) section.stock.add(net.minecraft.nbt.NbtUtils.loadUUID(id));
            section.staffAt = each.getInt("staff");
            section.intruder = each.hasUUID("intruder") ? each.getUUID("intruder") : null;
            section.intruderName = name(each.getString("intruder_name"), registries);
            section.intrudedAt = each.getLong("intruded_at");
            all.sections.add(section);
            all.index(section);
        }
        return all;
    }

    private static Component name(String json, HolderLookup.Provider registries) {
        Component name = json.isEmpty() ? null : Component.Serializer.fromJson(json, registries);
        return name == null ? Component.empty() : name;
    }
}
