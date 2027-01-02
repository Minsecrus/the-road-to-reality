package com.trtr.life;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Forestry;
import com.trtr.process.Tapping;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 林子的账（docs/020 林木）：哪棵树是几时栽的、几时砍的，割着的树还剩几分元气，杯里接了多少脂。
 * 规则在 {@link Forestry} 和 {@link Tapping}，这里把它们接到世界里。
 *
 * <p>只记动过的树：天然林里的树没有记录，当作成材的老树（{@link Tapping#OLD_YEARS}）。记录存在区块上，
 * 人走开的时候什么也不算，回来第一次问到才按过了多久补上。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Woodland {
    /** 没有记录的树是几时生的：老树。 */
    public static final long UNKNOWN = Long.MIN_VALUE;

    /**
     * 一棵树，记在树根那一格上。
     *
     * @param born    几时种下、几时砍成树桩的（{@link Level#getDayTime} 的刻）；天然的是 {@link #UNKNOWN}
     * @param reserve 割着的树脂道、乳管里还有几成
     * @param vigour  长势
     * @param at      上两样记到的时刻
     */
    record Stand(long born, double reserve, double vigour, long at) {
        static final Codec<Stand> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.fieldOf("born").forGetter(Stand::born), Codec.DOUBLE.fieldOf("reserve").forGetter(Stand::reserve),
                Codec.DOUBLE.fieldOf("vigour").forGetter(Stand::vigour), Codec.LONG.fieldOf("at").forGetter(Stand::at)).apply(instance, Stand::new));

        static Stand born(long when) {
            return new Stand(when, 1, 1, UNKNOWN);
        }

        Tapping.Tree tree() {
            return new Tapping.Tree(reserve, vigour, at);
        }

        Stand with(Tapping.Tree tree) {
            return new Stand(born, tree.reserve(), tree.vigour(), tree.at());
        }
    }

    /**
     * 一只接脂的杯子，记在割口那一格上。ready 已经流进杯里，pending 是上一刀还要流出来的，at 是记到的时刻。
     * 单位：松脂千克，胶乳毫升。
     */
    record Cup(double ready, double pending, long at) {
        static final Codec<Cup> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("ready").forGetter(Cup::ready), Codec.DOUBLE.fieldOf("pending").forGetter(Cup::pending),
                Codec.LONG.fieldOf("at").forGetter(Cup::at)).apply(instance, Cup::new));

        Cup settle(Tapping.Kind kind, long now) {
            double moved = Tapping.flowed(kind, pending, now - at);
            return new Cup(ready + moved, pending - moved, now);
        }
    }

    /** 一个区块里动过的树和割口。 */
    public static final class Map {
        private record Entry(long pos, java.util.Optional<Stand> stand, java.util.Optional<Cup> cup) {
            static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                    Stand.CODEC.optionalFieldOf("tree").forGetter(Entry::stand), Cup.CODEC.optionalFieldOf("cup").forGetter(Entry::cup))
                    .apply(instance, Entry::new));
        }

        public static final Codec<Map> CODEC = Entry.CODEC.listOf().xmap(entries -> {
            Map map = new Map();
            for (Entry entry : entries) {
                entry.stand().ifPresent(stand -> map.trees.put(entry.pos(), stand));
                entry.cup().ifPresent(cup -> map.cups.put(entry.pos(), cup));
            }
            return map;
        }, map -> {
            Set<Long> all = new HashSet<>(map.trees.keySet());
            all.addAll(map.cups.keySet());
            List<Entry> entries = new ArrayList<>();
            for (long pos : all) entries.add(new Entry(pos, java.util.Optional.ofNullable(map.trees.get(pos)), java.util.Optional.ofNullable(map.cups.get(pos))));
            return entries;
        });

        private final Long2ObjectOpenHashMap<Stand> trees = new Long2ObjectOpenHashMap<>();
        private final Long2ObjectOpenHashMap<Cup> cups = new Long2ObjectOpenHashMap<>();

        public boolean isEmpty() {
            return trees.isEmpty() && cups.isEmpty();
        }
    }

    private static Map map(ServerLevel level, BlockPos pos) {
        return level.getChunkAt(pos).getData(LifeWorks.WOODLAND.get());
    }

    private static Stand stand(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(LifeWorks.WOODLAND.get()) ? chunk.getData(LifeWorks.WOODLAND.get()).trees.get(pos.asLong()) : null;
    }

    private static void put(ServerLevel level, BlockPos pos, Stand stand) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (stand == null) {
            if (!chunk.hasData(LifeWorks.WOODLAND.get())) return;
            chunk.getData(LifeWorks.WOODLAND.get()).trees.remove(pos.asLong());
        } else map(level, pos).trees.put(pos.asLong(), stand);
        chunk.setUnsaved(true);
    }

    private static Cup cup(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(LifeWorks.WOODLAND.get()) ? chunk.getData(LifeWorks.WOODLAND.get()).cups.get(pos.asLong()) : null;
    }

    private static void put(ServerLevel level, BlockPos pos, Cup cup) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (cup == null) {
            if (!chunk.hasData(LifeWorks.WOODLAND.get())) return;
            chunk.getData(LifeWorks.WOODLAND.get()).cups.remove(pos.asLong());
        } else map(level, pos).cups.put(pos.asLong(), cup);
        chunk.setUnsaved(true);
    }

    // ---- 树龄

    /** 这一格往下顺着树干走到底，是树根。 */
    public static BlockPos base(Level level, BlockPos pos) {
        BlockPos at = pos;
        while (trunk(level.getBlockState(at.below()))) at = at.below();
        return at;
    }

    private static boolean trunk(BlockState state) {
        return state.is(BlockTags.LOGS) || state.getBlock() instanceof LifeBlocks.TappedLogBlock
                || state.getBlock() instanceof com.trtr.polymer.PolymerBlocks.TappedJungleLogBlock;
    }

    /** 四棵一起长成的大树，四根树干各有各的根；记录在哪一根上都算这棵树的。 */
    private static final int[][] GIANT = {{0, 0}, {-1, 0}, {0, -1}, {-1, -1}, {1, 0}, {0, 1}, {1, 1}, {1, -1}, {-1, 1}};

    /** 树根在 base 的那棵树记在哪一格；没有记录是 null（天然的老树）。挨着的只有同一根粗干的才算，旁边另一棵树的不算。 */
    private static BlockPos recorded(ServerLevel level, BlockPos base) {
        for (int[] offset : GIANT) {
            BlockPos at = base.offset(offset[0], 0, offset[1]);
            if ((at.equals(base) || trunk(level.getBlockState(at))) && stand(level, at) != null) return at;
        }
        return null;
    }

    private static Stand treeAt(ServerLevel level, BlockPos base) {
        BlockPos at = recorded(level, base);
        return at == null ? null : stand(level, at);
    }

    private static BlockPos keyOf(ServerLevel level, BlockPos base) {
        BlockPos at = recorded(level, base);
        return at == null ? base : at;
    }

    /** 这棵树几岁了，按树的钟（{@link Forestry#YEAR_TICKS}）；天然林里的老树是 {@link Tapping#OLD_YEARS}。 */
    public static double ageYears(ServerLevel level, BlockPos base) {
        Stand stand = treeAt(level, base);
        return stand == null || stand.born() == UNKNOWN ? Tapping.OLD_YEARS : Math.max(0, (level.getDayTime() - stand.born()) / Forestry.YEAR_TICKS);
    }

    static String species(BlockState state) {
        String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return path.replace("stripped_", "").replaceAll("_(log|wood|sapling|propagule)$", "").replace("flowering_", "");
    }

    /**
     * 树苗长成树要好些年：没到年头的不长，骨粉也催不动。种下的那一刻记下来；没记过的（世界生成的、居民补种的）
     * 头一回想长的时候记。长成以后那棵树接着这个年纪算。
     */
    @SubscribeEvent
    public static void onGrowTree(BlockGrowFeatureEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.SAPLINGS)) return;
        Stand stand = stand(level, pos);
        long now = level.getDayTime();
        if (stand == null) {
            put(level, pos, Stand.born(now));
            event.setCanceled(true);
            return;
        }
        double years = (now - stand.born()) / Forestry.YEAR_TICKS, toTree = Forestry.saplingYears(species(state));
        boolean giant = giant(level, pos, state);
        if (years < toTree || giant && years < Forestry.GIANT_YEARS) event.setCanceled(true);
        // Past its first years a single sapling is a young tree, as tall as its age; four in a square wait as saplings for the giant.
        YoungTreeBlock.Wood wood = YoungTreeBlock.Wood.of(state);
        if (event.isCanceled() && !giant && wood != null && YoungTreeBlock.size(years, toTree) > 0) {
            level.setBlock(pos, LifeWorks.YOUNG_TREE.get().defaultBlockState().setValue(YoungTreeBlock.WOOD, wood)
                    .setValue(YoungTreeBlock.SIZE, YoungTreeBlock.size(years, toTree)), 3);
        }
    }

    /** 四棵同种的树苗挨成一方，长出来是一棵大树。 */
    private static boolean giant(ServerLevel level, BlockPos pos, BlockState sapling) {
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                boolean all = true;
                for (int x = 0; x <= 1 && all; x++) for (int z = 0; z <= 1 && all; z++) all = level.getBlockState(pos.offset(dx + x, 0, dz + z)).is(sapling.getBlock());
                if (all) return true;
            }
        }
        return false;
    }

    /** 亲手种下的树苗，从这一刻算年纪。 */
    @SubscribeEvent
    public static void onPlaced(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getPlacedBlock().is(BlockTags.SAPLINGS)) put(level, event.getPos(), Stand.born(level.getDayTime()));
    }

    /** 树苗没到年头，骨粉不管用，也不白费。 */
    @SubscribeEvent
    public static void onBonemeal(BonemealEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.getState().is(BlockTags.SAPLINGS)) return;
        Stand stand = stand(level, event.getPos());
        double years = stand == null ? 0 : (level.getDayTime() - stand.born()) / Forestry.YEAR_TICKS;
        if (years < Forestry.saplingYears(species(event.getState()))) {
            if (stand == null) put(level, event.getPos(), Stand.born(level.getDayTime()));
            event.setCanceled(true);
        }
    }

    // ---- 砍树：阔叶树留下树桩

    /** 这一刻砍断的树根，和它是什么木头：等方块真的空了再留树桩。 */
    private static final java.util.Map<ServerLevel, java.util.Map<BlockPos, BlockState>> FELLED = new java.util.WeakHashMap<>();

    /** 玩家砍断一棵树的根：这一格清空以后，阔叶树在这里留下一个会发枝的树桩。 */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || event.getPlayer().isCreative()) return;
        BlockPos pos = event.getPos();
        BlockState state = event.getState();
        if (!state.is(BlockTags.LOGS) && !trunk(state)) return;
        put(level, pos, (Stand) null);
        put(level, pos, (Cup) null);
        if (CoppiceStoolBlock.Wood.of(state) == null || !rooted(level, pos) || !isTree(level, pos)) return;
        FELLED.computeIfAbsent(level, key -> new HashMap<>()).put(pos.immutable(), state);
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        java.util.Map<BlockPos, BlockState> felled = FELLED.remove(level);
        if (felled == null) return;
        felled.forEach((pos, log) -> {
            if (level.getBlockState(pos).isAir()) coppice(level, pos, log);
        });
    }

    /** 树根在 pos、刚被砍倒的 log：阔叶树在原地留一个树桩，返回 true；针叶树不发，返回 false。居民樵夫也走这里。 */
    public static boolean coppice(ServerLevel level, BlockPos pos, BlockState log) {
        CoppiceStoolBlock.Wood wood = log == null ? null : CoppiceStoolBlock.Wood.of(log);
        if (wood == null || !rooted(level, pos)) return false;
        level.setBlock(pos, LifeWorks.COPPICE_STOOL.get().defaultBlockState().setValue(CoppiceStoolBlock.WOOD, wood), 3);
        put(level, pos, Stand.born(level.getDayTime()));
        return true;
    }

    private static boolean rooted(Level level, BlockPos pos) {
        return level.getBlockState(pos.below()).is(BlockTags.DIRT);
    }

    /** 这根木头连着树叶，是棵树，不是木屋的墙脚。 */
    private static boolean isTree(ServerLevel level, BlockPos base) {
        return com.trtr.settler.WoodcutterJob.tree(level, base, true) != null;
    }

    /** 树桩砍下来多少年了。 */
    static double stoolYears(ServerLevel level, BlockPos pos) {
        Stand stand = stand(level, pos);
        if (stand == null) {
            // A stool from before the ledger knew it: count from now on.
            put(level, pos, Stand.born(level.getDayTime()));
            return 0;
        }
        return Math.max(0, (level.getDayTime() - stand.born()) / Forestry.YEAR_TICKS);
    }

    /** 砍了树桩上的萌条，从头再长。 */
    static void recut(ServerLevel level, BlockPos pos) {
        put(level, pos, Stand.born(level.getDayTime()));
    }

    /** 树桩长成了树：树记着从树桩砍下那年起的岁数。 */
    static void regrown(ServerLevel level, BlockPos pos, long cutAt) {
        put(level, pos, Stand.born(cutAt));
    }

    static long bornAt(ServerLevel level, BlockPos pos) {
        Stand stand = stand(level, pos);
        return stand == null ? level.getDayTime() : stand.born();
    }

    /** 这一格上记着的树和杯子都不作数了（展览重搭、测试重来：方块是直接换掉的，没人砍过它）。 */
    public static void forget(ServerLevel level, BlockPos pos) {
        put(level, pos, (Stand) null);
        put(level, pos, (Cup) null);
    }

    // ---- 割脂割胶

    /** 割口的样子：杯里有没有够接一次的，割面干没干。 */
    public record Panel(boolean ready, boolean dry) {}

    /** 杯里有多少才看得出、值得取：松脂一件（多重问 {@link com.trtr.component.Weights}），胶乳薄薄一层。 */
    public static double unit(Tapping.Kind kind) {
        return kind == Tapping.Kind.RESIN ? com.trtr.component.Weights.kgEach(new net.minecraft.world.item.ItemStack(LifeModule.RESIN.get())) : LATEX_UNIT_MB;
    }

    /** 杯底积起这么多胶乳，一眼看得出白了一层，值得去倒。 */
    public static final double LATEX_UNIT_MB = 20;

    /** 这处割口此刻什么样；顺便排好下一次该变样的时刻。 */
    public static Panel look(ServerLevel level, BlockPos pos, Tapping.Kind kind, net.minecraft.world.level.block.Block block, boolean wasReady) {
        long now = level.getDayTime();
        Cup cup = cup(level, pos);
        if (cup == null) {
            // A cut from before the ledger: what was in its cup is still there, and it was cut just now.
            cup = new Cup(wasReady ? unit(kind) : 0, 0, now);
            put(level, pos, cup);
        }
        cup = cup.settle(kind, now);
        put(level, pos, cup);
        BlockPos base = base(level, pos);
        Tapping.Tree tree = tree(level, base).settle(kind, now);
        boolean ready = cup.ready() >= unit(kind);
        double wait = Tapping.ticksUntil(kind, cup.ready(), cup.pending(), unit(kind));
        if (!ready && wait > 0) level.scheduleTick(pos, block, (int) Math.min(Integer.MAX_VALUE / 2, Math.ceil(wait) + 1));
        return new Panel(ready, tree.dry());
    }

    private static Tapping.Tree tree(ServerLevel level, BlockPos base) {
        Stand stand = treeAt(level, base);
        return stand == null ? Tapping.Tree.FRESH : stand.tree();
    }

    /**
     * 在 pos 这处割口上新割一刀。流出来的慢慢进杯；树伤了一点。割死了的树掉光叶子。
     * 返回这一刀会流出多少（松脂千克、胶乳毫升）。
     */
    public static double cut(ServerLevel level, BlockPos pos, Tapping.Kind kind) {
        long now = level.getDayTime();
        BlockPos base = base(level, pos);
        BlockPos key = keyOf(level, base);
        Stand stand = treeAt(level, base);
        if (stand == null) stand = Stand.born(UNKNOWN);
        double flow = kind == Tapping.Kind.RESIN ? Tapping.resinFlow(Atmosphere.ambientK(level, pos))
                : Tapping.latexFlow(Atmosphere.ambientK(level, pos), Atmosphere.humidity(level, pos));
        boolean wasDead = stand.tree().settle(kind, now).dead();
        Tapping.Cut cut = Tapping.cut(kind, stand.tree(), now, ageYears(level, base), flow);
        put(level, key, stand.with(cut.after()));
        Cup cup = cup(level, pos);
        cup = (cup == null ? new Cup(0, 0, now) : cup).settle(kind, now);
        put(level, pos, new Cup(cup.ready(), cup.pending() + cut.amount(), now));
        if (!wasDead && cut.after().dead()) die(level, base);
        return cut.amount();
    }

    /** 从杯里取走至多 max（松脂千克、胶乳毫升），返回取到的。 */
    public static double take(ServerLevel level, BlockPos pos, Tapping.Kind kind, double max) {
        long now = level.getDayTime();
        Cup cup = cup(level, pos);
        if (cup == null) return 0;
        cup = cup.settle(kind, now);
        double taken = Math.min(max, cup.ready());
        put(level, pos, new Cup(cup.ready() - taken, cup.pending(), now));
        return taken;
    }

    /** 杯里已经接着的。 */
    public static double inCup(ServerLevel level, BlockPos pos, Tapping.Kind kind) {
        Cup cup = cup(level, pos);
        return cup == null ? 0 : cup.settle(kind, level.getDayTime()).ready();
    }

    /** 割口整个拆掉（砍倒那一段）：杯里的洒了。 */
    public static void removed(ServerLevel level, BlockPos pos) {
        put(level, pos, (Cup) null);
    }

    /**
     * 树死了：叶子落光，只剩光秃秃的干。只摘这棵树的叶子：一片叶子离这棵树的干有多远，正好等于它离最近的干有多远，
     * 才算它的（原版的树叶自己记着离最近的木头几格）。
     */
    static void die(ServerLevel level, BlockPos base) {
        Set<BlockPos> logs = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(base);
        logs.add(base);
        // Only to keep one call from running away through a log cabin: no tree has this many logs.
        while (!queue.isEmpty() && logs.size() < 4096) {
            BlockPos at = queue.poll();
            for (BlockPos next : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 1, 1))) {
                if (!logs.contains(next) && trunk(level.getBlockState(next))) {
                    BlockPos found = next.immutable();
                    logs.add(found);
                    queue.add(found);
                }
            }
        }
        java.util.Map<BlockPos, Integer> leaves = new HashMap<>();
        ArrayDeque<BlockPos> front = new ArrayDeque<>();
        for (BlockPos log : logs) {
            for (Direction side : Direction.values()) {
                BlockPos next = log.relative(side);
                if (!leaves.containsKey(next) && level.getBlockState(next).getBlock() instanceof LeavesBlock) {
                    leaves.put(next, 1);
                    front.add(next);
                }
            }
        }
        while (!front.isEmpty()) {
            BlockPos at = front.poll();
            int distance = leaves.get(at);
            if (distance >= LeavesBlock.DECAY_DISTANCE - 1) continue;
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (!leaves.containsKey(next) && level.getBlockState(next).getBlock() instanceof LeavesBlock) {
                    leaves.put(next, distance + 1);
                    front.add(next);
                }
            }
        }
        for (var leaf : leaves.entrySet()) {
            BlockState state = level.getBlockState(leaf.getKey());
            if (state.getValue(LeavesBlock.PERSISTENT) || state.getValue(LeavesBlock.DISTANCE) != leaf.getValue()) continue;
            level.destroyBlock(leaf.getKey(), true);
        }
        level.sendParticles(ParticleTypes.FALLING_SPORE_BLOSSOM, base.getX() + 0.5, base.getY() + 3, base.getZ() + 0.5, 20, 1.5, 1.5, 1.5, 0);
        for (BlockPos log : logs) {
            BlockState state = level.getBlockState(log);
            BlockState stripped = stripped(state);
            if (stripped != null) level.setBlock(log, stripped, 3);
        }
    }

    /** 枯死的干：皮掉了。 */
    private static BlockState stripped(BlockState log) {
        var id = BuiltInRegistries.BLOCK.getKey(log.getBlock());
        if (!id.getPath().endsWith("_log") || id.getPath().startsWith("stripped_")) return null;
        var bare = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "stripped_" + id.getPath());
        if (!BuiltInRegistries.BLOCK.containsKey(bare)) return null;
        BlockState state = BuiltInRegistries.BLOCK.get(bare).defaultBlockState();
        return state.hasProperty(RotatedPillarBlock.AXIS) && log.hasProperty(RotatedPillarBlock.AXIS)
                ? state.setValue(RotatedPillarBlock.AXIS, log.getValue(RotatedPillarBlock.AXIS)) : state;
    }

    /** 测试用：pos 上记着的树和杯子往前拨 ticks 刻，就像过了那么久没人来。 */
    public static void backdate(ServerLevel level, BlockPos pos, long ticks) {
        Stand stand = stand(level, pos);
        if (stand != null) put(level, pos, new Stand(stand.born() == UNKNOWN ? UNKNOWN : stand.born() - ticks, stand.reserve(), stand.vigour(),
                stand.at() == UNKNOWN ? UNKNOWN : stand.at() - ticks));
        Cup cup = cup(level, pos);
        if (cup != null) put(level, pos, new Cup(cup.ready(), cup.pending(), cup.at() - ticks));
    }

    /** 测试、展览用：把 base 这棵树记成 years 岁。 */
    public static void plantedYearsAgo(ServerLevel level, BlockPos base, double years) {
        put(level, base, Stand.born(level.getDayTime() - (long) (years * Forestry.YEAR_TICKS)));
    }

    /** 测试用：这棵树的长势。 */
    public static double vigour(ServerLevel level, BlockPos base, Tapping.Kind kind) {
        return tree(level, base).settle(kind, level.getDayTime()).vigour();
    }

    static boolean sapling(BlockState state) {
        return state.getBlock() instanceof SaplingBlock || state.is(Blocks.MANGROVE_PROPAGULE);
    }

    private Woodland() {}
}
