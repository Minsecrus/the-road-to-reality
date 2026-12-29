package com.trtr.life;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Applied;
import com.trtr.process.SoilRules.BiomeClass;
import com.trtr.process.SoilRules.Fertilizer;
import com.trtr.process.SoilRules.Soil;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.Tags;

/**
 * 土壤的存取（docs/020 第三节、docs/023 区块附加数据）。每块耕地一条，按耕地方块的位置记；
 * 没有记录的地块读出来是群系的初始肥力，第一次写入才落盘，所以是稀疏的。
 */
public final class Soils {
    /** 一个区块里的土壤记录。 */
    public static final class SoilMap {
        private record Entry(long pos, double n, double p, double k, double ph, double leach, boolean burned, long fallowSince) {
            static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                    Codec.DOUBLE.fieldOf("n").forGetter(Entry::n),
                    Codec.DOUBLE.fieldOf("p").forGetter(Entry::p),
                    Codec.DOUBLE.fieldOf("k").forGetter(Entry::k),
                    Codec.DOUBLE.fieldOf("ph").forGetter(Entry::ph),
                    Codec.DOUBLE.optionalFieldOf("leach", 1.0).forGetter(Entry::leach),
                    Codec.BOOL.optionalFieldOf("burned", false).forGetter(Entry::burned),
                    Codec.LONG.optionalFieldOf("fallow_since", SoilRules.NOT_FALLOW).forGetter(Entry::fallowSince))
                    .apply(instance, Entry::new));
        }

        public static final Codec<SoilMap> CODEC = Entry.CODEC.listOf().xmap(SoilMap::new, SoilMap::entries);

        private final Long2ObjectOpenHashMap<Soil> soils = new Long2ObjectOpenHashMap<>();

        public SoilMap() {}

        private SoilMap(List<Entry> entries) {
            for (Entry e : entries) {
                soils.put(e.pos(), new Soil(e.n(), e.p(), e.k(), e.ph(), e.leach(), e.burned(), e.fallowSince()));
            }
        }

        private List<Entry> entries() {
            List<Entry> entries = new ArrayList<>(soils.size());
            soils.long2ObjectEntrySet().forEach(e -> {
                Soil s = e.getValue();
                entries.add(new Entry(e.getLongKey(), s.n(), s.p(), s.k(), s.ph(), s.leach(), s.burned(), s.fallowSince()));
            });
            return entries;
        }

        public boolean isEmpty() {
            return soils.isEmpty();
        }

        public int size() {
            return soils.size();
        }
    }

    /** 肥力溢出的回调：任一项超过 100 的部分。水体、污染模块接这里做藻华。 */
    @FunctionalInterface
    public interface OverflowListener {
        void onOverflow(ServerLevel level, BlockPos farmland, double n, double p, double k);
    }

    private record FertilizerItem(Supplier<? extends Item> item, Fertilizer fertilizer) {}

    private static final List<OverflowListener> OVERFLOW = new CopyOnWriteArrayList<>();
    private static final List<FertilizerItem> FERTILIZERS = new CopyOnWriteArrayList<>();

    /** 扩展点：化肥过量时通知。 */
    public static void registerOverflowListener(OverflowListener listener) {
        OVERFLOW.add(listener);
    }

    /** 扩展点：把一种物品登记为肥料或改良剂。 */
    public static void registerFertilizer(Supplier<? extends Item> item, Fertilizer fertilizer) {
        FERTILIZERS.add(new FertilizerItem(item, fertilizer));
    }

    /** 产量的外加乘数（污染模块的熏害、脏水灌溉）。farmland 是耕地方块的位置。 */
    @FunctionalInterface
    public interface YieldModifier {
        double factor(Level level, BlockPos farmland);
    }

    private static final List<YieldModifier> YIELD_MODIFIERS = new CopyOnWriteArrayList<>();

    /** 扩展点：登记一个产量乘数；收获和查看产量时各乘一遍。 */
    public static void registerYieldModifier(YieldModifier modifier) {
        YIELD_MODIFIERS.add(modifier);
    }

    /** 全部外加乘数的乘积；没有登记时是 1。 */
    public static double yieldMultiplier(Level level, BlockPos farmland) {
        double factor = 1;
        for (YieldModifier modifier : YIELD_MODIFIERS) {
            factor *= modifier.factor(level, farmland);
        }
        return factor;
    }

    public static Fertilizer fertilizerOf(ItemStack stack) {
        for (FertilizerItem entry : FERTILIZERS) {
            if (stack.is(entry.item().get())) return entry.fertilizer();
        }
        return null;
    }

    public static boolean enabled(Level level) {
        return level.getGameRules().getBoolean(LifeModule.RULE_SOIL_FERTILITY);
    }

    public static BiomeClass biomeClass(Level level, BlockPos pos) {
        var biome = level.getBiome(pos);
        if (biome.is(BiomeTags.IS_JUNGLE)) return BiomeClass.JUNGLE;
        if (biome.is(Tags.Biomes.IS_PLAINS) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_SAVANNA)) {
            return BiomeClass.FERTILE;
        }
        if (biome.is(BiomeTags.IS_TAIGA) || biome.is(Tags.Biomes.IS_DESERT) || biome.is(BiomeTags.IS_BADLANDS)
                || biome.is(BiomeTags.IS_BEACH)) {
            return BiomeClass.POOR;
        }
        return BiomeClass.ORDINARY;
    }

    /** 这块地的土壤；没有记录时是群系初始值（不写入）。 */
    public static Soil get(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        Soil soil = chunk.hasData(LifeModule.SOIL.get()) ? chunk.getData(LifeModule.SOIL.get()).soils.get(pos.asLong()) : null;
        return soil != null ? soil : biomeClass(level, pos).initial();
    }

    public static boolean hasRecord(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(LifeModule.SOIL.get()) && chunk.getData(LifeModule.SOIL.get()).soils.containsKey(pos.asLong());
    }

    public static void set(Level level, BlockPos pos, Soil soil) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(LifeModule.SOIL.get()).soils.put(pos.asLong(), soil);
        chunk.setUnsaved(true);
    }

    /** 施一份肥。超过 100 的部分通知溢出监听者。 */
    public static Applied fertilize(ServerLevel level, BlockPos pos, Fertilizer fertilizer) {
        return store(level, pos, SoilRules.apply(get(level, pos), fertilizer));
    }

    /** 刀耕火种：一块地只生效一次。返回是否生效。 */
    public static boolean slashAndBurn(ServerLevel level, BlockPos pos) {
        Soil before = get(level, pos);
        if (before.burned()) {
            return false;
        }
        store(level, pos, SoilRules.slashAndBurn(before));
        return true;
    }

    private static Applied store(ServerLevel level, BlockPos pos, Applied applied) {
        set(level, pos, applied.soil());
        if (applied.overflow() > 0) {
            for (OverflowListener listener : OVERFLOW) {
                listener.onOverflow(level, pos, applied.overflowN(), applied.overflowP(), applied.overflowK());
            }
        }
        return applied;
    }

    private Soils() {}
}
