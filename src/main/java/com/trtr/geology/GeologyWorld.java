package com.trtr.geology;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.TRTR;
import com.trtr.process.Ores;
import com.trtr.process.geo.DepositField;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.Lithology;
import com.trtr.process.geo.RockType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * 一个世界的地质状态：岩性场、矿床分布、方块解析缓存。全部由种子和矿床数据推出，不存档；
 * 只有校正步骤放置的保底矿床记在 {@link GeologyData} 里。可从世界生成线程访问。
 */
public final class GeologyWorld {
    public static final TagKey<Block> DEPOSIT_REPLACEABLE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "deposit_replaceable"));

    /** 埋在地下的土、沙砾、黏土团块：离地面 {@link #BURIED_DEPTH} 格以下时任何矿体都可以替换。 */
    public static final TagKey<Block> DEPOSIT_REPLACEABLE_BURIED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "deposit_replaceable_buried"));
    public static final int BURIED_DEPTH = 6;

    private static final Map<ResourceKey<Level>, GeologyWorld> STATES = new ConcurrentHashMap<>();
    /** 各维度的保底矿床记录；在服务端主线程从存档读入，生成线程只读。 */
    private static final Map<ResourceKey<Level>, List<GeologyData.Forced>> FORCED = new ConcurrentHashMap<>();

    private final long seed;
    private final Lithology lithology;
    private final DepositField field;
    private final BlockState[] rockStates = new BlockState[RockType.values().length];
    private final Map<String, Optional<BlockState[]>> oreStates = new ConcurrentHashMap<>();
    private final Map<DepositType, java.util.Set<Block>> extraReplace = new ConcurrentHashMap<>();
    private final Map<Long, List<DepositField.PlacerSource>> placerCache = new ConcurrentHashMap<>();

    private GeologyWorld(long seed, ChunkGenerator generator, RandomState randomState, LevelHeightAccessor level,
            List<GeologyData.Forced> forcedDeposits) {
        this.seed = seed;
        this.lithology = new Lithology(seed);
        int seaLevel = generator.getSeaLevel();
        this.field = new DepositField(seed, DepositLoader.types(), lithology, new DepositField.Terrain() {
            @Override
            public int surfaceY(int x, int z) {
                return generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState);
            }

            @Override
            public int seaLevel() {
                return seaLevel;
            }

            @Override
            public boolean biomeMatches(String selector, int x, int y, int z) {
                Holder<Biome> biome = generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y),
                        QuartPos.fromBlock(z), randomState.sampler());
                for (String part : selector.split(",")) {
                    if (part.startsWith("#")
                            ? biome.is(TagKey.create(Registries.BIOME, ResourceLocation.parse(part.substring(1))))
                            : biome.is(ResourceLocation.parse(part))) {
                        return true;
                    }
                }
                return false;
            }
        });
        for (RockType rock : RockType.values()) {
            rockStates[rock.ordinal()] = resolveRock(rock);
        }
        for (GeologyData.Forced forced : forcedDeposits) {
            DepositType type = field.type(forced.type());
            if (type != null) {
                field.addForced(DepositInstance.create(type, forced.seed(), forced.x(), forced.surfaceY(), forced.z()));
            }
        }
    }

    public static GeologyWorld of(ServerLevel level) {
        return STATES.computeIfAbsent(level.dimension(), key -> new GeologyWorld(level.getSeed(), level.getChunkSource().getGenerator(),
                level.getChunkSource().randomState(), level, FORCED.getOrDefault(level.dimension(), List.of())));
    }

    /** 不挂在任何世界上的地质状态：给定种子和地形生成器即可（离线检查、测试用真实地形验证生成）。 */
    public static GeologyWorld detached(long seed, ChunkGenerator generator, RandomState randomState, LevelHeightAccessor heights) {
        return new GeologyWorld(seed, generator, randomState, heights, List.of());
    }

    /** 矿床数据或标签变了：丢掉缓存，下次用到时重建。 */
    public static void reset() {
        STATES.clear();
    }

    static void setForced(ResourceKey<Level> dimension, List<GeologyData.Forced> forced) {
        FORCED.put(dimension, List.copyOf(forced));
        STATES.remove(dimension);
    }

    static void clearForced() {
        FORCED.clear();
        STATES.clear();
    }

    public long seed() {
        return seed;
    }

    public Lithology lithology() {
        return lithology;
    }

    public DepositField field() {
        return field;
    }

    /** 某种岩石在世界里用的方块；该方块没有登记（石灰岩模块缺席）时返回 null，调用方保留原版石头。 */
    public BlockState rockState(RockType rock) {
        return rockStates[rock.ordinal()];
    }

    /** 矿石方块在某品位下的状态；方块不存在返回 null。host 是被替换的方块，用来选深板岩变种。 */
    public BlockState oreState(String block, Ores.Grade grade, BlockState host) {
        if (host.is(Blocks.DEEPSLATE) && DEEPSLATE_VARIANTS.containsKey(block)) {
            block = DEEPSLATE_VARIANTS.get(block);
        }
        BlockState[] states = oreStates.computeIfAbsent(block, GeologyWorld::resolveOre).orElse(null);
        if (states == null) return null;
        BlockState state = states[grade.ordinal()];
        return host.is(Blocks.DEEPSLATE) && state.hasProperty(DeepslateOre.DEEPSLATE) ? state.setValue(DeepslateOre.DEEPSLATE, true) : state;
    }

    /**
     * 同 {@link #canReplace(BlockState, DepositType)}，另外：这一格在地面以下 depth 格（地表第一格实心方块是 0），
     * 够深时原版撒在岩石里的土、沙砾、黏土团块也算围岩——那不是表土，只是矿体里的窟窿。
     */
    public boolean canReplace(BlockState state, DepositType type, int depth) {
        return canReplace(state, type) || (depth >= BURIED_DEPTH && state.is(DEPOSIT_REPLACEABLE_BURIED));
    }

    public boolean canReplace(BlockState state, DepositType type) {
        if (state.is(DEPOSIT_REPLACEABLE)) return true;
        if (type.extraReplace().isEmpty()) return false;
        return extraReplace.computeIfAbsent(type, key -> {
            java.util.Set<Block> blocks = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (String id : key.extraReplace()) {
                BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).ifPresent(blocks::add);
            }
            return blocks;
        }).contains(state.getBlock());
    }

    /** 原版矿石方块没有品位状态：按它在矿床里的位置重算；不在任何矿床里（玩家摆放的）按中品位。 */
    public Ores.Grade gradeAt(BlockPos pos, String block) {
        String id = block.replace("minecraft:deepslate_", "minecraft:");
        // 指定位置生成的矿床（命令、测试）先问：它和一处天然矿床重叠时，这一格的矿石是它摆下的。
        // 不这样的话，结果取决于附近恰好有没有同种矿石的天然矿床。
        List<DepositInstance> near = field.intersecting(pos.getX(), pos.getZ(), pos.getX(), pos.getZ());
        for (boolean forced : new boolean[] {true, false}) {
            for (DepositInstance deposit : near) {
                if (field.forced().contains(deposit) != forced) continue;
                Ores.Grade grade = deposit.gradeFor(pos.getX(), pos.getY(), pos.getZ(), id);
                if (grade != null) return grade;
            }
        }
        return Ores.Grade.MEDIUM;
    }

    /** 区块周围的砂矿来源，按区块缓存（docs/015 生成实现要点）。 */
    public List<DepositField.PlacerSource> placerSources(ChunkPos chunk) {
        if (placerCache.size() > 4096) placerCache.clear();
        return placerCache.computeIfAbsent(chunk.toLong(),
                key -> List.copyOf(field.placerSources(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ())));
    }

    private static final Map<String, String> DEEPSLATE_VARIANTS = Map.of(
            "minecraft:copper_ore", "minecraft:deepslate_copper_ore",
            "minecraft:iron_ore", "minecraft:deepslate_iron_ore",
            "minecraft:gold_ore", "minecraft:deepslate_gold_ore");

    private static BlockState resolveRock(RockType rock) {
        if (rock == RockType.LIMESTONE) {
            TagKey<Block> tag = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "rocks/limestone"));
            return BuiltInRegistries.BLOCK.getTag(tag).flatMap(holders -> holders.stream().findFirst())
                    .map(holder -> holder.value().defaultBlockState()).orElse(null);
        }
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(rock.block())).map(Block::defaultBlockState).orElse(null);
    }

    private static Optional<BlockState[]> resolveOre(String id) {
        Optional<Block> block = BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id));
        if (block.isEmpty()) return Optional.empty();
        BlockState base = block.get().defaultBlockState();
        BlockState[] states = new BlockState[Ores.Grade.values().length];
        Property<?> property = block.get().getStateDefinition().getProperty("grade");
        for (Ores.Grade grade : Ores.Grade.values()) {
            states[grade.ordinal()] = property == null ? base : withValue(base, property, grade.key());
        }
        return Optional.of(states);
    }

    private static <T extends Comparable<T>> BlockState withValue(BlockState state, Property<T> property, String name) {
        return property.getValue(name).map(value -> state.setValue(property, value)).orElse(state);
    }
}
