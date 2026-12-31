package com.trtr.environment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 施多了的肥：地里存不下的养分留在土面上，下雨才冲进沟里河里（{@link Pollution#addNutrients}）。
 * 盖着顶的地淋不到雨，也就冲不走。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Runoff extends SavedData {
    private static final int STEP_TICKS = 100;
    /** 每 5 秒的雨冲走剩下的这么多。 */
    private static final double WASHED = 0.2;

    private final Map<Long, Double> waiting = new HashMap<>();

    private static Runoff get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(Runoff::new, Runoff::load, null), "trtr_runoff");
    }

    /** 这块地上多出来的养分，等雨。 */
    public static void leave(ServerLevel level, BlockPos farmland, double amount) {
        Runoff data = get(level);
        data.waiting.merge(farmland.asLong(), amount, Double::sum);
        data.setDirty();
    }

    /** 淋到雨的这块地冲走一步。 */
    public static void wash(ServerLevel level, BlockPos pos) {
        Runoff data = get(level);
        double amount = data.waiting.getOrDefault(pos.asLong(), 0.0);
        if (amount <= 0) return;
        double washed = amount < 1 ? amount : amount * WASHED;
        Pollution.addNutrients(level, pos, washed);
        if (washed == amount) data.waiting.remove(pos.asLong()); else data.waiting.put(pos.asLong(), amount - washed);
        data.setDirty();
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % STEP_TICKS == 0 && level.isRaining()) {
            for (long field : List.copyOf(get(level).waiting.keySet())) {
                BlockPos pos = BlockPos.of(field);
                if (level.isLoaded(pos) && level.isRainingAt(pos.above())) wash(level, pos);
            }
        }
    }

    private static Runoff load(CompoundTag tag, HolderLookup.Provider registries) {
        Runoff data = new Runoff();
        long[] fields = tag.getLongArray("fields");
        for (int i = 0; i < fields.length; i++) data.waiting.put(fields[i], tag.getDouble("amount" + i));
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        long[] fields = waiting.keySet().stream().mapToLong(Long::longValue).toArray();
        tag.putLongArray("fields", fields);
        for (int i = 0; i < fields.length; i++) tag.putDouble("amount" + i, waiting.get(fields[i]));
        return tag;
    }
}
