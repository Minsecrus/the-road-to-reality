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

/** docs/015 矿床类型、生成实现要点：形状、分带、品位、地表迹象、放置的确定性。 */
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

    @Test
    void veinHasTheDesignedSizeAndIsOneConnectedSheet() {
        for (long seed = 1; seed <= 12; seed++) {
            DepositInstance deposit = DepositInstance.create(copperVein(), seed, 0, SURFACE, 0);
            MapSink sink = generateWhole(deposit, MapSink.flat(SURFACE));
            assertTrue(sink.blocks.size() > 2000, "a vein is a real ore body, got " + sink.blocks.size());
            int minY = sink.blocks.keySet().stream().mapToInt(MapSink.Cell::y).min().orElseThrow();
            int maxY = sink.blocks.keySet().stream().mapToInt(MapSink.Cell::y).max().orElseThrow();
            assertEquals(SURFACE - 1, maxY, "an outcropping vein reaches the surface");
            assertTrue(minY >= SURFACE - 1 - 61 && minY <= SURFACE - 1 - 45, "extends about 60 down, bottom at " + minY);
            double span = 0;
            for (MapSink.Cell a : sink.blocks.keySet()) {
                if (a.y() != SURFACE - 3) continue;
                for (MapSink.Cell b : sink.blocks.keySet()) {
                    if (b.y() == a.y()) span = Math.max(span, Math.hypot(a.x() - b.x(), a.z() - b.z()));
                }
            }
            assertTrue(span >= 34 && span <= 84, "strike length 40-80, got " + span);
            // 厚度：每个水平层上矿石格数 / 走向长度，不超过设计上限
            long atLevel = sink.blocks.keySet().stream().filter(cell -> cell.y() == SURFACE - 3).count();
            assertTrue(atLevel / span <= 4.6 && atLevel / span >= 1.0, "mean thickness 2-4, got " + atLevel / span);
        }
    }

    @Test
    void copperVeinIsZonedFromGossanDownToPrimarySulfide() {
        DepositInstance deposit = DepositInstance.create(copperVein(), SEED, 10, SURFACE, -20);
        MapSink sink = generateWhole(deposit, MapSink.flat(SURFACE));
        Map<String, double[]> depthRange = new HashMap<>();
        sink.blocks.forEach((cell, placed) -> {
            double depth = SURFACE - 1 - cell.y();
            double[] range = depthRange.computeIfAbsent(placed.block(), key -> new double[] {Double.MAX_VALUE, -1});
            range[0] = Math.min(range[0], depth);
            range[1] = Math.max(range[1], depth);
        });
        // 带界有 ±1.5 格的起伏
        assertRange(depthRange.get("trtr:gossan"), 0, 0, 5, 8);
        assertRange(depthRange.get("trtr:malachite_ore"), 4, 8, 18, 22);
        assertRange(depthRange.get("minecraft:copper_ore"), 18, 22, 33, 37);
        assertRange(depthRange.get("trtr:chalcopyrite_ore"), 33, 37, 50, 61);
        assertTrue(sink.count("trtr:pyrite_ore") > 0, "pyrite accompanies chalcopyrite");
        assertTrue(sink.count("trtr:chalcopyrite_ore") > 1.5 * sink.count("trtr:pyrite_ore"), "3:1 by weight");
        // 同一柱内自上而下带序不倒
        List<String> order = List.of("trtr:gossan", "trtr:malachite_ore", "minecraft:copper_ore", "trtr:chalcopyrite_ore");
        Map<Long, Integer> lastZone = new HashMap<>();
        sink.blocks.entrySet().stream().sorted((a, b) -> Integer.compare(b.getKey().y(), a.getKey().y())).forEach(entry -> {
            int zone = order.indexOf(entry.getValue().block().equals("trtr:pyrite_ore") ? "trtr:chalcopyrite_ore" : entry.getValue().block());
            long column = ((long) entry.getKey().x() << 32) ^ (entry.getKey().z() & 0xffffffffL);
            assertTrue(zone >= lastZone.getOrDefault(column, 0), "zones never invert going down a column");
            lastZone.put(column, zone);
        });
    }

    private static void assertRange(double[] range, double topMin, double topMax, double bottomMin, double bottomMax) {
        assertNotNull(range, "zone is present");
        assertTrue(range[0] >= topMin && range[0] <= topMax, "zone top at depth " + range[0]);
        assertTrue(range[1] >= bottomMin && range[1] <= bottomMax, "zone bottom at depth " + range[1]);
    }

    @Test
    void gradeIsRichAtTheCoreAndTheSupergeneZoneIsRichest() {
        Map<Ores.Grade, double[]> distance = new EnumMap<>(Ores.Grade.class);
        Map<String, int[]> richByBlock = new HashMap<>();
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
                        int[] rich = richByBlock.computeIfAbsent(sample.block(), key -> new int[2]);
                        if (sample.grade() == Ores.Grade.RICH) rich[0]++;
                        rich[1]++;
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
        for (Ores.Grade grade : Ores.Grade.values()) {
            double share = distance.get(grade)[1] / distance.values().stream().mapToDouble(sum -> sum[1]).sum();
            assertTrue(share > 0.12, grade + " makes up " + share + " of the vein");
        }
        double supergene = richByBlock.get("minecraft:copper_ore")[0] / (double) richByBlock.get("minecraft:copper_ore")[1];
        double oxide = richByBlock.get("trtr:malachite_ore")[0] / (double) richByBlock.get("trtr:malachite_ore")[1];
        assertTrue(supergene > oxide + 0.1, "secondary enrichment: rich share " + supergene + " below the oxide zone's " + oxide);
        assertEquals(Ores.Grade.RICH, DepositInstance.gradeOf(0.62));
        assertEquals(Ores.Grade.MEDIUM, DepositInstance.gradeOf(0.30));
        assertEquals(Ores.Grade.POOR, DepositInstance.gradeOf(0.29));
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
    void coalSeamsAreStackedWithFireclayBelowAndSideriteOnlyAbove() {
        DepositInstance deposit = DepositInstance.create(coalfield(), SEED, 0, SURFACE, 0);
        MapSink sink = generateWhole(deposit, MapSink.flat(SURFACE));
        long coal = sink.count("trtr:bituminous_coal_seam");
        assertTrue(coal > 20_000, "a coalfield lasts an era: " + coal + " blocks");
        assertTrue(sink.count("trtr:fireclay") > coal * 0.5, "every seam sits on fireclay");
        assertTrue(sink.count("trtr:siderite_ore") > 0 && sink.count("trtr:siderite_ore") < coal * 0.2, "siderite nodules are scattered");
        int floorChecked = 0;
        java.util.Set<Integer> seamLevels = new java.util.TreeSet<>();
        for (var entry : sink.blocks.entrySet()) {
            MapSink.Cell cell = entry.getKey();
            MapSink.Placed below = sink.blocks.get(new MapSink.Cell(cell.x(), cell.y() - 1, cell.z()));
            MapSink.Placed above = sink.blocks.get(new MapSink.Cell(cell.x(), cell.y() + 1, cell.z()));
            switch (entry.getValue().block()) {
                case "trtr:bituminous_coal_seam" -> {
                    if (cell.x() == 3 && cell.z() == 3) seamLevels.add(cell.y());
                    if (below != null && !below.block().equals("trtr:bituminous_coal_seam")) {
                        assertEquals("trtr:fireclay", below.block(), "seat earth under the coal");
                        floorChecked++;
                    }
                }
                case "trtr:siderite_ore" -> assertTrue(below != null && below.block().equals("trtr:bituminous_coal_seam"),
                        "siderite lies on top of a seam");
                case "trtr:fireclay" -> assertTrue(above != null && !above.block().equals("trtr:siderite_ore"));
                default -> fail("unexpected block " + entry.getValue().block());
            }
            assertTrue(SURFACE - 1 - cell.y() >= 8, "buried: depth " + (SURFACE - 1 - cell.y()));
        }
        assertTrue(floorChecked > 1000);
        // 多层：中心柱上至少两段不相连的煤
        int runs = 0;
        Integer previous = null;
        for (int y : seamLevels) {
            if (previous == null || y != previous + 1) runs++;
            previous = y;
        }
        assertTrue(runs >= 2 && runs <= 4, "2-4 seams, got " + runs + " at " + seamLevels);
    }

    @Test
    void lensPipeAndCrustHaveTheirShapes() {
        DepositType lens = DepositType.builder("t:lens", Kind.LENS).radius(10, 10).thickness(12, 12).top(10, 10)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        MapSink sink = generateWhole(DepositInstance.create(lens, 4, 0, SURFACE, 0), MapSink.flat(SURFACE));
        double volume = 4.0 / 3 * Math.PI * 10 * 13 * 6; // 平均水平半轴 10 × 13
        assertTrue(sink.blocks.size() > volume * 0.5 && sink.blocks.size() < volume * 1.8, "ellipsoid volume, got " + sink.blocks.size());
        for (MapSink.Cell cell : sink.blocks.keySet()) {
            int depth = SURFACE - 1 - cell.y();
            assertTrue(depth >= 9 && depth <= 24, "lens between 10 and 22 below surface: " + depth);
        }

        DepositType pipe = DepositType.builder("t:pipe", Kind.PIPE).radius(30, 30).depth(90, 90).top(6, 6).fill(0.3).gradeBias(-0.9)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        sink = generateWhole(DepositInstance.create(pipe, 4, 0, SURFACE, 0), MapSink.flat(SURFACE));
        double cylinder = Math.PI * 30 * 30 * 91;
        assertTrue(sink.blocks.size() > cylinder * 0.2 && sink.blocks.size() < cylinder * 0.42, "disseminated: ~30% of the pipe, got "
                + sink.blocks.size() / cylinder);
        assertTrue(sink.blocks.values().stream().allMatch(placed -> placed.grade() == Ores.Grade.POOR), "porphyry ore is all low grade");

        DepositType crust = DepositType.builder("t:crust", Kind.LAYER).radius(10, 10).thickness(1, 1).followSurface(true)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        java.util.function.IntBinaryOperator slope = (x, z) -> SURFACE + x / 2;
        MapSink sloped = generateWhole(DepositInstance.create(crust, 4, 0, SURFACE, 0), new MapSink(slope));
        assertTrue(sloped.blocks.size() > 150);
        for (MapSink.Cell cell : sloped.blocks.keySet()) {
            assertEquals(slope.applyAsInt(cell.x(), cell.z()) - 1, cell.y(), "a crust is the top block of the ground wherever the ground is");
        }
    }

    @Test
    void floatStonesThinOutWithDistanceAndPlantsGrowOnlyOverTheOre() {
        DepositType type = copperVein();
        assertEquals(0.05, DepositGenerator.indicatorChance(type.floatStones(), 0, true), 1e-9);
        assertTrue(DepositGenerator.indicatorChance(type.floatStones(), 10, true) > DepositGenerator.indicatorChance(type.floatStones(), 20, true));
        assertEquals(0, DepositGenerator.indicatorChance(type.floatStones(), 31, true));
        assertTrue(DepositGenerator.indicatorChance(type.floatStones(), 10, false) < 0.5 * DepositGenerator.indicatorChance(type.floatStones(), 10, true),
                "float rolls downhill");

        int near = 0, far = 0, flowers = 0;
        for (long seed = 1; seed <= 10; seed++) {
            DepositInstance deposit = DepositInstance.create(type, seed, 0, SURFACE, 0);
            MapSink sink = generateWhole(deposit, MapSink.flat(SURFACE));
            for (var entry : sink.surface.entrySet()) {
                double distance = deposit.horizontalDistance(entry.getKey().x(), entry.getKey().z());
                assertEquals(SURFACE, entry.getKey().y(), "indications sit on the ground");
                if (entry.getValue().equals("trtr:copper_flower")) {
                    assertTrue(distance <= 3, "indicator plants mark the ore body itself");
                    flowers++;
                } else {
                    assertEquals("trtr:malachite_float", entry.getValue());
                    assertTrue(distance <= 30);
                    if (distance <= 10) near++;
                    else if (distance > 20) far++;
                }
            }
        }
        assertTrue(near > 20 && flowers > 5, "found " + near + " float near the veins and " + flowers + " flowers");
        assertTrue(near > 3 * far, "float is dense near the vein (" + near + ") and sparse far away (" + far + ")");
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
    void frequencyHostRockBiomeAndDistanceFiltersHold() {
        DepositType any = DepositType.builder("t:any", Kind.LENS).frequency(2).radius(5, 5).thickness(6, 6)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        DepositType far = DepositType.builder("t:far", Kind.LENS).frequency(2).radius(5, 5).thickness(6, 6).minOriginDistance(3000)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        DepositType swamp = DepositType.builder("t:swamp", Kind.LAYER).frequency(4).radius(8, 8).thickness(1, 1).biomes("#c:is_swamp")
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).build();
        DepositType vein = copperVein();
        Lithology lithology = new Lithology(SEED);
        DepositField field = new DepositField(SEED, List.of(any, far, swamp, vein), lithology, FLAT);
        int half = 10_000; // 20 km × 20 km = 400 个"每千格见方"
        Map<String, Integer> counts = new HashMap<>();
        for (DepositInstance deposit : field.intersecting(-half, -half, half, half)) {
            if (Math.abs(deposit.x()) > half || Math.abs(deposit.z()) > half) continue;
            counts.merge(deposit.type().id(), 1, Integer::sum);
            switch (deposit.type().id()) {
                case "t:far" -> assertTrue(Math.hypot(deposit.x(), deposit.z()) >= 3000, "scarce resources keep away from the origin");
                case "t:swamp" -> assertTrue(Math.floorMod(deposit.x(), 512) < 256, "bog deposits only in swamp biomes");
                case "trtr:copper_vein" -> assertTrue(vein.hosts().contains(lithology.rockAt(deposit.x(), 63 - 8, deposit.z())),
                        "copper veins sit in andesite or diorite");
                default -> { }
            }
        }
        assertEquals(800, counts.get("t:any"), 80, "2 per 1000x1000 over 400 squares");
        assertTrue(counts.get("t:far") < counts.get("t:any") && counts.get("t:far") > 600);
        assertTrue(counts.get("t:swamp") > 1400 && counts.get("t:swamp") <= 1700, "swamp deposits " + counts.get("t:swamp"));
        // 围岩只占世界的一成多；网格按通过率加密，实得频率回到名义值（1.5 × 400 = 600）上下
        double share = field.acceptance(vein);
        assertTrue(share > 0.03 && share < 0.3, "andesite and diorite are a small part of the world: " + share);
        assertEquals(1.5 / share, field.candidateDensity(vein), 1e-9);
        assertEquals(1.0, field.acceptance(any), 1e-9, "an unrestricted type on land passes everywhere");
        assertEquals(0.5, field.acceptance(swamp), 0.03);
        assertEquals(600, counts.get("trtr:copper_vein"), 150, "copper veins " + counts.get("trtr:copper_vein"));
        assertEquals(577, vein.cellSize());
        assertEquals(0.5, vein.cellChance(), 0.01);
    }

    @Test
    void laterTypesStepAsideAndTheOrderOfPlacementIsFixed() {
        // 两类不挑围岩的大透镜，深度相同、密度高：不让开的话会大量重叠
        DepositType rare = DepositType.builder("t:rare", Kind.LENS).frequency(6).radius(30, 30).thickness(10, 10).top(10, 10)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:rare_ore", 1, 0)).build();
        DepositType common = DepositType.builder("t:common", Kind.LENS).frequency(12).radius(30, 30).thickness(10, 10).top(10, 10)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:common_ore", 1, 0)).build();
        // 深度不相干的一类：它不必让
        DepositType deep = DepositType.builder("t:deep", Kind.LENS).frequency(12).radius(30, 30).thickness(10, 10).top(60, 60)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:deep_ore", 1, 0)).build();
        DepositField field = new DepositField(SEED, List.of(common, deep, rare), new Lithology(SEED), FLAT);
        assertEquals(List.of("t:rare", "t:common", "t:deep"), field.placementOrder().stream().map(DepositType::id).toList(),
                "rarer types are placed first, ties by id");
        List<DepositInstance> all = field.intersecting(-3000, -3000, 3000, 3000);
        List<String> typeOrder = all.stream().map(deposit -> deposit.type().id()).distinct().toList();
        assertEquals(List.of("t:rare", "t:common", "t:deep"), typeOrder, "the list comes in the order it is written into the world");
        int rareCount = 0, commonCount = 0, deepOverRare = 0;
        for (DepositInstance a : all) {
            if (a.type() == rare) rareCount++;
            if (a.type() != common) continue;
            commonCount++;
            for (DepositInstance b : all) {
                if (b.type() == rare) assertFalse(a.mayOverlap(b), "a common body at " + a.x() + "," + a.z() + " overlaps a rare one at " + b.x() + "," + b.z());
            }
        }
        for (DepositInstance a : all) {
            if (a.type() != deep) continue;
            for (DepositInstance b : all) {
                if (b.type() == rare && Math.hypot(a.x() - b.x(), a.z() - b.z()) < 40) deepOverRare++;
            }
        }
        assertTrue(rareCount > 150 && commonCount > 300, rareCount + " rare and " + commonCount + " common bodies in 36 km2");
        assertTrue(deepOverRare > 0, "bodies at another depth need not step aside");
        // 同一批矿床，换个查询窗口顺序不变
        List<DepositInstance> again = new DepositField(SEED, List.of(common, deep, rare), new Lithology(SEED), FLAT).intersecting(-3000, -3000, 3000, 3000);
        assertEquals(all.stream().map(d -> d.type().id() + d.x() + ":" + d.z()).toList(), again.stream().map(d -> d.type().id() + d.x() + ":" + d.z()).toList());
    }

    @Test
    void zonesCanCarryTheirOresInLargerPatches() {
        DepositType type = DepositType.builder("t:patchy", Kind.LENS).frequency(1).radius(20, 20).thickness(20, 20).top(4, 4)
                .zone(new DepositType.Zone("oxide", 0, Double.POSITIVE_INFINITY,
                        List.of(new OreEntry("t:malachite", 5, 0), new OreEntry("t:tennantite", 1, 0)), 7)).build();
        DepositInstance deposit = DepositInstance.create(type, 5, 0, SURFACE, 0);
        MapSink sink = generateWhole(deposit, MapSink.flat(SURFACE));
        long arsenical = sink.blocks.values().stream().filter(placed -> placed.block().equals("t:tennantite")).count();
        double part = arsenical / (double) sink.blocks.size();
        assertTrue(part > 0.08 && part < 0.28, "about a sixth of the zone is arsenical: " + part);
        // 成段：含砷的格子，同一个 7 格见方的团里都是它
        for (var entry : sink.blocks.entrySet()) {
            if (!entry.getValue().block().equals("t:tennantite")) continue;
            MapSink.Cell cell = entry.getKey();
            var neighbour = sink.blocks.get(new MapSink.Cell(Math.floorDiv(cell.x(), 7) * 7 + (Math.floorMod(cell.x(), 7) == 0 ? 1 : 0), cell.y(), cell.z()));
            if (neighbour != null) assertEquals("t:tennantite", neighbour.block(), "arsenical ore comes in stretches, not specks");
        }
    }

    @Test
    void heavySandFadesWithDistanceAndFavoursTheDownstreamSide() {
        assertEquals(1.0, DepositField.placerAbundance(0, 200, true), 1e-9);
        assertEquals(0, DepositField.placerAbundance(200, 200, true), 1e-9);
        assertTrue(DepositField.placerAbundance(50, 200, true) > DepositField.placerAbundance(150, 200, true));
        assertEquals(0.3 * DepositField.placerAbundance(80, 200, true), DepositField.placerAbundance(80, 200, false), 1e-9);

        DepositType tin = DepositType.builder("t:tin", Kind.VEIN).frequency(0.5).length(20, 40).thickness(1, 2).depth(30, 30).dip(65, 90)
                .zone("z", 0, Double.POSITIVE_INFINITY, new OreEntry("t:ore", 1, 0)).placer("cassiterite", 200).build();
        DepositField field = new DepositField(SEED, List.of(tin), new Lithology(SEED), FLAT);
        DepositInstance deposit = field.intersecting(-4000, -4000, 4000, 4000).getFirst();
        List<DepositField.PlacerSource> close = field.placerSources(deposit.x() + 30, deposit.z());
        assertEquals(1, close.stream().filter(source -> source.mineral().equals("cassiterite") && Math.abs(source.distance() - 30) < 1e-6).count());
        assertTrue(close.getFirst().abundance(SURFACE - 5) > close.getFirst().abundance(SURFACE + 5), "sampling below the deposit finds more");
        assertTrue(field.placerSources(deposit.x() + 150, deposit.z()).stream().mapToDouble(s -> s.abundance(SURFACE)).max().orElse(0)
                < close.getFirst().abundance(SURFACE));
        assertTrue(field.placerSources(deposit.x() + 201, deposit.z()).stream().noneMatch(s -> Math.abs(s.distance() - 201) < 1e-6));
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
