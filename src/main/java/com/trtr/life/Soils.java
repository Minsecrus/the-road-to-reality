package com.trtr.life;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Nutrients;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.BiomeClass;
import com.trtr.process.SoilRules.Dose;
import com.trtr.process.SoilRules.Soil;
import com.trtr.water.Waters;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.Tags;

/**
 * 土壤的存取（docs/020 第三节、docs/023 区块附加数据）。每块耕地一条，按耕地方块的位置记；
 * 没有记录的地块读出来是群系的天然肥力，第一次写入才落盘，所以是稀疏的。
 *
 * <p>读的时候才把过去的日子补上：自己回的、雨带走的。带走的当场交给 {@link Waters#discharge}，一笔出一笔进。
 */
public final class Soils {
    /** 一个区块里的土壤记录。 */
    public static final class SoilMap {
        /** 旧存档记的是 0～100 的点数（n、p、k）和休耕起始日；现在记 mol（nitrogen…）和结算到的日子。 */
        private record Entry(long pos, double n, double p, double k, double nitrogen, double phosphorus, double potassium, double ph,
                double leach, boolean burned, long fallowSince, long day) {
            static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                    Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                    Codec.DOUBLE.optionalFieldOf("n", 0.0).forGetter(Entry::n),
                    Codec.DOUBLE.optionalFieldOf("p", 0.0).forGetter(Entry::p),
                    Codec.DOUBLE.optionalFieldOf("k", 0.0).forGetter(Entry::k),
                    Codec.DOUBLE.optionalFieldOf("nitrogen", -1.0).forGetter(Entry::nitrogen),
                    Codec.DOUBLE.optionalFieldOf("phosphorus", -1.0).forGetter(Entry::phosphorus),
                    Codec.DOUBLE.optionalFieldOf("potassium", -1.0).forGetter(Entry::potassium),
                    Codec.DOUBLE.fieldOf("ph").forGetter(Entry::ph),
                    Codec.DOUBLE.optionalFieldOf("leach", 1.0).forGetter(Entry::leach),
                    Codec.BOOL.optionalFieldOf("burned", false).forGetter(Entry::burned),
                    Codec.LONG.optionalFieldOf("fallow_since", SoilRules.UNSETTLED).forGetter(Entry::fallowSince),
                    Codec.LONG.optionalFieldOf("day", SoilRules.UNSETTLED).forGetter(Entry::day))
                    .apply(instance, Entry::new));

            static Entry of(long pos, Soil s) {
                return new Entry(pos, 0, 0, 0, s.n(), s.p(), s.k(), s.ph(), s.leach(), s.burned(), SoilRules.UNSETTLED, s.day());
            }

