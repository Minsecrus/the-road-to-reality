package com.trtr.process.geo;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.trtr.process.Ores;
import com.trtr.process.geo.DepositType.Kind;
import com.trtr.process.geo.DepositType.OreEntry;
import org.junit.jupiter.api.Test;

/** docs/015 矿床生成：与区块次序无关、放置的确定性、过滤与让位、品位重算。 */
class DepositTest {
    private static final long SEED = 77123L;
    private static final int SURFACE = 100;

    /** 脉状铜矿，数值与 data/trtr/trtr/deposit/copper_vein.json 相同。 */
    static DepositType copperVein() {
        return DepositType.builder("trtr:copper_vein", Kind.VEIN).frequency(1.5)
                .hosts(List.of(RockType.ANDESITE, RockType.DIORITE))
                .length(40, 80).thickness(2, 4).depth(60, 60).dip(70, 90).zonesFromSurface(true)
                .zone("gossan", 0, 6, new OreEntry("trtr:gossan", 1, 0))
                .zone("oxide", 6, 20, new OreEntry("trtr:malachite_ore", 1, 0))
                .zone("supergene", 20, 35, new OreEntry("minecraft:copper_ore", 1, 0.25))
                .zone("primary", 35, Double.POSITIVE_INFINITY, new OreEntry("trtr:chalcopyrite_ore", 3, 0), new OreEntry("trtr:pyrite_ore", 1, 0))
                .floatStones("trtr:malachite_float", 30, 0.05).plant("trtr:copper_flower", 3, 0.04).build();
    }

    static DepositType coalfield() {
        return DepositType.builder("trtr:bituminous_coalfield", Kind.LAYER).frequency(0.35)
                .radius(90, 140).thickness(1, 3).bodies(2, 4, 9).top(12, 40)
                .zone("seam", 0, Double.POSITIVE_INFINITY, new OreEntry("trtr:bituminous_coal_seam", 1, 0))
                .accessory("trtr:fireclay", true, 2, 1).accessory("trtr:siderite_ore", false, 1, 0.12).build();
    }

    private static MapSink generateWhole(DepositInstance deposit, MapSink sink) {
        DepositGenerator.generate(deposit, deposit.minX() - 40, deposit.minZ() - 40, deposit.maxX() + 40, deposit.maxZ() + 40, sink);
        return sink;
    }

    private static final DepositField.Terrain FLAT = new DepositField.Terrain() {
        @Override public int surfaceY(int x, int z) { return SURFACE; }
        @Override public int seaLevel() { return 63; }
        @Override public boolean biomeMatches(String selector, int x, int y, int z) { return selector.contains("swamp") && Math.floorMod(x, 512) < 256; }
    };

    /** 邻镇挖掉的几成成了填着废石的采房：多挖只多几间，先后生成的区块接得上；几条线程一边生成一边换表，谁也看不到半张。 */
    @Test
    void whatATownHasDugIsRoomsOfWaste() throws Exception {
        DepositInstance seam = DepositInstance.create(coalfield(), 7, 0, SURFACE, 0);
        String coal = "trtr:bituminous_coal_seam";
        long whole = generateWhole(seam, MapSink.flat(SURFACE)).count(coal);
        MapSink some = MapSink.flat(SURFACE), more = MapSink.flat(SURFACE);
        some.worked = deposit -> 0.3;
        more.worked = deposit -> 0.6;
        generateWhole(seam, some);
        generateWhole(seam, more);
        assertEquals(0.7, some.count(coal) / (double) whole, 0.05);
        assertEquals(0.4, more.count(coal) / (double) whole, 0.05);
        some.blocks.forEach((cell, placed) -> {
            if (placed.block().equals(DepositGenerator.BACKFILL)) assertEquals(DepositGenerator.BACKFILL, more.blocks.get(cell).block(), "what was gone is still gone");
        });

        Map<Long, Double>[] tables = new Map[] {Map.of(seam.seed(), 0.3), Map.of(seam.seed(), 0.6)};
        java.util.concurrent.atomic.AtomicReference<Map<Long, Double>> table = new java.util.concurrent.atomic.AtomicReference<>(tables[0]);
        java.util.concurrent.atomic.AtomicBoolean done = new java.util.concurrent.atomic.AtomicBoolean();
        Thread publisher = new Thread(() -> {
            for (int i = 0; !done.get(); i++) table.set(tables[i & 1]);
        });
        publisher.start();
        try (var workers = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            List<java.util.concurrent.Future<MapSink>> chunks = new java.util.ArrayList<>();
            for (int i = 0; i < 64; i++) {
                int x = 16 * (i % 8 - 4), z = 16 * (i / 8 - 4);
                chunks.add(workers.submit(() -> {
                    MapSink sink = MapSink.flat(SURFACE);
                    sink.worked = deposit -> table.get().getOrDefault(deposit.seed(), 0.0);
                    DepositGenerator.generate(seam, x, z, x + 15, z + 15, sink);
                    return sink;
                }));
            }
            for (var chunk : chunks) {
                chunk.get().blocks.forEach((cell, placed) -> assertTrue(placed.equals(some.blocks.get(cell)) || placed.equals(more.blocks.get(cell)),
                        "a chunk is written by one table or the other"));
            }
        } finally {
            done.set(true);
        }
    }

