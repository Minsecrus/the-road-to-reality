package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import com.trtr.process.RoadRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 聚落设施的清点（docs/021 五）：把聚落范围扫一遍，数出住所、水井、围墙、照明、医馆、学堂、码头和道路。
 * 每天结算时清点一次，结果只用来算需求和运费，不存档。
 *
 * <ul>
 * <li>住所：带顶的床（床头正上方挡雨），{@value #DOOR_RANGE} 格内有一扇门。</li>
 * <li>照明：床位处的方块光照 ≥ {@value #LIT_LEVEL}（灯、火把照得到）。过半床位有照明算"居住区有照明"。</li>
 * <li>围墙：范围内的栅栏、墙、料石等（方块标签 {@code minecraft:fences}、{@code minecraft:walls}、
 * {@code trtr:settler/walls}）每张床不少于 {@value #WALL_PER_BED} 块。</li>
 * <li>水井：井口正下方 {@value #WELL_DEPTH} 格内一路无阻见到水。水脏不脏、有没有汞看那里的水体（{@link #bad}）：
 * 有别的清水井时没人去喝臭的那口；汞看不出来，照喝。</li>
 * <li>医馆、学堂：带顶的屋里挂着医馆牌、学堂牌。</li>
 * <li>码头：系船柱，水平 {@value #DOCK_REACH} 格内有水。</li>
 * <li>道路：从篝火往四个方向各看一条线，路面（三个等级的标签）的平均质量，取最好的一条。</li>
 * </ul>
 */
public final class Facilities {
    public static final int WELL_DEPTH = 12;
    public static final int DOOR_RANGE = 5;
    public static final int LIT_LEVEL = 7;
    public static final int WALL_PER_BED = 4;
    public static final int DOCK_REACH = 2;
    public static final int CACHE_TICKS = 200;
    /** 围合洪泛的上限：走出这么多格还没漏出聚落就算围住了。 */
    public static final int ENCLOSURE_CELLS = 400;
    private static final int HEIGHT = 8;

    /**
     * @param beds 带顶的床位
     * @param homes 其中有门的（算住所）
     * @param litBeds 其中有照明的
     * @param enclosedBeds 其中被围合住的（从床位出发走不出聚落边界）
     * @param badWell 大家在喝、水却不好的那口井；没有是 null
     * @param foulWater 那口井的水又脏又臭
     * @param mercury 那口井的水里有几档汞，0～3
     */
    public record Survey(int beds, int homes, int litBeds, int enclosedBeds, boolean well, boolean infirmary, boolean school,
            boolean dock, boolean stall, double roadQuality, @org.jetbrains.annotations.Nullable BlockPos badWell,
            boolean foulWater, int mercury) {
        public static final Survey NONE = new Survey(0, 0, 0, 0, false, false, false, false, false, 0, null, false, 0);

        /** 夜间居住区有照明，且过半床位真的被墙围住（docs/021：不是数围墙方块，是围合）。 */
        public boolean safe() {
            return beds > 0 && litBeds * 2 >= beds && enclosedBeds * 2 >= beds;
        }
    }

    /**
     * 围合判定（docs/021 安全）：从床位沿地面洪泛（走一格高差），被实心方块、栅栏、墙、门挡住；
     * 走到聚落半径之外就是没围住。上限 {@value #ENCLOSURE_CELLS} 格，超出按围住算（大院子不罚）。
     */
    public static boolean enclosed(ServerLevel level, BlockPos bed, BlockPos center, int radius) {
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        queue.add(bed);
        seen.add(bed);
        while (!queue.isEmpty() && seen.size() <= ENCLOSURE_CELLS) {
            BlockPos at = queue.poll();
            if (Math.abs(at.getX() - center.getX()) > radius || Math.abs(at.getZ() - center.getZ()) > radius) {
                return false;
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(side);
                for (int dy : new int[] {0, 1, -1}) {
                    BlockPos step = next.above(dy);
                    if (seen.contains(step) || !level.isLoaded(step)) continue;
                    if (blocksWalking(level, step) || !standable(level, step)) continue;
                    seen.add(step.immutable());
                    queue.add(step.immutable());
                    break;
                }
            }
        }
        return true;
    }

    private static boolean blocksWalking(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        BlockState head = level.getBlockState(pos.above());
        return !state.getCollisionShape(level, pos).isEmpty() || state.is(BlockTags.FENCES) || state.is(BlockTags.WALLS)
                || state.is(SettlerModule.WALLS) || state.getBlock() instanceof DoorBlock
                || !head.getCollisionShape(level, pos.above()).isEmpty();
    }

    private static boolean standable(ServerLevel level, BlockPos pos) {
        BlockPos floor = pos.below();
        return !level.getBlockState(floor).getCollisionShape(level, floor).isEmpty();
    }

    /** 井口到水面的格数；{@link #WELL_DEPTH} 格内没见到水（或被堵住）返回 −1。 */
    public static int wellDepth(ServerLevel level, BlockPos well) {
        for (int depth = 1; depth <= WELL_DEPTH; depth++) {
            BlockPos below = well.below(depth);
            if (!level.isLoaded(below)) return -1;
            BlockState state = level.getBlockState(below);
            if (state.getFluidState().is(FluidTags.WATER)) return depth;
            if (!state.isAir()) return -1;
        }
        return -1;
    }

    /** 这口井打上来的水脏不脏（和玩家灌到脏水同一条线，life.Provisions.foul）。 */
    public static boolean foulWell(ServerLevel level, BlockPos well) {
        int depth = wellDepth(level, well);
        return depth > 0 && com.trtr.life.Provisions.foul(level, well.below(depth));
    }

    /** 这口井的水里有几档汞（0～3）。 */
    public static int mercuryInWell(ServerLevel level, BlockPos well) {
        int depth = wellDepth(level, well);
        return depth <= 0 ? 0 : com.trtr.process.PollutionRules.mercuryLevel(com.trtr.environment.Pollution.at(level, well.below(depth)));
    }

    /** 大家在喝的井里水不好的一口：有清亮的井就不喝臭的；剩下的挑汞最多的。都好返回 null。 */
    @org.jetbrains.annotations.Nullable
    private static BlockPos bad(ServerLevel level, List<BlockPos> wells) {
        List<BlockPos> clear = wells.stream().filter(well -> !foulWell(level, well)).toList();
        if (clear.isEmpty()) return wells.isEmpty() ? null : wells.getFirst();
        BlockPos worst = java.util.Collections.max(clear, java.util.Comparator.comparingInt(well -> mercuryInWell(level, well)));
        return mercuryInWell(level, worst) > 0 ? worst : null;
    }

    private static boolean postAtWater(ServerLevel level, BlockPos post) {
        for (BlockPos near : BlockPos.betweenClosed(post.offset(-DOCK_REACH, -2, -DOCK_REACH), post.offset(DOCK_REACH, 0, DOCK_REACH))) {
            if (level.isLoaded(near) && level.getFluidState(near).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** 这里是不是码头：{@value #DOCK_REACH} 格内有一根立在水边的系船柱。 */
    public static boolean isDock(ServerLevel level, BlockPos pos) {
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-DOCK_REACH, -1, -DOCK_REACH), pos.offset(DOCK_REACH, 1, DOCK_REACH))) {
            if (level.isLoaded(near) && level.getBlockState(near).is(SettlerModule.MOORING_POST.get()) && postAtWater(level, near)) {
                return true;
            }
        }
        return false;
    }

    private static boolean roofed(ServerLevel level, BlockPos pos) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 1;
    }

    /** 这个方块算哪一等路面。 */
    public static RoadRules.Surface surface(BlockState state) {
        if (state.is(SettlerModule.ROAD_PAVED)) return RoadRules.Surface.PAVED;
        if (state.is(SettlerModule.ROAD_GRAVEL)) return RoadRules.Surface.GRAVEL;
        if (state.is(SettlerModule.ROAD_EARTH)) return RoadRules.Surface.EARTH;
        return RoadRules.Surface.NONE;
    }

    /** from 到 to 的直线上，脚下路面的平均速度系数（1 = 全是野地）。 */
    public static double meanSpeed(ServerLevel level, BlockPos from, BlockPos to) {
        return alongTheWay(level, from, to, RoadRules.Surface::speed, 1);
    }

    /** 同上，路面的平均质量，0～1。 */
    static double meanQuality(ServerLevel level, BlockPos from, BlockPos to) {
        return alongTheWay(level, from, to, RoadRules.Surface::quality, 0);
    }

    /**
     * 沿直线一格一格看，取平均。没加载的那一段不去读（读了就得把几十个区块拉进来），按看得见的那几段估；一段也看不见算 wild。
     * 每一格先看两头连线的高度，那里没有路再看地面：长路要翻坡。
     */
    private static double alongTheWay(ServerLevel level, BlockPos from, BlockPos to, java.util.function.ToDoubleFunction<RoadRules.Surface> what, double wild) {
        int seen = 0;
        int steps = Math.max(1, Math.max(Math.abs(to.getX() - from.getX()), Math.abs(to.getZ() - from.getZ())));
        double total = 0;
        for (int i = 0; i <= steps; i++) {
            BlockPos at = BlockPos.containing(from.getX() + (to.getX() - from.getX()) * (double) i / steps,
                    from.getY() + (to.getY() - from.getY()) * (double) i / steps,
                    from.getZ() + (to.getZ() - from.getZ()) * (double) i / steps);
            if (!level.isLoaded(at)) continue;
            RoadRules.Surface way = ground(level, at);
            if (way == RoadRules.Surface.NONE) way = ground(level, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at));
            total += what.applyAsDouble(way);
            seen++;
        }
        return seen == 0 ? wild : total / seen;
    }

    /** 站在 at 这一格的人脚下的路面：这一格（半砖、路面板）或下面一格。 */
    public static RoadRules.Surface ground(ServerLevel level, BlockPos at) {
        if (!level.isLoaded(at)) return RoadRules.Surface.NONE;
        RoadRules.Surface here = surface(level.getBlockState(at));
        return here != RoadRules.Surface.NONE ? here : surface(level.getBlockState(at.below()));
    }

    private static double roadQuality(ServerLevel level, Settlement settlement) {
        BlockPos center = settlement.center();
        double best = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            double total = 0;
            int length = settlement.radius();
            for (int i = 2; i <= length; i++) {
                total += ground(level, center.relative(side, i)).quality();
            }
            best = Math.max(best, total / Math.max(1, length - 1));
        }
        return best;
    }

    /** 铁路连接（docs/021 邻近聚落）：从篝火往四个方向看，有一条连续铺到聚落边缘的铁轨（容许一格断口）。 */
    public static boolean railLink(ServerLevel level, Settlement settlement) {
        BlockPos center = settlement.center();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int rails = 0;
            int gaps = 0;
            for (int i = 2; i <= settlement.radius() && gaps <= 1; i++) {
                BlockPos at = center.relative(side, i);
                boolean rail = isRail(level, at) || isRail(level, at.below()) || isRail(level, at.above());
                if (rail) rails++;
                else if (rails > 0) gaps++;
            }
            if (rails >= settlement.radius() - 3) return true;
        }
        return false;
    }

    private static boolean isRail(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(BlockTags.RAILS);
    }

    public static Survey survey(ServerLevel level, Settlement settlement) {
        BlockPos center = settlement.center();
        int radius = settlement.radius();
        int height = Math.min(radius, HEIGHT);
        List<BlockPos> beds = new ArrayList<>();
        List<BlockPos> doors = new ArrayList<>();
        List<BlockPos> wells = new ArrayList<>();
        boolean infirmary = false, school = false, dock = false, stall = false;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (state.getBlock() instanceof BedBlock) {
                if (state.getValue(BedBlock.PART) == BedPart.HEAD && roofed(level, pos)) beds.add(pos.immutable());
            } else if (state.getBlock() instanceof DoorBlock) {
                if (state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) doors.add(pos.immutable());
            } else if (state.is(SettlerModule.WELL.get())) {
                if (wellDepth(level, pos) > 0) wells.add(pos.immutable());
            } else if (state.is(SettlerModule.INFIRMARY_SIGN.get())) {
                infirmary |= roofed(level, pos);
            } else if (state.is(SettlerModule.SCHOOL_SIGN.get())) {
                school |= roofed(level, pos);
            } else if (state.is(SettlerModule.MOORING_POST.get())) {
                dock |= postAtWater(level, pos);
            } else if (state.is(SettlerModule.MARKET_STALL.get())) {
                stall = true;
            }
        }
        int homes = 0;
        int lit = 0;
        int enclosedBeds = 0;
        for (BlockPos bed : beds) {
            for (BlockPos door : doors) {
                if (Math.abs(door.getX() - bed.getX()) <= DOOR_RANGE && Math.abs(door.getZ() - bed.getZ()) <= DOOR_RANGE
                        && Math.abs(door.getY() - bed.getY()) <= 2) {
                    homes++;
                    break;
                }
            }
            if (level.getBrightness(LightLayer.BLOCK, bed.above()) >= LIT_LEVEL) lit++;
            if (enclosed(level, bed, center, radius)) enclosedBeds++;
        }
        BlockPos bad = bad(level, wells);
        Survey survey = new Survey(beds.size(), homes, lit, enclosedBeds, !wells.isEmpty(), infirmary, school, dock, stall,
                roadQuality(level, settlement), bad, bad != null && foulWell(level, bad), bad == null ? 0 : mercuryInWell(level, bad));
        settlement.cacheSurvey(survey, level.getGameTime());
        return survey;
    }

    /** 最近一次清点；{@value #CACHE_TICKS} 刻之内清点过就用那一次的（报价、运费用，不必每次重扫）。 */
    public static Survey recent(ServerLevel level, Settlement settlement) {
        Survey cached = settlement.cachedSurvey(level.getGameTime(), CACHE_TICKS);
        return cached != null ? cached : survey(level, settlement);
    }

    private Facilities() {}
}
