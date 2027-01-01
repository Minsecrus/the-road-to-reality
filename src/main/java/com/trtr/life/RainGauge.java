package com.trtr.life;

import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;

import com.trtr.process.Freshness;
import com.trtr.process.SoilRules;

/**
 * 每天下了多久的雨。没加载的田不逐刻算，回来补的时候要知道那些天的雨（docs/057 “没加载的地方按经过的时间补”）。
 * 一个维度一本，一天一个数。
 */
public final class RainGauge extends SavedData {
    private static final int STEP_TICKS = 20;

    private final Long2DoubleOpenHashMap days = new Long2DoubleOpenHashMap();
    private long since = Long.MAX_VALUE;

    public static RainGauge of(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new Factory<>(RainGauge::new, RainGauge::load, null), "trtr_rain");
    }

    /** 每刻问一次；每秒记一笔。 */
    static void tick(ServerLevel level) {
        if (level.getGameTime() % STEP_TICKS != 0) return;
        RainGauge gauge = of(level);
        long today = Freshness.day(level.getDayTime());
        if (today < gauge.since) {
            gauge.since = today;
            gauge.setDirty();
        }
        if (level.isRaining()) gauge.record(today, STEP_TICKS / (double) Freshness.TICKS_PER_DAY);
    }

    /** 记上 day 那天又下了 share 天的雨。 */
    public void record(long day, double share) {
        since = Math.min(since, day);
        days.put(day, Math.min(1, days.get(day) + share));
        setDirty();
    }

    /** day 那天有几成时候在下雨。记录开始以前的日子按平均算。 */
    public double on(long day) {
        return day < since ? SoilRules.AVERAGE_RAIN : days.get(day);
    }

    /** 雨淋得到 pos 上面吗：这里会下雨下雪，头顶没有遮挡。 */
    static boolean reaches(ServerLevel level, BlockPos pos) {
        return level.getBiome(pos).value().getPrecipitationAt(pos) != Biome.Precipitation.NONE
                && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) <= pos.getY() + 1;
    }

    private static RainGauge load(CompoundTag tag, HolderLookup.Provider registries) {
        RainGauge gauge = new RainGauge();
        gauge.since = tag.getLong("since");
        CompoundTag days = tag.getCompound("days");
        for (String day : days.getAllKeys()) gauge.days.put(Long.parseLong(day), days.getDouble(day));
        return gauge;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag list = new CompoundTag();
        days.long2DoubleEntrySet().forEach(day -> list.putDouble(Long.toString(day.getLongKey()), day.getDoubleValue()));
        tag.put("days", list);
        tag.putLong("since", since);
        return tag;
    }
}
