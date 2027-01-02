package com.trtr.water;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.trtr.process.WaterLedger;
import com.trtr.process.WaterScale;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 拦河的坝（docs/058 堰坝）。坝是玩家用什么砌都行的一堵墙，墙头留一个堰口（{@link WeirBlock}）；河水在堰口后面一层一层涨上来，
 * 涨到堰口就漫过去。蓄水的时候下游少这么多水，满了又和原来一样；蓄着的水可以一下子放、一下子用，比河里来的多。
 *
 * <p>涨上来的是真的水，往上游铺多远由这条河多陡定：河每升一格，那里的水面就少高一格，铺到头正好和河面平。
 * 水只往围得住的地方涨；哪里能绕过坝、流到别处去，就涨不过那一层，堰口会说在哪里漏。
 */
final class Dams {
    /** 一座水库最多看这么多格，约合五百格长、六十格宽、八格深。再大就说铺不开，不去淹它。 */
    private static final int LIMIT = 262_144;
    /** 一秒最多看这么多格，水库大就多看几秒。 */
    private static final int LOOKS_AT_ONCE = 16_384;
    /** 一秒最多涨落这么多格。大河一秒来一两百格水。 */
    private static final int MOVES_AT_ONCE = 1024;
    private static final int LOOK_AGAIN_TICKS = 1200;
    /** 涨水时一秒几百格，不必一格格去惊动邻居：水自己会找要流的那一边。 */
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    /** 堰口往下这么多格以内要见到河面。 */
    private static final int REACH_DOWN = 64;
    /** 河床最深这么多格；再往下的是洞里的水，不从坝底下走。原版的河深五六格。 */
    private static final int RIVER_DEPTH = 10;
    /** 比河面低这么多格以上，就不是河谷里的洼地，是地洞了。 */
    private static final int CELLAR = 3;
    /** 闸门提起来，一米宽的口子每秒过多少：宽顶堰 Q = 1.7·b·h^1.5，m³/s。 */
    private static final double GATE = 1.7;
    private static final int GATE_STEPS = 50;

    enum Trouble { NONE, NO_RIVER, GOES_ROUND, LEAKS, TOO_WIDE, CAVE }

    static final class Dam {
        final BlockPos gate;
        Direction facing;
        /** 同一道坝上开了几个堰口，水由先放的那一个管；这是别的几个记着它。 */
        Dam main;
        /** 坝后那段河，河账上的编号。 */
        long reach = WaterLedger.NOWHERE;
        /** 蓄着多少水，mB。 */
        double volume;
        boolean open;
        /** 堰口拆掉了：把水放完就没有这座坝了。 */
        boolean gone;
        /** 涨上来的那些格，先放的在前，最高最远的在后。 */
        final LongArrayList held = new LongArrayList();
        final LongOpenHashSet index = new LongOpenHashSet();
        /** 能涨的那些格，由低到高；{@link #held} 总是它的前一截。还没看过地形是 null：刚读出来的存档，照旧蓄着。 */
        List<BlockPos> room;
        /** 河面以上每一层到第几格为止。 */
        int[] layers = new int[0];
        Trouble trouble = Trouble.NONE;
        BlockPos leak;
        /** 天然的河面在哪一格（那格水的 y）。 */
        int river;
        double inflow;
        /** 每秒存下多少，mB；负数是放出去。 */
        double kept;
        /** 这一秒漫过去、放下去的，mB。 */
        double spilling;
        /** 提着的闸板有几块。 */
        int lifted;
        /** 沿着坝的那条直线、从河底到堰口，水还穿得过去的格子，由低到高。没有漏就是空的。 */
        List<BlockPos> gaps = List.of();
        /** 照着 {@link #gaps} 补齐，最高抬得起几格；再高就从别的地方流走，或者铺得没有边。还没看完是 −1。 */
        int feasible = -1;
        /** 坝线上的水一直伸到没加载的地方：河多半顺着坝线流，照这个方向围不住。 */
        boolean beyond;
        /** 水从这里灌进了地洞，那才是要先堵的；没有是 null。 */
        BlockPos cave;
        /** 有人问过，到这一刻为止把漏的地方标出来。 */
        long markUntil = Long.MIN_VALUE / 2;
        private Look look;
        long lookedAt = Long.MIN_VALUE / 2;
        /** 水库的水面有多少格。 */
        int area;
        /** 沉下来、还不够一格的泥，kg；和沉成了淤泥的那些格，先沉的在前。 */
        double silt;
        final LongArrayList bed = new LongArrayList();
        /** 清水从坝上下去，少带了这么多泥沙，kg：它要从下游的河床上拿回来。 */
        double hungry;
        /** 正在冲沙、还不够一格的，kg。 */
        double flushed;
        /** 这一秒里留下的泥，和来的泥的比。 */
        private double caught;