    @Test
    void gradeIsRichAtTheCoreAndRecomputesTheSameWhenMined() {
        Map<Ores.Grade, double[]> distance = new EnumMap<>(Ores.Grade.class);
        for (long seed = 1; seed <= 6; seed++) {
            DepositInstance deposit = DepositInstance.create(copperVein(), seed, 0, SURFACE, 0);
            for (int x = deposit.minX(); x <= deposit.maxX(); x++) {
                for (int z = deposit.minZ(); z <= deposit.maxZ(); z++) {
                    if (!deposit.columnMayContain(x, z)) continue;
                    for (int y = SURFACE - 1; y > SURFACE - 64; y--) {
                        DepositInstance.Sample sample = deposit.sample(x, y, z, SURFACE);
                        if (sample == null) continue;
                        double[] sum = distance.computeIfAbsent(sample.grade(), key -> new double[2]);
                        sum[0] += sample.coreDistance();
                        sum[1]++;
                        assertEquals(sample.grade(), deposit.gradeFor(x, y, z, sample.block()),
                                "a vanilla ore block recomputes the same grade when it is mined");
                    }
                }
            }
        }
        double rich = distance.get(Ores.Grade.RICH)[0] / distance.get(Ores.Grade.RICH)[1];
        double medium = distance.get(Ores.Grade.MEDIUM)[0] / distance.get(Ores.Grade.MEDIUM)[1];
        double poor = distance.get(Ores.Grade.POOR)[0] / distance.get(Ores.Grade.POOR)[1];
        assertTrue(rich < medium && medium < poor, "core distance by grade: " + rich + " " + medium + " " + poor);
    }

    @Test
    void generatingChunkByChunkInAnyOrderEqualsGeneratingAtOnce() {
        for (DepositType type : List.of(copperVein(), coalfield())) {
            DepositInstance deposit = DepositInstance.create(type, SEED, 5, SURFACE, 9);
            java.util.function.IntBinaryOperator hills = (x, z) -> SURFACE + (int) Math.round(6 * GeoNoise.value2(5, x / 40.0, z / 40.0));
            MapSink whole = generateWhole(deposit, new MapSink(hills));
            MapSink chunked = new MapSink(hills);
            List<int[]> chunks = new ArrayList<>();
            for (int cx = Math.floorDiv(deposit.minX() - 40, 16); cx <= Math.floorDiv(deposit.maxX() + 40, 16); cx++) {
                for (int cz = Math.floorDiv(deposit.minZ() - 40, 16); cz <= Math.floorDiv(deposit.maxZ() + 40, 16); cz++) {
                    chunks.add(new int[] {cx, cz});
                }
            }
            Collections.shuffle(chunks, new Random(3));
            for (int[] chunk : chunks) {
                DepositGenerator.generate(deposit, chunk[0] * 16, chunk[1] * 16, chunk[0] * 16 + 15, chunk[1] * 16 + 15, chunked);
            }
            assertFalse(whole.blocks.isEmpty());
            assertEquals(whole.blocks, chunked.blocks, type.id() + " ore");
            assertEquals(whole.surface, chunked.surface, type.id() + " surface indications");
            // 幂等：再生成一遍不会多放
            int before = chunked.blocks.size();
            generateWhole(deposit, chunked);
            assertEquals(before, chunked.blocks.size());
        }
    }

