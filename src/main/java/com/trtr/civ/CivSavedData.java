package com.trtr.civ;

import java.util.HashMap;
import java.util.Map;

import com.trtr.process.CivLedger;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** 文明等级的存档：挂在主世界的数据存储上，全服一份。 */
public final class CivSavedData extends SavedData {
    public static final String NAME = "trtr_civilization";
    public static final Factory<CivSavedData> FACTORY = new Factory<>(CivSavedData::new, CivSavedData::load);
    private static final String SERVER_KEY = "server";
    private static final String TEAMS_KEY = "teams";

    private final CivLedger ledger;

    public CivSavedData() {
        this(new CivLedger());
    }

    private CivSavedData(CivLedger ledger) {
        this.ledger = ledger;
    }

    public static CivSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public CivLedger ledger() {
        return ledger;
    }

    public static CivSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        Map<String, Integer> levels = new HashMap<>();
        levels.put(CivLedger.SERVER, tag.getInt(SERVER_KEY));
        CompoundTag teams = tag.getCompound(TEAMS_KEY);
        for (String team : teams.getAllKeys()) {
            if (teams.contains(team, Tag.TAG_ANY_NUMERIC)) {
                levels.put(team, teams.getInt(team));
            }
        }
        return new CivSavedData(new CivLedger(levels));
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag teams = new CompoundTag();
        ledger.snapshot().forEach((scope, level) -> {
            if (scope.equals(CivLedger.SERVER)) {
                tag.putInt(SERVER_KEY, level);
            } else {
                teams.putInt(scope, level);
            }
        });
        tag.put(TEAMS_KEY, teams);
        return tag;
    }
}
