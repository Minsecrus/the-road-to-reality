package com.trtr.water;

import java.util.ArrayList;
import java.util.List;

import com.trtr.process.Drainage;
import com.trtr.process.Floods;
import com.trtr.process.Sediment;
import com.trtr.process.Tides;
import com.trtr.process.WaterLedger;
import com.trtr.process.WaterScale;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 漫岸的水（docs/058 洪水）：河水比岸高的时候，真的往低处铺；水退了收回来。哪一段河涨到哪里由流量定，见 {@link Floods#stage}，
 * 海边由潮和风暴定。水一格一格往外走，碰到挡水的就停，所以堤是什么砌的都行，矮一格、缺一口就进来。
 *
 * <p>铺在地上的水是从河里分出来的，河账上照扣，下游就少涨一点；退下去又还给河。没有人在场的地方不铺。
 */
final class FloodPlain {
    /** 离玩家这么多个区块以内才铺水。 */
    private static final int AROUND = 10;
    /** 一秒分成这么多份做，每刻一份。 */
    private static final int PARTS = 20;
    /** 一刻最多放、收这么多格。 */
    private static final int MOVES_AT_ONCE = 256;
    /** 岸那边比水面低这么多格以内的洼地，水会把它填满；再深的是坑是井，水只是挂下去。 */
    private static final int HOLLOW = 3;
    /** 光秃的土堤、沙堤漫了顶，每格每秒有这么大的机会被冲掉：不护面的土堤漫顶，现实里几个小时就垮。长了草的、砌了石头的不怕。 */
    private static final double WASHED_OUT = 1 / 90.0;
    /** 洼地里退不掉的水每秒渗掉几成。 */
    private static final double SOAKS = 1 / 120.0;
    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** 一个区块里铺着的水，和它是从哪一段河来的。 */
    static final class Sheet {
        long reach;
        boolean sea;
        final LongOpenHashSet held = new LongOpenHashSet();
        long since;
        int deepest;
    }

    final Long2ObjectOpenHashMap<Sheet> sheets = new Long2ObjectOpenHashMap<>();
    /** 这一秒里各段河分出去（负数是收回来）多少格。 */
    private final Long2DoubleOpenHashMap parted = new Long2DoubleOpenHashMap();
    private int moves;

    boolean holds(BlockPos pos) {
        Sheet sheet = sheets.isEmpty() ? null : sheets.get(ChunkPos.asLong(pos));
        return sheet != null && sheet.held.contains(pos.asLong());
    }

    Sheet at(BlockPos pos) {
        return sheets.get(ChunkPos.asLong(pos));
    }

    /** 挨着漫岸的水的空格：原版的续水规则不许从这里长，不然水退了它还在。 */
    boolean beside(BlockPos pos) {
        if (sheets.isEmpty()) return false;
        for (Direction side : Direction.Plane.HORIZONTAL) if (holds(pos.relative(side))) return true;
        return false;
    }

    // ---- 每刻做一份

    void tick(ServerLevel level, WaterData data) {
        long now = level.getGameTime();
        int part = (int) Math.floorMod(now, (long) PARTS);
        if (part == 0) settleBooks(data, now);
        moves = MOVES_AT_ONCE;
        LongOpenHashSet done = new LongOpenHashSet();
        for (ServerPlayer player : level.players()) {
            ChunkPos at = player.chunkPosition();
            for (int dx = -AROUND; dx <= AROUND; dx++) for (int dz = -AROUND; dz <= AROUND; dz++) visit(level, data, ChunkPos.asLong(at.x + dx, at.z + dz), part, done);
        }
        for (long chunk : sheets.keySet().toLongArray()) visit(level, data, chunk, part, done);
    }

    /** 这一刻还许放、收这么多格（测试直接一秒一秒地走时用）。 */
    void allow(int blocks) {
        moves = blocks;
    }

    private void visit(ServerLevel level, WaterData data, long chunk, int part, LongOpenHashSet done) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        if (Math.floorMod(x * 7 + z * 3, PARTS) != part || !done.add(chunk) || level.getChunkSource().getChunkNow(x, z) == null) return;
        step(level, data, chunk);
    }

    /** 一个区块的一秒。 */
    void step(ServerLevel level, WaterData data, long chunk) {
        Sheet sheet = sheets.get(chunk);
        long reach = own(data, chunk);
        if (reach == WaterLedger.NOWHERE && sheet != null) reach = sheet.reach;
        if (reach == WaterLedger.NOWHERE) return;
        boolean sea = data.rivers.ground(reach) == Drainage.Ground.SEA;
        int bank = data.rivers.sheet(reach, level), layers = WaterModule.floods(level) ? Floods.layers(stage(level, data, reach)) : 0;
        List<BlockPos> risen = new ArrayList<>();
        if (layers > 0) spread(level, data, chunk, reach, sea, bank, layers, risen);
        Standing.lift(level, risen);
        sheet = sheets.get(chunk);
        if (sheet != null) recede(level, chunk, sheet, bank + (sheet.reach == reach ? layers : Floods.layers(stage(level, data, sheet.reach))), bank);
    }

    /** 这个区块里的河、海是哪一段；没有返回 {@link WaterLedger#NOWHERE}。 */
    private static long own(WaterData data, long chunk) {
        int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
        if (!data.rivers.survey(x, z) || !data.rivers.maybeNear(x, z)) return WaterLedger.NOWHERE;
        long reach = data.rivers.reach(chunk);
        return data.rivers.ground(reach) == Drainage.Ground.LAND ? WaterLedger.NOWHERE : reach;
    }

    /** 那一段的水面比岸高几格，负数是还差几格。 */
    static double stage(ServerLevel level, WaterData data, long reach) {
        if (data.rivers.ground(reach) == Drainage.Ground.SEA) return Tides.level(level.getDayTime()) + Tides.surge(data.rivers.storm.wet(0)) - Tides.SHORE;
        double mean = data.rivers.meanMb(reach);
        return mean <= 0 ? -1 : Floods.stage(data.ledger.flow(reach, WaterLedger.NOWHERE, level.getGameTime()) / mean);
    }

    private void spread(ServerLevel level, WaterData data, long chunk, long reach, boolean sea, int bank, int layers, List<BlockPos> risen) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        RandomSource random = level.random;
        for (int i = 0; i < 256; i++) {
            pos.set(ChunkPos.getX(chunk) * 16 + (i & 15), bank, ChunkPos.getZ(chunk) * 16 + (i >> 4));
            for (int y = bank; y <= bank + layers && moves > 0; y++) {
                pos.setY(y);
                if (!level.getFluidState(pos).isSource() || !Standing.isWater(level, pos)) continue;
                BlockPos above = pos.above();
                boolean up = y < bank + layers && fillable(level, above);
                if (y == bank && up && Standing.living(level, data, pos) == null) up = false; // a pond that happens to stand as high
                if (up) place(level, above, reach, sea, y + 1 - bank, risen);
                if (y == bank || !holds(pos)) continue;
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    BlockPos beside = pos.relative(side);
                    if (!level.isLoaded(beside) || !fillable(level, beside)) continue;
                    BlockPos floor = beside;
                    int down = 0;
                    while (down <= HOLLOW && fillable(level, floor.below())) {
                        floor = floor.below();
                        down++;
                    }
                    if (down > 0 && random.nextDouble() < WASHED_OUT && washes(level.getBlockState(pos.below())) && !level.getBlockState(pos.below(2)).isAir()) {
                        level.destroyBlock(pos.below(), false); // over the crest and down the far side: bare earth goes with it
                    }
                    if (down <= HOLLOW) place(level, floor, reach, sea, y - bank, risen);
                }
            }
        }
    }

    private static boolean fillable(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && Standing.canFill(level.getBlockState(pos));
    }

    private void place(ServerLevel level, BlockPos pos, long reach, boolean sea, int depth, List<BlockPos> risen) {
        level.setBlock(pos, Blocks.WATER.defaultBlockState(), QUIETLY);
        Sheet sheet = sheets.get(ChunkPos.asLong(pos));
        boolean fresh = sheet == null;
        if (fresh) {
            sheet = new Sheet();
            sheet.since = level.getGameTime();
            sheets.put(ChunkPos.asLong(pos), sheet);
        }
        sheet.reach = reach;
        sheet.sea = sea;
        sheet.deepest = Math.max(sheet.deepest, depth);
        sheet.held.add(pos.asLong());
        if (!sea) parted.addTo(reach, 1);
        risen.add(pos.immutable());
        moves--;
        if (fresh) Waters.tellFlood(level, new ChunkPos(pos), true, depth, 0);
    }

    /** 裸土、沙、砾石冲得掉；草皮、石头冲不掉。 */
    private static boolean washes(BlockState state) {
        return state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.DIRT) || state.is(Blocks.COARSE_DIRT) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH)
                || state.is(Blocks.MUD) || state.is(Blocks.CLAY) || state.is(WaterModule.RIVER_SILT.get());
    }

    /** 水退到 top 那一层；岸以下的洼地里剩的慢慢渗掉。 */
    private void recede(ServerLevel level, long chunk, Sheet sheet, int top, int bank) {
        LongArrayList over = new LongArrayList();
        int soaking = top > bank ? 0 : (int) Math.ceil(sheet.held.size() * SOAKS);
        for (var each = sheet.held.iterator(); each.hasNext();) {
            long key = each.nextLong();
            int y = BlockPos.getY(key);
            if (y > top || y <= bank && soaking-- > 0) over.add(key);
        }
        // The front of it draws back unevenly, highest first.
        over.sort((a, b) -> Integer.compare(BlockPos.getY(b), BlockPos.getY(a)));
        int most = Math.min(moves, 8 + over.size() / 8);
        for (int i = 0; i < over.size() && i < most; i++) {
            long key = over.getLong(i);
            BlockPos pos = BlockPos.of(key);
            sheet.held.remove(key);
            moves--;
            if (!sheet.sea) parted.addTo(sheet.reach, -1);
            BlockState state = level.getBlockState(pos);
            if (!state.is(Blocks.WATER) && !state.is(Blocks.ICE)) continue; // somebody built here
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            leave(level, pos.below(), sheet.sea);
        }
        if (sheet.held.isEmpty()) {
            sheets.remove(chunk);
            Waters.tellFlood(level, new ChunkPos(chunk), false, sheet.deepest, (level.getGameTime() - sheet.since) / 20);
        }
    }

    /** 渗进一格地里的海水，升。 */
    private static final double SALTED_LITRES = 30;

    /** 水退了，田里留下东西：河水留一层泥，肥田；海水留下盐，要好好洗。 */
    private static void leave(ServerLevel level, BlockPos ground, boolean sea) {
        if (!level.getBlockState(ground).is(Blocks.FARMLAND)) return;
        if (!sea) {
            com.trtr.life.Soils.fertilize(level, ground, new ItemStack(com.trtr.life.LifeModule.RIVER_MUD.get(), Sediment.FLOOD_MUD));
            return;
        }
        var water = com.trtr.process.SoilRules.dose(com.trtr.process.Brines.seaWater(WaterScale.BLOCK_MB).solutes());
        com.trtr.life.Soils.add(level, ground, new com.trtr.process.SoilRules.Dose(com.trtr.process.Nutrients.NONE, 0, 0, water.salt() * SALTED_LITRES));
    }

    /** 河分到岸上的水，下游就少这么多；退回来就多。 */
    private void settleBooks(WaterData data, long now) {
        parted.forEach((reach, blocks) -> data.ledger.use(KEY ^ reach, reach, blocks * WaterScale.BLOCK_MB, now));
        parted.keySet().removeIf(reach -> Math.abs(parted.get((long) reach)) < 0.5);
        parted.replaceAll((reach, blocks) -> 0.0);
    }

    private static final long KEY = 1L << 61;

    // ---- 存盘

    ListTag save() {
        ListTag list = new ListTag();
        sheets.forEach((chunk, sheet) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("chunk", chunk);
            entry.putLong("reach", sheet.reach);
            entry.putBoolean("sea", sheet.sea);
            entry.putLong("since", sheet.since);
            entry.putInt("deepest", sheet.deepest);
            entry.putLongArray("held", sheet.held.toLongArray());
            list.add(entry);
        });
        return list;
    }

    void load(ListTag list) {
        for (Tag each : list) {
            CompoundTag entry = (CompoundTag) each;
            Sheet sheet = new Sheet();
            sheet.reach = entry.getLong("reach");
            sheet.sea = entry.getBoolean("sea");
            sheet.since = entry.getLong("since");
            sheet.deepest = entry.getInt("deepest");
            for (long key : entry.getLongArray("held")) sheet.held.add(key);
            sheets.put(entry.getLong("chunk"), sheet);
        }
    }
}
