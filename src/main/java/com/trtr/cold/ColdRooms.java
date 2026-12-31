package com.trtr.cold;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.chem.Heat;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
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
    /** 一间库最多这么多格；再大就当露天（和气体的房间上限一个道理）。 */
    public static final int ROOM_LIMIT = 1024;
    /** 一间库里最多照看这么多只容器。 */
    public static final int CONTAINER_LIMIT = 64;
    /** 算得上"冷藏"的温度上限：真实冷藏库 0～+4 ℃，放宽到 +7 ℃。 */
    public static final double COLD_STORE_MAX_K = 280;

    /** 保温材料：垒在墙上算保温（本模块的保温板，别的模块可以追加）。 */
    public static final TagKey<Block> INSULATION = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "cold/insulation"));
    /** 贴着盘管就当装了夹套的设备：容器、碳化塔、漂白粉室。 */
    public static final TagKey<Block> JACKETED = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "cold/jacketed"));

    /**
     * 一间库：空格、围护面里保温的比例、库里的容器。传热面积按外包络算（2(wh+wd+hd)），
     * 所以库里摆的箱子、机器不会被当成额外的墙。
     */
    public record Room(Set<BlockPos> cells, double insulatedFaces, double plainFaces, List<BlockPos> containers) {
        public int size() {
            return cells.size();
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
        List<BlockPos> containers = new ArrayList<>();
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
                if (containers.size() < CONTAINER_LIMIT && wall.hasBlockEntity()
                        && level.getBlockEntity(next) instanceof Container && !containers.contains(next)) {
                    containers.add(next.immutable());
                }
            }
        }
        double width = maxX - minX + 1;
        double height = maxY - minY + 1;
        double depth = maxZ - minZ + 1;
        double envelope = 2 * (width * height + width * depth + height * depth);
        double share = faces == 0 ? 0 : insulated / (double) faces;
        return new Room(cells, envelope * share, envelope * (1 - share), containers);
    }

    /**
     * pos 这个地方的温度：贴着的夹套盘管最冷，其次是它所在的冷库，都没有就是常温。
     * 这是每台容器每秒都要问的一句，所以世界里一台盘管也没有时先走掉。
     */
    public static double ambientK(ServerLevel level, BlockPos pos) {
        Set<BlockPos> coils = COILS.get(level.dimension());
        if (coils == null || coils.isEmpty()) {
            return Heat.AMBIENT_K;
        }
        double coldest = Heat.AMBIENT_K;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof EvaporatorBlockEntity coil
                    && coil.fed() && coil.serves() == EvaporatorBlockEntity.Serves.JACKET) {
                coldest = Math.min(coldest, coil.jacketK());
            }
        }
        return Math.min(coldest, temperatureK(level, pos));
    }

    /** pos 所在的冷库的库温；不在冷库里就是常温。 */
    public static double temperatureK(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return Heat.AMBIENT_K;
        }
        double coldest = Heat.AMBIENT_K;
        Set<BlockPos> coils = COILS.get(server.dimension());
        if (coils == null) {
            return coldest;
        }
        for (BlockPos coil : List.copyOf(coils)) {
            if (!(server.getBlockEntity(coil) instanceof EvaporatorBlockEntity entity)) {
                coils.remove(coil); // the coil is gone or its chunk is out: forget it
            } else if (entity.holds(pos)) {
                coldest = Math.min(coldest, entity.roomK());
            }
        }
        return coldest;
    }

    /** 这个地方算不算在一间开着的冷库里（别的模块要"冷而洁净的地方"时问这个）。 */
    public static boolean coldStore(Level level, BlockPos pos) {
        return temperatureK(level, pos) <= COLD_STORE_MAX_K;
    }

    private ColdRooms() {}
}
