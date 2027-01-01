package com.trtr.water;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.process.WaterLedger;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 一个维度的水账，随世界存盘：河里流着什么、谁在取水、死水池欠着几毫桶、哪里有泉。读写走 {@link Waters}。 */
final class WaterData extends SavedData {
    private static final String NAME = "trtr_water";

    /**
     * 一格（区块）里的死水。水是整格整格的方块，取和放却是一毫桶一毫桶的：不够一格的零头记在这里，攒够一格才动方块。
     * 取水的零头和放水的零头分开记：同一个区块里上面一只池、下面一只池，混成一个数就抵消了。
     */
    static final class Pond {
        /** 已经取走、还没从方块上扣掉的，mB，不到一格。 */
        double debt;
        /** 已经放进来、还没变成方块的，mB，不到一格。 */
        double credit;
        /** 泉水、地下水每秒补进来多少，mB。 */
        double inflow;
        /** 满着的池子里这几秒流来、还没流走的水，mB。 */
        double spill;
        /** 被取走、该由来水补回去的格数。 */
        int missing;
        /** 往哪里补。 */
        BlockPos anchor = BlockPos.ZERO;
        long at;

        boolean idle() {
            return debt < 1e-6 && credit < 1e-6 && missing == 0;
        }
    }

    final Rivers rivers;
    final WaterLedger ledger;
    final Long2ObjectOpenHashMap<Pond> ponds = new Long2ObjectOpenHashMap<>();
    /** 登记过的泉眼：位置 → 每秒多少毫桶。 */
    final Long2DoubleOpenHashMap springs = new Long2DoubleOpenHashMap();
    /** 这阵子下了多少雨，0～1：下着就涨，停了慢慢落。 */
    double wetness = 0.16;

    private WaterData(ServerLevel level) {
        rivers = new Rivers(level);
        ledger = new WaterLedger(rivers);
    }

    static WaterData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(() -> new WaterData(level), (tag, registries) -> load(level, tag)), NAME);
    }

    private static WaterData load(ServerLevel level, CompoundTag tag) {
        WaterData data = new WaterData(level);
        if (tag.contains("wetness")) data.wetness = tag.getDouble("wetness");
        for (Tag each : tag.getList("cells", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            WaterLedger.Cell cell = new WaterLedger.Cell();
            cell.dissolved = MixtureNbt.read(entry.getCompound("dissolved"));
            cell.solids = MixtureNbt.read(entry.getCompound("solids"));
            cell.nutrients = entry.getDouble("nutrients");
            cell.heat = entry.getDouble("heat");
            cell.depth = entry.getDouble("depth");
            cell.renewal = entry.getDouble("renewal");
            cell.passing = MixtureNbt.read(entry.getCompound("passing"));
            cell.silt = MixtureNbt.read(entry.getCompound("silt"));
            cell.passingNutrients = entry.getDouble("passing_nutrients");
            cell.passingHeat = entry.getDouble("passing_heat");
            cell.stamp = entry.getLong("stamp");
            data.ledger.restore(entry.getLong("cell"), cell);
        }
        for (Tag each : tag.getList("uses", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            data.ledger.restore(entry.getLong("who"), new WaterLedger.Use(entry.getLong("cell"), entry.getDouble("rate"), entry.getLong("at")));
        }
        for (Tag each : tag.getList("ponds", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            Pond pond = new Pond();
            pond.debt = entry.getDouble("debt");
            pond.credit = entry.getDouble("credit");
            pond.inflow = entry.getDouble("inflow");
            pond.missing = entry.getInt("missing");
            pond.anchor = BlockPos.of(entry.getLong("anchor"));
            pond.at = entry.getLong("at");
            data.ponds.put(entry.getLong("cell"), pond);
        }
        long[] springs = tag.getLongArray("springs");
        for (int i = 0; i < springs.length; i++) data.springs.put(springs[i], tag.getDouble("spring" + i));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putDouble("wetness", wetness);
        ListTag cells = new ListTag();
        // The stamps are of game time, so what is written here is settled by whoever reads it, however long that takes.
        ledger.cells().forEach((key, cell) -> {
            if (cell.blank()) return;
            CompoundTag entry = new CompoundTag();
            entry.putLong("cell", key);
            put(entry, "dissolved", cell.dissolved);
            put(entry, "solids", cell.solids);
            entry.putDouble("nutrients", cell.nutrients);
            entry.putDouble("heat", cell.heat);
            entry.putDouble("depth", cell.depth);
            entry.putDouble("renewal", cell.renewal);
            put(entry, "passing", cell.passing);
            put(entry, "silt", cell.silt);
            entry.putDouble("passing_nutrients", cell.passingNutrients);
            entry.putDouble("passing_heat", cell.passingHeat);
            entry.putLong("stamp", cell.stamp);
            cells.add(entry);
        });
        tag.put("cells", cells);
        ListTag uses = new ListTag();
        ledger.uses().forEach((who, use) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("who", who);
            entry.putLong("cell", use.cell());
            entry.putDouble("rate", use.rate());
            entry.putLong("at", use.at());
            uses.add(entry);
        });
        tag.put("uses", uses);
        ListTag standing = new ListTag();
        ponds.forEach((key, pond) -> {
            if (pond.idle()) return;
            CompoundTag entry = new CompoundTag();
            entry.putLong("cell", key);
            entry.putDouble("debt", pond.debt);
            entry.putDouble("credit", pond.credit);
            entry.putDouble("inflow", pond.inflow);
            entry.putInt("missing", pond.missing);
            entry.putLong("anchor", pond.anchor.asLong());
            entry.putLong("at", pond.at);
            standing.add(entry);
        });
        tag.put("ponds", standing);
        long[] sources = springs.keySet().toLongArray();
        tag.putLongArray("springs", sources);
        for (int i = 0; i < sources.length; i++) tag.putDouble("spring" + i, springs.get(sources[i]));
        return tag;
    }

    private static void put(CompoundTag entry, String name, Mixture mixture) {
        if (!mixture.isEmpty()) entry.put(name, MixtureNbt.write(mixture.atTemperature(Heat.AMBIENT_K)));
    }
}
