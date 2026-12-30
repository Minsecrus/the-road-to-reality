package com.trtr.rockbreak;

import java.util.function.DoubleSupplier;

import com.trtr.process.RoofStability;
import com.trtr.process.RoofStability.RockClass;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 顶板塌落（docs/019 二）。只在玩家挖掘点周围 8 格内判定：无支撑的天然岩石顶板，
 * 最短边超过自稳跨度就进入观察名单，每个游戏分钟掷一次；掷中后先有 10 秒掉渣和响声，再塌成碎石堆。
 * 玩家放置的方块不参与。名单不存档，重进游戏后下一次挖掘会重新判定。
 */
public final class RoofCollapse {
    private static final int RADIUS = RoofStability.SCAN_RADIUS;
    private static final int SIZE = RADIUS * 2 + 1;
    private static final int MAX_WATCHED = 4096;
    /** 木支柱最多接这么高。 */
    private static final int MAX_PROP_HEIGHT = 16;

    /** 一个世界的观察名单。 */
    static final class Watch {
        /** 超跨的顶板方块 → 下一次掷骰的游戏刻。 */
        final Long2LongOpenHashMap unstable = new Long2LongOpenHashMap();
        /** 已经掷中、正在掉渣的方块 → 塌落的游戏刻。 */
        final Long2LongOpenHashMap warned = new Long2LongOpenHashMap();
        final LongArrayList pendingScans = new LongArrayList();
    }

    public static boolean enabled(ServerLevel level) {
        return RockBreakModule.roofCollapseRule() == null
                || level.getGameRules().getBoolean(RockBreakModule.roofCollapseRule());
    }

    public static RockClass classOf(BlockState state) {
        if (state.is(RockBreakModule.ROOF_WEAK)) return RockClass.WEAK;
        if (state.is(RockBreakModule.ROOF_LAYERED)) return RockClass.LAYERED;
        if (state.is(RockBreakModule.ROOF_HARD)) return RockClass.HARD;
        return RockClass.MEDIUM;
    }

