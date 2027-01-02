package com.trtr.life;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.chem.TRTRSubstances;
import com.trtr.cold.ColdRooms;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Glasshouse;
import com.trtr.process.Glasshouse.House;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 玻璃房和暖房：围起来的一间屋子，太阳从玻璃顶进来，散热管（{@link HeatingPipe}、暖气片，{@link com.trtr.heat.RoomHeater}）送来别处不要的热，墙和天窗往外漏。
 * 怎么算在 {@link Glasshouse}；这里从世界里量出那间屋子，把结果交给 {@link Atmosphere}，于是庄稼、发酵的缸、晾的东西、温度计问到的是同一个数。
 *
 * <p>没有专门的“温室方块”：玻璃、大棚膜、保温板、砖墙、活板门都是玩家自己砌的。开着的活板门就是天窗，红石管得动；
 * 顶上盖住几块就是遮阳。屋里的样子十秒重看一遍。
 */
public final class Greenhouses {
    /** 透光的围护：玻璃、玻璃板、大棚膜。 */
    public static final TagKey<Block> GLAZING = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "greenhouse/glazing"));
    private static final int SURVEY_TICKS = 200;
    /**
     * 一间屋子至多量这么多格（四十格见方、四十格高），为了一次洪泛不卡住服务器。比这大的屋子算敞着的；
     * 真的温室一栋也就几千平方米，够用。
     */
    public static final int ROOM_LIMIT = 1 << 16;

    /** 一间量过的屋子。 */
    private record Room(LongOpenHashSet cells, House house, List<BlockPos> pipes, long surveyed) {
        double heating(ServerLevel level) {
            double watts = 0;
            for (BlockPos pipe : pipes) if (level.isLoaded(pipe) && level.getBlockEntity(pipe) instanceof com.trtr.heat.RoomHeater heater) watts += heater.watts();
            return watts;
        }

        boolean glazed() {
            return house.sunlit() > 0;
        }
    }

    private static final class Known {
        final List<Room> rooms = new ArrayList<>();
        /** 问过、不在哪间屋子里的地方，到几时再问。 */
        final Long2LongOpenHashMap outdoors = new Long2LongOpenHashMap();
        final Set<BlockPos> pipes = new HashSet<>();
        /** 散热管挨着的屋子量到了几时：有管子的屋子不必等人问，顶上没有玻璃也是暖房。 */
        long pipedAt = Long.MIN_VALUE;
        long swept;
    }

    private static final Map<ServerLevel, Known> KNOWN = new WeakHashMap<>();

    private static Known known(ServerLevel level) {
        return KNOWN.computeIfAbsent(level, key -> new Known());
    }

    /** 装进空气那本账（{@link Atmosphere#setShelter}）。 */
    static void init() {
        Atmosphere.setShelter(new Atmosphere.Shelter() {
            @Override
            public double warmerK(ServerLevel level, BlockPos pos, boolean allDay) {
                Room room = room(level, pos);
                if (room == null) return 0;
                return room.house().warmerK(allDay ? Glasshouse.meanSun() : Glasshouse.sun(level.getDayTime(), level.getRainLevel(1)), room.heating(level));
            }

            @Override
            public double humidity(ServerLevel level, BlockPos pos, double outside) {
                Room room = room(level, pos);
                // Leaves breathe the water out: a heated cellar without a plant in the sun stays as dry as it is.
                return room == null || !room.glazed() ? outside : room.house().humidity(outside);
            }
        });
    }

    public static void join(ServerLevel level, BlockPos pipe) {
        Known known = known(level);
        known.pipes.add(pipe.immutable());
        forget(known);
    }

    public static void leave(ServerLevel level, BlockPos pipe) {
        Known known = known(level);
        known.pipes.remove(pipe);
        forget(known);
    }

    /** 屋子改过了（测试、展览里一下子砌好、开了天窗）：马上重新量，不等十秒。 */
    public static void changed(ServerLevel level) {
        forget(known(level));
    }

    private static void forget(Known known) {
        known.outdoors.clear();
        known.rooms.clear();
        known.pipedAt = Long.MIN_VALUE;
    }

    /** pos 所在的玻璃房或暖房；不在里面返回 null。 */
    private static Room room(ServerLevel level, BlockPos pos) {
        // Only the server thread may walk the world, and only where it is loaded: a question about a place nobody is at
        // (a settlement catching up its days) must not pull its chunks in. There it is the open air.
        if (!level.getServer().isSameThread() || !level.isLoaded(pos)) return null;
        BlockPos cell = Atmosphere.passable(level, pos) ? pos : pos.above();
        long now = level.getGameTime();
        Known known = known(level);
        if (now >= known.swept + SURVEY_TICKS) {
            known.rooms.removeIf(room -> now >= room.surveyed() + SURVEY_TICKS);
            known.outdoors.long2LongEntrySet().removeIf(entry -> entry.getLongValue() <= now);
            known.swept = now;
        }
        if (now >= known.pipedAt + SURVEY_TICKS && !known.pipes.isEmpty()) {
            known.pipedAt = now;
            for (BlockPos pipe : List.copyOf(known.pipes)) {
                if (!level.isLoaded(pipe)) continue;
                for (Direction side : Direction.values()) {
                    BlockPos next = pipe.relative(side);
                    if (level.isLoaded(next) && Atmosphere.passable(level, next) && find(known, next) == null) surveyFrom(level, known, next);
                }
            }
        }
        Room found = find(known, cell);
        if (found != null) return found;
        if (known.outdoors.get(cell.asLong()) > now) return null;
        return underGlass(level, cell) ? surveyFrom(level, known, cell) : remember(known, cell, now);
    }

    private static Room find(Known known, BlockPos cell) {
        for (Room room : known.rooms) if (room.cells().contains(cell.asLong())) return room;
        return null;
    }

    private static Room remember(Known known, BlockPos cell, long now) {
        known.outdoors.put(cell.asLong(), now + SURVEY_TICKS);
        return null;
    }

    private static Room surveyFrom(ServerLevel level, Known known, BlockPos seed) {
        LongOpenHashSet visited = new LongOpenHashSet();
        Room found = survey(level, seed, visited);
        long until = level.getGameTime() + SURVEY_TICKS;
        if (found != null) known.rooms.add(found);
        else for (long cell : visited) known.outdoors.put(cell, until); // the whole open space it ran through, not just where it started
        return found;
    }

    /** 往上数，头顶第一块挡路的是玻璃或大棚膜。 */
    private static boolean underGlass(ServerLevel level, BlockPos cell) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, cell.getX(), cell.getZ());
        BlockPos.MutableBlockPos at = cell.mutable();
        for (int y = cell.getY() + 1; y <= top; y++) {
            at.setY(y);
            if (!Atmosphere.passable(level, at)) return level.getBlockState(at).is(GLAZING);
        }
        return false;
    }

    /** 从 seed 洪泛出这间屋子，顺便数围护；围不住、既没有太阳也没有散热管的返回 null。visited 里留下走过的格子。 */
    private static Room survey(ServerLevel level, BlockPos seed, LongOpenHashSet cells) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (!Atmosphere.passable(level, seed)) return null;
        cells.add(seed.asLong());
        queue.add(seed.immutable());
        List<BlockPos> inside = new ArrayList<>();
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            inside.add(cell);
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (cells.contains(next.asLong())) continue;
                if (level.isOutsideBuildHeight(next) || !level.isLoaded(next)) return null;
                if (!Atmosphere.passable(level, next)) continue;
                if (cells.size() >= ROOM_LIMIT) return null;
                cells.add(next.asLong());
                queue.add(next);
            }
        }
        double single = 0, doubled = 0, plain = 0, insulated = 0, sunlit = 0;
        Set<BlockPos> vents = new HashSet<>(), pipes = new HashSet<>();
        for (BlockPos cell : inside) {
            if (heats(level, cell, level.getBlockState(cell))) pipes.add(cell.immutable()); // it stands in the room, and the air goes round it
            BlockPos roof = cell.above();
            // The ground under a glass roof with nothing opaque over it: the sun comes in here.
            if (!cells.contains(roof.asLong()) && level.getBlockState(roof).is(GLAZING) && level.getBrightness(LightLayer.SKY, cell) >= 14) sunlit++;
            for (Direction side : Direction.values()) {
                BlockPos wall = cell.relative(side);
                if (cells.contains(wall.asLong())) continue;
                BlockState state = level.getBlockState(wall);
                if (heats(level, wall, state)) pipes.add(wall.immutable());
                // A bench, a machine, a pillar: the room goes on behind it.
                if (cells.contains(wall.relative(side).asLong())) continue;
                if (state.getBlock() instanceof TrapDoorBlock && state.getValue(TrapDoorBlock.OPEN)) vents.add(wall.immutable());
                else if (state.is(GLAZING)) {
                    BlockPos beyond = wall.relative(side);
                    if (level.isLoaded(beyond) && level.getBlockState(beyond).is(GLAZING)) doubled++;
                    else single++;
                } else if (state.is(ColdRooms.INSULATION)) insulated++;
                else if (side != Direction.DOWN && !state.is(BlockTags.DIRT) && !state.is(Blocks.FARMLAND)) plain++; // the ground keeps what it is given
            }
        }
        if (sunlit <= 0 && pipes.isEmpty()) return null;
        return new Room(cells, House.of(cells.size(), sunlit, single, doubled, plain, insulated, vents.size()), List.copyOf(pipes), level.getGameTime());
    }

    private static boolean heats(ServerLevel level, BlockPos pos, BlockState state) {
        return state.hasBlockEntity() && level.getBlockEntity(pos) instanceof com.trtr.heat.RoomHeater;
    }

    // ---- 庄稼问的

    /** pos 在玻璃房里。 */
    public static boolean inside(ServerLevel level, BlockPos pos) {
        Room room = room(level, pos);
        return room != null && room.glazed();
    }

    /** 这会儿的冷热和二氧化碳让它长到几成；露天的只看热不热。 */
    static double paceFactor(ServerLevel level, BlockPos crop) {
        double heat = Glasshouse.heatFactor(Atmosphere.ambientK(level, crop));
        Room room = room(level, crop);
        if (room == null || !room.glazed()) return heat;
        House house = room.house();
        double closed = house.lossWPerK() / (house.lossWPerK() + house.vents() * Glasshouse.VENT_W_PER_K);
        return heat * Glasshouse.carbonFactor(closed, Atmosphere.concentration(level, crop, TRTRSubstances.CARBON_DIOXIDE));
    }

    /** 正午最热的时候热不热得过头；叶子的样子按它说。 */
    static double noonFactor(ServerLevel level, BlockPos crop) {
        Room room = room(level, crop);
        if (room == null || !room.glazed()) return 1;
        // At night the open air is colder than it will be at noon; the mean is the lower bound of the afternoon.
        double outside = Math.max(Atmosphere.naturalK(level, crop), Atmosphere.meanK(level, crop));
        double noon = outside + room.house().warmerK(Glasshouse.NOON_SUN, room.heating(level));
        return Glasshouse.heatFactor(noon);
    }

    /** 关得太严，灰霉起来了，剩几成；露天的是 1。 */
    static double mouldFactor(ServerLevel level, BlockPos crop) {
        return inside(level, crop) ? Glasshouse.mouldFactor(Atmosphere.dailyHumidity(level, crop)) : 1;
    }

    private Greenhouses() {}
}