        /** 悬着的泥到了坝后沉得下几成。 */
        double trapped() {
            return caught;
        }

        Dam(BlockPos gate, Direction facing) {
            this.gate = gate.immutable();
            this.facing = facing;
        }

        /** 把河抬高 blocks 格，坝上还差几格。 */
        int missing(int blocks) {
            int count = 0;
            for (BlockPos gap : gaps) if (gap.getY() <= river + blocks) count++;
            return count;
        }

        double capacity() {
            return gone ? 0 : (room == null ? held.size() : room.size()) * WaterScale.BLOCK_MB;
        }

        boolean full() {
            return trouble == Trouble.NONE && room != null && !room.isEmpty() && volume >= capacity() - WaterScale.BLOCK_MB;
        }

        /** 蓄着的水面比天然的河面高几格，不到一层的按那一层满了几成算。 */
        double high() {
            return high(volume);
        }

        private double high(double held) {
            double cells = held / WaterScale.BLOCK_MB;
            int from = 0;
            for (int i = 0; i < layers.length; i++) {
                if (cells < layers[i]) return i + (cells - from) / (layers[i] - from);
                from = layers[i];
            }
            return layers.length;
        }

        /** 从空的涨到堰口、或者涨到漏的那一层，还要几秒；来水不够是无穷大。 */
        double fillSeconds() {
            double missing = capacity() - volume;
            return missing <= 0 ? 0 : kept <= 0 ? Double.POSITIVE_INFINITY : missing / kept;
        }

        /** pos 在坝的上游一侧。 */
        boolean behind(BlockPos pos) {
            return (pos.getX() - gate.getX()) * facing.getStepX() + (pos.getZ() - gate.getZ()) * facing.getStepZ() < 0;
        }
    }

    final List<Dam> dams = new ArrayList<>();

    Dam at(BlockPos gate) {
        for (Dam dam : dams) if (dam.gate.equals(gate) && !dam.gone) return dam;
        return null;
    }

    void build(BlockPos gate, Direction facing) {
        for (Dam dam : dams) {
            if (!dam.gate.equals(gate)) continue;
            dam.facing = facing; // put back before the pool had run out
            dam.gone = false;
            dam.lookedAt = Long.MIN_VALUE / 2;
            return;
        }
        dams.add(new Dam(gate, facing));
    }

    /** 管着这个堰口的那座坝：同一道坝上的几个堰口是一座。 */
    Dam of(BlockPos gate) {
        Dam dam = at(gate);
        return dam == null || dam.main == null ? dam : dam.main;
    }

    /** 哪座坝把水涨到了 pos 这一格。 */
    Dam holding(BlockPos pos) {
        for (Dam dam : dams) if (dam.index.contains(pos.asLong())) return dam;
        return null;
    }

