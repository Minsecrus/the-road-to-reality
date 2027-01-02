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
     * 一潭死水的账。水是整格整格的方块，取和放却是一毫桶一毫桶的：不够一格的零头记在这里，攒够一格才动方块。
     * 水里溶着什么、多热，记在 {@link #pools} 的同一个 key 下。
     */
    static final class Pond {
        /** 谁这一秒先说好要用多少。 */
        record Claim(double amount, long at) {}

        /** 水里的一格，认这潭水用。 */
        long key;
        /** 已经取走、还没从方块上扣掉的，mB，不到一格。 */
        double debt;
        /** 已经放进来、还不够再添一格的，mB。水面涨了几层、从哪个口子放进来的，都在这一处。 */
        double extra;
        /** 来水攒着要补回去的，mB。 */
        double stored;
        /** 泉水、地下水每秒补进来多少，mB。 */
        double inflow;
        /** 其中泉眼的那一份，mB/秒；别的来自地下水。 */
        double springs;
        /** 水面每比地下水面低一米，每秒渗进来多少，mB。 */
        double yield;
        /** 满着的池子里这几秒流来、还没流走的水，mB。 */
        double spill;
        /** 被取走、该由来水补回去的格数。 */
        int missing;
        /** 往哪里补。 */
        BlockPos anchor = BlockPos.ZERO;
        long at;
        final Long2ObjectOpenHashMap<Claim> claims = new Long2ObjectOpenHashMap<>();

        /** 来水里地下水占几成。 */
        double seeping() {
            return inflow <= 0 ? 0 : Math.max(0, 1 - springs / inflow);
        }

        boolean idle() {
            return debt < 1e-6 && extra < 1e-6 && stored < 1e-6 && missing == 0;
        }
    }

    /** 死水各是各的：没有下游，也不在陆地上流。 */
    private static final WaterLedger.Network APART = new WaterLedger.Network() {
        @Override
        public long next(long cell) {
            return WaterLedger.NOWHERE;
        }

        @Override
        public com.trtr.process.Drainage.Ground ground(long cell) {
            return com.trtr.process.Drainage.Ground.LAND;
        }

        @Override
        public double naturalMb(long cell) {
            return 0;
        }
    };

    final Rivers rivers;
    final WaterLedger ledger;
    final Groundwater ground;
    final Dams dams = new Dams();
    /** 每一潭死水里溶着什么，按 {@link Pond#key} 记。 */
    final WaterLedger pools = new WaterLedger(APART);
    final Long2ObjectOpenHashMap<Pond> ponds = new Long2ObjectOpenHashMap<>();
    /** 往各处放的水，不够一格的零头：落水的那一格 → mB。 */
    final Long2DoubleOpenHashMap poured = new Long2DoubleOpenHashMap();
    /** 登记过的泉眼：位置 → 每秒多少毫桶。 */
    final Long2DoubleOpenHashMap springs = new Long2DoubleOpenHashMap();
    final FloodPlain floods = new FloodPlain();
    /** 闸口下面冲出来的急流：挨着闸口的那一格 → 多急、多大。 */
    final Long2ObjectOpenHashMap<Race> races = new Long2ObjectOpenHashMap<>();

    /** speed m/s；flow mB/秒；到 until 那一刻为止没有再报，就是闸关了。 */
    record Race(double speed, double flow, long until) {}

    /** cell 那段河在 pos 一带天然带着什么。 */
    com.trtr.process.WaterQuality.Raw silt(long cell, BlockPos pos) {
        return com.trtr.process.WaterQuality.river(rivers.wet(cell, false), rivers.wet(cell, true), ground.limestone(pos));
    }

    private WaterData(ServerLevel level) {
        rivers = new Rivers(level);
        ledger = new WaterLedger(rivers);
        ground = new Groundwater(level, rivers);
    }

    static WaterData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(() -> new WaterData(level), (tag, registries) -> load(level, tag)), NAME);
    }

    static WaterData load(ServerLevel level, CompoundTag tag) {
        WaterData data = new WaterData(level);
        ListTag storm = tag.getList("storm", Tag.TAG_DOUBLE);
        if (!storm.isEmpty()) data.rivers.storm.restore(java.util.stream.IntStream.range(0, storm.size()).mapToDouble(storm::getDouble).toArray());
        else if (tag.contains("wetness")) data.rivers.storm.restore(tag.getDouble("wetness")); // from when it rained everywhere at once
        data.floods.load(tag.getList("floods", Tag.TAG_COMPOUND));
        readCells(tag.getList("cells", Tag.TAG_COMPOUND), data.ledger);
        readCells(tag.getList("pools", Tag.TAG_COMPOUND), data.pools);
        for (Tag each : tag.getList("uses", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            data.ledger.restore(entry.getLong("who"), new WaterLedger.Use(entry.getLong("cell"), entry.getDouble("rate"), entry.getLong("at"),
                    entry.contains("lasts") ? entry.getInt("lasts") : 50));
        }
        for (Tag each : tag.getList("ponds", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            Pond pond = new Pond();
            pond.key = entry.getLong("key");
            pond.debt = entry.getDouble("debt");
            pond.extra = entry.getDouble("extra");
            pond.stored = entry.getDouble("stored");
            pond.inflow = entry.getDouble("inflow");
            pond.springs = entry.contains("springs") ? entry.getDouble("springs") : pond.inflow;
            pond.yield = entry.getDouble("yield");
            pond.missing = entry.getInt("missing");
            pond.anchor = BlockPos.of(entry.getLong("anchor"));
            pond.at = entry.getLong("at");
            data.ponds.put(pond.key, pond);
        }
        data.dams.load(tag.getList("dams", Tag.TAG_COMPOUND));
        long[] outlets = tag.getLongArray("poured");
        for (int i = 0; i < outlets.length; i++) data.poured.put(outlets[i], tag.getDouble("poured" + i));
        long[] lowered = tag.getLongArray("lowered");
        for (int i = 0; i < lowered.length; i++) data.ground.aquifer.restore(lowered[i], tag.getDouble("lowered" + i));
        long[] springs = tag.getLongArray("springs");
        for (int i = 0; i < springs.length; i++) data.springs.put(springs[i], tag.getDouble("spring" + i));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag storm = new ListTag();
        for (double wet : rivers.storm.saved()) storm.add(net.minecraft.nbt.DoubleTag.valueOf(wet));
        tag.put("storm", storm);
        tag.put("floods", floods.save());
        tag.put("cells", writeCells(ledger));
        tag.put("pools", writeCells(pools));
        ListTag uses = new ListTag();
        ledger.uses().forEach((who, use) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("who", who);
            entry.putLong("cell", use.cell());
            entry.putDouble("rate", use.rate());
            entry.putLong("at", use.at());
            entry.putInt("lasts", use.lasts());
            uses.add(entry);
        });
        tag.put("uses", uses);
        ListTag standing = new ListTag();
        ponds.forEach((key, pond) -> {
            if (pond.idle() && !pools.cells().containsKey((long) key)) return;
            CompoundTag entry = new CompoundTag();
            entry.putLong("key", key);
            entry.putDouble("debt", pond.debt);
            entry.putDouble("extra", pond.extra);
            entry.putDouble("stored", pond.stored);
            entry.putDouble("inflow", pond.inflow);
            entry.putDouble("springs", pond.springs);
            entry.putDouble("yield", pond.yield);
            entry.putInt("missing", pond.missing);
            entry.putLong("anchor", pond.anchor.asLong());
            entry.putLong("at", pond.at);
            standing.add(entry);
        });
        tag.put("ponds", standing);
        tag.put("dams", dams.save());
        long[] outlets = poured.keySet().toLongArray();
        tag.putLongArray("poured", outlets);
        for (int i = 0; i < outlets.length; i++) tag.putDouble("poured" + i, poured.get(outlets[i]));
        var cones = java.util.List.copyOf(ground.aquifer.saved().entrySet());
        tag.putLongArray("lowered", cones.stream().mapToLong(java.util.Map.Entry::getKey).toArray());
        for (int i = 0; i < cones.size(); i++) tag.putDouble("lowered" + i, cones.get(i).getValue());
        long[] sources = springs.keySet().toLongArray();
        tag.putLongArray("springs", sources);
        for (int i = 0; i < sources.length; i++) tag.putDouble("spring" + i, springs.get(sources[i]));
        return tag;
    }

    // The stamps are of game time, so what is written here is settled by whoever reads it, however long that takes.

    private static ListTag writeCells(WaterLedger ledger) {
        ListTag cells = new ListTag();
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
            put(entry, "drawn", cell.drawn);
            put(entry, "drawn_silt", cell.drawnSilt);
            entry.putDouble("drawn_heat", cell.drawnHeat);
            entry.putLong("stamp", cell.stamp);
            cells.add(entry);
        });
        return cells;
    }

    private static void readCells(ListTag cells, WaterLedger ledger) {
        for (Tag each : cells) {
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
            cell.drawn = MixtureNbt.read(entry.getCompound("drawn"));
            cell.drawnSilt = MixtureNbt.read(entry.getCompound("drawn_silt"));
            cell.drawnHeat = entry.getDouble("drawn_heat");
            cell.stamp = entry.getLong("stamp");
            ledger.restore(entry.getLong("cell"), cell);
        }
    }

    private static void put(CompoundTag entry, String name, Mixture mixture) {
        if (!mixture.isEmpty()) entry.put(name, MixtureNbt.write(mixture.atTemperature(Heat.AMBIENT_K)));
    }
}
