package com.trtr.life;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import net.minecraft.world.level.biome.Biome;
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
                double leach, boolean burned, long fallowSince, long day, double salt, String host, double blight, String strain) {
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
                    Codec.LONG.optionalFieldOf("day", SoilRules.UNSETTLED).forGetter(Entry::day),
                    Codec.DOUBLE.optionalFieldOf("salt", 0.0).forGetter(Entry::salt),
                    Codec.STRING.optionalFieldOf("host", "").forGetter(Entry::host),
                    Codec.DOUBLE.optionalFieldOf("blight", 0.0).forGetter(Entry::blight),
                    Codec.STRING.optionalFieldOf("strain", "").forGetter(Entry::strain))
                    .apply(instance, Entry::new));

            static Entry of(long pos, Soil s) {
                return new Entry(pos, 0, 0, 0, s.n(), s.p(), s.k(), s.ph(), s.leach(), s.burned(), SoilRules.UNSETTLED, s.day(),
                        s.salt(), s.host(), s.blight(), s.strain());
            }

            Soil soil() {
                if (nitrogen >= 0) return new Soil(nitrogen, phosphorus, potassium, ph, leach, burned, day, salt, host, blight, strain);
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
        Soil soil = recorded(chunk, pos);
        if (soil == null) return biomeClass(level, pos).initial();
        if (!(level instanceof ServerLevel server) || !enabled(level) || soil.day() == Perishables.today(level)) return soil;
        settleAll(server, chunk);
        Soil settled = recorded(chunk, pos);
        return settled == null ? biomeClass(level, pos).initial() : settled;
    }

    private static Soil recorded(LevelChunk chunk, BlockPos pos) {
        return chunk.hasData(LifeModule.SOIL.get()) ? chunk.getData(LifeModule.SOIL.get()).soils.get(pos.asLong()) : null;
    }

    /** 干旱、不下雨的群系，还有海滩：底下的水是咸的。 */
    private static double groundSalt(ServerLevel level, BlockPos pos) {
        var biome = level.getBiome(pos);
        return biome.is(BiomeTags.IS_BEACH) || biome.value().getPrecipitationAt(pos) == Biome.Precipitation.NONE ? SoilRules.ARID_GROUNDWATER : 0;
    }

    /**
     * 这个区块里的地都算到今天：每块地自己回了多少、浇了多少水、水里带来什么、雨和沟带走什么。
     * 同一格水浇着的地合在一起取一次水，取到的带着那里的成分（{@link Waters#draw}）；漏进沟里的带着盐还回去。
     */
    static void settleAll(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(LifeModule.SOIL.get()) || !enabled(level)) return;
        long today = Perishables.today(level);
        RainGauge gauge = RainGauge.of(level);
        Drains drains = new Drains(level);
        record Plot(BlockPos pos, Soil soil, SoilRules.Water water, BlockPos supply) {}
        List<Plot> plots = new ArrayList<>();
        Map<BlockPos, Double> wanted = new HashMap<>();
        Map<BlockPos, Long> days = new HashMap<>();
        for (Map.Entry<Long, Soil> entry : List.copyOf(chunk.getData(LifeModule.SOIL.get()).soils.long2ObjectEntrySet())) {
            Soil soil = entry.getValue();
            if (soil.day() == today) continue;
            BlockPos pos = BlockPos.of(entry.getKey());
            boolean open = RainGauge.reaches(level, pos);
            BlockState ground = level.getBlockState(pos);
            boolean wet = ground.is(Blocks.FARMLAND) && ground.getValue(FarmBlock.MOISTURE) > 0;
            BlockPos supply = wet ? drains.supply(pos) : null;
            double salt = groundSalt(level, pos);
            SoilRules.Water water = new SoilRules.Water(day -> open ? gauge.on(day) : 0.0, Atmosphere.dailyDrying(level, pos), supply != null,
                    NOTHING, 0, supply != null && drains.outlet(pos) != null, salt);
            plots.add(new Plot(pos, soil, water, supply));
            if (supply == null) continue;
            long since = soil.day() == SoilRules.UNSETTLED ? today : soil.day();
            wanted.merge(supply, SoilRules.demandL(water, since, today), Double::sum);
            days.merge(supply, today - since, Math::max);
        }
        Map<BlockPos, Solution> drawn = new HashMap<>();
        // A day's water all at once: the stream had the whole day to bring it.
        wanted.forEach((supply, litres) -> drawn.put(supply, Waters.drawOver(level, supply, litres, days.get(supply) * 1200.0,
                chunk.getPos().getBlockAt(supply.getX() & 15, supply.getY(), supply.getZ() & 15))));
        for (Plot plot : plots) {
            SoilRules.Water water = plot.water();
            Solution got = plot.supply() == null ? Solution.EMPTY : drawn.get(plot.supply());
            if (!got.isEmpty()) {
                water = new SoilRules.Water(water.rain(), water.dries(), true, perLitre(got), Math.min(1, got.volumeMb() / Math.max(1e-9, wanted.get(plot.supply()))),
                        water.drained(), water.groundSalt());
            }
            var settled = SoilRules.settle(plot.soil(), biomeClass(level, plot.pos()).initial().store(), today, water);
            store(level, plot.pos(), settled.soil());
            if (asNature(level, plot.pos(), settled.soil())) chunk.getData(LifeModule.SOIL.get()).soils.remove(plot.pos().asLong());
            double waterK = Atmosphere.meanK(level, plot.pos());
            if (!settled.reached().isEmpty()) Waters.discharge(level, plot.pos(), leachate(settled.reached(), waterK));
            if (settled.saltOut() > 0 || settled.drainedL() > 0) {
                BlockPos out = water.drained() ? drains.outlet(plot.pos()) : null;
                // What the rain flushes goes down with the rain, which is on the river's own account: only the salt is handed over.
                Waters.discharge(level, out == null ? plot.pos() : out, Solution.of(Math.max(1, settled.drainedL()),
                        Mixture.of(waterK, FluidSubstances.SODIUM_CHLORIDE, settled.saltOut() / SALT_SCALE), waterK));
            }
            FieldLooks.refresh(level, plot.pos());
        }
    }

    /** 牧场上、粪落过的地方：又和天然的一样了，就不必再记。耕地总是记着。 */
    private static boolean asNature(ServerLevel level, BlockPos pos, Soil soil) {
        if (level.getBlockState(pos).is(Blocks.FARMLAND) || soil.burned() || soil.salt() > 0.1 || soil.blight() > 0.02) return false;
        Soil natural = biomeClass(level, pos).initial();
        return Math.abs(soil.n() - natural.n()) < 0.02 * natural.n() && Math.abs(soil.p() - natural.p()) < 0.02 * natural.p()
                && Math.abs(soil.k() - natural.k()) < 0.02 * natural.k() && Math.abs(soil.ph() - natural.ph()) < 0.05;
    }

    private static final Dose NOTHING = new Dose(Nutrients.NONE, 0, 0, 0);
    /** 开阔的水一毫桶是一升（一格一立方米），里面溶着的东西却按一毫升记，所以盐按浓度折，差一千倍的是尺度，不是盐。 */
    private static final double SALT_SCALE = 1000;

    /** 浇进来的一升水带着什么。盐按浓度算；肥按真取到的那么多算，水里有多少才给多少。 */
    private static Dose perLitre(Solution water) {
        Dose whole = SoilRules.dose(water.solutes());
        double mb = water.volumeMb();
        return new Dose(whole.nutrients().times(1 / mb), whole.base() / mb, 0, whole.salt() / mb * SALT_SCALE);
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
        if (level instanceof ServerLevel server) FieldLooks.refresh(server, pos);
    }

    private static void store(Level level, BlockPos pos, Soil soil) {
        LevelChunk chunk = level.getChunkAt(pos);
        chunk.getData(LifeModule.SOIL.get()).soils.put(pos.asLong(), soil);
        chunk.setUnsaved(true);
    }

    /** 刚加载进来的区块：把每块地的样子看一遍，送给看得见的人。 */
    static void show(ServerLevel level, LevelChunk chunk) {
        if (!chunk.hasData(LifeModule.SOIL.get()) || !enabled(level)) return;
        for (long pos : chunk.getData(LifeModule.SOIL.get()).soils.keySet().toLongArray()) FieldLooks.refresh(level, BlockPos.of(pos));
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
        for (BlockPos plot : plots) {
            FieldStake.fed(level, plot, share.nutrients());
            add(level, plot, share);
        }
    }

    /** 刀耕火种：一块地只生效一次。返回是否生效。 */
    public static boolean slashAndBurn(ServerLevel level, BlockPos pos) {
        Soil before = get(level, pos);
        if (before.burned()) return false;
        Soil after = SoilRules.apply(before, SoilRules.BURNT_BRUSH);
        set(level, pos, after.onceBurned());
        return true;
    }

    private Soils() {}
}
