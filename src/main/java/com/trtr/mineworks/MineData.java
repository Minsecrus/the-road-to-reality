package com.trtr.mineworks;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 井巷模块存进世界的东西：会渗水的采空区格子、点着的火把的时间戳。 */
public final class MineData extends SavedData {
    private static final String NAME = "trtr_mineworks";

    private final LongLinkedOpenHashSet workings = new LongLinkedOpenHashSet();
    private final Long2LongOpenHashMap torches = new Long2LongOpenHashMap();

    public static MineData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(MineData::new, MineData::load), NAME);
    }

    /** 采空区格子，按登记的先后排着。 */
    public LongLinkedOpenHashSet workings() {
        return workings;
    }

    /** 火把位置 → 点着的游戏刻。 */
    public Long2LongMap torches() {
        return torches;
    }

    private static MineData load(CompoundTag tag, HolderLookup.Provider registries) {
        MineData data = new MineData();
        for (long pos : tag.getLongArray("workings")) data.workings.add(pos);
        long[] torchPos = tag.getLongArray("torch_pos");
        long[] torchLit = tag.getLongArray("torch_lit");
        for (int i = 0; i < Math.min(torchPos.length, torchLit.length); i++) data.torches.put(torchPos[i], torchLit[i]);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("workings", workings.toLongArray());
        tag.putLongArray("torch_pos", torches.keySet().toLongArray());
        long[] lit = new long[torches.size()];
        int index = 0;
        for (long key : torches.keySet()) lit[index++] = torches.get(key);
        tag.putLongArray("torch_lit", lit);
        return tag;
    }
}
