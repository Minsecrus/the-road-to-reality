package com.trtr.mineworks;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.trtr.water.Waters;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 井巷模块存进世界的东西：会渗水的坑道、点着的火把的时间戳。 */
public final class MineData extends SavedData {
    private static final String NAME = "trtr_mineworks";

    /** 采空的一格：四周的岩面每米水位差透过来多少水（还没看过是 NaN），现在淹着没有。 */
    static final class Cell {
        float faces = Float.NaN;
        boolean wet;
    }

    /**
     * 一座矿、一口井：挨着挖开的那些格子，共一潭水。没人在的时候照样渗：岩面记得住，抽水的快慢按走开前那一阵的算。
     */
    static final class Mine implements Waters.Seep {
        final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
        /** 渗出来还没聚成一格的水，mB。 */
        double waiting;
        /** 每秒渗进来多少，mB；{@link MineDrainage} 几秒算一次。 */
        double rate;
        /** 在场的时候泵每秒取走多少，一分钟的平均，mB。 */
        double pumped;
        /** 涨到头也只会自己流走：有平硐，或者全在出口以上。 */
        boolean drained;
        /** 最低的一格，水往那里聚。 */
        BlockPos lowest = BlockPos.ZERO;
        /** 这一秒被取走的。 */
        double taken;
        long checkedAt = Long.MIN_VALUE / 2;
        long placedAt = Long.MIN_VALUE / 2;
        /** 各区块渗出来的份额：区块 → mB/秒。 */
        final java.util.Map<Long, Double> shares = new java.util.HashMap<>();

        @Override
        public double rate() {
            return rate;
        }

        @Override
        public double waiting() {
            return waiting;
        }

        @Override
        public void taken(double fromWaiting, double total) {
            waiting = Math.max(0, waiting - fromWaiting);
            taken += total;
            if (total > fromWaiting) checkedAt = Math.min(checkedAt, placedAt); // the water stands lower now
        }
    }

    private final Set<Mine> mines = new LinkedHashSet<>();
    private final Long2ObjectOpenHashMap<Mine> index = new Long2ObjectOpenHashMap<>();
    private final Long2LongOpenHashMap torches = new Long2LongOpenHashMap();

    public static MineData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(MineData::new, MineData::load), NAME);
    }

    Set<Mine> mines() {
        return mines;
    }

    /** pos 属于哪座矿；没挖过返回 null。 */
    Mine at(BlockPos pos) {
        return index.get(pos.asLong());
    }

    /** 新挖开的一格：挨着哪座矿就归哪座，把两座挖通了就并成一座。 */
    Mine dig(BlockPos pos) {
        Mine mine = index.get(pos.asLong());
        if (mine != null) return mine;
        for (Direction side : Direction.values()) {
            Mine beside = index.get(pos.relative(side).asLong());
            if (beside == null || beside == mine) continue;
            mine = mine == null ? beside : join(mine, beside);
        }
        if (mine == null) {
            mine = new Mine();
            mines.add(mine);
        }
        mine.cells.put(pos.asLong(), new Cell());
        index.put(pos.asLong(), mine);
        if (mine.cells.size() == 1 || pos.getY() < mine.lowest.getY()) mine.lowest = pos.immutable();
        mine.checkedAt = Long.MIN_VALUE / 2;
        setDirty();
        return mine;
    }

    private Mine join(Mine a, Mine b) {
        Mine large = a.cells.size() >= b.cells.size() ? a : b;
        Mine small = large == a ? b : a;
        large.cells.putAll(small.cells);
        for (long key : small.cells.keySet()) index.put(key, large);
        large.waiting += small.waiting;
        large.pumped += small.pumped;
        large.taken += small.taken;
        if (small.lowest.getY() < large.lowest.getY()) large.lowest = small.lowest;
        mines.remove(small);
        return large;
    }

    /** 填实了的一格。整座矿都填了就没有这座矿。 */
    void fill(Mine mine, long key) {
        mine.cells.remove(key);
        index.remove(key);
        if (mine.cells.isEmpty()) {
            mines.remove(mine);
        } else if (mine.lowest.asLong() == key) {
            mine.lowest = mine.cells.keySet().longStream().mapToObj(BlockPos::of).min(java.util.Comparator.comparingInt(BlockPos::getY)).orElseThrow();
        }
        setDirty();
    }

    /** 火把位置 → 点着的游戏刻。 */
    public Long2LongMap torches() {
        return torches;
    }

    static MineData load(CompoundTag tag, HolderLookup.Provider registries) {
        MineData data = new MineData();
        // Saves from before mines were told apart: one list of cells, the faces looked at again when somebody comes by.
        for (long pos : tag.getLongArray("workings")) data.dig(BlockPos.of(pos));
        for (Tag each : tag.getList("mines", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            Mine mine = new Mine();
            long[] cells = entry.getLongArray("cells");
            int[] faces = entry.getIntArray("faces");
            byte[] wet = entry.getByteArray("wet");
            for (int i = 0; i < cells.length; i++) {
                Cell cell = new Cell();
                cell.faces = Float.intBitsToFloat(faces[i]);
                cell.wet = wet[i] != 0;
                mine.cells.put(cells[i], cell);
                data.index.put(cells[i], mine);
            }
            mine.waiting = entry.getDouble("waiting");
            mine.pumped = entry.getDouble("pumped");
            mine.drained = entry.getBoolean("drained");
            mine.lowest = BlockPos.of(entry.getLong("lowest"));
            if (!mine.cells.isEmpty()) data.mines.add(mine);
        }
        long[] torchPos = tag.getLongArray("torch_pos");
        long[] torchLit = tag.getLongArray("torch_lit");
        for (int i = 0; i < Math.min(torchPos.length, torchLit.length); i++) data.torches.put(torchPos[i], torchLit[i]);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag saved = new ListTag();
        for (Mine mine : mines) {
            CompoundTag entry = new CompoundTag();
            List<java.util.Map.Entry<Long, Cell>> cells = new ArrayList<>(mine.cells.entrySet());
            entry.putLongArray("cells", cells.stream().mapToLong(java.util.Map.Entry::getKey).toArray());
            entry.putIntArray("faces", cells.stream().mapToInt(cell -> Float.floatToRawIntBits(cell.getValue().faces)).toArray());
            byte[] wet = new byte[cells.size()];
            for (int i = 0; i < wet.length; i++) wet[i] = (byte) (cells.get(i).getValue().wet ? 1 : 0);
            entry.putByteArray("wet", wet);
            entry.putDouble("waiting", mine.waiting);
            entry.putDouble("pumped", mine.pumped);
            entry.putBoolean("drained", mine.drained);
            entry.putLong("lowest", mine.lowest.asLong());
            saved.add(entry);
        }
        tag.put("mines", saved);
        tag.putLongArray("torch_pos", torches.keySet().toLongArray());
        long[] lit = new long[torches.size()];
        int index = 0;
        for (long key : torches.keySet()) lit[index++] = torches.get(key);
        tag.putLongArray("torch_lit", lit);
        return tag;
    }
}
