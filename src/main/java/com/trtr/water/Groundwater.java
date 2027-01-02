package com.trtr.water;

import com.trtr.process.AirTemperature;
import com.trtr.process.Aquifer;
import com.trtr.process.Drainage;
import com.trtr.process.MineWater;
import com.trtr.rockbreak.RockBreak;
import it.unimi.dsi.fastutil.longs.Long2DoubleOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 地下水面在哪里（docs/058 地下水）：天然的水面由地势、离河多高、当地下不下雨定，抽水把它拉低（{@link Aquifer}）。
 * 高度都按方块坐标说。地势问世界生成器，不加载区块，玩家后来堆的山、挖的坑不算。
 */
final class Groundwater implements Aquifer.Land {
    /** 含水层、隔水层的岩石。 */
    static final TagKey<Block> AQUIFER = tag("aquifer"), AQUITARD = tag("aquitard");

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, name));
    }

    /**
     * 地下水面是地面的一个压扁的影子：离河面越高，地下水面也越高，只是没有那么高。湿润的地方高出三成半，
     * 一年流不走三百毫米雨的地方按比例少，沙漠里就和河面一样平（Haitjema、Mitchell-Bruker 2005 对地形控制的讨论）。
     */
    private static final double SHADOW = 0.35, WET_MM = 300;
    /** 地面以下至少这么深才见水，格。 */
    private static final double DRY_CRUST = 2;
    /** 地下水面年年涨落，它上下这么多格的石头裂隙最多。 */
    private static final int LOOSENED = 8;
    private static final int SIDES = 4;
    private static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};
    private static final int STEP_TICKS = 20;

    /** 一格（区块）地的天然样子，问一次就记住。地有多高要问两毫秒，只在真的有井有矿的地方问；漏斗铺到的地方只问群系。 */
    private record Site(double ground, double table) {}

    /** rock：石头山；不是的底下是冲积土、风化土。 */
    private record Soil(boolean rock, double runoffMm, double runoffMb) {}

    private final ServerLevel level;
    /** 海面。{@link net.minecraft.world.level.Level#getSeaLevel} 一概答 63，超平坦世界的海面却在地底下，所以问生成器。 */
    private final int sea;
    private final Rivers rivers;
    private final Long2ObjectOpenHashMap<Site> sites = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<Soil> soils = new Long2ObjectOpenHashMap<>();
    /** 人工划定的地下水面（测试用）：区块 → 高度。 */
    private final Long2DoubleOpenHashMap laid = new Long2DoubleOpenHashMap();
    /** 上次报给河账的数。变得不多就照旧报，省得一条河从头改到尾。 */
    private final Long2DoubleOpenHashMap reported = new Long2DoubleOpenHashMap();
    final Aquifer aquifer = new Aquifer(this);

    /** 水从多大一片石头里过来，看这几格：横着隔八格，往下隔六格。 */
    private static final int[] REACH = {-12, -4, 4, 12}, DEEP = {0, -6, -12, -18};
    /** 沾着两三成石灰岩，水就带够了它的钙：溶得快，走几十米就近饱和。 */
    private static final double TASTES = 3;
    private static final TagKey<Block> LIMESTONE = tag("rocks/limestone");
    /** 十六格见方一块地，问一次就记住。 */
    private final Long2DoubleOpenHashMap limestone = new Long2DoubleOpenHashMap();

    /** pos 的水有多像从石灰岩里来的，0～1。 */
    double limestone(BlockPos pos) {
        long key = net.minecraft.core.SectionPos.asLong(pos);
        double known = limestone.getOrDefault(key, -1);
        if (known >= 0) return known;
        int rock = 0, lime = 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int dy : DEEP) for (int dx : REACH) for (int dz : REACH) {
            at.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
            if (!level.isLoaded(at)) continue;
            BlockState state = level.getBlockState(at);
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            rock++;
            if (state.is(LIMESTONE)) lime++;
        }
        double share = rock == 0 ? 0 : Math.min(1, TASTES * lime / rock);
        limestone.put(key, share);
        return share;
    }

    Groundwater(ServerLevel level, Rivers rivers) {
        this.level = level;
        this.rivers = rivers;
        sea = level.getChunkSource().getGenerator().getSeaLevel();
    }

    /** 这个维度里没有地下水：下界、末地。 */
    private boolean none() {
        return level.dimensionType().ultraWarm() || !level.dimensionType().hasSkyLight();
    }

    void lay(ChunkPos chunk, double table) {
        if (Double.isNaN(table)) laid.remove(chunk.toLong()); else laid.put(chunk.toLong(), table);
    }

    // ---- 天然水面

    private Soil land(long cell) {
        Soil known = soils.get(cell);
        if (known != null) return known;
        if (soils.size() > 65536) soils.clear();
        int x = (ChunkPos.getX(cell) << 4) + 8;
        int z = (ChunkPos.getZ(cell) << 4) + 8;
        var chunks = level.getChunkSource();
        var biome = chunks.getGenerator().getBiomeSource().getNoiseBiome(x >> 2, sea >> 2, z >> 2, chunks.randomState().sampler());
        var climate = biome.value().getModifiedClimateSettings();
        double runoff = Drainage.runoffMm(AirTemperature.meanK(climate.temperature()), climate.downfall());
        Soil soil = new Soil(biome.is(BiomeTags.IS_MOUNTAIN) || biome.is(BiomeTags.IS_HILL) || biome.is(BiomeTags.IS_BADLANDS), runoff, Drainage.runoffMb(runoff));
        soils.put(cell, soil);
        return soil;
    }

    private Site site(long cell) {
        Site known = sites.get(cell);
        if (known != null) return known;
        if (sites.size() > 65536) sites.clear();
        int x = (ChunkPos.getX(cell) << 4) + 8;
        int z = (ChunkPos.getZ(cell) << 4) + 8;
        var chunks = level.getChunkSource();
        int ground = chunks.getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, chunks.randomState());
        double table = ground <= sea ? sea : Math.max(sea, Math.min(ground - DRY_CRUST, sea + SHADOW * Math.min(1, land(cell).runoffMm / WET_MM) * (ground - sea)));
        Site site = new Site(ground, table);
        sites.put(cell, site);
        return site;
    }

    /** pos 那里没人抽水时的地下水面，方块坐标；四个区块中心之间连成斜坡。没有地下水的维度在无穷深处。 */
    double natural(BlockPos pos) {
        if (none()) return Double.NEGATIVE_INFINITY;
        long cell = ChunkPos.asLong(pos);
        if (laid.containsKey(cell)) return laid.get(cell);
        double x = (pos.getX() - 8) / 16.0;
        double z = (pos.getZ() - 8) / 16.0;
        int west = (int) Math.floor(x);
        int north = (int) Math.floor(z);
        double east = x - west;
        double south = z - north;
        return (1 - south) * ((1 - east) * site(ChunkPos.asLong(west, north)).table + east * site(ChunkPos.asLong(west + 1, north)).table)
                + south * ((1 - east) * site(ChunkPos.asLong(west, north + 1)).table + east * site(ChunkPos.asLong(west + 1, north + 1)).table);
    }

    /** pos 那里此刻的地下水面，方块坐标。 */
    double table(BlockPos pos) {
        return natural(pos) - aquifer.lowered(ChunkPos.asLong(pos));
    }

    // ---- 岩面

    /** 天然的土和石头：地下水渗得过来。砌的、铺的不算。 */
    static boolean porous(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL)
                || state.is(AQUIFER) || state.is(AQUITARD) || RockBreak.isNaturalRock(state);
    }

    /** pos 那格土石朝里的一面，水位每高一米，每秒渗过来多少 mB；不透水的是 0。 */
    double face(BlockPos pos, BlockState state) {
        if (state.isAir() || !porous(state)) return 0;
        Site site = site(ChunkPos.asLong(pos));
        boolean weathered = pos.getY() >= Math.min(site.ground - MineWater.WEATHERED, site.table - LOOSENED);
        if (state.is(AQUITARD)) return MineWater.ROCK_FACE * MineWater.AQUITARD_FACTOR;
        if (state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL)) return MineWater.SAND_FACE;
        if (weathered) return ground(ChunkPos.asLong(pos)) == Aquifer.Ground.FILL ? MineWater.LOOSE_FACE : MineWater.WEATHERED_FACE;
        return MineWater.ROCK_FACE * (state.is(AQUIFER) ? MineWater.AQUIFER_FACTOR : 1);
    }

    // ---- 降落漏斗

    @Override
    public Aquifer.Ground ground(long cell) {
        return land(cell).rock ? Aquifer.Ground.ROCK : Aquifer.Ground.FILL;
    }

    @Override
    public boolean open(long cell) {
        return rivers.ground(cell) != Drainage.Ground.LAND;
    }

    @Override
    public double recharge(long cell) {
        return land(cell).runoffMb * rivers.weather();
    }

    @Override
    public long beside(long cell, int side) {
        return ChunkPos.asLong(ChunkPos.getX(cell) + DX[side % SIDES], ChunkPos.getZ(cell) + DZ[side % SIDES]);
    }

    /** 漏斗补水在河账上用的名字，同 {@link Standing#pondKey} 错开。 */
    private static long key(long cell) {
        return Long.MIN_VALUE | cell ^ 0x3C3C_3C3CL;
    }

    /** 每秒一步。补进漏斗的水，是这一格少流进河里的、或者河里少了的。 */
    void step(WaterData data, long now) {
        if (aquifer.isEmpty()) return;
        aquifer.step(STEP_TICKS / 20.0, (cell, milliBuckets) -> {
            double before = reported.get(cell);
            double rate = Math.abs(milliBuckets - before) < 0.05 * Math.abs(before) ? before : milliBuckets;
            reported.put(cell, rate);
            data.ledger.use(key(cell), cell, rate, now);
        });
        if (aquifer.isEmpty()) reported.clear();
        data.setDirty();
    }
}
