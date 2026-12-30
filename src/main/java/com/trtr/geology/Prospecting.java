package com.trtr.geology;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.process.geo.Assay;
import com.trtr.process.geo.DepositField;
import com.trtr.process.geo.GeoSubstances;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * 找矿的公共接口（docs/015 找矿）。淘洗、仪器等模块从这里取数据：
 * 河砂重矿物、敲样鉴定、磁铁矿方位。
 */
public final class Prospecting {
    /** 磁铁矿使罗盘偏转的距离（格）。 */
    public static final int MAGNET_RANGE = 20;

    /** 重砂的颜色：黑（锡石、磁铁矿、铬铁矿）、黄（金）、红（朱砂）。 */
    public enum SandColor { BLACK, YELLOW, RED }

    /** 一种重矿物在某处河砂里的丰度（0～1，随上游矿床的距离衰减）。 */
    public record HeavyMineral(String mineral, SandColor color, double abundance) {}

    /**
     * 这里的河砂里淘得出哪些重矿物。由周围（重点是上游）有没有相应矿床决定，来源按区块缓存。
     * 丰度从大到小排列；没有任何重矿物时返回空表。调用方自行判断脚下是不是水边的沙砾。
     */
    public static List<HeavyMineral> heavyMinerals(ServerLevel level, BlockPos pos) {
        Map<String, Double> miss = new LinkedHashMap<>();
        for (DepositField.PlacerSource source : GeologyWorld.of(level).placerSources(new ChunkPos(pos))) {
            double abundance = source.abundance(pos.getY());
            if (abundance > 0) miss.merge(source.mineral(), 1 - abundance, (a, b) -> a * b);
        }
        List<HeavyMineral> minerals = new ArrayList<>();
        miss.forEach((mineral, chance) -> minerals.add(new HeavyMineral(mineral, colorOf(mineral), 1 - chance)));
        minerals.sort(Comparator.comparingDouble(HeavyMineral::abundance).reversed());
        return minerals;
    }

    /**
     * 淘一份沙砾得到的重砂成分：每种重矿物按丰度的一半为概率出现，量 0.1～0.5 mol，另带少量石英。
     * 什么都没淘到时返回空混合物。供淘洗模块把结果做成精矿物品。水慢下来的地方（{@link #trap}）三倍富。
     */
    public static Mixture panSample(ServerLevel level, BlockPos pos, RandomSource random) {
        Mixture sample = Mixture.empty(Heat.AMBIENT_K);
        double rich = trap(level, pos) ? TRAP_ENRICHMENT : 1;
        for (HeavyMineral mineral : heavyMinerals(level, pos)) {
            if (random.nextDouble() < Math.min(1, mineral.abundance() * 0.5 * rich)) {
                sample = sample.plus(GeoSubstances.get(mineral.mineral()), 0.1 + 0.4 * random.nextDouble() * mineral.abundance());
            }
        }
        return sample.isEmpty() ? sample : sample.plus(TRTRSubstances.SILICA, 0.5);
    }

    /** 富集点比别处多几倍（docs/015 砂金：河湾内侧、基岩凹坑）。 */
    public static final double TRAP_ENRICHMENT = 3;
    private static final int BEND_RADIUS = 5;
    /** 直岸边上水面约占一半；岸往水里凸出去（河湾内侧）时水面占得更多。 */
    private static final double INNER_BEND_WATER = 0.62;

    /** 重砂落下来的地方：贴着岸、岸往水里凸的河湾内侧；或者河底比四周深两格以上的坑。 */
    public static boolean trap(Level level, BlockPos water) {
        boolean bank = false;
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            bank |= !isWater(level, water.relative(side));
        }
        if (bank) {
            int wet = 0;
            int cells = 0;
            for (int dx = -BEND_RADIUS; dx <= BEND_RADIUS; dx++) {
                for (int dz = -BEND_RADIUS; dz <= BEND_RADIUS; dz++) {
                    if (dx * dx + dz * dz > BEND_RADIUS * BEND_RADIUS) continue;
                    cells++;
                    if (isWater(level, water.offset(dx, 0, dz))) wet++;
                }
            }
            return wet >= INNER_BEND_WATER * cells;
        }
        int depth = depth(level, water);
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (depth(level, water.relative(side, 2)) > depth - 2) return false;
        }
        return true;
    }

    private static boolean isWater(Level level, BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER);
    }

    private static int depth(Level level, BlockPos water) {
        int depth = 0;
        while (depth < 16 && isWater(level, water.below(depth))) depth++;
        return depth;
    }

    public static SandColor colorOf(String mineral) {
        return switch (mineral) {
            case "gold" -> SandColor.YELLOW;
            case "cinnabar" -> SandColor.RED;
            default -> SandColor.BLACK;
        };
    }

    /** 能敲样的东西：通用矿块、孔雀石矿块、原版粗矿、碎矿。 */
    public static boolean isSample(ItemStack stack) {
        return stack.is(GeologyModule.ORE_CHUNK.get()) || stack.is(TRTRItems.MALACHITE_CHUNK.get())
                || stack.is(TRTRItems.CRUSHED_ORE.get()) || GeoOres.typeOfRaw(stack) != null;
    }

    /** 敲样看断口：矿物名与估计品位。认不出返回空。 */
    public static Optional<Assay.Result> assay(ItemStack stack) {
        return isSample(stack) ? Optional.ofNullable(Assay.identify(Compositions.of(stack))) : Optional.empty();
    }

    /** 石锤能直接敲碎、而 M2 的石锤还不认识的矿块。 */
    public static boolean isNewCrushable(ItemStack stack) {
        return stack.is(GeologyModule.ORE_CHUNK.get()) || stack.is(Items.RAW_IRON) || stack.is(Items.RAW_GOLD);
    }

    /** radius 格内最近的磁铁矿方块；没有返回空。只看已加载的区块，客户端也能调用。 */
    public static Optional<BlockPos> nearestMagnetite(Level level, BlockPos origin, int radius) {
        Block magnetite = GeologyModule.ORES.get(OreType.MAGNETITE).get();
        BlockPos best = null;
        double bestDistance = (double) radius * radius + 1;
        int minY = Math.max(level.getMinBuildHeight(), origin.getY() - radius);
        int maxY = Math.min(level.getMaxBuildHeight() - 1, origin.getY() + radius);
        for (int chunkX = SectionPos.blockToSectionCoord(origin.getX() - radius); chunkX <= SectionPos.blockToSectionCoord(origin.getX() + radius); chunkX++) {
            for (int chunkZ = SectionPos.blockToSectionCoord(origin.getZ() - radius); chunkZ <= SectionPos.blockToSectionCoord(origin.getZ() + radius); chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) continue;
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                for (int sectionY = SectionPos.blockToSectionCoord(minY); sectionY <= SectionPos.blockToSectionCoord(maxY); sectionY++) {
                    LevelChunkSection section = chunk.getSection(chunk.getSectionIndexFromSectionY(sectionY));
                    if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(magnetite))) continue;
                    for (int y = 0; y < 16; y++) {
                        for (int z = 0; z < 16; z++) {
                            for (int x = 0; x < 16; x++) {
                                if (!section.getBlockState(x, y, z).is(magnetite)) continue;
                                BlockPos pos = new BlockPos((chunkX << 4) + x, (sectionY << 4) + y, (chunkZ << 4) + z);
                                double distance = pos.distSqr(origin);
                                if (distance < bestDistance) {
                                    bestDistance = distance;
                                    best = pos;
                                }
                            }
                        }
                    }
                }
            }
        }
        return Optional.ofNullable(best);
    }

    private Prospecting() {}
}
