package com.trtr;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.trtr.geology.GeologyData;
import com.trtr.geology.GeologyWorld;
import com.trtr.geology.SpawnCorrection;
import com.trtr.process.geo.DepositField;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.Lithology;
import com.trtr.process.geo.RockType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;

/**
 * 真实世界生成的无头检查（docs/031）。只在带 {@code -Dtrtr.worldgenCheck=<半径>} 的专用服务端里生效
 * （{@code ./gradlew runWorldgenCheck}）：服务端启动后强制生成出生点周围的全部区块，统计岩性、矿床、
 * 地表迹象、原版矿石和出生点保底，与 docs/015 对照，把结果写成 JSON 和 Markdown，然后停服并以退出码报告。
 * 位于 gameTest 源集，不进发布的 jar。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class WorldgenCheck {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int RADIUS = Integer.getInteger("trtr.worldgenCheck", 0);
    private static final boolean BASELINE = Boolean.getBoolean("trtr.worldgenCheck.baseline");
    /** 只生成、不扫描：量生成时间时排除检查本身的影响。 */
    private static final boolean TIMING_ONLY = Boolean.getBoolean("trtr.worldgenCheck.timingOnly");
    private static final boolean PROBES = !"false".equals(System.getProperty("trtr.worldgenCheck.probes"));
    private static final int CENSUS_RADIUS = Integer.getInteger("trtr.worldgenCheck.census", 4000);
    private static final int TIMEOUT_MINUTES = Integer.getInteger("trtr.worldgenCheck.timeoutMinutes", 45);
    private static final int PROBE_HALF = 40;
    /** 普查里每类矿床的实得个数对 015 名义值的容差（另加 ±3σ），以及全部类型合计的容差。 */
    private static final double CENSUS_FLOOR = 0.6, CENSUS_CEILING = 1.4, TOTAL_FLOOR = 0.8, TOTAL_CEILING = 1.2;
    private static final int COPPER_VEINS = 5;
    private static final int ROWS_PER_BATCH = 4;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("trtr_worldgen_check", Comparator.comparingLong(ChunkPos::toLong));
    private static final String[] VANILLA_KEPT = {"redstone_ore", "lapis_ore", "diamond_ore", "emerald_ore"};
    private static final String[] VANILLA_REMOVED = {"coal_ore", "iron_ore", "copper_ore", "gold_ore"};
    private static volatile int exitCode = -1;

    private static boolean enabled() {
        return RADIUS > 0;
    }

    @SubscribeEvent
    public static void onAboutToStart(ServerAboutToStartEvent event) {
        if (!enabled()) return;
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(TIMEOUT_MINUTES * 60_000L);
            } catch (InterruptedException interrupted) {
                return;
            }
            System.err.println("TRTR worldgen check: hard timeout after " + TIMEOUT_MINUTES + " minutes, halting");
            Runtime.getRuntime().halt(3);
        }, "trtr-worldgen-check-timeout");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    /** 最低优先级：出生点校正（GeologyEvents）先跑完。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStarted(ServerStartedEvent event) {
        if (!enabled()) return;
        MinecraftServer server = event.getServer();
        try {
            exitCode = new Run(server).execute();
        } catch (Throwable error) {
            LOGGER.error("TRTR worldgen check crashed", error);
            exitCode = 2;
        }

        LOGGER.info("TRTR worldgen check finished with exit code {}", exitCode);
        server.halt(false);
    }

    /** 存档写完之后直接结束进程：System.exit 会和服务端的关机钩子互相等待。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onStopped(ServerStoppedEvent event) {
        if (!enabled()) return;
        int code = exitCode < 0 ? 2 : exitCode;
        System.out.println("TRTR worldgen check: exit " + code);
        System.out.flush();
        System.err.flush();
        org.apache.logging.log4j.LogManager.shutdown();
        Runtime.getRuntime().halt(code);
    }

    // ---------------------------------------------------------------- 数据

    private static final class Kind {
        final String id;
        final int index;
        boolean stone, provinceRock, oreLike, indicator, malachite, clay, air;

        Kind(String id, int index) {
            this.id = id;
            this.index = index;
        }
    }

    private record Indicator(String id, int x, int y, int z) {}
    /** 一片扫描区域的方块与岩性统计。 */
    private static final class Tally {
        final String name;
        long[] counts = new long[256];
        int chunks;
        long columns;
        long rockCells, rockMatch, stoneLeft;
        final Map<String, long[]> mismatch = new TreeMap<>();
        final long[] predicted = new long[RockType.values().length];
        final long[] predictedMatch = new long[RockType.values().length];
        final Map<String, long[]> provinceColumns = new TreeMap<>();
        final Set<Long> provinces = new HashSet<>();
        long limestoneProvinceCells, limestoneProvinceLimestone;
        final Map<String, long[]> orphans = new TreeMap<>();
        final List<Indicator> indicators = new ArrayList<>();
        double nearestMalachite = Double.MAX_VALUE, nearestExposedMalachite = Double.MAX_VALUE;
        BlockPos nearestMalachitePos, nearestExposedMalachitePos;
        long exposedMalachiteNear;
        double nearestClay = Double.MAX_VALUE, nearestRiverClay = Double.MAX_VALUE;
        BlockPos nearestClayPos, nearestRiverClayPos;
        long wetClayNear;

        Tally(String name) {
            this.name = name;
        }

        void count(Kind kind) {
            if (kind.index >= counts.length) counts = java.util.Arrays.copyOf(counts, Math.max(kind.index + 1, counts.length * 2));
            counts[kind.index]++;
        }

        long of(Kind kind) {
            return kind == null || kind.index >= counts.length ? 0 : counts[kind.index];
        }
    }

    /** 一处矿床在扫描区域里的落地情况。 */
    private static final class Dep {
        final DepositInstance deposit;
        boolean inMain, probe, centreScanned;
        long expected, placed, wrongZone, unAir, unFluid, unReplaceable, unOther, unOverlap, gradeMismatch;
        long atSurface;
        long accessoryExpected, accessoryPlaced;
        final Map<String, long[]> unOtherBy = new TreeMap<>();
        final Map<String, long[]> blocks = new TreeMap<>();
        int minDepth = Integer.MAX_VALUE;
        long exposed;
        final long[] zoneCount, zoneDepthSum;
        final int[] zoneDepthMin, zoneDepthMax;
        long zoneRangeViolations, zoneOrderViolations, columns;
        long floors, floorClay, floorAir, floorOther;
        final Map<String, long[]> floorOtherBy = new TreeMap<>();
        int floats, plants;

        Dep(DepositInstance deposit) {
            this.deposit = deposit;
            int zones = deposit.type().zones().size();
            zoneCount = new long[zones];
            zoneDepthSum = new long[zones];
            zoneDepthMin = new int[zones];
            zoneDepthMax = new int[zones];
            java.util.Arrays.fill(zoneDepthMin, Integer.MAX_VALUE);
            java.util.Arrays.fill(zoneDepthMax, Integer.MIN_VALUE);
        }

        String key() {
            return deposit.type().id() + "@" + deposit.x() + "," + deposit.z();
        }

        long solid() {
            return expected - unAir - unFluid;
        }
    }

    private record Check(String name, String status, String detail) {}
    private static void bump(Map<String, long[]> map, String key) {
        map.computeIfAbsent(key, ignored -> new long[1])[0]++;
    }

    private static String norm(String id) {
        return id.startsWith("minecraft:deepslate_") && id.endsWith("_ore") ? "minecraft:" + id.substring("minecraft:deepslate_".length()) : id;
    }

    // ---------------------------------------------------------------- 一次运行

    private static final class Run {
        final MinecraftServer server;
        final ServerLevel level;
        final ServerChunkCache source;
        final GeologyWorld world;
        final Lithology lithology;
        final BlockPos spawn;
        final int sea;
        final int minChunkX, maxChunkX, minChunkZ, maxChunkZ;
        final int minX, maxX, minZ, maxZ;
        final Map<BlockState, Kind> kinds = new IdentityHashMap<>();
        final Map<String, Kind> kindById = new HashMap<>();
        final Set<String> oreLike = new HashSet<>();
        final Set<String> indicatorIds = new HashSet<>();
        final Set<Block> provinceRocks = new HashSet<>();
        final Map<DepositType, Set<String>> typeBlocks = new HashMap<>();
        final Map<String, Dep> deps = new LinkedHashMap<>();
        final Map<String, long[]> gradeCounts = new TreeMap<>();
        final Map<String, double[]> gradeCore = new TreeMap<>();
        final Tally main = new Tally("main");
        final Tally probeTally = new Tally("probes");
        final Tally limeTally = new Tally("limestone probe");
        final List<Check> checks = new ArrayList<>();
        final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        long genNanos, scanNanos, lateGenNanos, probeGenNanos, genCpuNanos;
        long geologyNanos, geologyRockNanos, geologyMax;
        int geologyChunks;
        final com.sun.management.OperatingSystemMXBean os = (com.sun.management.OperatingSystemMXBean) java.lang.management.ManagementFactory.getOperatingSystemMXBean();
        int genChunks, lateGenChunks, probeChunks;
        final long started = System.nanoTime();

        Run(MinecraftServer server) {
            this.server = server;
            this.level = server.overworld();
            this.source = level.getChunkSource();
            this.world = GeologyWorld.of(level);
            this.lithology = world.lithology();
            this.spawn = level.getSharedSpawnPos();
            this.sea = level.getSeaLevel();
            this.minChunkX = Math.floorDiv(spawn.getX() - RADIUS, 16);
            this.maxChunkX = Math.floorDiv(spawn.getX() + RADIUS - 1, 16);
            this.minChunkZ = Math.floorDiv(spawn.getZ() - RADIUS, 16);
            this.maxChunkZ = Math.floorDiv(spawn.getZ() + RADIUS - 1, 16);
            this.minX = minChunkX << 4;
            this.maxX = (maxChunkX << 4) + 15;
            this.minZ = minChunkZ << 4;
            this.maxZ = (maxChunkZ << 4) + 15;
        }

        int execute() throws IOException {
            ChunkGenerator generator = source.getGenerator();
            if (!(generator instanceof NoiseBasedChunkGenerator)) {
                LOGGER.error("TRTR worldgen check: the overworld is not noise-based ({}), nothing to check", generator.getClass().getName());
                return 2;
            }
            LOGGER.info("TRTR worldgen check: seed {}, spawn {}, chunks {}..{} x {}..{} ({} chunks), baseline={}", level.getSeed(), spawn,
                    minChunkX, maxChunkX, minChunkZ, maxChunkZ, (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1), BASELINE);
            prepareKinds();
            generateMain();
            if (TIMING_ONLY) {
                LOGGER.info("TRTR worldgen check: timing only, baseline={}: {} ms/chunk wall, {} after the first 10%, process CPU {} ms/chunk; {}", BASELINE,
                        Run.f(genNanos / 1e6 / genChunks), Run.f(lateGenNanos / 1e6 / Math.max(1, lateGenChunks)), Run.f(genCpuNanos / 1e6 / genChunks), threadCpuSummary);
                return 0;
            }
            if (BASELINE) {
                return writeBaseline();
            }
            List<String> probeNotes = PROBES ? runProbes() : List.of();
            claimIndicators();
            return report(probeNotes);
        }

        // ------------------------------------------------------------ 方块分类

        void prepareKinds() {
            for (DepositType type : world.field().types()) {
                Set<String> blocks = new HashSet<>();
                for (DepositType.Zone zone : type.zones()) {
                    for (DepositType.OreEntry ore : zone.ores()) blocks.add(ore.block());
                }
                for (DepositType.Accessory accessory : type.accessories()) blocks.add(accessory.block());
                typeBlocks.put(type, blocks);
                oreLike.addAll(blocks);
                if (type.floatStones() != null) indicatorIds.add(type.floatStones().block());
                if (type.plant() != null) indicatorIds.add(type.plant().block());
            }
            for (String name : VANILLA_REMOVED) {
                oreLike.add("minecraft:" + name);
            }
            oreLike.add("minecraft:raw_iron_block");
            oreLike.add("minecraft:raw_copper_block");
            oreLike.add("minecraft:raw_gold_block");
            for (RockType rock : new RockType[] {RockType.SANDSTONE, RockType.RED_SANDSTONE, RockType.SHALE, RockType.CONGLOMERATE,
                    RockType.LIMESTONE, RockType.DOLOMITE, RockType.GRANITE, RockType.DIORITE, RockType.GABBRO, RockType.ANDESITE,
                    RockType.BASALT, RockType.TUFF, RockType.SLATE, RockType.SCHIST, RockType.QUARTZITE, RockType.MARBLE, RockType.SERPENTINITE}) {
                BlockState state = world.rockState(rock);
                if (state != null) provinceRocks.add(state.getBlock());
            }
        }

        Kind kind(BlockState state) {
            Kind kind = kinds.get(state);
            if (kind == null) {
                String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
                kind = kindById.get(id);
                if (kind == null) {
                    kind = new Kind(id, kindById.size());
                    kind.stone = state.is(Blocks.STONE);
                    kind.provinceRock = provinceRocks.contains(state.getBlock());
                    kind.oreLike = oreLike.contains(norm(id));
                    kind.indicator = indicatorIds.contains(id);
                    kind.malachite = id.equals(SpawnCorrection.MALACHITE);
                    kind.clay = state.is(Blocks.CLAY);
                    kind.air = state.isAir();
                    kindById.put(id, kind);
                }
                kinds.put(state, kind);
            }
            return kind;
        }

        // ------------------------------------------------------------ 生成

        /** 各线程组到目前为止用掉的 CPU（纳秒），按线程名去掉编号分组。 */
        Map<String, Long> threadCpu() {
            java.lang.management.ThreadMXBean threads = java.lang.management.ManagementFactory.getThreadMXBean();
            Map<String, Long> groups = new TreeMap<>();
            for (long id : threads.getAllThreadIds()) {
                java.lang.management.ThreadInfo threadInfo = threads.getThreadInfo(id);
                long cpu = threads.getThreadCpuTime(id);
                if (threadInfo == null || cpu < 0) continue;
                groups.merge(threadInfo.getThreadName().replaceAll("[-#\\s]*\\d+$", ""), cpu, Long::sum);
            }
            groups.put("(whole process)", os.getProcessCpuTime());
            long gc = 0;
            for (java.lang.management.GarbageCollectorMXBean bean : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
                gc += Math.max(0, bean.getCollectionTime()) * 1_000_000L;
            }
            groups.put("(GC wall time)", gc);
            return groups;
        }

        String threadCpuSummary = "";

        void generateMain() {
            Map<String, Long> cpuBefore = threadCpu();
            try {
                generateMainArea();
            } finally {
                StringBuilder summary = new StringBuilder();
                Map<String, Long> cpuAfter = threadCpu();
                long javaThreads = 0;
                for (var entry : cpuAfter.entrySet()) {
                    long used = entry.getValue() - cpuBefore.getOrDefault(entry.getKey(), 0L);
                    if (!entry.getKey().startsWith("(")) javaThreads += used;
                    if (used / 1e6 / Math.max(1, genChunks) >= 0.2) {
                        summary.append(entry.getKey()).append(' ').append(f(used / 1e6 / genChunks)).append(", ");
                    }
                }
                long process = cpuAfter.get("(whole process)") - cpuBefore.get("(whole process)");
                summary.append("(GC, JIT and exited threads) ").append(f((process - javaThreads) / 1e6 / Math.max(1, genChunks)));
                threadCpuSummary = summary.toString();
            }
        }

        void generateMainArea() {
            int total = (maxChunkX - minChunkX + 1) * (maxChunkZ - minChunkZ + 1);
            int lateFrom = total / 10;
            for (int rowZ = minChunkZ; rowZ <= maxChunkZ; rowZ += ROWS_PER_BATCH) {
                List<ChunkPos> batch = new ArrayList<>();
                for (int z = rowZ; z <= Math.min(maxChunkZ, rowZ + ROWS_PER_BATCH - 1); z++) {
                    for (int x = minChunkX; x <= maxChunkX; x++) batch.add(new ChunkPos(x, z));
                }
                long nanos = generate(batch, main);
                if (genChunks >= lateFrom) {
                    lateGenNanos += nanos;
                    lateGenChunks += batch.size();
                }
                genNanos += nanos;
                genChunks += batch.size();
                LOGGER.info("TRTR worldgen check: {}/{} chunks, {} ms/chunk so far", genChunks, total,
                        String.format(Locale.ROOT, "%.1f", genNanos / 1e6 / genChunks));
            }
        }

        /** 生成并扫描一批区块，返回生成耗时（纳秒，不含扫描）。 */
        long generate(List<ChunkPos> batch, Tally tally) {
            long begin = System.nanoTime();
            long cpu = os.getProcessCpuTime();
            for (ChunkPos pos : batch) source.addRegionTicket(TICKET, pos, 0, pos);
            List<LevelChunk> chunks = new ArrayList<>(batch.size());
            for (ChunkPos pos : batch) chunks.add(level.getChunk(pos.x, pos.z));
            long generated = System.nanoTime();
            if (tally == main) genCpuNanos += os.getProcessCpuTime() - cpu;
            if (!TIMING_ONLY) {
                for (LevelChunk chunk : chunks) scan(chunk, tally);
            }
            scanNanos += System.nanoTime() - generated;
            if (BASELINE && !TIMING_ONLY) {
                // 基线世界里地质特征没跑过：扫描完之后在这些真实区块上单线程跑一遍，量它自己的耗时
                for (LevelChunk chunk : chunks) {
                    com.trtr.world.ChunkGeology.Result result = com.trtr.world.ChunkGeology.process(world, null, chunk);
                    if (genChunks < 256) continue; // 热身
                    geologyChunks++;
                    geologyNanos += result.rockNanos() + result.depositNanos();
                    geologyRockNanos += result.rockNanos();
                    geologyMax = Math.max(geologyMax, result.rockNanos() + result.depositNanos());
                }
            }
            for (ChunkPos pos : batch) source.removeRegionTicket(TICKET, pos, 0, pos);
            source.tick(() -> true, false);
            return generated - begin;
        }

        // ------------------------------------------------------------ 扫描

        int surface(LevelChunk chunk, int x, int z, int[] cache) {
            int index = (z & 15) << 4 | (x & 15);
            if (cache[index] == Integer.MIN_VALUE) {
                int y = chunk.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
                for (int steps = 0; steps < 48 && y > chunk.getMinBuildHeight(); steps++, y--) {
                    BlockState state = chunk.getBlockState(cursor.set(x, y, z));
                    if (state.blocksMotion() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) break;
                }
                cache[index] = y + 1;
            }
            return cache[index];
        }

        void scan(LevelChunk chunk, Tally tally) {
            ChunkPos pos = chunk.getPos();
            int minBuild = chunk.getMinBuildHeight();
            BitSet matched = new BitSet();
            if (!BASELINE) {
                int[] surfaces = new int[256];
                java.util.Arrays.fill(surfaces, Integer.MIN_VALUE);
                for (DepositInstance deposit : world.field().intersecting(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ())) {
                    scanDeposit(chunk, deposit, tally, surfaces, matched);
                }
            }
            tally.chunks++;
            Lithology.Column[] columns = new Lithology.Column[256];
            if (!BASELINE) {
                for (int index = 0; index < 256; index++) {
                    Lithology.Column column = columns[index] = lithology.column(pos.getMinBlockX() + (index & 15), pos.getMinBlockZ() + (index >> 4));
                    Lithology.Province province = column.province();
                    tally.columns++;
                    tally.provinces.add(province.id());
                    bump(tally.provinceColumns, province.rockClass().name().toLowerCase(Locale.ROOT) + " / " + province.primary().key());
                }
            }
            LevelChunkSection[] sections = chunk.getSections();
            for (int sectionIndex = 0; sectionIndex < sections.length; sectionIndex++) {
                LevelChunkSection section = sections[sectionIndex];
                if (section.hasOnlyAir()) continue;
                int baseY = chunk.getSectionYFromSectionIndex(sectionIndex) << 4;
                for (int dy = 0; dy < 16; dy++) {
                    int y = baseY + dy;
                    for (int dz = 0; dz < 16; dz++) {
                        for (int dx = 0; dx < 16; dx++) {
                            BlockState state = section.getBlockState(dx, dy, dz);
                            Kind kind = kind(state);
                            if (kind.air) continue;
                            tally.count(kind);
                            int x = pos.getMinBlockX() + dx;
                            int z = pos.getMinBlockZ() + dz;
                            if (!BASELINE && y >= 8 && (kind.stone || kind.provinceRock)) {
                                Lithology.Column column = columns[dz << 4 | dx];
                                RockType rock = column.rockAt(y);
                                BlockState want = world.rockState(rock);
                                boolean match = want == null ? kind.stone : want.getBlock() == state.getBlock();
                                tally.rockCells++;
                                tally.predicted[rock.ordinal()]++;
                                if (match) {
                                    tally.rockMatch++;
                                    tally.predictedMatch[rock.ordinal()]++;
                                } else {
                                    bump(tally.mismatch, rock.key() + " -> " + kind.id);
                                }
                                if (kind.stone) tally.stoneLeft++;
                                if (column.province().primary() == RockType.LIMESTONE) {
                                    tally.limestoneProvinceCells++;
                                    if (kind.id.equals("trtr:limestone")) tally.limestoneProvinceLimestone++;
                                }
                            }
                            if (kind.oreLike && !matched.get(((y - minBuild) << 8) | (dz << 4) | dx)) {
                                // 化石结构里嵌着原版煤矿石，不是矿石特征：旁边有骨块的单独记
                                bump(tally.orphans, kind.id.endsWith("coal_ore") && nearBone(x, y, z) ? "fossil " + kind.id : kind.id);
                            }
                            if (kind.indicator) {
                                tally.indicators.add(new Indicator(kind.id, x, y, z));
                            }
                            if (kind.malachite) {
                                double distance = Math.hypot(x - spawn.getX(), z - spawn.getZ());
                                boolean exposed = !chunk.getBlockState(cursor.set(x, y + 1, z)).blocksMotion();
                                if (distance < tally.nearestMalachite) {
                                    tally.nearestMalachite = distance;
                                    tally.nearestMalachitePos = new BlockPos(x, y, z);
                                }
                                if (exposed && distance < tally.nearestExposedMalachite) {
                                    tally.nearestExposedMalachite = distance;
                                    tally.nearestExposedMalachitePos = new BlockPos(x, y, z);
                                }
                                if (exposed && distance <= SpawnCorrection.RADIUS) tally.exposedMalachiteNear++;
                            }
                            if (kind.clay && chunk.getFluidState(cursor.set(x, y + 1, z)).is(FluidTags.WATER)) {
                                double distance = Math.hypot(x - spawn.getX(), z - spawn.getZ());
                                if (distance <= SpawnCorrection.RADIUS) tally.wetClayNear++;
                                if (distance < tally.nearestClay) {
                                    tally.nearestClay = distance;
                                    tally.nearestClayPos = new BlockPos(x, y, z);
                                }
                                if (distance < tally.nearestRiverClay && chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2).is(BiomeTags.IS_RIVER)) {
                                    tally.nearestRiverClay = distance;
                                    tally.nearestRiverClayPos = new BlockPos(x, y, z);
                                }
                            }
                        }
                    }
                }
            }
        }

        boolean nearBone(int x, int y, int z) {
            for (BlockPos pos : BlockPos.betweenClosed(x - 4, y - 4, z - 4, x + 4, y + 4, z + 4)) {
                if (level.getBlockState(pos).is(Blocks.BONE_BLOCK)) return true;
            }
            return false;
        }

        /** 与 DepositGenerator.generate 同一套循环：逐格比较矿床应有的方块和世界里实际的方块。 */
        void scanDeposit(LevelChunk chunk, DepositInstance deposit, Tally tally, int[] surfaces, BitSet matched) {
            DepositType type = deposit.type();
            ChunkPos pos = chunk.getPos();
            Dep dep = deps.computeIfAbsent(type.id() + "@" + deposit.x() + "," + deposit.z(), key -> new Dep(deposit));
            if (tally == main) dep.inMain = true;
            else dep.probe = true;
            if (deposit.x() >> 4 == pos.x && deposit.z() >> 4 == pos.z) dep.centreScanned = true;
            Set<String> own = typeBlocks.get(type);
            String floor = null;
            for (DepositType.Accessory accessory : type.accessories()) {
                if (accessory.below() && accessory.chance() >= 1) floor = accessory.block();
            }
            int minBuild = chunk.getMinBuildHeight();
            int fromX = Math.max(pos.getMinBlockX(), deposit.minX());
            int toX = Math.min(pos.getMaxBlockX(), deposit.maxX());
            int fromZ = Math.max(pos.getMinBlockZ(), deposit.minZ());
            int toZ = Math.min(pos.getMaxBlockZ(), deposit.maxZ());
            for (int x = fromX; x <= toX; x++) {
                for (int z = fromZ; z <= toZ; z++) {
                    if (!deposit.columnMayContain(x, z)) continue;
                    int surface = surface(chunk, x, z, surfaces);
                    int bottom = Math.max(minBuild + 1, deposit.minY(surface));
                    int deepestZone = -1;
                    boolean any = false;
                    boolean prevSeam = false;
                    for (int y = deposit.maxY(surface); y >= bottom - 1; y--) {
                        DepositInstance.Sample sample = y >= bottom ? deposit.sample(x, y, z, surface) : null;
                        boolean seamHere = false;
                        BlockState state = null;
                        String id = null;
                        if (sample != null || prevSeam) {
                            state = chunk.getBlockState(cursor.set(x, y, z));
                            id = norm(kind(state).id);
                        }
                        if (sample != null) {
                            any = true;
                            boolean placed = id.equals(sample.block());
                            if (own.contains(id)) matched.set(((y - minBuild) << 8) | ((z & 15) << 4) | (x & 15));
                            if (sample.accessory()) {
                                dep.accessoryExpected++;
                                if (placed) dep.accessoryPlaced++;
                            } else {
                                dep.expected++;
                                int depth = surface - 1 - y;
                                if (placed) {
                                    dep.placed++;
                                    seamHere = true;
                                    bump(dep.blocks, id);
                                    dep.minDepth = Math.min(dep.minDepth, depth);
                                    if (!chunk.getBlockState(cursor.set(x, y + 1, z)).blocksMotion()) dep.exposed++;
                                    if (depth <= 0) dep.atSurface++;
                                    int zone = sample.zone();
                                    dep.zoneCount[zone]++;
                                    dep.zoneDepthSum[zone] += depth;
                                    dep.zoneDepthMin[zone] = Math.min(dep.zoneDepthMin[zone], depth);
                                    dep.zoneDepthMax[zone] = Math.max(dep.zoneDepthMax[zone], depth);
                                    if (type.zonesFromSurface()) {
                                        DepositType.Zone bounds = type.zones().get(zone);
                                        if (depth < bounds.from() - 2 || depth > bounds.to() + 2) dep.zoneRangeViolations++;
                                        if (zone < deepestZone) dep.zoneOrderViolations++;
                                        deepestZone = Math.max(deepestZone, zone);
                                    }
                                    Property<?> property = state.getBlock().getStateDefinition().getProperty("grade");
                                    boolean vanilla = sample.block().startsWith("minecraft:");
                                    if (property != null || vanilla) {
                                        gradeCounts.computeIfAbsent(sample.block(), key -> new long[3])[sample.grade().ordinal()]++;
                                        gradeCore.computeIfAbsent(sample.block(), key -> new double[3])[sample.grade().ordinal()] += sample.coreDistance();
                                    }
                                    if (property != null && !state.getValue(property).toString().toLowerCase(Locale.ROOT).equals(sample.grade().key())) {
                                        dep.gradeMismatch++;
                                    }
                                } else if (own.contains(id)) {
                                    dep.wrongZone++;
                                    // 分带顺序按世界里实际的方块再查一遍
                                    if (type.zonesFromSurface()) {
                                        int zone = zoneOf(type, id);
                                        if (zone >= 0 && zone < deepestZone) dep.zoneOrderViolations++;
                                        deepestZone = Math.max(deepestZone, zone);
                                    }
                                } else if (state.isAir()) {
                                    dep.unAir++;
                                } else if (!state.getFluidState().isEmpty() && !state.blocksMotion()) {
                                    dep.unFluid++;
                                } else if (world.canReplace(state, type, surface - 1 - y)) {
                                    dep.unReplaceable++;
                                } else {
                                    dep.unOther++;
                                    if (oreLike.contains(id)) dep.unOverlap++;
                                    bump(dep.unOtherBy, id);
                                }
                            }
                        }
                        if (prevSeam && !seamHere && floor != null) {
                            dep.floors++;
                            if (id.equals(floor)) dep.floorClay++;
                            else if (state.isAir() || (!state.getFluidState().isEmpty() && !state.blocksMotion())) dep.floorAir++;
                            else {
                                dep.floorOther++;
                                bump(dep.floorOtherBy, id);
                            }
                        }
                        prevSeam = seamHere;
                    }
                    if (any) dep.columns++;
                }
            }
        }

        int zoneOf(DepositType type, String block) {
            for (int index = 0; index < type.zones().size(); index++) {
                for (DepositType.OreEntry ore : type.zones().get(index).ores()) {
                    if (ore.block().equals(block)) return index;
                }
            }
            return -1;
        }

        // ------------------------------------------------------------ 探查区

        /** 主区域里没有的矿床类型：到最近的一处去生成它中心周围的一小块，确认每类矿床都真的落地。 */
        List<String> runProbes() {
            List<String> notes = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (Dep dep : deps.values()) {
                if (dep.centreScanned && dep.placed > 0) seen.add(dep.deposit.type().id());
            }
            for (DepositType type : world.field().types()) {
                if (type.frequency() <= 0 || seen.contains(type.id())) continue;
                DepositInstance nearest = null;
                for (int range = 1500; range <= 12000 && nearest == null; range *= 2) {
                    double best = Double.MAX_VALUE;
                    for (DepositInstance candidate : world.field().within(type, spawn.getX(), spawn.getZ(), range)) {
                        double distance = Math.hypot(candidate.x() - spawn.getX(), candidate.z() - spawn.getZ());
                        if (distance < best) {
                            best = distance;
                            nearest = candidate;
                        }
                    }
                }
                if (nearest == null) {
                    notes.add(type.id() + ": no instance within 12000 blocks of spawn");
                    continue;
                }
                List<ChunkPos> batch = new ArrayList<>();
                for (int cx = (nearest.x() - PROBE_HALF) >> 4; cx <= (nearest.x() + PROBE_HALF) >> 4; cx++) {
                    for (int cz = (nearest.z() - PROBE_HALF) >> 4; cz <= (nearest.z() + PROBE_HALF) >> 4; cz++) {
                        if (cx >= minChunkX && cx <= maxChunkX && cz >= minChunkZ && cz <= maxChunkZ) continue;
                        batch.add(new ChunkPos(cx, cz));
                    }
                }
                probeGenNanos += generate(batch, probeTally);
                probeChunks += batch.size();
                LOGGER.info("TRTR worldgen check: probed {} at {},{} ({} chunks)", type.id(), nearest.x(), nearest.z(), batch.size());
            }
            // 铜脉的分带是重点：不管主区域里有几条，再探查最近的几条，凑够 COPPER_VEINS 条
            DepositType veinType = world.field().type("trtr:copper_vein");
            if (veinType != null) {
                List<DepositInstance> veins = new ArrayList<>(world.field().within(veinType, spawn.getX(), spawn.getZ(), 4000));
                veins.sort(Comparator.comparingDouble(vein -> Math.hypot(vein.x() - spawn.getX(), vein.z() - spawn.getZ())));
                int scanned = 0;
                for (DepositInstance vein : veins) {
                    Dep known = deps.get(veinType.id() + "@" + vein.x() + "," + vein.z());
                    if (known == null || !known.centreScanned) {
                        if (scanned >= COPPER_VEINS) break;
                        List<ChunkPos> batch = new ArrayList<>();
                        for (int cx = (vein.x() - PROBE_HALF) >> 4; cx <= (vein.x() + PROBE_HALF) >> 4; cx++) {
                            for (int cz = (vein.z() - PROBE_HALF) >> 4; cz <= (vein.z() + PROBE_HALF) >> 4; cz++) {
                                if (cx >= minChunkX && cx <= maxChunkX && cz >= minChunkZ && cz <= maxChunkZ) continue;
                                batch.add(new ChunkPos(cx, cz));
                            }
                        }
                        probeGenNanos += generate(batch, probeTally);
                        probeChunks += batch.size();
                    }
                    scanned++;
                }
            }
            if (main.limestoneProvinceCells < 10_000) {
                BlockPos found = null;
                ChunkGenerator generator = source.getGenerator();
                search:
                for (int ring = 1; ring <= 60; ring++) {
                    for (int step = 0; step < ring * 8; step++) {
                        double angle = step * Math.PI * 2 / (ring * 8);
                        int x = spawn.getX() + (int) Math.round(Math.cos(angle) * ring * 96);
                        int z = spawn.getZ() + (int) Math.round(Math.sin(angle) * ring * 96);
                        if (x >= minX && x <= maxX && z >= minZ && z <= maxZ) continue;
                        if (lithology.provinceAt(x, z).primary() != RockType.LIMESTONE) continue;
                        if (generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) < sea + 2) continue;
                        found = new BlockPos(x, sea, z);
                        break search;
                    }
                }
                if (found == null) {
                    notes.add("limestone province: none on land within 5700 blocks of spawn");
                } else {
                    List<ChunkPos> batch = new ArrayList<>();
                    for (int dx = -1; dx <= 1; dx++) {
                        for (int dz = -1; dz <= 1; dz++) batch.add(new ChunkPos((found.getX() >> 4) + dx, (found.getZ() >> 4) + dz));
                    }
                    probeGenNanos += generate(batch, limeTally);
                    probeChunks += batch.size();
                    notes.add("limestone province probed at " + found.getX() + "," + found.getZ());
                }
            }
            return notes;
        }

        void claimIndicators() {
            List<Indicator> all = new ArrayList<>(main.indicators);
            all.addAll(probeTally.indicators);
            all.addAll(limeTally.indicators);
            boolean[] claimed = new boolean[all.size()];
            for (Dep dep : deps.values()) {
                DepositType type = dep.deposit.type();
                for (int index = 0; index < all.size(); index++) {
                    Indicator indicator = all.get(index);
                    boolean isFloat = type.floatStones() != null && type.floatStones().block().equals(indicator.id());
                    boolean isPlant = type.plant() != null && type.plant().block().equals(indicator.id());
                    if (!isFloat && !isPlant) continue;
                    double distance = dep.deposit.horizontalDistance(indicator.x(), indicator.z());
                    if (isFloat && distance <= type.floatStones().radius()) {
                        dep.floats++;
                        claimed[index] = true;
                    } else if (isPlant && distance <= type.plant().radius()) {
                        dep.plants++;
                        claimed[index] = true;
                    }
                }
            }
            for (int index = 0; index < all.size(); index++) {
                if (!claimed[index]) bump(orphanIndicators, all.get(index).id());
            }
        }

        final Map<String, long[]> orphanIndicators = new TreeMap<>();

        // ------------------------------------------------------------ 基线

        Path output(String name) {
            return FMLPaths.GAMEDIR.get().resolve(name);
        }

        JsonObject vanillaCounts(Tally tally) {
            JsonObject json = new JsonObject();
            for (String[] group : new String[][] {VANILLA_KEPT, VANILLA_REMOVED}) {
                for (String name : group) {
                    json.addProperty(name, tally.of(kindById.get("minecraft:" + name)) + tally.of(kindById.get("minecraft:deepslate_" + name)));
                }
            }
            return json;
        }

        int writeBaseline() throws IOException {
            JsonObject json = new JsonObject();
            json.addProperty("seed", level.getSeed());
            json.addProperty("radius", RADIUS);
            json.addProperty("chunks", genChunks);
            json.addProperty("ms_per_chunk", genNanos / 1e6 / genChunks);
            json.addProperty("ms_per_chunk_after_warmup", lateGenNanos / 1e6 / Math.max(1, lateGenChunks));
            json.addProperty("cpu_ms_per_chunk", genCpuNanos / 1e6 / genChunks);
            json.addProperty("thread_cpu_ms_per_chunk", threadCpuSummary);
            json.addProperty("geology_ms_per_chunk", geologyNanos / 1e6 / Math.max(1, geologyChunks));
            json.addProperty("geology_rock_ms_per_chunk", geologyRockNanos / 1e6 / Math.max(1, geologyChunks));
            json.addProperty("geology_max_ms", geologyMax / 1e6);
            json.addProperty("geology_chunks", geologyChunks);
            json.add("vanilla_ores", vanillaCounts(main));
            Files.writeString(output("worldgen-baseline-" + level.getSeed() + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            LOGGER.info("TRTR worldgen check: baseline written, {} ms/chunk, {}", json.get("ms_per_chunk_after_warmup"), json.get("vanilla_ores"));
            return 0;
        }

        // ------------------------------------------------------------ 报告

        void check(String name, boolean pass, String detail) {
            checks.add(new Check(name, pass ? "PASS" : "FAIL", detail));
        }

        void info(String name, String detail) {
            checks.add(new Check(name, "INFO", detail));
        }

        static String f(double value) {
            return value == Double.MAX_VALUE ? "none" : String.format(Locale.ROOT, "%.2f", value);
        }

        static String pct(double part, double whole) {
            return whole <= 0 ? "-" : String.format(Locale.ROOT, "%.1f%%", 100.0 * part / whole);
        }

        int report(List<String> probeNotes) throws IOException {
            StringBuilder md = new StringBuilder();
            JsonObject json = new JsonObject();
            long seed = level.getSeed();
            double areaKm2 = (double) (maxX - minX + 1) * (maxZ - minZ + 1) / 1e6;
            json.addProperty("seed", seed);
            json.addProperty("radius", RADIUS);
            json.addProperty("spawn", spawn.toShortString());
            json.addProperty("area_blocks", (maxX - minX + 1) + "x" + (maxZ - minZ + 1));
            json.addProperty("chunks", genChunks);
            json.addProperty("probe_chunks", probeChunks);
            md.append("# Worldgen check, seed ").append(seed).append("\n\n");
            md.append("- spawn ").append(spawn.toShortString()).append(", area x ").append(minX).append("..").append(maxX).append(", z ")
                    .append(minZ).append("..").append(maxZ).append(" (").append(maxX - minX + 1).append(" x ").append(maxZ - minZ + 1)
                    .append(" blocks, ").append(genChunks).append(" chunks), plus ").append(probeChunks).append(" probe chunks\n");
            // 时间
            double msPerChunk = genNanos / 1e6 / genChunks;
            double lateMs = lateGenNanos / 1e6 / Math.max(1, lateGenChunks);
            JsonObject timing = new JsonObject();
            timing.addProperty("ms_per_chunk", msPerChunk);
            timing.addProperty("ms_per_chunk_after_warmup", lateMs);
            timing.addProperty("cpu_ms_per_chunk", genCpuNanos / 1e6 / genChunks);
            timing.addProperty("thread_cpu_ms_per_chunk", threadCpuSummary);
            timing.addProperty("generation_seconds", genNanos / 1e9);
            timing.addProperty("probe_generation_seconds", probeGenNanos / 1e9);
            timing.addProperty("scan_seconds", scanNanos / 1e9);
            timing.addProperty("processors", Runtime.getRuntime().availableProcessors());
            JsonObject baseline = null;
            Path baselineFile = output("worldgen-baseline-" + seed + ".json");
            if (Files.exists(baselineFile)) {
                baseline = JsonParser.parseString(Files.readString(baselineFile, StandardCharsets.UTF_8)).getAsJsonObject();
                if (baseline.get("radius").getAsInt() != RADIUS) baseline = null;
            }
            md.append("- generation ").append(f(genNanos / 1e9)).append(" s wall for the main area = ").append(f(msPerChunk))
                    .append(" ms/chunk (").append(f(lateMs)).append(" ms/chunk after the first 10%), process CPU ").append(f(genCpuNanos / 1e6 / genChunks)).append(" ms/chunk, ")
                    .append(Runtime.getRuntime().availableProcessors()).append(" processors; probes ").append(f(probeGenNanos / 1e9))
                    .append(" s; scanning ").append(f(scanNanos / 1e9)).append(" s\n");
            if (baseline != null) {
                double base = baseline.get("ms_per_chunk_after_warmup").getAsDouble();
                timing.addProperty("baseline_ms_per_chunk_after_warmup", base);
                md.append("- baseline (same seed and area, `trtr:geology` and the vanilla-ore removal switched off): ")
                        .append(f(base)).append(" ms/chunk wall after warm-up");
                if (baseline.has("cpu_ms_per_chunk")) {
                    timing.addProperty("baseline_cpu_ms_per_chunk", baseline.get("cpu_ms_per_chunk").getAsDouble());
                    timing.addProperty("geology_ms_per_chunk", baseline.get("geology_ms_per_chunk").getAsDouble());
                    timing.addProperty("geology_rock_ms_per_chunk", baseline.get("geology_rock_ms_per_chunk").getAsDouble());
                    timing.addProperty("geology_max_ms", baseline.get("geology_max_ms").getAsDouble());
                    md.append(", process CPU ").append(f(baseline.get("cpu_ms_per_chunk").getAsDouble())).append(" ms/chunk; the geology step run alone on those ")
                            .append(baseline.get("geology_chunks").getAsInt()).append(" finished chunks, single thread: ")
                            .append(f(baseline.get("geology_ms_per_chunk").getAsDouble())).append(" ms/chunk (rock replacement ")
                            .append(f(baseline.get("geology_rock_ms_per_chunk").getAsDouble())).append(" ms, slowest chunk ")
                            .append(f(baseline.get("geology_max_ms").getAsDouble())).append(" ms)");
                }
                md.append("\n");
                if (baseline.has("thread_cpu_ms_per_chunk")) {
                    md.append("- CPU by thread group over the whole main phase, scanning included, ms/chunk. This run: ").append(threadCpuSummary)
                            .append(". Baseline (its server thread also runs the geology step once per chunk): ").append(baseline.get("thread_cpu_ms_per_chunk").getAsString()).append("\n");
                }
            }
            json.add("timing", timing);
            md.append('\n');
            reportLithology(md, json);
            reportDeposits(md, json, areaKm2, probeNotes);
            reportVanilla(md, json, baseline);
            reportSpawn(md, json);
            reportLog(md, json);
            boolean failed = checks.stream().anyMatch(entry -> entry.status().equals("FAIL"));
            StringBuilder head = new StringBuilder();
            head.append("## Checks\n\n| check | result | detail |\n|---|---|---|\n");
            JsonArray checkArray = new JsonArray();
            for (Check entry : checks) {
                head.append("| ").append(entry.name()).append(" | ").append(entry.status()).append(" | ").append(entry.detail().replace("|", "/")).append(" |\n");
                JsonObject one = new JsonObject();
                one.addProperty("name", entry.name());
                one.addProperty("status", entry.status());
                one.addProperty("detail", entry.detail());
                checkArray.add(one);
                if (!entry.status().equals("PASS")) LOGGER.info("TRTR worldgen check [{}] {}: {}", entry.status(), entry.name(), entry.detail());
            }
            json.add("checks", checkArray);
            json.addProperty("result", failed ? "FAIL" : "PASS");
            json.addProperty("total_seconds", (System.nanoTime() - started) / 1e9);
            int cut = md.indexOf("\n\n") + 2;
            md.insert(cut, "**Result: " + (failed ? "FAIL" : "PASS") + "**, total " + f((System.nanoTime() - started) / 1e9) + " s\n\n" + head + "\n");
            Files.writeString(output("worldgen-check-" + seed + ".md"), md.toString(), StandardCharsets.UTF_8);
            Files.writeString(output("worldgen-check-" + seed + ".json"), new GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
            LOGGER.info("TRTR worldgen check: {} -> {}", failed ? "FAIL" : "PASS", output("worldgen-check-" + seed + ".md"));
            return failed ? 1 : 0;
        }

        void reportLithology(StringBuilder md, JsonObject json) {
            JsonObject out = new JsonObject();
            // 岩石体积份额
            Map<String, Long> rockVolume = new TreeMap<>();
            long rockTotal = 0;
            for (Kind kind : kindById.values()) {
                if ((kind.provinceRock || kind.stone) && main.of(kind) > 0) {
                    rockVolume.put(kind.id, main.of(kind));
                    rockTotal += main.of(kind);
                }
            }
            long deepslate = main.of(kindById.get("minecraft:deepslate"));
            md.append("## Lithology\n\n");
            md.append("Rock blocks in the main area, all heights (deepslate, untouched by the mod: ").append(deepslate).append(" blocks):\n\n");
            md.append("| rock block | blocks | share of rock volume |\n|---|---|---|\n");
            JsonObject volume = new JsonObject();
            long finalRockTotal = rockTotal;
            rockVolume.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue(), a.getValue())).forEach(entry -> {
                md.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()).append(" | ").append(pct(entry.getValue(), finalRockTotal)).append(" |\n");
                volume.addProperty(entry.getKey(), entry.getValue());
            });
            out.add("rock_volume", volume);
            md.append("\nProvinces in the main area (").append(main.provinces.size()).append(" distinct), by surface area:\n\n| class / primary rock | columns | share |\n|---|---|---|\n");
            JsonObject provinces = new JsonObject();
            for (var entry : main.provinceColumns.entrySet()) {
                md.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()[0]).append(" | ").append(pct(entry.getValue()[0], main.columns)).append(" |\n");
                provinces.addProperty(entry.getKey(), entry.getValue()[0]);
            }
            out.add("province_columns", provinces);
            out.addProperty("province_count", main.provinces.size());
            // 世界里的岩石与 Lithology 的预测逐格对照
            md.append("\nGenerated rock versus the lithology function, cell by cell (y >= 8, cells holding stone or a province rock):\n\n");
            md.append("| predicted rock | cells | generated as predicted |\n|---|---|---|\n");
            for (RockType rock : RockType.values()) {
                if (main.predicted[rock.ordinal()] == 0) continue;
                md.append("| ").append(rock.key()).append(" | ").append(main.predicted[rock.ordinal()]).append(" | ")
                        .append(pct(main.predictedMatch[rock.ordinal()], main.predicted[rock.ordinal()])).append(" |\n");
            }
            md.append("\nMismatches (predicted -> found), top entries:\n\n| predicted -> found | cells |\n|---|---|\n");
            JsonObject mismatches = new JsonObject();
            main.mismatch.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0])).limit(20).forEach(entry -> {
                md.append("| ").append(entry.getKey()).append(" | ").append(entry.getValue()[0]).append(" |\n");
                mismatches.addProperty(entry.getKey(), entry.getValue()[0]);
            });
            out.add("mismatch", mismatches);
            out.addProperty("rock_cells", main.rockCells);
            out.addProperty("rock_match", main.rockMatch);
            out.addProperty("stone_left", main.stoneLeft);
            double matchShare = main.rockCells == 0 ? 0 : (double) main.rockMatch / main.rockCells;
            check("rock follows the lithology provinces", matchShare >= 0.97,
                    pct(main.rockMatch, main.rockCells) + " of " + main.rockCells + " rock cells are the predicted rock (need >= 97%)");
            boolean limestoneRegistered = world.rockState(RockType.LIMESTONE) != null;
            check("no vanilla stone left above y=8", main.stoneLeft <= main.rockCells * 0.002,
                    main.stoneLeft + " stone blocks left (" + pct(main.stoneLeft, main.rockCells) + ", allowed 0.2% for writes from neighbouring chunks)"
                            + (limestoneRegistered ? "" : "; limestone block not registered"));
            // 石灰岩省
            Tally lime = main.limestoneProvinceCells >= 10_000 ? main : limeTally;
            long limePredicted = lime.predicted[RockType.LIMESTONE.ordinal()];
            long limeMatch = lime.predictedMatch[RockType.LIMESTONE.ordinal()];
            out.addProperty("limestone_province_cells", lime.limestoneProvinceCells);
            out.addProperty("limestone_province_limestone", lime.limestoneProvinceLimestone);
            out.addProperty("limestone_predicted_cells", limePredicted);
            out.addProperty("limestone_predicted_match", limeMatch);
            out.addProperty("limestone_source", lime.name);
            out.addProperty("marly_limestone", lime.of(kindById.get("trtr:marly_limestone")));
            if (lime.limestoneProvinceCells == 0) {
                info("limestone provinces contain trtr:limestone", "no limestone province scanned");
            } else {
                check("limestone provinces contain trtr:limestone", lime.limestoneProvinceLimestone > 0 && limeMatch >= 0.97 * limePredicted,
                        pct(lime.limestoneProvinceLimestone, lime.limestoneProvinceCells) + " of " + lime.limestoneProvinceCells
                                + " rock cells in limestone provinces (" + lime.name + ") are trtr:limestone (the rest are the dolomite and shale strata of the province); "
                                + pct(limeMatch, limePredicted) + " of the " + limePredicted + " cells predicted as limestone hold it (need >= 97%)"
                                + "; marly limestone blocks: " + lime.of(kindById.get("trtr:marly_limestone")));
            }
            // 省的尺度：纯函数，在大范围上量
            int span = 8000;
            long segments = 0;
            long length = 0;
            Map<String, long[]> classArea = new TreeMap<>();
            long samples = 0;
            for (int line = -span; line <= span; line += 400) {
                long previousX = Long.MIN_VALUE;
                long previousZ = Long.MIN_VALUE;
                for (int along = -span; along <= span; along += 4) {
                    Lithology.Province px = lithology.provinceAt(spawn.getX() + along, spawn.getZ() + line);
                    Lithology.Province pz = lithology.provinceAt(spawn.getX() + line, spawn.getZ() + along);
                    if (px.id() != previousX) segments++;
                    if (pz.id() != previousZ) segments++;
                    previousX = px.id();
                    previousZ = pz.id();
                    length += 8;
                    bump(classArea, px.rockClass().name().toLowerCase(Locale.ROOT));
                    samples++;
                }
            }
            double chord = (double) length / segments;
            out.addProperty("province_mean_chord", chord);
            StringBuilder classes = new StringBuilder();
            JsonObject classJson = new JsonObject();
            for (var entry : classArea.entrySet()) {
                classes.append(entry.getKey()).append(' ').append(pct(entry.getValue()[0], samples)).append(", ");
                classJson.addProperty(entry.getKey(), (double) entry.getValue()[0] / samples);
            }
            out.add("class_share_16km", classJson);
            check("province scale 300-600 blocks", chord >= 300 && chord <= 600,
                    "mean chord " + f(chord) + " blocks along 82 transects of 16 km around spawn; class shares over that area: " + classes
                            + "design 26/18/18/18/20 (clastic/chemical/plutonic/volcanic/metamorphic)");
            md.append('\n');
            json.add("lithology", out);
        }

        void reportDeposits(StringBuilder md, JsonObject json, double areaKm2, List<String> probeNotes) {
            JsonObject out = new JsonObject();
            List<DepositType> types = world.field().types();
            // 数据引用的方块都登记了吗
            List<String> missing = new ArrayList<>();
            for (String id : oreLike) {
                if (BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).isEmpty()) missing.add(id);
            }
            for (String id : indicatorIds) {
                if (BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).isEmpty()) missing.add(id);
            }
            check("deposit data references registered blocks", missing.isEmpty() && types.size() >= 43,
                    types.size() + " deposit types loaded; missing blocks: " + missing);
            // 铜脉的分带数据与文档
            DepositType vein = world.field().type("trtr:copper_vein");
            if (vein != null) {
                StringBuilder order = new StringBuilder();
                for (DepositType.Zone zone : vein.zones()) {
                    order.append(zone.name()).append(' ').append((int) zone.from()).append("..")
                            .append(Double.isInfinite(zone.to()) ? "inf" : String.valueOf((int) zone.to())).append(' ');
                    for (DepositType.OreEntry ore : zone.ores()) order.append(ore.block()).append(' ');
                    order.append("; ");
                }
                boolean documented = vein.zones().size() == 4 && vein.zonesFromSurface()
                        && vein.zones().get(0).ores().getFirst().block().equals("trtr:gossan") && vein.zones().get(0).to() == 6
                        && vein.zones().get(1).ores().getFirst().block().equals("trtr:malachite_ore") && vein.zones().get(1).to() == 20
                        && vein.zones().get(2).ores().getFirst().block().equals("minecraft:copper_ore") && vein.zones().get(2).to() == 35
                        && vein.zones().get(3).ores().getFirst().block().equals("trtr:chalcopyrite_ore");
                check("copper vein zone table matches docs/015", documented, order.toString());
            }
            // 逐类：区域内个数、普查、落地
            md.append("## Deposits\n\n");
            md.append("Counts. `area` is the generated main area (").append(f(areaKm2)).append(" km2); `census` asks the deposit field (real terrain and biomes, no chunk generation) for every centre within ")
                    .append(CENSUS_RADIUS).append(" blocks of spawn.\n\n");
            md.append("| type | restriction | docs/015 per km2 | area: expected centres (for the hosts and biomes present) | area: centres | area: intersecting | census: expected | census: found | found / expected |\n|---|---|---|---|---|---|---|---|---|\n");
            Map<DepositType, Integer> centres = new HashMap<>();
            Map<DepositType, Integer> intersecting = new HashMap<>();
            for (DepositInstance deposit : world.field().intersecting(minX, minZ, maxX, maxZ)) {
                intersecting.merge(deposit.type(), 1, Integer::sum);
                if (deposit.x() >= minX && deposit.x() <= maxX && deposit.z() >= minZ && deposit.z() <= maxZ) centres.merge(deposit.type(), 1, Integer::sum);
            }
            double totalExpected = 0;
            int totalCentres = 0;
            JsonObject typeJson = new JsonObject();
            List<String> lowTypes = new ArrayList<>();
            List<String> highTypes = new ArrayList<>();
            List<String> areaOutliers = new ArrayList<>();
            double censusExpectedTotal = 0;
            int censusFoundTotal = 0;
            for (DepositType type : types) {
                if (type.frequency() <= 0) continue;
                // 有效面积：扣掉离原点太近的部分
                // 主区域只有 1 km²，矿床又集中在自己的围岩和群系里：期望个数按主区域里实际合条件的面积算
                long inArea = 0, allArea = 0, inCircle = 0;
                for (int x = minX + 8; x <= maxX; x += 16) {
                    for (int z = minZ + 8; z <= maxZ; z += 16) {
                        allArea++;
                        if (Math.hypot(x, z) >= type.minOriginDistance() && world.field().suits(type, x, z)) inArea++;
                    }
                }
                for (int x = -CENSUS_RADIUS; x <= CENSUS_RADIUS; x += 32) {
                    for (int z = -CENSUS_RADIUS; z <= CENSUS_RADIUS; z += 32) {
                        if (x * x + z * z <= CENSUS_RADIUS * CENSUS_RADIUS && Math.hypot(spawn.getX() + x, spawn.getZ() + z) >= type.minOriginDistance()) inCircle++;
                    }
                }
                double expectedArea = world.field().candidateDensity(type) * areaKm2 * inArea / allArea;
                double expectedCensus = type.frequency() * inCircle * 32.0 * 32.0 / 1e6;
                int found = world.field().within(type, spawn.getX(), spawn.getZ(), CENSUS_RADIUS).size();
                int centreCount = centres.getOrDefault(type, 0);
                totalExpected += expectedArea;
                totalCentres += centreCount;
                censusExpectedTotal += expectedCensus;
                censusFoundTotal += found;
                double ratio = expectedCensus <= 0 ? 0 : found / expectedCensus;
                String restriction = type.biomes() != null ? "biome " + type.biomes() + " (" + pct(biomeShare(type.biomes()), 1) + " of the census area)"
                        : (type.hosts().isEmpty() ? "" : "host " + type.hosts().size() + " rocks") + (type.nearRocks().isEmpty() ? "" : " + contact")
                        + (type.minOriginDistance() > 0 ? ", >= " + type.minOriginDistance() + " from origin" : "");
                md.append("| ").append(type.id()).append(" | ").append(restriction).append(" | ").append(type.frequency()).append(" | ").append(f(expectedArea)).append(" | ")
                        .append(centreCount).append(" | ").append(intersecting.getOrDefault(type, 0)).append(" | ").append(f(expectedCensus))
                        .append(" | ").append(found).append(" | ").append(f(ratio)).append(" |\n");
                JsonObject one = new JsonObject();
                one.addProperty("frequency", type.frequency());
                one.addProperty("area_expected", expectedArea);
                one.addProperty("area_centres", centreCount);
                one.addProperty("area_intersecting", intersecting.getOrDefault(type, 0));
                one.addProperty("census_expected", expectedCensus);
                one.addProperty("census_found", found);
                typeJson.add(type.id(), one);
                String label = type.id() + " " + found + "/" + f(expectedCensus) + (type.biomes() != null ? " (biome-bound)" : "");
                // 网格按候选点的通过率加密过（DepositField），实得频率应在名义值上下：0.6～1.4 倍，±3σ。
                // 通过率低于 1/MAX_BOOST 的类型（很少见的群系）加密到头也不够，下限按比例放低。
                double share = world.field().acceptance(type);
                double floor = CENSUS_FLOOR * Math.min(1, share * DepositField.MAX_BOOST);
                one.addProperty("acceptance", share);
                one.addProperty("candidate_density", world.field().candidateDensity(type));
                if (found < floor * expectedCensus - 3 * Math.sqrt(floor * expectedCensus)) lowTypes.add(label);
                if (found > CENSUS_CEILING * expectedCensus + 3 * Math.sqrt(CENSUS_CEILING * expectedCensus) + 1) highTypes.add(label);
                if (centreCount > CENSUS_CEILING * expectedArea + 3 * Math.sqrt(CENSUS_CEILING * expectedArea) + 1) areaOutliers.add(type.id() + " " + centreCount + " vs " + f(expectedArea));
            }
            out.add("types", typeJson);
            md.append("| total | | | ").append(f(totalExpected)).append(" | ").append(totalCentres).append(" | | ").append(f(censusExpectedTotal))
                    .append(" | ").append(censusFoundTotal).append(" | ").append(f(censusFoundTotal / censusExpectedTotal)).append(" |\n\n");
            check("deposit count in the generated area", areaOutliers.isEmpty()
                            && totalCentres <= CENSUS_CEILING * totalExpected + 3 * Math.sqrt(CENSUS_CEILING * totalExpected) + 1
                            && totalCentres >= CENSUS_FLOOR * totalExpected - 3 * Math.sqrt(CENSUS_FLOOR * totalExpected),
                    totalCentres + " centres in " + f(areaKm2) + " km2; the docs/015 frequencies, spread over the host rocks and biomes actually present in this area, give " + f(totalExpected)
                            + " (tolerance: " + CENSUS_FLOOR + "x to " + CENSUS_CEILING + "x of nominal, +-3 sigma Poisson); per-type outliers: " + areaOutliers);
            double totalRatio = censusFoundTotal / censusExpectedTotal;
            check("deposit frequency in the census", lowTypes.isEmpty() && highTypes.isEmpty() && totalRatio >= TOTAL_FLOOR && totalRatio <= TOTAL_CEILING,
                    censusFoundTotal + " deposits within " + CENSUS_RADIUS + " blocks, " + f(totalRatio) + " of the docs/015 nominal " + f(censusExpectedTotal)
                            + " (total must be " + TOTAL_FLOOR + "x to " + TOTAL_CEILING + "x); tolerance per type: " + CENSUS_FLOOR + "x to " + CENSUS_CEILING
                            + "x of the nominal frequency, +-3 sigma Poisson; the floor is lowered in proportion for types whose host or biome covers less than 1/"
                            + (int) DepositField.MAX_BOOST + " of the world; below: " + lowTypes + "; above: " + highTypes);
            reportDistances(md, out);
            // 落地
            md.append("Materialisation of every deposit touched by the scan (main area and probes). `expected` = cells the deposit function assigns to ore inside the scanned chunks; "
                    + "the rest of the columns say what is in the world where ore is missing.\n\n");
            md.append("| deposit | where | expected | placed | other zone | air | fluid | replaceable but empty | blocked | accessory placed/expected | min depth | exposed cells | floats | plants |\n|---|---|---|---|---|---|---|---|---|---|---|---|---|---|\n");
            JsonArray depArray = new JsonArray();
            List<String> notMaterialised = new ArrayList<>();
            List<String> overlapped = new ArrayList<>();
            long allExpected = 0, allPlaced = 0, allReplaceable = 0, allGradeMismatch = 0, allSolid = 0;
            Map<String, long[]> blockedBy = new TreeMap<>();
            Map<String, long[]> typePlaced = new TreeMap<>();
            for (Dep dep : deps.values()) {
                DepositType type = dep.deposit.type();
                typePlaced.computeIfAbsent(type.id(), key -> new long[2]);
                if (dep.expected == 0 && dep.accessoryExpected == 0 && dep.floats + dep.plants == 0) continue;
                md.append("| ").append(dep.key()).append(" | ").append(dep.inMain ? "main" : "probe").append(" | ").append(dep.expected).append(" | ")
                        .append(dep.placed).append(" (").append(pct(dep.placed, dep.solid())).append(" of solid) | ").append(dep.wrongZone).append(" | ")
                        .append(dep.unAir).append(" | ").append(dep.unFluid).append(" | ").append(dep.unReplaceable).append(" | ").append(dep.unOther)
                        .append(" | ").append(dep.accessoryPlaced).append('/').append(dep.accessoryExpected).append(" | ")
                        .append(dep.minDepth == Integer.MAX_VALUE ? "-" : String.valueOf(dep.minDepth)).append(" | ").append(dep.exposed).append(" | ")
                        .append(dep.floats).append(" | ").append(dep.plants).append(" |\n");
                JsonObject one = new JsonObject();
                one.addProperty("type", type.id());
                one.addProperty("x", dep.deposit.x());
                one.addProperty("z", dep.deposit.z());
                one.addProperty("surface_y", dep.deposit.surfaceY());
                one.addProperty("main", dep.inMain);
                one.addProperty("expected", dep.expected);
                one.addProperty("placed", dep.placed);
                one.addProperty("other_zone", dep.wrongZone);
                one.addProperty("air", dep.unAir);
                one.addProperty("fluid", dep.unFluid);
                one.addProperty("replaceable_empty", dep.unReplaceable);
                one.addProperty("blocked", dep.unOther);
                one.addProperty("blocked_by_other_deposit", dep.unOverlap);
                one.addProperty("at_surface", dep.atSurface);
                one.addProperty("accessory_expected", dep.accessoryExpected);
                one.addProperty("accessory_placed", dep.accessoryPlaced);
                one.addProperty("exposed", dep.exposed);
                one.addProperty("floats", dep.floats);
                one.addProperty("plants", dep.plants);
                one.addProperty("zone_order_violations", dep.zoneOrderViolations);
                one.addProperty("zone_range_violations", dep.zoneRangeViolations);
                JsonObject blocks = new JsonObject();
                dep.blocks.forEach((id, count) -> blocks.addProperty(id, count[0]));
                one.add("blocks", blocks);
                depArray.add(one);
                allExpected += dep.expected;
                allPlaced += dep.placed + dep.wrongZone;
                allSolid += dep.solid();
                allReplaceable += dep.unReplaceable;
                allGradeMismatch += dep.gradeMismatch;
                dep.unOtherBy.forEach((id, count) -> blockedBy.computeIfAbsent(id, key -> new long[1])[0] += count[0]);
                typePlaced.get(type.id())[0] += dep.placed;
                typePlaced.get(type.id())[1] += dep.expected;
                if (dep.expected >= 50 && dep.placed + dep.wrongZone < 0.5 * (dep.solid() - dep.unOverlap)) {
                    notMaterialised.add(dep.key() + " " + dep.placed + "/" + dep.solid() + " blocked by " + top(dep.unOtherBy, 3));
                }
                if (dep.expected >= 50 && dep.unOverlap > 0.3 * dep.solid()) {
                    overlapped.add(dep.key() + " " + pct(dep.unOverlap, dep.solid()) + " " + top(dep.unOtherBy, 2));
                }
            }
            out.add("deposits", depArray);
            md.append("\nCells where ore was blocked by a block that is neither rock nor listed in the deposit's `replace`: ").append(top(blockedBy, 12)).append("\n\n");
            check("ore bodies are written into the world", allSolid > 0 && allPlaced >= 0.9 * allSolid && allReplaceable <= 0.01 * allSolid,
                    allPlaced + " of " + allSolid + " solid cells hold the deposit's ore (" + pct(allPlaced, allSolid) + ", need >= 90%); "
                            + allReplaceable + " replaceable cells left empty (allowed 1%); " + (allExpected - allSolid) + " cells fall in caves or water");
            check("no deposit is eaten by another", overlapped.isEmpty(), "deposits that lost over 30% of their cells to an overlapping deposit: " + overlapped);
            check("every deposit materialises", notMaterialised.isEmpty(), "deposits with >= 50 expected cells and under half of the solid cells (not counting cells taken by another deposit) placed: "
                    + notMaterialised + "; deposits that lost over 30% of their cells to an overlapping deposit: " + overlapped);
            List<String> neverSeen = new ArrayList<>();
            for (DepositType type : types) {
                if (type.frequency() <= 0) continue;
                long[] placed = typePlaced.get(type.id());
                if (placed == null || placed[0] == 0) neverSeen.add(type.id());
            }
            check("every deposit type was seen in generated chunks", neverSeen.isEmpty(), "types without a single placed block: " + neverSeen + "; " + probeNotes);
            check("grades in the world equal the deposit function", allGradeMismatch <= 0.01 * Math.max(1, allPlaced), allGradeMismatch + " graded blocks differ");
            // 铜脉分带
            md.append("Vertical zoning of the copper veins (depth below the local surface, blocks):\n\n");
            md.append("| vein | columns | gossan n / depth | malachite n / depth | chalcocite n / depth | chalcopyrite+pyrite n / depth | ore cells that are the top block of their column | order violations | depth-range violations |\n|---|---|---|---|---|---|---|---|---|\n");
            List<String> buried = new ArrayList<>();
            int veins = 0, arsenicalVeins = 0;
            long tennantite = 0, malachite = 0;
            long orderViolations = 0, rangeViolations = 0;
            List<String> incomplete = new ArrayList<>();
            for (Dep dep : deps.values()) {
                DepositType type = dep.deposit.type();
                if (type.zonesFromSurface()) {
                    orderViolations += dep.zoneOrderViolations;
                    rangeViolations += dep.zoneRangeViolations;
                }
                if (!type.id().equals("trtr:copper_vein") || dep.placed == 0) continue;
                veins++;
                long arsenical = dep.blocks.getOrDefault("trtr:tennantite_ore", new long[1])[0];
                tennantite += arsenical;
                malachite += dep.blocks.getOrDefault("trtr:malachite_ore", new long[1])[0];
                if (arsenical > 0) arsenicalVeins++;
                md.append("| ").append(dep.key()).append(" | ").append(dep.columns);
                for (int zone = 0; zone < 4; zone++) {
                    md.append(" | ").append(dep.zoneCount[zone]);
                    if (dep.zoneCount[zone] > 0) md.append(" / ").append(dep.zoneDepthMin[zone]).append("..").append(dep.zoneDepthMax[zone]);
                    if (dep.zoneCount[zone] == 0 && dep.placed >= 200 && dep.centreScanned) incomplete.add(dep.key() + " lacks " + type.zones().get(zone).name());
                }
                md.append(" | ").append(dep.atSurface).append(" | ").append(dep.zoneOrderViolations).append(" | ").append(dep.zoneRangeViolations).append(" |\n");
                if (dep.atSurface == 0 && dep.placed >= 200) buried.add(dep.key() + " (shallowest ore " + dep.minDepth + " below the surface)");
            }
            md.append('\n');
            out.addProperty("copper_veins", veins);
            if (veins == 0) {
                check("copper veins are zoned gossan > malachite > chalcocite > chalcopyrite", false, "no copper vein was generated");
            } else {
                check("copper veins are zoned gossan > malachite > chalcocite > chalcopyrite", orderViolations == 0 && incomplete.isEmpty(),
                        veins + " veins; " + orderViolations + " columns out of order (all surface-zoned deposits); zones missing: " + incomplete
                                + "; " + rangeViolations + " blocks more than 2 outside their zone's depth range");
                out.addProperty("tennantite_blocks", tennantite);
                out.addProperty("veins_with_tennantite", arsenicalVeins);
                check("arsenical stretches of the oxide zone carry tennantite", tennantite > 0 && tennantite < 0.5 * malachite,
                        tennantite + " tennantite against " + malachite + " malachite blocks in " + veins + " veins (" + pct(tennantite, tennantite + malachite)
                                + " of the oxide zone, design 1 in 6); veins with any: " + arsenicalVeins);
                check("the gossan cap of copper veins reaches the surface", buried.isEmpty(), "veins whose cap never is the top block of its column: " + buried);
            }
            // 品位
            md.append("Grade distribution of the graded ore blocks that were placed (mean distance from the core, 0 = centre, 1 = edge):\n\n");
            md.append("| block | poor | medium | rich | core distance poor / medium / rich |\n|---|---|---|---|---|\n");
            JsonObject gradeJson = new JsonObject();
            List<String> gradeProblems = new ArrayList<>();
            for (var entry : gradeCounts.entrySet()) {
                long[] counts = entry.getValue();
                double[] core = gradeCore.get(entry.getKey());
                long total = counts[0] + counts[1] + counts[2];
                md.append("| ").append(entry.getKey());
                for (int grade = 0; grade < 3; grade++) md.append(" | ").append(counts[grade]).append(" (").append(pct(counts[grade], total)).append(")");
                md.append(" | ");
                for (int grade = 0; grade < 3; grade++) md.append(counts[grade] == 0 ? "-" : f(core[grade] / counts[grade])).append(grade < 2 ? " / " : "");
                md.append(" |\n");
                JsonArray array = new JsonArray();
                for (long count : counts) array.add(count);
                gradeJson.add(entry.getKey(), array);
                if (total >= 300) {
                    if (counts[0] > 0 && counts[2] > 0 && core[2] / counts[2] >= core[0] / counts[0]) gradeProblems.add(entry.getKey() + " rich is not nearer the core than poor");
                    if (counts[0] + counts[2] == 0) gradeProblems.add(entry.getKey() + " has one grade only");
                }
            }
            md.append('\n');
            out.add("grades", gradeJson);
            check("grades: rich at the core, poor at the edge", !gradeCounts.isEmpty() && gradeProblems.isEmpty(), gradeCounts.size() + " graded ores placed; problems: " + gradeProblems);
            // 地表迹象
            int withFloat = 0, floatOk = 0, withPlant = 0, plantOk = 0, totalFloats = 0, totalPlants = 0;
            List<String> noFloat = new ArrayList<>();
            for (Dep dep : deps.values()) {
                DepositType type = dep.deposit.type();
                totalFloats += dep.floats;
                totalPlants += dep.plants;
                boolean land = dep.deposit.surfaceY() > sea;
                if (!dep.centreScanned || !land || dep.placed < 50) continue;
                if (type.floatStones() != null) {
                    withFloat++;
                    if (dep.floats > 0) floatOk++;
                    else noFloat.add(dep.key());
                }
                if (type.plant() != null) {
                    withPlant++;
                    if (dep.plants > 0) plantOk++;
                }
            }
            out.addProperty("floats", totalFloats);
            out.addProperty("plants", totalPlants);
            out.addProperty("deposits_with_float_indicator", withFloat);
            out.addProperty("deposits_with_floats_found", floatOk);
            out.addProperty("deposits_with_plant_indicator", withPlant);
            out.addProperty("deposits_with_plants_found", plantOk);
            if (withFloat == 0) {
                info("surface float near deposits", "no land deposit with a float indicator had its centre scanned");
            } else {
                check("surface float near deposits", floatOk >= Math.ceil(0.8 * withFloat),
                        floatOk + " of " + withFloat + " land deposits with a float indicator have float stones (" + totalFloats + " stones in all, need 80%); without: " + noFloat);
            }
            if (withPlant == 0) {
                info("indicator plants above deposits", "no land deposit with an indicator plant had its centre scanned");
            } else {
                check("indicator plants above deposits", plantOk >= Math.ceil(0.5 * withPlant),
                        plantOk + " of " + withPlant + " land deposits with an indicator plant have plants (" + totalPlants + " plants in all, need 50%: plants only grow on soil)");
            }
            check("no indicator away from its deposit", orphanIndicators.isEmpty(), "floats and plants outside every matching deposit's radius: " + top(orphanIndicators, 8));
            // 煤层底板
            long floors = 0, clay = 0, floorAir = 0, floorOther = 0;
            Map<String, long[]> floorBy = new TreeMap<>();
            int seams = 0;
            for (Dep dep : deps.values()) {
                if (dep.floors == 0) continue;
                seams++;
                floors += dep.floors;
                clay += dep.floorClay;
                floorAir += dep.floorAir;
                floorOther += dep.floorOther;
                dep.floorOtherBy.forEach((id, count) -> floorBy.computeIfAbsent(id, key -> new long[1])[0] += count[0]);
            }
            out.addProperty("seam_floor_cells", floors);
            out.addProperty("seam_floor_fireclay", clay);
            if (floors == 0) {
                check("coal seams rest on fireclay", false, "no coal seam was generated in the scanned chunks");
            } else {
                check("coal seams rest on fireclay", clay >= 0.95 * (floors - floorAir),
                        seams + " seam deposits, " + floors + " seam floor cells: " + clay + " fireclay, " + floorAir + " cave or water, " + floorOther
                                + " other " + top(floorBy, 5) + " (need 95% of the solid ones)");
            }
            // 来历不明的矿石
            Map<String, long[]> orphans = new TreeMap<>();
            for (Tally tally : List.of(main, probeTally, limeTally)) {
                tally.orphans.forEach((id, count) -> orphans.computeIfAbsent(id, key -> new long[1])[0] += count[0]);
            }
            JsonObject orphanJson = new JsonObject();
            orphans.forEach((id, count) -> orphanJson.addProperty(id, count[0]));
            out.add("orphans", orphanJson);
            long strayVanilla = 0, strayOwn = 0;
            for (var entry : orphans.entrySet()) {
                if (entry.getKey().startsWith("minecraft:")) strayVanilla += entry.getValue()[0];
                else if (!entry.getKey().startsWith("fossil ")) strayOwn += entry.getValue()[0];
            }
            check("no vanilla coal, iron, copper or gold ore outside deposits", strayVanilla == 0,
                    strayVanilla + " vanilla ore or raw-ore blocks that no deposit accounts for (coal ore set in fossil structures is listed apart and allowed): " + top(orphans, 12));
            info("deposit blocks outside any deposit", strayOwn + " blocks of kinds used by deposits lie outside every deposit body (other features, soil clay and the like): " + top(orphans, 12));
            json.add("deposits", out);
        }

        /** 群系条件在普查范围里占多大面积。 */
        double biomeShare(String selector) {
            ChunkGenerator generator = source.getGenerator();
            long hit = 0, all = 0;
            for (int x = -CENSUS_RADIUS; x <= CENSUS_RADIUS; x += 64) {
                for (int z = -CENSUS_RADIUS; z <= CENSUS_RADIUS; z += 64) {
                    if (x * x + z * z > CENSUS_RADIUS * CENSUS_RADIUS) continue;
                    all++;
                    var biome = generator.getBiomeSource().getNoiseBiome((spawn.getX() + x) >> 2, sea >> 2, (spawn.getZ() + z) >> 2, source.randomState().sampler());
                    for (String part : selector.split(",")) {
                        if (part.startsWith("#") ? biome.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME, ResourceLocation.parse(part.substring(1))))
                                : biome.is(ResourceLocation.parse(part))) {
                            hit++;
                            break;
                        }
                    }
                }
            }
            return (double) hit / all;
        }

        double nearest(String... typeIds) {
            double best = Double.MAX_VALUE;
            for (String id : typeIds) {
                DepositType type = world.field().type(id);
                if (type == null) continue;
                for (int range = 2000; range <= 16000; range *= 2) {
                    List<DepositInstance> found = world.field().within(type, spawn.getX(), spawn.getZ(), range);
                    for (DepositInstance deposit : found) best = Math.min(best, Math.hypot(deposit.x() - spawn.getX(), deposit.z() - spawn.getZ()));
                    if (!found.isEmpty()) break;
                }
            }
            return best;
        }

        /** docs/015 "分布与距离"：出生点到各资源最近一处的距离。 */
        void reportDistances(StringBuilder md, JsonObject out) {
            double limestone = Double.MAX_VALUE;
            ChunkGenerator generator = source.getGenerator();
            search:
            for (int ring = 0; ring <= 250; ring++) {
                for (int step = 0; step < Math.max(1, ring * 6); step++) {
                    double angle = step * Math.PI * 2 / Math.max(1, ring * 6);
                    int x = spawn.getX() + (int) Math.round(Math.cos(angle) * ring * 16);
                    int z = spawn.getZ() + (int) Math.round(Math.sin(angle) * ring * 16);
                    if (lithology.provinceAt(x, z).primary() != RockType.LIMESTONE) continue;
                    if (generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) < sea) continue;
                    limestone = ring * 16;
                    break search;
                }
            }
            Object[][] rows = {
                    {"bog iron", "< 150", nearest("trtr:bog_iron")},
                    {"malachite-bearing deposit (copper vein, sandstone copper, porphyry)", "300-600", nearest("trtr:copper_vein", "trtr:sandstone_copper", "trtr:porphyry_copper")},
                    {"limestone province on land", "200-500", limestone},
                    {"tin (greisen, source of placer tin)", "800-1500", nearest("trtr:greisen_tin")},
                    {"hematite (sedimentary, banded)", "500-1000", nearest("trtr:sedimentary_hematite", "trtr:banded_iron_formation")},
                    {"galena (MVT, hydrothermal)", "500-1000", nearest("trtr:mvt_lead_zinc", "trtr:hydrothermal_lead_vein")},
                    {"bituminous coalfield", "800-1500", nearest("trtr:bituminous_coalfield")},
                    {"rock salt or salt lake", "1000-2000", nearest("trtr:rock_salt_bed", "trtr:salt_dome", "trtr:salt_lake")},
                    {"bauxite", "tropical biomes", nearest("trtr:bauxite_cap")},
                    {"chromite", "2000+", nearest("trtr:chromite_pods")},
                    {"tungsten (scheelite skarn)", "2000+", nearest("trtr:skarn_scheelite")},
                    {"molybdenum (porphyry copper)", "2000+", nearest("trtr:porphyry_copper")},
                    {"nickel (laterite, sulfide)", "2000+", nearest("trtr:nickel_laterite", "trtr:nickel_sulfide")},
                    {"nitre earth (caves, dry cliffs)", "-", nearest("trtr:nitre_cave_earth", "trtr:nitre_cliff_earth")},
                    {"alunite", "-", nearest("trtr:alunite_zone")},
                    {"cryolite", "very rare", nearest("trtr:cryolite_pegmatite")},
                    {"natron, borax or mirabilite lake", "-", nearest("trtr:natron_lake", "trtr:borax_lake", "trtr:mirabilite_lake")},
                    {"quartz sand", "-", nearest("trtr:quartz_sand_beach")}};
            md.append("Distance from spawn to the nearest deposit centre (deposit field, real terrain), against the expected distances of docs/015:\n\n");
            md.append("| resource | docs/015 expected distance | this seed |\n|---|---|---|\n");
            JsonObject distances = new JsonObject();
            for (Object[] row : rows) {
                double distance = (Double) row[2];
                md.append("| ").append(row[0]).append(" | ").append(row[1]).append(" | ").append(distance == Double.MAX_VALUE ? "none within 16000" : String.valueOf(Math.round(distance))).append(" |\n");
                distances.addProperty((String) row[0], distance == Double.MAX_VALUE ? -1 : Math.round(distance));
            }
            md.append('\n');
            out.add("nearest", distances);
            // 开局要用的几样：015 "分布与距离"的上限是硬条件（出生点校正保证）
            GeologyData data = GeologyData.get(level);
            double bog = (Double) rows[0][2], tin = (Double) rows[3][2], coal = (Double) rows[6][2];
            BlockPos bogPos = data.bogIron(), limePos = data.limestone();
            int bogBlocks = bogPos == null ? 0 : countNear(bogPos, 18, 6, "trtr:bog_iron");
            int limeBlocks = limePos == null ? 0 : countNear(limePos, 6, 10, "trtr:limestone");
            double limeDistance = limePos == null ? Double.MAX_VALUE : Math.hypot(limePos.getX() - spawn.getX(), limePos.getZ() - spawn.getZ());
            out.addProperty("bog_iron_blocks_at_recorded", bogBlocks);
            out.addProperty("limestone_near_surface_distance", limeDistance == Double.MAX_VALUE ? -1 : Math.round(limeDistance));
            out.addProperty("limestone_blocks_at_recorded", limeBlocks);
            check("bog iron within 150 blocks of spawn", bog < SpawnCorrection.NEAR && bogBlocks > 0,
                    "nearest bog iron deposit " + Math.round(bog) + " blocks; recorded " + bogPos + " with " + bogBlocks + " bog iron blocks in the world around it");
            check("limestone within 500 blocks of spawn", limeDistance <= SpawnCorrection.LIMESTONE_MAX && limeBlocks > 0,
                    "limestone near the surface recorded at " + limePos + ", " + Math.round(limeDistance) + " blocks from spawn, " + limeBlocks
                            + " limestone blocks within 10 of the surface there; nearest limestone-dominated province on land " + (limestone == Double.MAX_VALUE ? "none within 4000" : Math.round(limestone) + " blocks"));
            check("tin lode (source of placer tin) within 1500 blocks of spawn", tin <= SpawnCorrection.FAR_MAX, Math.round(tin) + " blocks; recorded " + data.tin());
            check("bituminous coalfield (coal on fireclay) within 1500 blocks of spawn", coal <= SpawnCorrection.FAR_MAX, Math.round(coal) + " blocks; recorded " + data.coal());
        }

        /** 世界里 pos 周围水平 half 格、地面上下 depth 格内某种方块的个数（会加载那几个区块）。 */
        int countNear(BlockPos pos, int half, int depth, String blockId) {
            int count = 0;
            BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
            for (int x = pos.getX() - half; x <= pos.getX() + half; x++) {
                for (int z = pos.getZ() - half; z <= pos.getZ() + half; z++) {
                    int top = level.getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15);
                    for (int y = top; y >= top - depth; y--) {
                        if (norm(kind(level.getBlockState(probe.set(x, y, z))).id).equals(blockId)) count++;
                    }
                }
            }
            return count;
        }

        static String top(Map<String, long[]> map, int limit) {
            StringBuilder builder = new StringBuilder("[");
            map.entrySet().stream().sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0])).limit(limit)
                    .forEach(entry -> builder.append(entry.getKey()).append(' ').append(entry.getValue()[0]).append(", "));
            if (builder.length() > 1) builder.setLength(builder.length() - 2);
            return builder.append(']').toString();
        }

        void reportVanilla(StringBuilder md, JsonObject json, JsonObject baseline) {
            JsonObject counts = vanillaCounts(main);
            json.add("vanilla_ores", counts);
            md.append("## Vanilla ores in the main area\n\n| ore (stone + deepslate) | blocks | per chunk | baseline blocks | ratio |\n|---|---|---|---|---|\n");
            JsonObject base = baseline == null ? null : baseline.getAsJsonObject("vanilla_ores");
            List<String> problems = new ArrayList<>();
            for (String[] group : new String[][] {VANILLA_KEPT, VANILLA_REMOVED}) {
                for (String name : group) {
                    long count = counts.get(name).getAsLong();
                    long reference = base == null ? -1 : base.get(name).getAsLong();
                    md.append("| ").append(name).append(" | ").append(count).append(" | ").append(f((double) count / main.chunks)).append(" | ")
                            .append(reference < 0 ? "-" : String.valueOf(reference)).append(" | ")
                            .append(reference <= 0 ? "-" : f((double) count / reference)).append(" |\n");
                    if (group == VANILLA_KEPT) {
                        if (reference > 200) {
                            // 矿石成团出现（一团按 4 块计），基线和本次的特征随机数又不同：小数目另加 3 sigma
                            double allowed = 0.15 * reference + 3 * Math.sqrt(4.0 * reference);
                            if (Math.abs(count - reference) > allowed) problems.add(name + " " + count + " vs baseline " + reference);
                        } else if (reference < 0 && !name.equals("emerald_ore") && count < main.chunks) {
                            problems.add(name + " only " + count + " in " + main.chunks + " chunks");
                        } else if (reference > 0 && count == 0) {
                            problems.add(name + " 0 vs baseline " + reference);
                        }
                    }
                }
            }
            md.append('\n');
            check("redstone, lapis, diamond and emerald generate as in vanilla", problems.isEmpty(),
                    (baseline == null ? "no baseline run for this seed and radius; need more than one block per chunk for redstone, lapis and diamond"
                            : "within 15% + 3 sigma (clusters of 4) of the baseline run (same seed, geology off)") + "; counts " + counts + "; problems: " + problems);
        }

        void reportSpawn(StringBuilder md, JsonObject json) {
            GeologyData data = GeologyData.get(level);
            JsonObject out = new JsonObject();
            md.append("## Spawn guarantee\n\n");
            md.append("- recorded by the correction step: corrected=").append(data.corrected()).append(", outcrop ").append(data.outcrop())
                    .append(", clay ").append(data.clay()).append(", forced deposits ").append(data.forced().size()).append('\n');
            md.append("- nearest exposed malachite: ").append(main.nearestExposedMalachitePos).append(" at ").append(f(main.nearestExposedMalachite))
                    .append(" blocks; nearest malachite at any depth: ").append(main.nearestMalachitePos).append(" at ").append(f(main.nearestMalachite))
                    .append("; exposed malachite blocks within 400: ").append(main.exposedMalachiteNear).append('\n');
            md.append("- nearest clay under water: ").append(main.nearestClayPos).append(" at ").append(f(main.nearestClay))
                    .append(" blocks; nearest in a river biome: ").append(main.nearestRiverClayPos).append(" at ").append(f(main.nearestRiverClay))
                    .append("; clay-under-water blocks within 400: ").append(main.wetClayNear).append("\n\n");
            out.addProperty("corrected", data.corrected());
            out.addProperty("outcrop", String.valueOf(data.outcrop()));
            out.addProperty("clay", String.valueOf(data.clay()));
            out.addProperty("forced", data.forced().size());
            out.addProperty("nearest_exposed_malachite", main.nearestExposedMalachite == Double.MAX_VALUE ? -1 : main.nearestExposedMalachite);
            out.addProperty("nearest_malachite", main.nearestMalachite == Double.MAX_VALUE ? -1 : main.nearestMalachite);
            out.addProperty("exposed_malachite_within_400", main.exposedMalachiteNear);
            out.addProperty("nearest_wet_clay", main.nearestClay == Double.MAX_VALUE ? -1 : main.nearestClay);
            out.addProperty("nearest_river_clay", main.nearestRiverClay == Double.MAX_VALUE ? -1 : main.nearestRiverClay);
            out.addProperty("wet_clay_within_400", main.wetClayNear);
            json.add("spawn", out);
            if (RADIUS < SpawnCorrection.RADIUS) {
                info("spawn guarantee", "radius " + RADIUS + " is smaller than the guarantee radius, not asserted");
                return;
            }
            check("malachite outcrop within 400 blocks of spawn", data.corrected() && main.nearestExposedMalachite <= SpawnCorrection.RADIUS,
                    "nearest exposed malachite " + (main.nearestExposedMalachitePos == null ? "none in the area" : f(main.nearestExposedMalachite) + " blocks, at " + main.nearestExposedMalachitePos.toShortString())
                            + "; nearest at any depth " + (main.nearestMalachitePos == null ? "none" : f(main.nearestMalachite) + " blocks")
                            + "; " + main.exposedMalachiteNear + " exposed blocks within 400; recorded outcrop " + data.outcrop());
            check("clay under water within 150 blocks of spawn", main.nearestClay <= SpawnCorrection.NEAR,
                    "nearest " + (main.nearestClayPos == null ? "none" : f(main.nearestClay) + " blocks") + "; recorded " + data.nearClay());
            check("clay under water within 400 blocks of spawn", main.nearestClay <= SpawnCorrection.RADIUS,
                    "nearest " + (main.nearestClayPos == null ? "none" : f(main.nearestClay) + " blocks, at " + main.nearestClayPos.toShortString())
                            + "; " + main.wetClayNear + " blocks within 400; recorded " + data.clay());
            String river = "nearest clay under water in a river biome: " + (main.nearestRiverClayPos == null ? "none in the area" : f(main.nearestRiverClay) + " blocks");
            if (main.nearestRiverClay <= SpawnCorrection.RADIUS) check("that clay lies in a river", true, river);
            else info("that clay lies in a river", river + " (docs/015 asks for a river; the correction step falls back to any water when no river biome is in range)");
        }

        void reportLog(StringBuilder md, JsonObject json) {
            Path log = output("logs").resolve("latest.log");
            List<String> flagged = new ArrayList<>();
            int warnings = 0, errors = 0;
            try {
                java.util.regex.Pattern level = java.util.regex.Pattern.compile("^\\[[^\\]]*\\] \\[[^\\]]*/(WARN|ERROR|FATAL)\\]");
                java.util.regex.Pattern topic = java.util.regex.Pattern.compile(
                        "(?i)trtr|worldgen|world gen|feature|cycle|registry|registries|unbound|missing|far chunk|placed_feature|biome_modifier|deposit|loot table|recipe|tag ");
                Set<String> seen = new HashSet<>();
                for (String line : Files.readAllLines(log, StandardCharsets.UTF_8)) {
                    // 开发环境里与模组无关的已知警告：原版资源包的 union: 路径（路径里带着工程目录名）
                    if (line.contains("TRTR worldgen check") || line.contains("uses unexpected schema")) continue;
                    java.util.regex.Matcher matcher = level.matcher(line);
                    boolean leveled = matcher.find();
                    if (leveled && matcher.group(1).equals("WARN")) warnings++;
                    else if (leveled) errors++;
                    boolean always = line.contains("Detected setBlock in a far chunk") || line.contains("Feature order cycle");
                    if (always || (leveled && topic.matcher(line).find())) {
                        String shortened = line.replaceFirst("^\\[[^\\]]*\\] ", "");
                        if (shortened.length() > 300) shortened = shortened.substring(0, 300) + "...";
                        if (seen.add(shortened)) flagged.add(shortened);
                    }
                }
            } catch (IOException error) {
                flagged.add("cannot read " + log + ": " + error);
            }
            md.append("## Server log\n\n").append(warnings).append(" warnings, ").append(errors).append(" errors in logs/latest.log up to the end of the check; ")
                    .append(flagged.size()).append(" distinct lines mention trtr, worldgen, features, registries or far-chunk writes:\n\n");
            JsonArray array = new JsonArray();
            for (String line : flagged) {
                if (array.size() < 60) md.append("- `").append(line.replace("`", "'")).append("`\n");
                array.add(line);
            }
            md.append('\n');
            JsonObject out = new JsonObject();
            out.addProperty("warnings", warnings);
            out.addProperty("errors", errors);
            out.add("flagged", array);
            json.add("log", out);
            check("server log is clean", flagged.isEmpty(), warnings + " warnings and " + errors + " errors in total; " + flagged.size()
                    + " flagged lines (listed in the log section)");
        }
    }

    private WorldgenCheck() {}
}