    @Test
    void placementIsDeterministicAndIndependentOfTheQueryWindow() {
        DepositType any = DepositType.builder("t:any", Kind.LENS).frequency(2).radius(5, 5).thickness(6, 6).top(10, 20)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        DepositField a = new DepositField(SEED, List.of(any, copperVein()), new Lithology(SEED), FLAT);
        DepositField b = new DepositField(SEED, List.of(any, copperVein()), new Lithology(SEED), FLAT);
        List<DepositInstance> big = a.intersecting(-3000, -3000, 3000, 3000);
        assertFalse(big.isEmpty());
        for (DepositInstance deposit : big) {
            // 从另一个场、用只盖住矿床一角的小窗口查，得到同一处矿床
            List<DepositInstance> small = b.intersecting(deposit.x() + 3, deposit.z() - 9, deposit.x() + 18, deposit.z() + 6);
            DepositInstance twin = small.stream().filter(other -> other.type().id().equals(deposit.type().id())
                    && other.x() == deposit.x() && other.z() == deposit.z()).findFirst().orElse(null);
            assertNotNull(twin, "deposit at " + deposit.x() + "," + deposit.z() + " seen from a neighbouring chunk");
            assertEquals(deposit.seed(), twin.seed());
            for (int probe = 0; probe < 50; probe++) {
                int x = deposit.x() + probe % 7 - 3, y = SURFACE - 12 - probe % 9, z = deposit.z() + probe % 5 - 2;
                assertEquals(deposit.sample(x, y, z, SURFACE), twin.sample(x, y, z, SURFACE));
            }
        }
        DepositField other = new DepositField(SEED + 1, List.of(any, copperVein()), new Lithology(SEED + 1), FLAT);
        List<DepositInstance> elsewhere = other.intersecting(-3000, -3000, 3000, 3000);
        assertNotEquals(big.stream().map(d -> d.x() + ":" + d.z()).toList(), elsewhere.stream().map(d -> d.x() + ":" + d.z()).toList());
    }

    @Test
    void frequencyHostRockAndBiomeFiltersHold() {
        DepositType any = DepositType.builder("t:any", Kind.LENS).frequency(2).radius(5, 5).thickness(6, 6)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        DepositType swamp = DepositType.builder("t:swamp", Kind.LAYER).frequency(4).radius(8, 8).thickness(1, 1).biomes("#c:is_swamp")
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        DepositType vein = copperVein();
        Lithology lithology = new Lithology(SEED);
        DepositField field = new DepositField(SEED, List.of(any, swamp, vein), lithology, FLAT);
        int half = 10_000; // 20 km × 20 km = 400 个"每千格见方"
        Map<String, Integer> counts = new HashMap<>();
        for (DepositInstance deposit : field.intersecting(-half, -half, half, half)) {
            if (Math.abs(deposit.x()) > half || Math.abs(deposit.z()) > half) continue;
            counts.merge(deposit.type().id(), 1, Integer::sum);
            switch (deposit.type().id()) {
                case "t:swamp" -> assertTrue(Math.floorMod(deposit.x(), 512) < 256, "bog deposits only in swamp biomes");
                case "trtr:copper_vein" -> assertTrue(vein.hosts().contains(lithology.rockAt(deposit.x(), 63 - 8, deposit.z())),
                        "copper veins sit in andesite or diorite");
                default -> { }
            }
        }
        assertEquals(800, counts.get("t:any"), 80, "2 per 1000x1000 over 400 squares");
        assertTrue(counts.get("t:swamp") > 1400 && counts.get("t:swamp") <= 1700, "swamp deposits " + counts.get("t:swamp"));
        // 围岩只占世界的一成多；网格按通过率加密，实得频率回到名义值（1.5 × 400 = 600）上下
        double share = field.acceptance(vein);
        assertTrue(share > 0.03 && share < 0.3, "andesite and diorite are a small part of the world: " + share);
        assertEquals(1.5 / share, field.candidateDensity(vein), 1e-9);
        assertEquals(1.0, field.acceptance(any), 1e-9, "an unrestricted type on land passes everywhere");
        assertEquals(0.5, field.acceptance(swamp), 0.03);
        assertEquals(600, counts.get("trtr:copper_vein"), 150, "copper veins " + counts.get("trtr:copper_vein"));
    }

    @Test
    void forcedDepositsJoinTheFieldLikeNaturalOnes() {
        DepositType outcrop = DepositType.builder("trtr:spawn_copper_outcrop", Kind.VEIN).frequency(0).length(22, 30).thickness(3, 4)
                .depth(26, 26).dip(75, 90).zonesFromSurface(true)
                .zone("oxide", 0, Double.POSITIVE_INFINITY, new OreEntry("trtr:malachite_ore", 1, 0)).build();
        DepositField field = new DepositField(SEED, List.of(outcrop), new Lithology(SEED), FLAT);
        assertTrue(field.intersecting(-5000, -5000, 5000, 5000).isEmpty(), "frequency 0 never generates on its own");
        DepositInstance forced = field.instantiate(outcrop, 200, -100, 1);
        field.addForced(forced);
        assertEquals(List.of(forced), field.intersecting(192, -112, 207, -97));
        assertEquals(List.of(forced), field.within(outcrop, 0, 0, 400));
        assertTrue(field.intersecting(2000, 2000, 2015, 2015).isEmpty());
        MapSink sink = generateWhole(forced, MapSink.flat(SURFACE));
        assertTrue(sink.blocks.keySet().stream().anyMatch(cell -> cell.y() == SURFACE - 1), "the guaranteed vein crops out");
        assertTrue(sink.blocks.values().stream().allMatch(placed -> placed.block().equals("trtr:malachite_ore")));
    }
}
