package com.trtr.geology;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 随存档保存的地质数据：只有校正步骤的结果。其余一切都能由种子重算。 */
public final class GeologyData extends SavedData {
    /** 校正步骤指定的矿床：类型、种子和锚点。 */
    public record Forced(String type, long seed, int x, int surfaceY, int z) {}

    private static final Factory<GeologyData> FACTORY = new Factory<>(GeologyData::new, GeologyData::load);

    final List<Forced> forced = new ArrayList<>();
    boolean corrected;
    BlockPos outcrop;
    BlockPos clay;
    BlockPos nearClay;
    BlockPos bogIron;
    BlockPos limestone;
    BlockPos tin;
    BlockPos coal;

    public static GeologyData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "trtr_geology");
    }

    /** 出生点校正是否已经做过。 */
    public boolean corrected() {
        return corrected;
    }

    /** 保证存在的孔雀石露头（天然的或补放的）；没做过校正时为 null。 */
    public BlockPos outcrop() {
        return outcrop;
    }

    /** 保证存在的带黏土的水边。 */
    public BlockPos clay() {
        return clay;
    }

    /** 出生点 150 格内的水下黏土（可能与 {@link #clay} 是同一处）。 */
    public BlockPos nearClay() {
        return nearClay;
    }

    /** 出生点 150 格内的沼铁矿（天然的或补放的）。 */
    public BlockPos bogIron() {
        return bogIron;
    }

    /** 出生点 500 格内靠近地表的石灰岩（岩性省里的或补放的露头）。 */
    public BlockPos limestone() {
        return limestone;
    }

    /** 出生点 1500 格内的锡矿脉（砂锡的源头）。 */
    public BlockPos tin() {
        return tin;
    }

    /** 出生点 1500 格内的烟煤田（煤层下是耐火黏土）。 */
    public BlockPos coal() {
        return coal;
    }

    public void addForced(Forced entry) {
        forced.add(entry);
        setDirty();
    }

    public List<Forced> forced() {
        return List.copyOf(forced);
    }

    /** 挖掉的沼铁结壳：位置 → 长回来的游戏刻（{@link BogIronRegrowth}）。按挖的先后，最多记 {@link #MAX_REGROWTH} 处。 */
    final java.util.LinkedHashMap<Long, Long> regrowth = new java.util.LinkedHashMap<>();
    public static final int MAX_REGROWTH = 4096;

    void addRegrowth(BlockPos pos, long dueTick) {
        regrowth.remove(pos.asLong());
        regrowth.put(pos.asLong(), dueTick);
        while (regrowth.size() > MAX_REGROWTH) regrowth.remove(regrowth.keySet().iterator().next());
        setDirty();
    }

    public java.util.Map<Long, Long> regrowth() {
        return java.util.Collections.unmodifiableMap(regrowth);
    }

    public static GeologyData load(CompoundTag tag, HolderLookup.Provider registries) {
        GeologyData data = new GeologyData();
        data.corrected = tag.getBoolean("corrected");
        data.outcrop = NbtUtils.readBlockPos(tag, "outcrop").orElse(null);
        data.clay = NbtUtils.readBlockPos(tag, "clay").orElse(null);
        data.nearClay = NbtUtils.readBlockPos(tag, "near_clay").orElse(null);
        data.bogIron = NbtUtils.readBlockPos(tag, "bog_iron").orElse(null);
        data.limestone = NbtUtils.readBlockPos(tag, "limestone").orElse(null);
        data.tin = NbtUtils.readBlockPos(tag, "tin").orElse(null);
        data.coal = NbtUtils.readBlockPos(tag, "coal").orElse(null);
        for (Tag element : tag.getList("forced", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            data.forced.add(new Forced(entry.getString("type"), entry.getLong("seed"), entry.getInt("x"),
                    entry.getInt("surface_y"), entry.getInt("z")));
        }
        long[] regrowth = tag.getLongArray("bog_regrowth");
        for (int index = 0; index + 1 < regrowth.length; index += 2) {
            data.regrowth.put(regrowth[index], regrowth[index + 1]);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putBoolean("corrected", corrected);
        if (outcrop != null) tag.put("outcrop", NbtUtils.writeBlockPos(outcrop));
        if (clay != null) tag.put("clay", NbtUtils.writeBlockPos(clay));
        if (nearClay != null) tag.put("near_clay", NbtUtils.writeBlockPos(nearClay));
        if (bogIron != null) tag.put("bog_iron", NbtUtils.writeBlockPos(bogIron));
        if (limestone != null) tag.put("limestone", NbtUtils.writeBlockPos(limestone));
        if (tin != null) tag.put("tin", NbtUtils.writeBlockPos(tin));
        if (coal != null) tag.put("coal", NbtUtils.writeBlockPos(coal));
        ListTag list = new ListTag();
        for (Forced entry : forced) {
            CompoundTag element = new CompoundTag();
            element.putString("type", entry.type());
            element.putLong("seed", entry.seed());
            element.putInt("x", entry.x());
            element.putInt("surface_y", entry.surfaceY());
            element.putInt("z", entry.z());
            list.add(element);
        }
        tag.put("forced", list);
        if (!regrowth.isEmpty()) {
            long[] pairs = new long[regrowth.size() * 2];
            int index = 0;
            for (var entry : regrowth.entrySet()) {
                pairs[index++] = entry.getKey();
                pairs[index++] = entry.getValue();
            }
            tag.putLongArray("bog_regrowth", pairs);
        }
        return tag;
    }
}
