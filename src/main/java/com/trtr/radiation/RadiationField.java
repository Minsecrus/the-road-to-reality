package com.trtr.radiation;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.process.RadiationRules;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 一处的剂量率。源（封装的镭、燃料、X 光管、箱子里的矿）各自每隔一两秒报一次自己在哪、有多强，不报就过期；
 * 问到某一点时才把附近的源按距离和当中的方块折算过来。没有人、没有仪器的地方什么也不算。
 */
public final class RadiationField {
    /** 够不着的距离，格。 */
    public static final int RANGE = 32;
    private static final int ORE_RANGE = 5;
    private static final int BOX_RANGE = 8;
    /** 弱到这个数的不必去数当中隔着什么，mSv/h。 */
    private static final double NEGLIGIBLE = 1e-6;
    /** 射束外面：管壳挡住了，只漏百分之一。 */
    private static final double LEAK = 0.01;
    /** 射束的半张角约 20°。 */
    private static final double CONE = 0.94;
    static final int SURVEY_TICKS = 40;

    /** 方块标签：挡得住射线的分几档，其余整块的按岩石、砖石 2.5 g/cm³ 算。 */
    public static final TagKey<Block> LEAD = tag("shielding/lead"), IRON = tag("shielding/iron"), GRAPHITE = tag("shielding/graphite"),
            LIGHT = tag("shielding/light");
    /** 铀矿：带子体的矿层，也往巷道里放氡（mineworks.MineAtmosphere）。 */
    public static final TagKey<Block> URANIUM_ORES = tag("uranium_ores");

    private record Source(BlockPos pos, double strength, Direction beam, long expires) {}

    private static final class State {
        final Long2ObjectOpenHashMap<List<Source>> byChunk = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Long> surveyed = new Long2ObjectOpenHashMap<>();
    }

