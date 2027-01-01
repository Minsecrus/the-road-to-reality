package com.trtr.environment;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.TRTR;
import com.trtr.chem.Element;
import com.trtr.chem.EnvironmentSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.CivModule;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.GasRules;
import com.trtr.process.PollutionRules;
import com.trtr.process.PollutionRules.Kind;
import com.trtr.process.PollutionRules.Load;
import com.trtr.process.PollutionRules.Wind;
import com.trtr.process.WaterLedger;
import com.trtr.water.Waters;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 污染的存取（docs/018「污染与环境」）。公共接口：
 * <ul>
 * <li>{@link #at} 某处所在区块现在的污染量；规则 trtrPollution 关闭时恒为 {@link Load#CLEAN}。移民、生锈等别的模块读这个。</li>
 * <li>{@link #cropFactor}、{@link #soilPh}、{@link #waterPh}、{@link #rustFactor}、{@link #fishFactor}、{@link #smokeless} 各项后果。</li>
 * <li>{@link #emit} 一份气体到了露天；{@link #spill} 一份液体倒在地上或水里；{@link #addWastewater}、{@link #addNutrients}。</li>
 * <li>{@link #registerMetalLoadListener} 铅、砷负荷的出口，慢性中毒模块接这里。</li>
 * </ul>
 * 空气里的只动已经加载的区块，绝不为了扩散去加载区块：吹到没加载的地方就算吹走了。
 * 水里的走 {@link Waters}：沿真正的水系往下游去，那里没加载也照记。
 */
public final class Pollution {
    /** 算固体废物的方块（废石、废渣）。 */
    public static final TagKey<Block> WASTE_SOLID = blockTag("waste/solid");
    /** 遇潮放 H2S 的废渣；也算固体废物。 */
    public static final TagKey<Block> WASTE_SULFIDE = blockTag("waste/sulfide");
    /** 露天淋湿后流酸性矿水的岩石：黄铁矿、含硫的煤。 */
    public static final TagKey<Block> ACID_GENERATING = blockTag("waste/acid_generating");

    /** 同一个区块两次清点之间至少隔这么多游戏刻。 */
    public static final int SURVEY_INTERVAL_TICKS = 600;
    private static final int FARMLAND_WATER_RANGE = 4;

    /** 铅、砷负荷的出口。每 {@link EnvironmentEvents#EXPOSURE_SECONDS} 秒对身处有负荷的区块里的玩家调用一次。 */
    @FunctionalInterface
    public interface MetalLoadListener {
        /** lead、arsenic 是该区块粉尘里现有的量（mol）。 */
        void onExposure(ServerPlayer player, double lead, double arsenic);
    }

    /** 一次清点的结果。 */
    public record Survey(int solidWaste, int sulfideWaste, int wetAcidRock) {}

    private static final List<MetalLoadListener> METAL_LISTENERS = new CopyOnWriteArrayList<>();
    private static final Map<ServerLevel, Long2LongOpenHashMap> SURVEYED = new WeakHashMap<>();

    /** 扩展点：慢性中毒模块登记铅、砷负荷的去处。 */
    public static void registerMetalLoadListener(MetalLoadListener listener) {
        METAL_LISTENERS.add(listener);
    }

    /** 把 player 所在区块的铅、砷负荷报给登记过的监听者；没有负荷（或规则关闭）时不报。返回是否报了。 */
    public static boolean notifyMetalLoad(ServerPlayer player) {
        Load load = at(player.level(), player.blockPosition());
        if (load.lead() + load.arsenic() <= 0) {
            return false;
        }
        for (MetalLoadListener listener : METAL_LISTENERS) {
            listener.onExposure(player, load.lead(), load.arsenic());
        }
        return true;
    }

    /** 规则 trtrPollution；规则还没登记（模组初始化之前）时按开启算。 */
    public static boolean enabled(Level level) {
        return CivModule.pollutionRule() == null || level.getGameRules().getBoolean(CivModule.pollutionRule());
    }

    /** 这个世界的盛行风（风吹去的方向）。 */
    public static Wind wind(ServerLevel level) {
        return Wind.ofSeed(level.getSeed() + level.dimension().location().hashCode());
    }

    // ---- 读

    /** pos 所在区块现在的污染量。规则关闭、客户端、区块没加载时都是 CLEAN。 */
    public static Load at(Level level, BlockPos pos) {
        return level instanceof ServerLevel server && enabled(level) ? stored(server, new ChunkPos(pos)) : Load.CLEAN;
    }

    /** 不看规则开关的存量（调试命令和测试用）。空气里的记在区块上，水里的问 {@link Waters}，区块没加载也有。 */
    public static Load stored(ServerLevel level, ChunkPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        Load air = Load.CLEAN;
        if (chunk != null && chunk.hasData(EnvironmentModule.POLLUTION.get())) {
            PollutionData data = chunk.getData(EnvironmentModule.POLLUTION.get());
            air = data.settle(level.getGameTime());
            if (air.wastewater() > 0 || air.nutrients() > 0 || air.mercury() > 0) {
                // Worlds from before the water had a ledger of its own kept these on the chunk: hand them over, once.
                data.load = new Load(air.acidGas(), air.dust(), 0, air.solidWaste(), air.lead(), air.arsenic(), 0, 0);
                chunk.setUnsaved(true);
                BlockPos middle = pos.getMiddleBlockPosition(level.getSeaLevel());
                Waters.foul(level, middle, acid(air.wastewater()), quicksilver(air.mercury()), air.nutrients());
                air = data.load;
            }
        }
        WaterLedger.Reading water = Waters.read(level, pos);
        double waste = waterUnits(water.dissolved(), water.solids());
        double mercury = mercuryIn(water.dissolved()) + mercuryIn(water.solids());
        double nutrients = water.nutrients() + com.trtr.process.Nutrients.of(water.dissolved()).algae();
        return waste <= 0 && mercury <= 0 && nutrients <= 0 ? air
                : new Load(air.acidGas(), air.dust(), waste, air.solidWaste(), air.lead(), air.arsenic(), nutrients, mercury);
    }

    /** 水里的东西算多少废水当量：溶着的酸碱、重金属、有机物，加上泥渣（重金属只溶出一成）。汞另记。 */
    private static double waterUnits(Mixture dissolved, Mixture solids) {
        if (dissolved.isEmpty() && solids.isEmpty()) return 0;
        Mixture clean = dissolved.filter(substance -> !WaterLedger.mercury(substance));
        Mixture mud = solids.filter(substance -> !WaterLedger.mercury(substance));
        return wasteUnits(Solution.of(0, clean, dissolved.temperatureK())) + PollutionRules.tailingsUnits(heavyMetals(mud), mud.totalMoles());
    }

    /** units 份废水当量的酸水：硫酸，每 mol 两份。酸性矿水就是它。 */
    private static Mixture acid(double units) {
        return Mixture.empty(com.trtr.chem.Heat.AMBIENT_K).plus(com.trtr.chem.FluidSubstances.SULFURIC_ACID, units / 2);
    }

    private static Mixture quicksilver(double mol) {
        return Mixture.empty(com.trtr.chem.Heat.AMBIENT_K).plus(com.trtr.chem.LeadSilverSubstances.MERCURY, mol);
    }

    // ---- 写

    private static boolean change(ServerLevel level, int chunkX, int chunkZ, java.util.function.UnaryOperator<Load> change) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) {
            return false;
        }
        PollutionData data = chunk.getData(EnvironmentModule.POLLUTION.get());
        data.load = change.apply(data.settle(level.getGameTime()));
        chunk.setUnsaved(true);
        return true;
    }

    /** 一份气体到了露天（Atmosphere 的露天监听口调这里）：按物质归类，顺风分给最多 3 个区块。 */
    public static void emit(ServerLevel level, BlockPos pos, Mixture gas) {
        if (!enabled(level)) {
            return;
        }
        double acid = 0;
        double dust = 0;
        double lead = 0;
        double arsenic = 0;
        for (Map.Entry<Substance, Double> entry : gas.asMap().entrySet()) {
            Substance substance = entry.getKey();
            Map<Element, Integer> atoms = substance.formula().atoms();
            int pb = atoms.getOrDefault(Element.PB, 0);
            int as = atoms.getOrDefault(Element.AS, 0);
            boolean toxic = pb > 0 || as > 0 || atoms.containsKey(Element.HG);
            Kind kind = PollutionRules.classify(substance.id(), GasRules.isFume(substance), toxic);
            if (kind == Kind.ACID_GAS) {
                acid += entry.getValue();
            } else if (kind == Kind.DUST) {
                dust += entry.getValue();
                lead += pb * entry.getValue();
                arsenic += as * entry.getValue();
            }
        }
        addAirborne(level, pos, acid, dust, lead, arsenic);
    }

    /** 直接加气载污染（mol），顺风扩散。 */
    public static void addAirborne(ServerLevel level, BlockPos pos, double acid, double dust, double lead, double arsenic) {
        if (!enabled(level) || acid + dust <= 0) {
            return;
        }
        double[] shares = PollutionRules.windShares(level.isRaining());
        Wind wind = wind(level);
        ChunkPos source = new ChunkPos(pos);
        for (int i = 0; i < shares.length; i++) {
            double share = shares[i];
            if (share > 0) {
                change(level, source.x + wind.dx * i, source.z + wind.dz * i, load -> load.plusAirborne(acid * share, dust * share,
                        lead * share, arsenic * share));
            }
        }
    }

    /** 弄脏水的有机物（酚、焦油）：物质 → 每 mol 折多少废水当量。有机模块登记（docs/038 后果）。 */
    private static final Map<Substance, Double> WATER_FOULERS = new java.util.concurrent.ConcurrentHashMap<>();

    /** 扩展点：登记一种倒进水里按 unitsPerMol 记废水的物质。 */
    public static void registerWaterFouler(Substance substance, double unitsPerMol) {
        WATER_FOULERS.put(substance, unitsPerMol);
    }

    /** 一份液体的废水当量：酸碱当量 + 溶着的重金属 + 悬浮物 + 登记过的有机物。清水是 0。 */
    public static double wasteUnits(Solution solution) {
        double fouled = 0;
        for (Map.Entry<Substance, Double> entry : solution.solutes().asMap().entrySet()) {
            fouled += WATER_FOULERS.getOrDefault(entry.getKey(), 0.0) * entry.getValue();
        }
        return PollutionRules.wasteUnits(solution.acidEquivalents(), heavyMetals(solution.solutes()),
                solution.suspended().totalMoles()) + fouled;
    }

    /** 一份固体里的重金属原子数（mol）。 */
    public static double heavyMetals(Mixture mixture) {
        double total = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            for (Map.Entry<Element, Integer> atom : entry.getKey().formula().atoms().entrySet()) {
                if (PollutionRules.HEAVY_METALS.contains(atom.getKey().name())) {
                    total += atom.getValue() * entry.getValue();
                }
            }
        }
        return total;
    }

    /** 一份液体倒在 pos（地面或水里）。返回它算多少废水当量。 */
    public static double spill(ServerLevel level, BlockPos pos, Solution solution) {
        Waters.discharge(level, pos, enabled(level) ? solution : Solution.water(solution.waterMb()).atTemperature(solution.temperatureK()));
        return wasteUnits(solution);
    }

    /** 一份东西里的汞原子数，mol。硫化汞（朱砂）不溶，不算。 */
    private static double mercuryIn(Mixture mixture) {
        double total = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            if (!entry.getKey().id().equals("cinnabar")) total += entry.getKey().formula().atoms().getOrDefault(Element.HG, 0) * entry.getValue();
        }
        return total;
    }

    /** 汞进了水（汞槽的流失、倒掉的含汞废液）：顺水走，沉在底泥里很久不散，进鱼、进人（{@link MercuryTaint}）。 */
    public static void addMercury(ServerLevel level, BlockPos pos, double mol) {
        if (enabled(level) && mol > 0) {
            foul(level, pos, EMPTY, quicksilver(mol), 0);
        }
    }

    private static final Mixture EMPTY = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);

    private static void foul(ServerLevel level, BlockPos pos, Mixture dissolved, Mixture solids, double nutrients) {
        Waters.foul(level, pos, dissolved, solids, nutrients);
    }

    /** 从 pos 那里的水里沉下最多 mol 的汞。返回实际沉下的量。 */
    public static double removeMercury(ServerLevel level, BlockPos pos, double mol) {
        return mol <= 0 ? 0 : Waters.cleanse(level, new ChunkPos(pos), substance -> WaterLedger.mercury(substance) && !substance.id().equals("cinnabar"),
                (dissolved, solids) -> mercuryIn(dissolved) + mercuryIn(solids), mol);
    }

    /** 加废水，按酸水记（酸性矿水；说不清成分的）。倒在河里的随水走，倒在地上的往低处渗（{@link Waters}）。 */
    public static void addWastewater(ServerLevel level, BlockPos pos, double units) {
        if (enabled(level) && units > 0) {
            foul(level, pos, acid(units), EMPTY, 0);
        }
    }

    /** 加碱水（赤泥里的残碱），按烧碱记，units 份废水当量。 */
    public static void addAlkali(ServerLevel level, BlockPos pos, double units) {
        if (enabled(level) && units > 0) {
            foul(level, pos, EMPTY.plus(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE, units), EMPTY, 0);
        }
    }

    /** 泥渣进了水：尾矿、淘砂搅起的泥。 */
    public static void addSludge(ServerLevel level, BlockPos pos, Mixture solids) {
        if (enabled(level) && !solids.isEmpty()) {
            foul(level, pos, EMPTY, solids, 0);
        }
    }

    /** 搅浑的泥，units 份废水当量。 */
    public static void addMud(ServerLevel level, BlockPos pos, double units) {
        addSludge(level, pos, EMPTY.plus(TRTRSubstances.SILICA, units / PollutionRules.SUSPENDED_WASTE_WEIGHT));
    }

    /** 加肥分，折成氮的 mol（{@link com.trtr.process.Nutrients#algae}）：同废水一样顺水走，多了就是藻华。溶在液体里的不用另加，{@link #stored} 照成分算。 */
    public static void addNutrients(ServerLevel level, BlockPos pos, double amount) {
        if (enabled(level) && amount > 0) {
            foul(level, pos, EMPTY, EMPTY, amount);
        }
    }

    /** 从 pos 那里的水里去掉最多 units 的废水（中和、沉淀）。返回实际去掉的量。 */
    public static double removeWastewater(ServerLevel level, BlockPos pos, double units) {
        return units <= 0 ? 0 : Waters.cleanse(level, new ChunkPos(pos), substance -> !WaterLedger.mercury(substance), Pollution::waterUnits, units);
    }

    /** 让一个区块的污染多过 days 个游戏日（调试命令和测试用；平时衰减按游戏刻自动结算）。 */
    public static void age(ServerLevel level, ChunkPos pos, double days) {
        change(level, pos.x, pos.z, load -> PollutionRules.decay(load, days));
        Waters.age(level, pos, days);
    }

    /** 清掉一个区块的全部污染记录。 */
    public static void clear(ServerLevel level, ChunkPos pos) {
        change(level, pos.x, pos.z, load -> Load.CLEAN);
        Waters.clear(level, pos);
        Long2LongOpenHashMap surveyed = SURVEYED.get(level);
        if (surveyed != null) {
            surveyed.remove(pos.toLong());
        }
    }

    // ---- 清点：废渣个数、硫化物废渣放气、淋湿的黄铁矿流酸水

    /** 到时候了就清点一次（每个区块至多 {@link #SURVEY_INTERVAL_TICKS} 一次）。区块没加载或还没到时候返回 null。 */
    static Survey surveyIfDue(ServerLevel level, ChunkPos pos) {
        Long2LongOpenHashMap surveyed = SURVEYED.computeIfAbsent(level, key -> new Long2LongOpenHashMap());
        long now = level.getGameTime();
        long key = pos.toLong();
        long last = surveyed.containsKey(key) ? surveyed.get(key) : now - SURVEY_INTERVAL_TICKS;
        if (now - last < SURVEY_INTERVAL_TICKS) {
            return null;
        }
        if (surveyed.size() > 4096) {
            surveyed.clear();
        }
        surveyed.put(key, now);
        return survey(level, pos, Math.min(now - last, 2L * SURVEY_INTERVAL_TICKS) / 20.0);
    }

    /**
     * 清点一个区块，并结算 seconds 秒的缓慢来源：废渣方块数记为固体废物；硫化物废渣放 H2S（交给 Atmosphere）；
     * 最上面一层淋湿的黄铁矿、含硫煤流出酸性矿水。先看各区段的调色板，没有相关方块的区段不逐格扫。
     */
    public static Survey survey(ServerLevel level, ChunkPos pos, double seconds) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        if (chunk == null || !enabled(level)) {
            return null;
        }
        int[] counts = new int[2];
        BlockPos sulfideAt = null;
        boolean acidRock = false;
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (section.hasOnlyAir() || !section.maybeHas(Pollution::relevant)) {
                continue;
            }
            acidRock |= section.maybeHas(state -> state.is(ACID_GENERATING));
            int before = counts[1];
            section.getStates().count((state, count) -> {
                if (state.is(WASTE_SULFIDE)) {
                    counts[1] += count;
                } else if (state.is(WASTE_SOLID)) {
                    counts[0] += count;
                }
            });
            if (counts[1] > before && sulfideAt == null) {
                sulfideAt = find(chunk, section, chunk.getSectionYFromSectionIndex(index));
            }
        }
        List<BlockPos> seeps = acidRock ? wetAcidRock(level, chunk) : List.of();
        int wet = seeps.size();
        int solid = counts[0] + counts[1];
        if (solid != (int) Math.round(stored(level, pos).solidWaste())) {
            change(level, pos.x, pos.z, load -> load.withSolidWaste(solid));
        }
        for (BlockPos seep : seeps) addWastewater(level, seep, PollutionRules.drainage(1, seconds));
        if (sulfideAt != null) {
            com.trtr.integration.ReactionWatch.near(level, sulfideAt, EnvironmentSubstances.SULFIDE_WASTE_WEATHERING);
            Atmosphere.release(level, sulfideAt.above(), EnvironmentSubstances.HYDROGEN_SULFIDE,
                    PollutionRules.sulfideGas(counts[1], seconds));
        }
        return new Survey(solid, counts[1], wet);
    }

    private static boolean relevant(BlockState state) {
        return state.is(WASTE_SOLID) || state.is(WASTE_SULFIDE) || state.is(ACID_GENERATING);
    }

    private static BlockPos find(LevelChunk chunk, LevelChunkSection section, int sectionY) {
        for (int y = 15; y >= 0; y--) {
            for (int z = 0; z < 16; z++) {
                for (int x = 0; x < 16; x++) {
                    if (section.getBlockState(x, y, z).is(WASTE_SULFIDE)) {
                        return new BlockPos(chunk.getPos().getMinBlockX() + x, sectionY * 16 + y, chunk.getPos().getMinBlockZ() + z);
                    }
                }
            }
        }
        return null;
    }

    /** 每一列最上面那块实心方块：是产酸岩石，而且淋着雨或挨着水，就算一块。返回每块的酸水流到哪里：挨着的水，没有就是石头面上。 */
    private static List<BlockPos> wetAcidRock(ServerLevel level, LevelChunk chunk) {
        List<BlockPos> wet = new java.util.ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                cursor.set(chunk.getPos().getMinBlockX() + x, y, chunk.getPos().getMinBlockZ() + z);
                if (!chunk.getBlockState(cursor).is(ACID_GENERATING)) continue;
                BlockPos beside = Waters.beside(level, cursor);
                if (beside != null && beside.getY() >= y) wet.add(beside);
                else if (level.isRainingAt(cursor.above())) wet.add(cursor.above().immutable());
            }
        }
        return wet;
    }

    // ---- 后果

    /** 这块耕地浇的是不是附近的水（湿着，而且四格内有水；只靠雨水的不算）。 */
    public static boolean irrigated(Level level, BlockPos farmland) {
        BlockState state = level.getBlockState(farmland);
        if (!state.is(Blocks.FARMLAND) || state.getValue(FarmBlock.MOISTURE) <= 0) {
            return false;
        }
        for (BlockPos near : BlockPos.betweenClosed(farmland.offset(-FARMLAND_WATER_RANGE, 0, -FARMLAND_WATER_RANGE),
                farmland.offset(FARMLAND_WATER_RANGE, 1, FARMLAND_WATER_RANGE))) {
            if (level.isLoaded(near) && level.getFluidState(near).is(FluidTags.WATER)) {
                return true;
            }
        }
        return false;
    }

    /** 这块耕地上作物产量的乘数（熏害、脏水灌溉；不含 pH 漂移，那一项见 {@link #soilPhShift}）。 */
    public static double cropFactor(Level level, BlockPos farmland) {
        Load load = at(level, farmland);
        return load == Load.CLEAN ? 1 : PollutionRules.cropFactor(load, irrigated(level, farmland));
    }

    /** 这块耕地的 pH 因污染偏了多少（负数或 0）。 */
    public static double soilPhShift(Level level, BlockPos farmland) {
        Load load = at(level, farmland);
        return load == Load.CLEAN ? 0 : PollutionRules.soilPhShift(load, irrigated(level, farmland));
    }

    /** pos 处水的 pH：舀起来是多少就是多少；地里渗过来的酸水没进到这一格，也看得出来。 */
    public static double waterPh(Level level, BlockPos pos) {
        double around = PollutionRules.waterPh(at(level, pos));
        if (!(level instanceof ServerLevel server) || !enabled(level)) return around;
        Solution dipped = Waters.sample(server, pos);
        double here = dipped.isEmpty() ? 7 : dipped.pH();
        return Math.abs(here - 7) > Math.abs(around - 7) ? here : around;
    }

    /** pos 处裸铁生锈速度的倍数（1 = 平常）。生锈机制接这里。 */
    public static double rustFactor(Level level, BlockPos pos) {
        return PollutionRules.rustFactor(at(level, pos));
    }

    /** pos 处鱼还剩几成。 */
    public static double fishFactor(Level level, BlockPos pos) {
        return PollutionRules.fishFactor(at(level, pos));
    }

    /** "无烟城"的判据：pos 周围 5×5 个区块（已加载的）四个量全在起点以下。 */
    public static boolean smokeless(ServerLevel level, BlockPos pos) {
        ChunkPos centre = new ChunkPos(pos);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (!stored(level, new ChunkPos(centre.x + dx, centre.z + dz)).clean()) {
                    return false;
                }
            }
        }
        return true;
    }

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    private Pollution() {}
}