            Soil soil() {
                if (nitrogen >= 0) return new Soil(nitrogen, phosphorus, potassium, ph, leach, burned, day);
                // 旧存档：满分 100 就是这块地存得下的量；休耕从记着的那天起接着算。
                return new Soil(Soil.filled(n, p, k, ph).store(), ph, leach, burned, fallowSince);
            }
        }

        public static final Codec<SoilMap> CODEC = Entry.CODEC.listOf().xmap(SoilMap::new, SoilMap::entries);

        private final Long2ObjectOpenHashMap<Soil> soils = new Long2ObjectOpenHashMap<>();

        public SoilMap() {}

        private SoilMap(List<Entry> entries) {
            for (Entry e : entries) soils.put(e.pos(), e.soil());
        }

        private List<Entry> entries() {
            List<Entry> entries = new ArrayList<>(soils.size());
            soils.long2ObjectEntrySet().forEach(e -> entries.add(Entry.of(e.getLongKey(), e.getValue())));
            return entries;
        }

        public boolean isEmpty() {
            return soils.isEmpty();
        }

        public int size() {
            return soils.size();
        }
    }

    private static final List<Supplier<? extends Item>> FERTILIZERS = new CopyOnWriteArrayList<>();

    /** 扩展点：这种物品可以撒在地里。撒下去是什么由它自己的成分定（{@link PlantFood#dose}）。 */
    public static void registerFertilizer(Supplier<? extends Item> item) {
        FERTILIZERS.add(item);
    }

    public static boolean isFertilizer(ItemStack stack) {
        for (Supplier<? extends Item> item : FERTILIZERS) {
            if (stack.is(item.get())) return true;
        }
        return false;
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

    /** 这块地此刻的土壤，过去的日子已经补上；没有记录时是群系的天然肥力（不写入）。 */
    public static Soil get(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        Soil soil = chunk.hasData(LifeModule.SOIL.get()) ? chunk.getData(LifeModule.SOIL.get()).soils.get(pos.asLong()) : null;
        if (soil == null) return biomeClass(level, pos).initial();
        return level instanceof ServerLevel server && enabled(level) ? settle(server, pos, soil, Perishables.today(level)) : soil;
    }

    /** 把 soil 算到 today，写回去，冲走的交给水。 */
    private static Soil settle(ServerLevel level, BlockPos pos, Soil soil, long today) {
        if (soil.day() == today) return soil;
        RainGauge gauge = RainGauge.of(level);
        boolean open = RainGauge.reaches(level, pos);
        BlockState ground = level.getBlockState(pos);
        boolean watered = ground.is(Blocks.FARMLAND) && ground.getValue(FarmBlock.MOISTURE) > 0;
        var settled = SoilRules.settle(soil, biomeClass(level, pos).initial().store(), today, day -> open ? gauge.on(day) : 0, watered);
        store(level, pos, settled.soil());
        if (!settled.reached().isEmpty()) Waters.discharge(level, pos, leachate(settled.reached(), Atmosphere.meanK(level, pos)));
        return settled.soil();
    }

    /** 这个区块里的地都算到今天，让雨带走的及时进河。 */
    static void settleAll(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(LifeModule.SOIL.get()) || !enabled(level)) return;
        for (long pos : chunk.getData(LifeModule.SOIL.get()).soils.keySet().toLongArray()) get(level, BlockPos.of(pos));
    }

    /** 渗下去、冲下来的肥水里有什么：硝态氮跟着钾和钙走，磷是溶得开的磷酸一钙。水本身由雨那边记，这里只算托着它的一升。 */
    private static Solution leachate(Nutrients washed, double temperatureK) {
        double nitre = Math.min(washed.n(), washed.k());
        return Solution.of(1000, Mixture.of(temperatureK, FluidSubstances.POTASSIUM_NITRATE, nitre)
                .plus(FluidSubstances.CALCIUM_NITRATE, (washed.n() - nitre) / 2)
                .plus(FluidSubstances.POTASSIUM_CARBONATE, (washed.k() - nitre) / 2)
                .plus(ChemWorksSubstances.MONOCALCIUM_PHOSPHATE, washed.p() / 2), temperatureK);
    }

    public static boolean hasRecord(Level level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(LifeModule.SOIL.get()) && chunk.getData(LifeModule.SOIL.get()).soils.containsKey(pos.asLong());
    }

    /** 写一条记录，从今天起算。 */
    public static void set(Level level, BlockPos pos, Soil soil) {
        store(level, pos, soil.day() == SoilRules.UNSETTLED ? soil.onDay(Perishables.today(level)) : soil);
    }

    private static void store(Level level, BlockPos pos, Soil soil) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(LifeModule.SOIL.get()).soils.put(pos.asLong(), soil);
        chunk.setUnsaved(true);
    }

    /** 一格地里添进一份东西：种子落土、粪漫出槽。 */
    public static void add(ServerLevel level, BlockPos pos, Dose dose) {
        if (enabled(level) && !dose.isEmpty()) set(level, pos, SoilRules.apply(get(level, pos), dose));
    }

    /** 一把撒开能盖住周围一格，共九块地；旁边不是耕地的不撒。 */
    public static final int CAST = 1;

    /** 撒一件肥料：站在一处一扬手，平均落在这块地和周围八块耕地上。存不下的浮在面上，下雨冲进河。 */
    public static void fertilize(ServerLevel level, BlockPos pos, ItemStack fertilizer) {
        List<BlockPos> plots = new ArrayList<>();
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-CAST, 0, -CAST), pos.offset(CAST, 0, CAST))) {
            if (near.equals(pos) || level.isLoaded(near) && level.getBlockState(near).is(Blocks.FARMLAND)) plots.add(near.immutable());
        }
        Dose share = PlantFood.dose(fertilizer).times(1.0 / plots.size());
        for (BlockPos plot : plots) add(level, plot, share);
    }

    /** 刀耕火种：一块地只生效一次。返回是否生效。 */
    public static boolean slashAndBurn(ServerLevel level, BlockPos pos) {
        Soil before = get(level, pos);
        if (before.burned()) return false;
        Soil after = SoilRules.apply(before, SoilRules.BURNT_BRUSH);
        set(level, pos, new Soil(after.store(), after.ph(), after.leach(), true, after.day()));
        return true;
    }

    private Soils() {}
}
