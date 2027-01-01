package com.trtr.cold;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 冷库：围起来的一间屋子，里面站着一台蒸发器盘管。墙是玩家自己砌的，保温与否算在传热系数里
 * （{@link Refrigeration#leakWatts}），所以一间保温库和一间砖墙库的耗电差得出来。
 *
 * <p>这里也是"这个地方冷不冷"的统一出口：{@link #ambientK} 装进 {@link Atmosphere#setCoolant}，
 * 容器、碳化塔、漂白粉室每秒问它该向哪个温度趋近。别的模块要问一个地方算不算冷库，用 {@link #coldStore}。
 */
public final class ColdRooms {
    /** 一间库最多这么多格，和气体算密闭房间用同一个数。 */
    public static final int ROOM_LIMIT = com.trtr.process.GasRules.ROOM_LIMIT;
    /** 算得上"冷藏"的温度上限：真实冷藏库 0～+4 ℃，放宽到 +7 ℃。 */
    public static final double COLD_STORE_MAX_K = 280;

    /** 保温材料：垒在墙上算保温（本模块的保温板，别的模块可以追加）。 */
    public static final TagKey<Block> INSULATION = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "cold/insulation"));
    /** 贴着盘管就当装了夹套的设备：容器、碳化塔、漂白粉室。 */
    public static final TagKey<Block> JACKETED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "cold/jacketed"));

    /**
     * 一间库：空格、围护面里保温的比例。传热面积按外包络算（2(wh+wd+hd)），
     * 所以库里摆的箱子、机器不会被当成额外的墙。outside 是六面墙外各取一处，库外的气温在那里量。
     */
    public record Room(Set<BlockPos> cells, double insulatedFaces, double plainFaces, List<BlockPos> outside) {
        public int size() {
            return cells.size();
        }

        /** pos 在库里：是库里的空处，或者是摆在库里、嵌在墙上朝库里开的箱子和机器。 */
        public boolean holds(Level level, BlockPos pos) {
            if (cells.contains(pos)) return true;
            if (!level.getBlockState(pos).hasBlockEntity()) return false;
            for (Direction side : Direction.values()) {
                if (cells.contains(pos.relative(side))) return true;
            }
            return false;
        }

        /** 库外的气温：六面的平均。埋在地下的那几面就是岩土的温度。 */
        public double outsideK(Level level) {
            return outside.stream().mapToDouble(pos -> Atmosphere.naturalK(level, pos)).average().orElseThrow();
        }
    }

    private static final Map<ResourceKey<Level>, Set<BlockPos>> COILS = new HashMap<>();

    static void join(ServerLevel level, BlockPos pos) {
        COILS.computeIfAbsent(level.dimension(), key -> new LinkedHashSet<>()).add(pos.immutable());
    }

    static void leave(ServerLevel level, BlockPos pos) {
        Set<BlockPos> coils = COILS.get(level.dimension());
        if (coils != null) coils.remove(pos);
    }

    /**
     * 从盘管周围洪泛出它所在的那间屋子；围不住（通到露天、超过上限、出了已加载的范围）返回 null。
     */
    public static Room scan(ServerLevel level, BlockPos coil) {
        Set<BlockPos> cells = new LinkedHashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (Direction side : Direction.values()) {
            BlockPos next = coil.relative(side);
            if (level.isLoaded(next) && Atmosphere.passable(level, next) && cells.add(next.immutable())) queue.add(next.immutable());
        }
        if (cells.isEmpty()) {
            return null;
        }
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (cells.contains(next)) {
                    continue;
                }
                if (level.isOutsideBuildHeight(next) || !level.isLoaded(next)) {
                    return null;
                }
                if (Atmosphere.passable(level, next)) {
                    if (cells.size() >= ROOM_LIMIT) {
                        return null;
                    }
                    cells.add(next.immutable());
                    queue.add(next.immutable());
                }
            }
        }
        int insulated = 0;
        int faces = 0;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos cell : cells) {
            minX = Math.min(minX, cell.getX());
            minY = Math.min(minY, cell.getY());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxY = Math.max(maxY, cell.getY());
            maxZ = Math.max(maxZ, cell.getZ());
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (cells.contains(next)) {
                    continue;
                }
                BlockState wall = level.getBlockState(next);
                faces++;
                if (wall.is(INSULATION)) insulated++;
            }
        }
        double width = maxX - minX + 1;
        double height = maxY - minY + 1;
        double depth = maxZ - minZ + 1;
        double envelope = 2 * (width * height + width * depth + height * depth);
        double share = faces == 0 ? 0 : insulated / (double) faces;
        // One block of wall, then the block behind it.
        int x = (minX + maxX) / 2, y = (minY + maxY) / 2, z = (minZ + maxZ) / 2;
        List<BlockPos> outside = List.of(new BlockPos(minX - 2, y, z), new BlockPos(maxX + 2, y, z), new BlockPos(x, minY - 2, z),
                new BlockPos(x, maxY + 2, z), new BlockPos(x, y, minZ - 2), new BlockPos(x, y, maxZ + 2));
        return new Room(cells, envelope * share, envelope * (1 - share), outside);
    }

    /**
     * pos 这个地方的温度：贴着开着的夹套盘管就是盘管那么冷，在冷库里就是库温，都没有就是当地的自然气温。
     * 这是每台设备每秒都要问的一句，所以世界里一台盘管也没有时先走掉。
     */
    public static double ambientK(ServerLevel level, BlockPos pos) {
        double here = temperatureK(level, pos);
        Set<BlockPos> coils = COILS.get(level.dimension());
        if (coils == null || coils.isEmpty()) {
            return here;
        }
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof EvaporatorBlockEntity coil
                    && coil.fed() && coil.serves() == EvaporatorBlockEntity.Serves.JACKET) {
                here = Math.min(here, coil.jacketK());
            }
        }
        return here;
    }

    /** pos 所在的冷库的库温；不在冷库里就是当地的自然气温。 */
    public static double temperatureK(Level level, BlockPos pos) {
        double room = roomK(level, pos);
        return Double.isNaN(room) ? Atmosphere.naturalK(level, pos) : room;
    }

    /** pos 所在的冷库的库温，停了机的库也算；不在冷库里是 NaN。几台盘管管着同一间时取最冷的。 */
    private static double roomK(Level level, BlockPos pos) {
        Set<BlockPos> coils = level instanceof ServerLevel ? COILS.get(level.dimension()) : null;
        double coldest = Double.NaN;
        if (coils == null || coils.isEmpty()) {
            return coldest;
        }
        for (BlockPos coil : List.copyOf(coils)) {
            if (!(level.getBlockEntity(coil) instanceof EvaporatorBlockEntity entity)) {
                coils.remove(coil); // the coil is gone or its chunk is out: forget it
            } else if (entity.holds(pos) && !(coldest <= entity.roomK())) {
                coldest = entity.roomK();
            }
        }
        return coldest;
    }

    /**
     * pos 这一格是不是一个冷源，够贴着它的东西用：冰、装着冰的冰窖、冷着的冷藏柜、正在出冷的盘管。
     * 停了机的、化空了的不算。
     */
    public static boolean coldSource(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(com.trtr.life.LifeGaps.ICE_BOX.get())) return com.trtr.life.LifeGaps.IceBoxBlock.stocked(level, pos);
        if (!state.is(ColdModule.COLD_STORE)) return false;
        return level.getBlockEntity(pos) instanceof EvaporatorBlockEntity coil ? coil.fed()
                : !(level.getBlockEntity(pos) instanceof RefrigeratorBlockEntity cabinet) || cabinet.insideK() <= COLD_STORE_MAX_K;
    }

    /** 这个地方算不算在一间够冷的冷库里（别的模块要"冷而洁净的地方"时问这个）。雪地里不算。 */
    public static boolean coldStore(Level level, BlockPos pos) {
        return roomK(level, pos) <= COLD_STORE_MAX_K;
    }

    private ColdRooms() {}
}
