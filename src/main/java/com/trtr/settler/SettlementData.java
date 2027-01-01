package com.trtr.settler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/**
 * 聚落的存档，每个维度一份（数据存储 {@code trtr_settlements}）。
 * 同一份里还记着每个玩家亲手做成过哪些工序（"带徒弟"的依据，见 {@link Mastery}），
 * 以及正在录的配料单和正在照单重放的设备（{@link ChargeSheets}）：存盘重开接着来。
 */
public final class SettlementData extends SavedData {
    public static final String NAME = "trtr_settlements";
    public static final Factory<SettlementData> FACTORY = new Factory<>(SettlementData::new, SettlementData::load);

    private final List<Settlement> settlements = new ArrayList<>();
    private final Map<UUID, Set<String>> mastered = new HashMap<>();
    /** 设备 → 正在录它的那张配料单；设备 → 正在照单干它的工人。由 {@link ChargeSheets} 读写。 */
    final Map<BlockPos, ChargeSheets.Recording> recordings = new HashMap<>();
    final Map<BlockPos, ChargeSheets.Replay> replays = new HashMap<>();
    /** 世界里的邻镇，不归哪个聚落。 */
    private final List<Town> towns = new ArrayList<>();
    private int nextId = 1;

    public static SettlementData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public List<Settlement> all() {
        return Collections.unmodifiableList(settlements);
    }

    public List<Town> towns() {
        return Collections.unmodifiableList(towns);
    }

    /** 在 pos 添一座邻镇，goods 是它的出产，主业在前。 */
    public Town addTown(BlockPos pos, List<String> goods) {
        Town town = new Town(towns.stream().mapToInt(Town::id).max().orElse(0) + 1, pos, goods);
        towns.add(town);
        setDirty();
        return town;
    }

    public void removeTown(Town town) {
        if (towns.remove(town)) setDirty();
    }

    /** 以某个篝火为中心建立聚落。 */
    public Settlement create(BlockPos center, UUID owner, long day) {
        Settlement settlement = new Settlement(nextId++, center, owner, day);
        settlement.onDirty(this::setDirty);
        settlements.add(settlement);
        setDirty();
        return settlement;
    }

    public void remove(Settlement settlement) {
        if (settlements.remove(settlement)) setDirty();
    }

    @Nullable
    public Settlement byId(int id) {
        for (Settlement settlement : settlements) {
            if (settlement.id() == id) return settlement;
        }
        return null;
    }

    /** 范围覆盖这个位置的聚落里中心最近的一个。 */
    @Nullable
    public Settlement at(BlockPos pos) {
        Settlement best = null;
        for (Settlement settlement : settlements) {
            if (settlement.contains(pos)
                    && (best == null || settlement.center().distSqr(pos) < best.center().distSqr(pos))) {
                best = settlement;
            }
        }
        return best;
    }

    /** 中心在 range 格以内的最近聚落（不管它自己的范围多大）。 */
    @Nullable
    public Settlement nearest(BlockPos pos, int range) {
        Settlement best = null;
        double limit = (double) range * range;
        for (Settlement settlement : settlements) {
            double distance = settlement.center().distSqr(pos);
            if (distance <= limit && (best == null || distance < best.center().distSqr(pos))) {
                best = settlement;
            }
        }
        return best;
    }

    /** 这个玩家管得了的聚落里，中心离 pos 最近的一个，不论多远；他一个也管不了返回 null。 */
    @Nullable
    public Settlement nearestManaged(BlockPos pos, Player player) {
        return settlements.stream().filter(settlement -> settlement.canManage(player))
                .min(Comparator.comparingDouble(settlement -> settlement.center().distSqr(pos))).orElse(null);
    }

    /** 这面仓库旗记在哪个聚落名下；没有返回 null。 */
    @Nullable
    public Settlement ofStorage(BlockPos flag) {
        for (Settlement settlement : settlements) if (settlement.storageFlags().contains(flag)) return settlement;
        return null;
    }

    /** 把这面仓库旗记到一个聚落名下，别的聚落就不再算它：一只箱子不能两家都当自己的。 */
    void claimStorage(BlockPos flag, Settlement owner) {
        for (Settlement settlement : settlements) if (settlement != owner) settlement.removeStorage(flag);
        owner.addStorage(flag);
    }

    @Nullable
    public Settlement ofResident(UUID settler) {
        for (Settlement settlement : settlements) {
            if (settlement.residents().contains(settler)) return settlement;
        }
        return null;
    }

    boolean hasMastered(UUID player, String process) {
        return mastered.getOrDefault(player, Set.of()).contains(process);
    }

    boolean master(UUID player, String process) {
        boolean added = mastered.computeIfAbsent(player, key -> new HashSet<>()).add(process);
        if (added) setDirty();
        return added;
    }

    public static SettlementData load(CompoundTag tag, HolderLookup.Provider registries) {
        SettlementData data = new SettlementData();
        for (Tag town : tag.getList("towns", Tag.TAG_COMPOUND)) data.towns.add(Town.load((CompoundTag) town, registries));
        ListTag list = tag.getList("settlements", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            Settlement settlement = Settlement.load(list.getCompound(i), registries, data.towns);
            settlement.onDirty(data::setDirty);
            data.settlements.add(settlement);
            data.nextId = Math.max(data.nextId, settlement.id() + 1);
        }
        CompoundTag players = tag.getCompound("mastered");
        for (String key : players.getAllKeys()) {
            Set<String> done = new HashSet<>();
            for (Tag entry : players.getList(key, Tag.TAG_STRING)) {
                done.add(entry.getAsString());
            }
            try {
                data.mastered.put(UUID.fromString(key), done);
            } catch (IllegalArgumentException ignored) {
                // Not a UUID: written by something else, skip.
            }
        }
        ChargeSheets.load(tag, data);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        settlements.forEach(settlement -> list.add(settlement.save(registries)));
        tag.put("settlements", list);
        ListTag places = new ListTag();
        towns.forEach(town -> places.add(town.save(registries)));
        tag.put("towns", places);
        CompoundTag players = new CompoundTag();
        mastered.forEach((player, done) -> {
            ListTag entries = new ListTag();
            done.stream().sorted().forEach(process -> entries.add(StringTag.valueOf(process)));
            players.put(player.toString(), entries);
        });
        tag.put("mastered", players);
        ChargeSheets.save(tag, this);
        return tag;
    }
}