    private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, path));
    }

    private static State state(ServerLevel level) {
        return STATES.computeIfAbsent(level, key -> new State());
    }

    // ---- 报到

    /** pos 处有一个源，一米外 strength mSv/h；ticks 刻以内要再报一次，不报就当它走了。 */
    public static void report(ServerLevel level, BlockPos pos, double strength, int ticks) {
        put(level, new Source(pos.immutable(), strength, null, level.getGameTime() + ticks));
    }

    /**
     * 给 X 光管用：管子开着时每秒报一次。射线从 tube 朝 facing 射出一束，正前方一米外每小时 milliSieverts 毫希；
     * 照到的人和居民自动记进剂量，底片、计数器也看得见，铅和墙照样挡。
     */
    public static void beam(ServerLevel level, BlockPos tube, Direction facing, double milliSieverts) {
        put(level, new Source(tube.immutable(), milliSieverts, facing, level.getGameTime() + 19)); // seen by one reckoning a second, never by two
    }

    private static void put(ServerLevel level, Source source) {
        List<Source> list = state(level).byChunk.computeIfAbsent(chunk(source.pos), key -> new ArrayList<>());
        list.removeIf(old -> old.pos.equals(source.pos) && old.beam == source.beam);
        if (source.strength > 0) list.add(source);
    }

    private static long chunk(BlockPos pos) {
        return net.minecraft.world.level.ChunkPos.asLong(pos);
    }

    // ---- 查询

    /** 空间一点的剂量率，mSv/h，不含天然本底。 */
    public static double at(ServerLevel level, Vec3 point) {
        double total = Contamination.near(level, point);
        State state = STATES.get(level);
        if (state == null) return total;
        long now = level.getGameTime();
        int chunkX = SectionPos.blockToSectionCoord(point.x), chunkZ = SectionPos.blockToSectionCoord(point.z);
        for (int x = chunkX - 2; x <= chunkX + 2; x++) {
            for (int z = chunkZ - 2; z <= chunkZ + 2; z++) {
                List<Source> list = state.byChunk.get(net.minecraft.world.level.ChunkPos.asLong(x, z));
                if (list == null) continue;
                for (Iterator<Source> each = list.iterator(); each.hasNext(); ) {
                    Source source = each.next();
                    if (source.expires < now) {
                        each.remove();
                        continue;
                    }
                    Vec3 from = Vec3.atCenterOf(source.pos);
                    double distance = from.distanceTo(point);
                    if (distance > RANGE) continue;
                    double open = RadiationRules.inverseSquare(source.strength, distance);
                    if (source.beam != null && !inBeam(source, from, point, distance)) open *= LEAK;
                    if (open < NEGLIGIBLE) continue;
                    total += open * transmission(level, source.pos, from, point);
                }
            }
        }
        return total;
    }

    /** 地上一格的剂量率（仪器用）：先看一遍周围的矿和箱子。 */
    public static double measure(ServerLevel level, BlockPos pos) {
        survey(level, pos);
        return at(level, Vec3.atCenterOf(pos)) + dropped(level, Vec3.atCenterOf(pos));
    }

    private static boolean inBeam(Source source, Vec3 from, Vec3 point, double distance) {
        Vec3 axis = Vec3.atLowerCornerOf(source.beam.getNormal());
        return distance < 0.7 || point.subtract(from).dot(axis) >= CONE * distance;
    }

    /** 从源到这一点，当中的方块让几成过去。源和要量的那一格自己不算。 */
    private static double transmission(ServerLevel level, BlockPos source, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        double length = way.length();
        int steps = Math.max(1, (int) Math.ceil(length * 2));
        double each = length / steps;
        double left = 1;
        BlockPos target = BlockPos.containing(to);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int step = 0; step < steps && left > 1e-9; step++) {
            double t = (step + 0.5) / steps;
            cursor.set(from.x + way.x * t, from.y + way.y * t, from.z + way.z * t);
            if (cursor.equals(source) || cursor.equals(target) || !level.isLoaded(cursor)) continue;
            double density = density(level, cursor, level.getBlockState(cursor));
            if (density > 0) left *= RadiationRules.transmission(density, each);
        }
        return left;
    }

    /** 这一格挡射线的密度，g/cm³。不满一格的按碰撞箱占的体积折。 */
    public static double density(ServerLevel level, BlockPos pos, BlockState state) {
        if (state.isAir()) return 0;
        if (state.getFluidState().is(FluidTags.WATER)) return 1;
        var shape = state.getCollisionShape(level, pos);
        if (shape.isEmpty()) return 0;
        double filled = 1;
        if (!state.isCollisionShapeFullBlock(level, pos)) {
            AABB box = shape.bounds();
            filled = Math.min(1, box.getXsize() * box.getYsize() * box.getZsize());
        }
        return filled * (state.is(LEAD) ? 11.3 : state.is(IRON) ? 7.8 : state.is(GRAPHITE) ? 1.7
                : state.is(LIGHT) || state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.LEAVES) || state.is(BlockTags.WOOL) ? 0.6
                : state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? 1.6 : 2.5);
    }

    // ---- 清点周围不会自己报到的东西：矿层、箱子

    /** 看一遍 pos 周围的铀矿和装着放射性东西的箱子，替它们报到。同一处两秒内只看一次。 */
    static void survey(ServerLevel level, BlockPos pos) {
        State state = state(level);
        long key = SectionPos.asLong(pos), now = level.getGameTime();
        Long last = state.surveyed.get(key);
        if (last != null && now - last < SURVEY_TICKS && now >= last) return;
        if (state.surveyed.size() > 512) state.surveyed.clear();
        state.surveyed.put(key, Long.valueOf(now));
        for (BlockPos ore : ores(level, pos, ORE_RANGE)) report(level, ore, Radioactivity.ofOre(level.getBlockState(ore)), 2 * SURVEY_TICKS);
        for (int x = SectionPos.blockToSectionCoord(pos.getX() - BOX_RANGE); x <= SectionPos.blockToSectionCoord(pos.getX() + BOX_RANGE); x++) {
            for (int z = SectionPos.blockToSectionCoord(pos.getZ() - BOX_RANGE); z <= SectionPos.blockToSectionCoord(pos.getZ() + BOX_RANGE); z++) {
                if (!level.hasChunk(x, z)) continue;
                for (Map.Entry<BlockPos, BlockEntity> entry : level.getChunk(x, z).getBlockEntities().entrySet()) {
                    if (!(entry.getValue() instanceof Container box) || !entry.getKey().closerThan(pos, BOX_RANGE + 1)) continue;
                    double strength = 0;
                    for (int slot = 0; slot < Math.min(54, box.getContainerSize()); slot++) strength += Radioactivity.of(box.getItem(slot));
                    if (strength > NEGLIGIBLE) report(level, entry.getKey(), strength, 2 * SURVEY_TICKS);
                }
            }
        }
    }

    /** radius 格内的铀矿方块。整段没有铀矿的区段一步跳过。 */
    static List<BlockPos> ores(ServerLevel level, BlockPos origin, int radius) {
        return ores(level, origin, radius, radius, radius);
    }

    static List<BlockPos> ores(ServerLevel level, BlockPos origin, int radius, int up, int down) {
        List<BlockPos> found = new ArrayList<>();
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - down), maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + up);
        for (int chunkX = SectionPos.blockToSectionCoord(origin.getX() - radius); chunkX <= SectionPos.blockToSectionCoord(origin.getX() + radius); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(origin.getZ() - radius); chunkZ <= SectionPos.blockToSectionCoord(origin.getZ() + radius); chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) continue;
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                for (int sectionY = SectionPos.blockToSectionCoord(minY); sectionY <= SectionPos.blockToSectionCoord(maxY); sectionY++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));
                    if (section.hasOnlyAir() || !section.maybeHas(each -> each.is(URANIUM_ORES))) continue;
                    for (int y = Math.max(minY, sectionY << 4); y <= Math.min(maxY, (sectionY << 4) + 15); y++) {
                        for (int z = Math.max(origin.getZ() - radius, chunkZ << 4); z <= Math.min(origin.getZ() + radius, (chunkZ << 4) + 15); z++) {
                            for (int x = Math.max(origin.getX() - radius, chunkX << 4); x <= Math.min(origin.getX() + radius, (chunkX << 4) + 15); x++) {
                                if (section.getBlockState(x & 15, y & 15, z & 15).is(URANIUM_ORES)) found.add(new BlockPos(x, y, z));
                            }
                        }
                    }
                }
            }
        }
        return found;
    }

    /**
     * 土里冒上来的氡，折成剂量率给验电器和计数器看：矿埋在下面，伽马早被土挡光了，氡却顺着裂隙上来。
     * 1904 年起就这样找铀。只在有人拿仪器量的时候算。
     */
    static double emanation(ServerLevel level, BlockPos ground) {
        double total = 0;
        for (BlockPos ore : ores(level, ground, 6, 0, 32)) {
            double depth = ground.getY() - ore.getY();
            double aside = Math.hypot(ore.getX() - ground.getX(), ore.getZ() - ground.getZ());
            total += Radioactivity.ofOre(level.getBlockState(ore)) * Math.exp(-depth / 10 - aside / 3);
        }
        return total * 0.1;
    }

    /** 掉在地上的放射性东西。 */
    static double dropped(ServerLevel level, Vec3 point) {
        double total = 0;
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, AABB.ofSize(point, 2 * BOX_RANGE, BOX_RANGE, 2 * BOX_RANGE))) {
            double strength = Radioactivity.of(item.getItem());
            if (strength <= NEGLIGIBLE) continue;
            Vec3 from = item.position().add(0, 0.1, 0);
            total += RadiationRules.inverseSquare(strength, from.distanceTo(point)) * transmission(level, item.blockPosition().below(64), from, point);
        }
        return total;
    }

    private RadiationField() {}
}