    // ---- 支撑判定

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    /** 木支柱要一路立到实地上。 */
    static boolean propStands(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int i = 0; i < MAX_PROP_HEIGHT; i++) {
            cursor.move(Direction.DOWN);
            BlockState below = level.getBlockState(cursor);
            if (below.is(RockBreakModule.TIMBER_PROP.get())) continue;
            return !below.getCollisionShape(level, cursor).isEmpty();
        }
        return false;
    }

    private static boolean isBeam(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        BlockState state = level.getBlockState(pos);
        return state.is(RockBreakModule.TIMBER_SET.get()) && state.getValue(TimberSetBlock.AXIS) == axis;
    }

    private static boolean isSteel(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        BlockState state = level.getBlockState(pos);
        return state.is(RockBreakModule.STEEL_SUPPORTS) && steelAxis(state) == axis;
    }

    private static Direction.Axis steelAxis(BlockState state) {
        return state.hasProperty(TimberSetBlock.AXIS) ? state.getValue(TimberSetBlock.AXIS) : Direction.Axis.X;
    }

    /** 这一格钢梁最长能跨几格：钢支架 5，大梁按材质 8 或 10；别的模组加进标签的按钢支架算。 */
    private static int steelSpan(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getBlock() instanceof SteelSupportBlock beam ? beam.span() : RoofStability.STEEL_SUPPORT_SPAN;
    }

    /** 钢支架、大梁的横梁：不超过它的跨度（混着接按最短的算），两头要有腿（实心方块、支柱）或顶着岩壁。 */
    static boolean steelBears(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        Direction forward = Direction.get(Direction.AxisDirection.POSITIVE, axis);
        BlockPos first = pos;
        BlockPos last = pos;
        int length = 1;
        int span = steelSpan(level, pos);
        while (length <= span && isSteel(level, first.relative(forward.getOpposite()), axis)) {
            first = first.relative(forward.getOpposite());
            span = Math.min(span, steelSpan(level, first));
            length++;
        }
        while (length <= span && isSteel(level, last.relative(forward), axis)) {
            last = last.relative(forward);
            span = Math.min(span, steelSpan(level, last));
            length++;
        }
        return length <= span && endBears(level, first, forward.getOpposite()) && endBears(level, last, forward);
    }

    private static boolean isArch(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(RockBreakModule.MASONRY_ARCH.get());
    }

    /** 一根梁（或一段拱）沿轴线不超过 max 格，两头各搭在支柱、实心方块上或顶着岩壁。 */
    private static boolean bears(ServerLevel level, BlockPos pos, Direction.Axis axis, int max, boolean arch) {
        Direction forward = Direction.get(Direction.AxisDirection.POSITIVE, axis);
        Direction back = forward.getOpposite();
        BlockPos first = pos;
        BlockPos last = pos;
        int length = 1;
        while (arch ? isArch(level, first.relative(back)) : isBeam(level, first.relative(back), axis)) {
            first = first.relative(back);
            if (++length > max) return false;
        }
        while (arch ? isArch(level, last.relative(forward)) : isBeam(level, last.relative(forward), axis)) {
            last = last.relative(forward);
            if (++length > max) return false;
        }
        return endBears(level, first, back) && endBears(level, last, forward);
    }

    private static boolean endBears(ServerLevel level, BlockPos end, Direction outward) {
        BlockPos under = end.below();
        if (level.getBlockState(under).is(RockBreakModule.TIMBER_PROP.get())) return propStands(level, under);
        return solid(level, under) || solid(level, end.relative(outward));
    }

    static boolean beamBears(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        return bears(level, pos, axis, RoofStability.TIMBER_SET_SPAN, false);
    }

    static boolean archBears(ServerLevel level, BlockPos pos) {
        return bears(level, pos, Direction.Axis.X, RoofStability.MASONRY_ARCH_SPAN, true)
                || bears(level, pos, Direction.Axis.Z, RoofStability.MASONRY_ARCH_SPAN, true);
    }

    /** 顶板方块 roof 是否被撑住：下面是实的，或在某件支护的支撑范围内。 */
    public static boolean supported(ServerLevel level, BlockPos roof) {
        BlockPos below = roof.below();
        BlockState under = level.getBlockState(below);
        if (under.is(RockBreakModule.TIMBER_SET.get())) return beamBears(level, below, under.getValue(TimberSetBlock.AXIS));
        if (under.is(RockBreakModule.MASONRY_ARCH.get())) return archBears(level, below);
        if (under.is(RockBreakModule.STEEL_SUPPORTS)) return steelBears(level, below, steelAxis(under));
        if (under.is(RockBreakModule.TIMBER_PROP.get())) return propStands(level, below);
        if (!under.getCollisionShape(level, below).isEmpty()) return true;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos beside = below.relative(side);
            BlockState state = level.getBlockState(beside);
            // 木支柱：上方 1 格及四邻
            if (state.is(RockBreakModule.TIMBER_PROP.get()) && propStands(level, beside)) return true;
            // 木棚子：梁上方和沿巷道前后各一格
            if (state.is(RockBreakModule.TIMBER_SET.get()) && state.getValue(TimberSetBlock.AXIS) != side.getAxis()
                    && beamBears(level, beside, state.getValue(TimberSetBlock.AXIS))) {
                return true;
            }
            // 钢支架：同木棚子，梁上方和沿巷道前后各一格
            if (state.is(RockBreakModule.STEEL_SUPPORTS) && steelAxis(state) != side.getAxis()
                    && steelBears(level, beside, steelAxis(state))) {
                return true;
            }
        }
        return false;
    }

    /** 会塌的顶板：天然岩石、不是玩家放的、没被撑住。 */
    private static boolean hangs(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && RockBreak.isNaturalRock(level.getBlockState(pos))
                && !supported(level, pos) && !RockBreak.isPlayerPlaced(level, pos);
    }

    private static int run(ServerLevel level, BlockPos pos, Direction.Axis axis) {
        int length = 1;
        for (Direction.AxisDirection sign : Direction.AxisDirection.values()) {
            Direction direction = Direction.get(sign, axis);
            BlockPos.MutableBlockPos cursor = pos.mutable();
            for (int step = 0; step < RADIUS && hangs(level, cursor.move(direction)); step++) length++;
        }
        return length;
    }

    /** 单个方块现在是否超跨。 */
    public static boolean isUnstable(ServerLevel level, BlockPos pos) {
        if (!hangs(level, pos)) return false;
        return RoofStability.exceeds(classOf(level.getBlockState(pos)),
                run(level, pos, Direction.Axis.X), run(level, pos, Direction.Axis.Z));
    }

    // ---- 扫描

    static void queueScan(ServerLevel level, BlockPos pos) {
        RockBreak.state(level).roof.pendingScans.add(pos.asLong());
    }

    static void runPendingScans(ServerLevel level) {
        LongArrayList pending = RockBreak.state(level).roof.pendingScans;
        if (pending.isEmpty()) return;
        long[] centers = pending.toLongArray();
        pending.clear();
        for (long center : centers) scan(level, BlockPos.of(center));
    }

    /**
     * 判定 center 周围 8 格内的顶板，把超跨的方块记进观察名单。
     * @return 这一片里超跨的方块数
     */
    public static int scan(ServerLevel level, BlockPos center) {
        if (!enabled(level)) return 0;
        Watch watch = RockBreak.state(level).roof;
        boolean[][][] hanging = new boolean[SIZE][SIZE][SIZE];
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                for (int z = 0; z < SIZE; z++) {
                    cursor.setWithOffset(center, x - RADIUS, y - RADIUS, z - RADIUS);
                    if (hangs(level, cursor)) {
                        hanging[x][y][z] = true;
                        any = true;
                    }
                }
            }
        }
        if (!any) return 0;
        int found = 0;
        long firstRoll = level.getGameTime() + RoofStability.ROLL_TICKS;
        for (int x = 0; x < SIZE; x++) {
            for (int y = 0; y < SIZE; y++) {
                for (int z = 0; z < SIZE; z++) {
                    if (!hanging[x][y][z]) continue;
                    int runX = 1;
                    for (int i = x + 1; i < SIZE && hanging[i][y][z]; i++) runX++;
                    for (int i = x - 1; i >= 0 && hanging[i][y][z]; i--) runX++;
                    int runZ = 1;
                    for (int i = z + 1; i < SIZE && hanging[x][y][i]; i++) runZ++;
                    for (int i = z - 1; i >= 0 && hanging[x][y][i]; i--) runZ++;
                    cursor.setWithOffset(center, x - RADIUS, y - RADIUS, z - RADIUS);
                    if (!RoofStability.exceeds(classOf(level.getBlockState(cursor)), runX, runZ)) continue;
                    found++;
                    long key = cursor.asLong();
                    if (watch.unstable.size() < MAX_WATCHED && !watch.warned.containsKey(key)) {
                        watch.unstable.putIfAbsent(key, firstRoll);
                    }
                }
            }
        }
        return found;
    }

    public static boolean isWatched(ServerLevel level, BlockPos pos) {
        Watch watch = RockBreak.state(level).roof;
        return watch.unstable.containsKey(pos.asLong()) || watch.warned.containsKey(pos.asLong());
    }

    // ---- 掷骰、预兆、塌落

    /** 每秒调用一次。 */
    static void tick(ServerLevel level) {
        Watch watch = RockBreak.state(level).roof;
        if (watch.unstable.isEmpty() && watch.warned.isEmpty()) return;
        if (!enabled(level)) {
            watch.unstable.clear();
            watch.warned.clear();
            return;
        }
        long now = level.getGameTime();
        roll(level, watch, now, false, level.random::nextDouble);
        LongArrayList due = new LongArrayList();
        for (Long2LongMap.Entry entry : watch.warned.long2LongEntrySet()) {
            if (now >= entry.getLongValue()) {
                due.add(entry.getLongKey());
            } else {
                warn(level, BlockPos.of(entry.getLongKey()), now);
            }
        }
        if (!due.isEmpty()) {
            for (int i = 0; i < due.size(); i++) watch.warned.remove(due.getLong(i));
            collapseTogether(level, due.toLongArray());
        }
    }

    private static int roll(ServerLevel level, Watch watch, long now, boolean force, DoubleSupplier random) {
        int warned = 0;
        for (Long2LongMap.Entry entry : new Long2LongOpenHashMap(watch.unstable).long2LongEntrySet()) {
            if (!force && now < entry.getLongValue()) continue;
            long key = entry.getLongKey();
            BlockPos pos = BlockPos.of(key);
            if (!isUnstable(level, pos)) {
                watch.unstable.remove(key);
            } else if (random.getAsDouble() < classOf(level.getBlockState(pos)).collapseChancePerMinute()) {
                watch.unstable.remove(key);
                watch.warned.put(key, now + RoofStability.WARNING_TICKS);
                warn(level, pos, 0);
                warned++;
            } else {
                watch.unstable.put(key, now + RoofStability.ROLL_TICKS);
            }
        }
        return warned;
    }

    /** 立刻给名单里的每个方块掷一次这一分钟的骰子（测试与调试用）。返回开始掉渣的方块数。 */
    public static int rollMinute(ServerLevel level, DoubleSupplier random) {
        if (!enabled(level)) return 0;
        return roll(level, RockBreak.state(level).roof, level.getGameTime(), true, random);
    }

    /** 让所有正在掉渣的方块立刻塌下来（测试与调试用）。返回塌落的方块数。 */
    public static int collapseWarned(ServerLevel level) {
        Watch watch = RockBreak.state(level).roof;
        long[] keys = watch.warned.keySet().toLongArray();
        watch.warned.clear();
        return collapseTogether(level, keys);
    }

    /**
     * 同一刻到期的方块一起塌：先全部判定，再全部落下。
     * 否则先掉的那几块会让剩下的"变稳"，一片顶板只塌一半。
     */
    private static int collapseTogether(ServerLevel level, long[] keys) {
        if (!enabled(level)) return 0;
        LongArrayList falling = new LongArrayList();
        for (long key : keys) {
            if (isUnstable(level, BlockPos.of(key))) falling.add(key);
        }
        for (int i = 0; i < falling.size(); i++) collapse(level, BlockPos.of(falling.getLong(i)));
        return falling.size();
    }

    private static void warn(ServerLevel level, BlockPos pos, long now) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        level.sendParticles(new BlockParticleOption(ParticleTypes.FALLING_DUST, state),
                pos.getX() + 0.5, pos.getY() - 0.05, pos.getZ() + 0.5, 4, 0.3, 0.0, 0.3, 0.0);
        if (now % 40 == 0) {
            level.playSound(null, pos, SoundEvents.GRAVEL_FALL, SoundSource.BLOCKS, 1.0F, 0.5F);
            level.playSound(null, pos, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 0.5F, 0.4F);
        }
    }

    /** 塌落：支护补上了就不塌。矿石掉矿块，其余变成下落的碎石堆，砸伤下面的生物。 */
    private static void collapse(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        RockBreak.clear(level, pos);
        level.playSound(null, pos, SoundEvents.STONE_BREAK, SoundSource.BLOCKS, 1.2F, 0.5F);
        if (RockBreak.isOre(state)) {
            Block.dropResources(state, level, pos);
            level.removeBlock(pos, false);
        } else {
            FallingBlockEntity falling = FallingBlockEntity.fall(level, pos,
                    RockBreakModule.RUBBLE.get().withLayers(RubbleBlock.MAX_LAYERS));
            falling.setHurtsEntities(2.0F, 40);
        }
    }

    private RoofCollapse() {}
}