    /** pos 这格水头上有没有坝涨上来的水；没有返回 null。 */
    Dam over(ServerLevel level, BlockPos pos) {
        if (dams.isEmpty()) return null;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int up = 0; up <= REACH_DOWN && Standing.isWater(level, cursor); up++, cursor.move(Direction.UP)) {
            Dam dam = holding(cursor);
            if (dam != null) return dam;
        }
        return null;
    }

    /** 河水在 pos 属于账上的哪一段：坝前坝后哪怕在同一格里，也分成两段，放下去的水回不到坝后。 */
    long reachAt(Rivers rivers, BlockPos pos) {
        long reach = rivers.reachAt(pos);
        for (Dam dam : dams) {
            if (dam.index.contains(pos.asLong())) return dam.reach;
            if (dam.reach == reach && !dam.behind(pos)) {
                long next = rivers.next(reach);
                if (next != WaterLedger.NOWHERE) return next;
            }
        }
        return reach;
    }

    /** 坝上的水挨着的空格：原版的续水规则不许从这里往外长。 */
    boolean beside(BlockPos pos) {
        for (Dam dam : dams) {
            if (dam.index.contains(pos.asLong())) return false;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (dam.index.contains(pos.relative(side).asLong())) return true;
            }
        }
        return false;
    }

    /** pos 附近的土石动了：坝可能漏了、宽了。 */
    void disturbed(BlockPos pos) {
        for (Dam dam : dams) {
            boolean near = pos.closerThan(dam.gate, 24);
            for (Direction side : Direction.values()) near |= dam.index.contains(pos.relative(side).asLong());
            if (near) dam.lookedAt = Long.MIN_VALUE / 2;
        }
    }

    // ---- 一秒一步

    void step(ServerLevel level, WaterData data) {
        if (dams.isEmpty()) return;
        for (Dam dam : List.copyOf(dams)) step(level, data, dam, 1);
        data.setDirty();
    }

    void step(ServerLevel level, WaterData data, Dam dam, double seconds) {
        long now = level.getGameTime();
        boolean here = level.isLoaded(dam.gate);
        if (dam.main != null && (dam.main.gone || !dams.contains(dam.main))) {
            dam.main = null;
            dam.lookedAt = Long.MIN_VALUE / 2;
        }
        if (here) {
            BlockState state = level.getBlockState(dam.gate);
            dam.gone |= !(state.getBlock() instanceof WeirBlock);
            dam.open = !dam.gone && state.getValue(WeirBlock.OPEN);
            if (dam.main == null) look(level, data, dam, now);
        }
        if (dam.main != null && !dam.gone) {
            if (here) WeirBlock.show(level, dam.gate, dam.main.full() && !dam.open && dam.main.lifted == 0 && dam.main.spilling > 0);
            return;
        }
        if (dam.gone && dam.held.isEmpty()) {
            dams.remove(dam);
            return;
        }
        long key = key(dam);
        // Its own storing and letting go are in the book already: what the river brings is without them.
        dam.inflow = dam.reach == WaterLedger.NOWHERE ? 0 : dam.kept >= 0 ? data.ledger.flow(dam.reach, key, now)
                : Math.max(0, data.ledger.flow(dam.reach, WaterLedger.NOWHERE, now) + dam.kept);
        double before = dam.volume;
        dam.lifted = dam.gone ? 0 : (int) dams.stream().filter(each -> (each == dam || each.main == dam) && each.open).count();
        double filled = dam.lifted > 0 ? before : before + dam.inflow * seconds;
        for (int part = 0; dam.lifted > 0 && part < GATE_STEPS; part++) { // the lower it stands the slower it goes: one long step would overshoot
            filled += dam.inflow * seconds / GATE_STEPS;
            filled = Math.max(0, filled - WaterScale.mbPerSecond(dam.lifted * GATE * Math.pow(dam.high(filled), 1.5)) * seconds / GATE_STEPS);
        }
        // A breach lets go fast, but not all in one second.
        double least = Math.max(0, before - MOVES_AT_ONCE * WaterScale.BLOCK_MB * seconds);
        dam.volume = Math.max(Math.min(filled, dam.capacity()), Math.min(least, filled));
        dam.kept = (dam.volume - before) / seconds;
        dam.spilling = Math.max(0, dam.inflow - dam.kept);
        if (dam.reach != WaterLedger.NOWHERE) data.ledger.use(key, dam.reach, dam.kept, now);
        if (here && now < dam.markUntil) mark(level, dam);
        if (dam.reach != WaterLedger.NOWHERE && !dam.gone) silt(level, data, dam, seconds, now, here);
        if (here) {
            settle(level, dam);
            WeirBlock.show(level, dam.gate, dam.full() && dam.lifted == 0 && dam.spilling > 0);
        }
    }

    // ---- 泥沙

    /** 冲刷坑最远到坝下这么多格；再往下，河自己慢慢又带上了泥。 */
    private static final int SCOUR_REACH = 32, SCOUR_ASIDE = 12;
    /** 一秒最多沉、冲这么多格；欠着的清水最多记这么多格，再多的在更下游拿了。 */
    private static final int SILT_MOVES = 4, HUNGER_BLOCKS = 64;
    /** 水往堰口收，越近越急，口子跟前这么多格以内存不住泥；坝也靠这里认得它拦的是哪条河。 */
    private static final int FUNNEL = 2;
    /** 原版的河槽这么深，格：冲刷从这里往下算。 */
    private static final double CHANNEL = 5;

    /**
     * 河水慢下来，泥沙就沉在坝后；放下去的清水再从坝脚的河床上把它拿回来。来多少泥由水多浑定（{@link WaterData#silt}）。
     * 闸提起来、水库放空的时候，河从淤泥上冲过去，又带走。
     */
    private void silt(ServerLevel level, WaterData data, Dam dam, double seconds, long now, boolean here) {
        double turbid = data.silt(dam.reach, dam.gate).silt();
        boolean empty = dam.volume < WaterScale.BLOCK_MB, drawn = dam.lifted > 0 && dam.high() < 1;
        dam.caught = empty || drawn ? 0 : com.trtr.process.Sediment.trapped(dam.inflow, Math.max(1, dam.area));
        if (!empty && !drawn && turbid > 0) {
            double stays = com.trtr.process.Sediment.kept(turbid, dam.inflow, Math.max(1, dam.area)) * seconds;
            dam.silt += stays;
            dam.hungry = Math.min(HUNGER_BLOCKS * com.trtr.process.Sediment.BLOCK_KG, dam.hungry + stays);
        }
        if (!here) return; // the mud waits till somebody can see where it lies
        for (int i = 0; i < SILT_MOVES && dam.silt >= com.trtr.process.Sediment.BLOCK_KG && lay(level, dam); i++) dam.silt -= com.trtr.process.Sediment.BLOCK_KG;
        if (drawn && !dam.bed.isEmpty()) { // down to about its own level the river runs over the mud
            double washed = com.trtr.process.Sediment.FLUSHED * dam.inflow / 1000 * seconds;
            dam.flushed += washed;
            long below = data.rivers.next(dam.reach);
            // A kilogram to the cubic metre is a gram to the litre: the book of what is in the water counts in litres.
            if (below != WaterLedger.NOWHERE) data.ledger.put(below, com.trtr.chem.Solution.EMPTY.withSuspended(com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K,
                    com.trtr.chem.TRTRSubstances.KAOLINITE, washed / com.trtr.chem.TRTRSubstances.KAOLINITE.molarMass())), 0, 0, false, now);
            for (int i = 0; i < SILT_MOVES && dam.flushed >= com.trtr.process.Sediment.BLOCK_KG && !dam.bed.isEmpty(); i++) {
                dam.flushed -= com.trtr.process.Sediment.BLOCK_KG;
                BlockPos mud = BlockPos.of(dam.bed.removeLong(dam.bed.size() - 1));
                if (!level.isLoaded(mud) || !muddy(level.getBlockState(mud))) continue; // dug out already
                level.setBlock(mud, mud.getY() <= dam.river ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                dam.lookedAt = Math.min(dam.lookedAt, now - LOOK_AGAIN_TICKS + 200);
            }
        }
        double speed = WaterScale.speed(data.rivers.meanMb(dam.reach), dam.spilling);
        for (int i = 0; i < SILT_MOVES && dam.hungry >= com.trtr.process.Sediment.BLOCK_KG; i++) if (scour(level, data, dam, speed)) dam.hungry -= com.trtr.process.Sediment.BLOCK_KG;
    }

    private static boolean muddy(BlockState state) {
        return state.is(WaterModule.RIVER_SILT.get()) || state.is(Blocks.SAND);
    }

    /** 沉下一格：细泥往最深的地方去，从底下铺平；每七格里有一格是粗沙，留在水库的尾巴上。 */
    private boolean lay(ServerLevel level, Dam dam) {
        if (dam.held.isEmpty()) return false;
        var random = level.random;
        boolean sand = random.nextInt(7) == 0;
        BlockPos best = null;
        for (int i = 0; i < 8; i++) {
            int from = sand ? dam.held.size() * 3 / 4 : 0;
            BlockPos.MutableBlockPos at = BlockPos.of(dam.held.getLong(from + random.nextInt(dam.held.size() - from))).mutable();
            if (!level.isLoaded(at) || !Standing.isWater(level, at) || Math.abs(at.getX() - dam.gate.getX()) + Math.abs(at.getZ() - dam.gate.getZ()) <= FUNNEL) continue;
            while (Standing.isWater(level, at.below()) && level.getFluidState(at.below()).isSource()) at.move(Direction.DOWN);
            if (!Standing.isWater(level, at.above()) || !level.getFluidState(at).isSource()) continue; // a hand's depth of water is left over it
            if (best == null || at.getY() < best.getY()) best = at.immutable();
        }
        if (best == null) return false;
        level.setBlock(best, sand ? Blocks.SAND.defaultBlockState() : WaterModule.RIVER_SILT.get().defaultBlockState(), Block.UPDATE_ALL);
        dam.bed.add(best.asLong());
        if (dam.index.contains(best.asLong())) dam.lookedAt = Math.min(dam.lookedAt, level.getGameTime() - LOOK_AGAIN_TICKS + 200);
        return true;
    }

    /** 坝下冲掉一格：河床，偶尔是水边上的。石头冲不动，够深了水慢下来也不冲了。坝脚底下是沙的，也会这样被掏空。 */
    private boolean scour(ServerLevel level, WaterData data, Dam dam, double speed) {
        var random = level.random;
        double far = random.nextDouble();
        int ahead = 1 + (int) (far * far * SCOUR_REACH), aside = random.nextInt(2 * SCOUR_ASIDE + 1) - SCOUR_ASIDE;
        BlockPos.MutableBlockPos at = new BlockPos(dam.gate.getX(), dam.river, dam.gate.getZ()).relative(dam.facing, ahead).relative(dam.facing.getClockWise(), aside).mutable();
        if (!level.isLoaded(at) || !Standing.isWater(level, at) || Standing.living(level, data, at) == null) return false;
        while (Standing.isWater(level, at.below())) at.move(Direction.DOWN);
        BlockPos bed = random.nextInt(5) == 0 ? at.relative(Direction.Plane.HORIZONTAL.getRandomDirection(random)) : at.below();
        var kind = bed(level.getBlockState(bed));
        if (kind == com.trtr.process.Sediment.Bed.ROCK || dam.river - bed.getY() + 1 > kind.scoured(CHANNEL, speed)) return false;
        level.setBlock(bed, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        disturbed(bed);
        return true;
    }

    private static com.trtr.process.Sediment.Bed bed(BlockState state) {
        if (state.is(WaterModule.RIVER_SILT.get()) || state.is(Blocks.MUD)) return com.trtr.process.Sediment.Bed.SILT;
        if (state.is(net.minecraft.tags.BlockTags.SAND)) return com.trtr.process.Sediment.Bed.SAND;
        if (state.is(Blocks.CLAY)) return com.trtr.process.Sediment.Bed.CLAY;
        if (state.is(Blocks.GRAVEL)) return com.trtr.process.Sediment.Bed.GRAVEL;
        return state.is(net.minecraft.tags.BlockTags.DIRT) ? com.trtr.process.Sediment.Bed.EARTH : com.trtr.process.Sediment.Bed.ROCK;
    }

    /** 坝在河账上的名字。 */
    private static long key(Dam dam) {
        return ~dam.gate.asLong() ^ 1L << 62;
    }

    /** 方块跟着账走：涨几格、落几格。 */
    private static void settle(ServerLevel level, Dam dam) {
        int wanted = (int) Math.floor(dam.volume / WaterScale.BLOCK_MB + 1e-6);
        int moves = 0;
        List<BlockPos> risen = new ArrayList<>();
        for (int i = dam.held.size(); dam.room != null && i < wanted && i < dam.room.size() && moves < MOVES_AT_ONCE; i++) {
            BlockPos next = dam.room.get(i);
            if (!level.isLoaded(next)) break;
            if (Standing.canFill(level.getBlockState(next))) level.setBlock(next, Blocks.WATER.defaultBlockState(), QUIETLY);
            dam.held.add(next.asLong());
            dam.index.add(next.asLong());
            risen.add(next);
            moves++;
        }
        Standing.lift(level, risen);
        while (dam.held.size() > wanted && moves++ < MOVES_AT_ONCE) {
            BlockPos last = BlockPos.of(dam.held.getLong(dam.held.size() - 1));
            if (!level.isLoaded(last)) break;
            dam.held.removeLong(dam.held.size() - 1);
            dam.index.remove(last.asLong());
            if (ours(level.getBlockState(last))) level.setBlock(last, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** 涨上来的水，和它冻成的冰。 */
    private static boolean ours(BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.ICE);
    }

    /** 从坝后取水，返回取到的：先用蓄着的。 */
    static double take(Dam dam, double milliBuckets) {
        double taken = Math.min(milliBuckets, dam.volume);
        dam.volume -= taken;
        return taken;
    }

    /** 漏的地方冒蓝点，照着堵就行。 */
    private static void mark(ServerLevel level, Dam dam) {
        for (var player : level.players()) {
            if (!player.blockPosition().closerThan(dam.gate, 128)) continue;
            dam.gaps.stream().sorted(Comparator.comparingDouble(pos -> pos.distSqr(player.blockPosition()))).limit(MARKS).forEach(pos ->
                    level.sendParticles(player, MARK, true, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 2, 0.2, 0.2, 0.2, 0));
        }
    }

    private static final int MARKS = 400;
    private static final net.minecraft.core.particles.DustParticleOptions MARK =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.2F, 0.5F, 1F), 1.8F);

    // ---- 看地形：水能涨到哪里

    /** 看到一半的一回。先在河面上往上游找，再一层一层往上涨。 */
    private static final class Look {
        final LongOpenHashSet upstream = new LongOpenHashSet();
        final LongOpenHashSet seen = new LongOpenHashSet();
        final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        final List<BlockPos> room = new ArrayList<>();
        /** 挨着水的别的堰口。 */
        final List<BlockPos> notches = new ArrayList<>();
        final it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap rises = new it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap();
        List<BlockPos> layer = new ArrayList<>();
        List<BlockPos> above = new ArrayList<>();
        boolean climbing;
        /** 只问坝要砌哪里：沿着坝的那条直线当作一堵看不见的墙，水碰到墙上的空格就记下来。 */
        final boolean planning;
        final List<BlockPos> gaps = new ArrayList<>();
        boolean beyond;
        /** 第一个往地底下灌的口子，和灌进去了多少格。 */
        BlockPos hole;
        int below;
        int height;
        Trouble trouble = Trouble.NONE;
        BlockPos leak;

        Look(boolean planning) {
            this.planning = planning;
        }
    }

    private static double rise(WaterData data, Look look, BlockPos pos) {
        return look.rises.computeIfAbsent(ChunkPos.asLong(pos), cell -> data.rivers.rise(data.rivers.reachAt(pos)));
    }

    private void look(ServerLevel level, WaterData data, Dam dam, long now) {
        if (dam.gone) return;
        if (dam.look == null) {
            if (now >= dam.lookedAt && now < dam.lookedAt + LOOK_AGAIN_TICKS) return;
            dam.look = begin(level, data, dam, false);
        }
        Look look = dam.look;
        for (int budget = LOOKS_AT_ONCE; budget > 0 && look.trouble == Trouble.NONE; budget--) {
            if (look.queue.isEmpty() && !next(dam, look)) break;
            BlockPos cell = look.queue.poll();
            if (look.climbing) climb(level, data, dam, look, cell); else wade(level, data, dam, look, cell);
        }
        if (look.trouble == Trouble.NONE && !(look.queue.isEmpty() && look.climbing && look.height >= dam.gate.getY())) return;
        if (look.planning) {
            dam.gaps = look.gaps;
            dam.gaps.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(pos -> pos.distSqr(dam.gate)));
            dam.beyond = look.beyond;
            dam.cave = look.trouble == Trouble.CAVE ? look.hole : null;
            dam.feasible = look.trouble == Trouble.NONE ? dam.gate.getY() - dam.river : Math.max(0, look.height - 1 - dam.river);
        } else {
            finish(level, data, dam, look);
            dam.gaps = List.of();
            dam.feasible = -1;
            if (dam.trouble != Trouble.NONE && dam.trouble != Trouble.NO_RIVER) {
                // It does not hold. Look once more, for where the wall wants blocks.
                dam.look = begin(level, data, dam, true);
                return;
            }
        }
        dam.look = null;
        dam.lookedAt = now;
    }

    /** pos 正在坝的那条直线上。 */
    private static boolean inLine(Dam dam, BlockPos pos) {
        return (pos.getX() - dam.gate.getX()) * dam.facing.getStepX() + (pos.getZ() - dam.gate.getZ()) * dam.facing.getStepZ() == 0;
    }

    private Look begin(ServerLevel level, WaterData data, Dam dam, boolean planning) {
        Look look = new Look(planning);
        BlockPos.MutableBlockPos cursor = dam.gate.relative(dam.facing.getOpposite()).mutable();
        for (int down = 0; down < REACH_DOWN; down++, cursor.move(Direction.DOWN)) {
            if (!level.isLoaded(cursor)) break;
            // Ask the whole sheet of water, not this one cell: the edge of a river often lies in the biome next to it.
            if (holding(cursor) == null && Standing.isWater(level, cursor) && Standing.find(level, data, cursor).kind == Standing.Kind.RIVER) {
                dam.river = cursor.getY();
                dam.reach = reachAt(data.rivers, cursor);
                look.queue.add(cursor.immutable());
                look.seen.add(cursor.asLong());
                return look;
            }
        }
        look.trouble = Trouble.NO_RIVER;
        return look;
    }

    /** 这一层找完了，往上一层。到堰口那么高就完了，返回 false。 */
    private static boolean next(Dam dam, Look look) {
        if (!look.climbing) {
            look.climbing = true;
            look.leak = null;
            look.height = dam.river;
            look.seen.clear();
        } else {
            look.room.addAll(look.layer); // water this high stays
            look.layer = new ArrayList<>();
        }
        while (look.queue.isEmpty() && look.height < dam.gate.getY()) {
            look.height++;
            look.queue.addAll(look.above);
            look.above = new ArrayList<>();
        }
        return !look.queue.isEmpty();
    }

    /** 沿着天然的河水往上游去。从坝底下、坝头上绕到了坝前，坝就没有拦住河。 */
    private void wade(ServerLevel level, WaterData data, Dam dam, Look look, BlockPos cell) {
        if (cell.getY() == dam.river) {
            look.upstream.add(BlockPos.asLong(cell.getX(), 0, cell.getZ()));
            look.above.add(cell.above());
        }
        double most = rise(data, look, dam.gate.relative(dam.facing.getOpposite())) + dam.gate.getY() - dam.river;
        for (Direction side : Direction.values()) {
            BlockPos next = cell.relative(side);
            // Far upstream the river bed cannot leak under the wall: its surface is enough. Nor do flooded caves deep below count.
            if (next.getY() > dam.river || next.getY() < dam.river && (next.getY() < dam.river - RIVER_DEPTH || !next.closerThan(dam.gate, 48))) continue;
            if (!level.isLoaded(next) || look.seen.contains(next.asLong()) || !Standing.isWater(level, next)
                    || level.getBlockState(next).getBlock() instanceof WeirBlock) continue;
            look.seen.add(next.asLong());
            if (look.planning && inLine(dam, next)) {
                gap(level, dam, look, next);
                continue;
            }
            if (look.leak == null && !dam.behind(next)) look.leak = next; // the first place where it gets past the line of the wall
            if (front(dam, next)) {
                look.trouble = Trouble.GOES_ROUND;
                return;
            }
            if (rise(data, look, next) < most) look.queue.add(next);
        }
        if (look.seen.size() > LIMIT) look.trouble = Trouble.TOO_WIDE;
    }

    /** 堰口正前方那一段河。 */
    private static boolean front(Dam dam, BlockPos pos) {
        int dx = pos.getX() - dam.gate.getX();
        int dz = pos.getZ() - dam.gate.getZ();
        int ahead = dx * dam.facing.getStepX() + dz * dam.facing.getStepZ();
        int aside = Math.abs(dx * dam.facing.getStepZ()) + Math.abs(dz * dam.facing.getStepX());
        return ahead > 0 && ahead <= 16 && aside <= 4;
    }

    private void climb(ServerLevel level, WaterData data, Dam dam, Look look, BlockPos cell) {
        if (!look.seen.add(cell.asLong())) return;
        boolean mine = dam.index.contains(cell.asLong());
        if (level.isLoaded(cell)) {
            BlockState state = level.getBlockState(cell);
            if (state.getBlock() instanceof WeirBlock) {
                if (!cell.equals(dam.gate)) look.notches.add(cell);
                return;
            }
            if (!(mine && state.is(Blocks.ICE)) && !Standing.passable(level, cell, state)) return;
            if (look.planning && inLine(dam, cell)) {
                if (!cell.equals(dam.gate)) gap(level, dam, look, cell); // dry holes under the river bed count too: the pool finds them
                return;
            }
            boolean water = !mine && Standing.isWater(level, cell);
            if (water && cell.getY() <= dam.river && look.upstream.contains(BlockPos.asLong(cell.getX(), 0, cell.getZ()))) return; // its own river bed
            if (water && Standing.living(level, data, cell) != null) {
                // An arm of the same river higher up is no leak: the pool spreads over it like over the rest.
                if (!data.ledger.upstream(reachAt(data.rivers, cell), dam.reach) || !dam.behind(cell)) {
                    look.trouble = Trouble.LEAKS;
                    look.leak = cell;
                    return;
                }
                look.upstream.add(BlockPos.asLong(cell.getX(), 0, cell.getZ()));
            }
            mine |= Standing.canFill(state);
        } else if (!mine) {
            return; // nobody sees it: as good as the valley's side
        }
        // Up the river its own water stands higher: the pool runs out where the two are level.
        if (cell.getY() + 1 > dam.gate.getY() + 1 - (rise(data, look, cell) - rise(data, look, dam.gate.relative(dam.facing.getOpposite())))) return;
        if (mine) look.layer.add(cell);
        if (cell.getY() < dam.river - CELLAR) {
            if (look.hole == null) look.hole = cell;
            look.below++;
        }
        for (Direction side : Direction.values()) {
            BlockPos next = cell.relative(side);
            if (look.seen.contains(next.asLong())) continue;
            if (next.getY() > look.height) look.above.add(next); else look.queue.add(next);
        }
        if (look.seen.size() > LIMIT) {
            boolean cave = look.below > LIMIT / 4;
            look.trouble = cave ? Trouble.CAVE : Trouble.TOO_WIDE;
            look.leak = cave ? look.hole : cell;
        }
    }

    /** 坝线上的一格空当。 */
    private static void gap(ServerLevel level, Dam dam, Look look, BlockPos pos) {
        look.gaps.add(pos);
        look.beyond |= !level.isLoaded(pos.relative(dam.facing.getClockWise())) || !level.isLoaded(pos.relative(dam.facing.getCounterClockWise()));
    }

    /** 看完了：能涨的格子换成新的，蓄着的水按新的样子摆好。 */
    private void finish(ServerLevel level, WaterData data, Dam dam, Look look) {
        if (look.trouble == Trouble.NONE) look.room.addAll(look.layer);
        LongArrayList standing = new LongArrayList(dam.held);
        for (BlockPos notch : look.notches) {
            Dam other = at(notch);
            if (other == null || other.main != null || dams.indexOf(other) < dams.indexOf(dam) || dams.stream().anyMatch(each -> each.main == other)) continue;
            // Another weir in the same wall: one pool, kept by the first of them.
            other.main = dam;
            dam.volume += other.volume;
            standing.addAll(other.held);
            data.ledger.use(key(other), other.reach == WaterLedger.NOWHERE ? dam.reach : other.reach, 0, level.getGameTime());
            other.volume = 0;
            other.kept = 0;
            other.held.clear();
            other.index.clear();
        }
        // The lowest notch is as high as it gets.
        int lowest = look.notches.stream().filter(notch -> at(notch) != null).mapToInt(BlockPos::getY).min().orElse(Integer.MAX_VALUE);
        look.room.removeIf(pos -> pos.getY() > lowest);
        if (look.trouble == Trouble.NO_RIVER || look.trouble == Trouble.GOES_ROUND) look.room.clear();
        look.room.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(pos -> pos.distSqr(dam.gate)));
        dam.trouble = look.trouble;
        dam.leak = look.leak;
        dam.room = look.room;
        dam.layers = new int[Math.max(0, dam.gate.getY() - dam.river)];
        for (BlockPos pos : look.room) dam.layers[Math.max(0, pos.getY() - dam.river - 1)]++;
        dam.area = java.util.Arrays.stream(dam.layers).max().orElse(0);
        for (int i = 1; i < dam.layers.length; i++) dam.layers[i] += dam.layers[i - 1];

        long[] before = standing.toLongArray();
        int missing = 0; // scooped up by somebody, or built over
        for (long key : before) {
            BlockPos pos = BlockPos.of(key);
            if (level.isLoaded(pos) && !level.getFluidState(pos).is(FluidTags.WATER) && !level.getBlockState(pos).is(Blocks.ICE)) missing++;
        }
        dam.volume = Math.max(0, dam.volume - missing * WaterScale.BLOCK_MB);
        int keep = Math.min(before.length - missing, look.room.size());
        dam.held.clear();
        dam.index.clear();
        for (BlockPos pos : look.room.subList(0, keep)) {
            dam.held.add(pos.asLong());
            dam.index.add(pos.asLong());
            if (level.isLoaded(pos) && Standing.canFill(level.getBlockState(pos))) level.setBlock(pos, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (long key : before) {
            BlockPos pos = BlockPos.of(key);
            if (!dam.index.contains(key) && level.isLoaded(pos) && ours(level.getBlockState(pos))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    // ---- 存盘

    ListTag save() {
        ListTag list = new ListTag();
        for (Dam dam : dams) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("gate", dam.gate.asLong());
            entry.putInt("facing", dam.facing.get2DDataValue());
            entry.putLong("reach", dam.reach);
            entry.putDouble("volume", dam.volume);
            entry.putBoolean("open", dam.open);
            entry.putBoolean("gone", dam.gone);
            entry.putInt("river", dam.river);
            entry.putLongArray("held", dam.held.toLongArray());
            entry.putDouble("kept", dam.kept);
            entry.putInt("area", dam.area);
            entry.putDouble("silt", dam.silt);
            entry.putDouble("hungry", dam.hungry);
            entry.putLongArray("bed", dam.bed.toLongArray());
            list.add(entry);
        }
        return list;
    }

    void load(ListTag list) {
        for (Tag each : list) {
            CompoundTag entry = (CompoundTag) each;
            Dam dam = new Dam(BlockPos.of(entry.getLong("gate")), Direction.from2DDataValue(entry.getInt("facing")));
            dam.reach = entry.getLong("reach");
            dam.volume = entry.getDouble("volume");
            dam.open = entry.getBoolean("open");
            dam.gone = entry.getBoolean("gone");
            dam.river = entry.getInt("river");
            dam.kept = entry.getDouble("kept");
            dam.area = entry.getInt("area");
            dam.silt = entry.getDouble("silt");
            dam.hungry = entry.getDouble("hungry");
            dam.bed.addAll(LongArrayList.wrap(entry.getLongArray("bed")));
            dam.held.addAll(LongArrayList.wrap(entry.getLongArray("held")));
            dam.index.addAll(dam.held);
            dams.add(dam);
        }
    }
}
