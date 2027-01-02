package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import com.trtr.process.RoadRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
 * 每天结算时清点一次，结果只用来算需求，不存档。
 *
 * <ul>
 * <li>住所：带顶的床（床头正上方挡雨），{@value #DOOR_RANGE} 格内有一扇门。</li>
 * <li>照明：床位处的方块光照 ≥ {@value #LIT_LEVEL}（灯、火把照得到）。过半床位有照明算"居住区有照明"。</li>
 * <li>围墙：范围内的栅栏、墙、料石等（方块标签 {@code minecraft:fences}、{@code minecraft:walls}、
 * {@code trtr:settler/walls}）每张床不少于 {@value #WALL_PER_BED} 块。</li>
 * <li>水井：井口正下方 {@value #WELL_DEPTH} 格内一路无阻见到水。水脏不脏、有没有汞看那里的水体（{@link #bad}）：
 * 有别的清水井时没人去喝臭的那口；汞看不出来，照喝。村里有一条干净的溪、一口塘（不是海水），没有井也行。</li>
 * <li>医馆、学堂：带顶的屋里挂着医馆牌、学堂牌。医馆夜里要照看病人、换药，牌子那里得有照明（和床位一个标准），黑着就不算：灯烛、电灯都行。</li>
 * <li>码头：系船柱，水平 {@value #DOCK_REACH} 格内有水。</li>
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
     * @param electricBeds 其中靠电灯照着的；停了电就不算，那一晚照旧点灯烛
     * @param idle 挂着却不算数的医馆牌、学堂牌；缺什么问 {@link #explain}
     * @param enclosedBeds 其中被围合住的（从床位出发走不出聚落边界）
     * @param water 有干净的水喝：一口好井、一条溪，或者一只接着清水的公用水龙头
     * @param badWell 大家在喝、水却不好的那口井；没有是 null
     * @param foulWater 那口井的水又脏又臭
     * @param mercury 那口井的水里有几档汞，0～3
     */
    public record Survey(int beds, int homes, int litBeds, int electricBeds, int enclosedBeds, boolean water, boolean infirmary, boolean school, List<BlockPos> idle,
            boolean stall, @org.jetbrains.annotations.Nullable BlockPos badWell, boolean foulWater, int mercury) {
        public static final Survey NONE = new Survey(0, 0, 0, 0, 0, false, false, false, List.of(), false, null, false, 0);

        /** 夜里的灯有几成是电灯。 */
        public double electricLight() {
            return beds <= 0 ? 0 : (double) electricBeds / beds;
        }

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

    // ---- 医馆牌、学堂牌：算不算数，缺什么

    /** 一块牌子还缺什么；空的就是算数。医馆要有顶、要亮，学堂只要有顶。 */
    public static List<Component> lacking(ServerLevel level, BlockPos sign) {
        List<Component> lacks = new ArrayList<>();
        if (!roofed(level, sign)) lacks.add(Component.translatable("message.trtr.sign.no_roof"));
        int light = level.getBrightness(LightLayer.BLOCK, sign);
        if (light < LIT_LEVEL && level.getBlockState(sign).is(SettlerModule.INFIRMARY_SIGN.get())) lacks.add(Component.translatable("message.trtr.sign.dark", light, LIT_LEVEL));
        return lacks;
    }

    /** 右键牌子看到的那句话：能用，有什么用；不能用，一样一样说缺什么。 */
    public static Component explain(ServerLevel level, BlockPos sign) {
        String kind = level.getBlockState(sign).is(SettlerModule.SCHOOL_SIGN.get()) ? "school" : "infirmary";
        List<Component> lacks = lacking(level, sign);
        if (SettlementData.get(level).at(sign) == null) lacks.add(Component.translatable("message.trtr.sign.no_settlement"));
        if (lacks.isEmpty()) return Component.translatable("message.trtr.sign." + kind + ".works");
        MutableComponent list = Component.empty();
        for (Component lack : lacks) {
            if (!list.getSiblings().isEmpty()) list.append(Component.translatable("message.trtr.list_comma"));
            list.append(lack);
        }
        return Component.translatable("message.trtr.sign." + kind + ".idle", list);
    }

    /** 聚落里挂着、却一块也没算上数的牌子，每种挑一块说明白。 */
    public static List<Component> idleSigns(ServerLevel level, Survey survey) {
        List<Component> lines = new ArrayList<>();
        for (boolean school : new boolean[] {false, true}) {
            if (school ? survey.school() : survey.infirmary()) continue;
            survey.idle().stream().filter(sign -> level.getBlockState(sign).is((school ? SettlerModule.SCHOOL_SIGN : SettlerModule.INFIRMARY_SIGN).get())).findFirst()
                    .ifPresent(sign -> lines.add(explain(level, sign)));
        }
        return lines;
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

    public static Survey survey(ServerLevel level, Settlement settlement) {
        BlockPos center = settlement.center();
        int radius = settlement.radius();
        int height = Math.min(radius, HEIGHT);
        List<BlockPos> beds = new ArrayList<>();
        List<BlockPos> doors = new ArrayList<>();
        List<BlockPos> wells = new ArrayList<>();
        List<BlockPos> idle = new ArrayList<>();
        java.util.Map<BlockPos, Integer> lamps = new java.util.HashMap<>();
        boolean infirmary = false, school = false, stall = false;
        int cells = 0;
        BlockPos brook = null, foulTap = null;
        boolean tap = false;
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
            } else if (level.getBlockEntity(pos) instanceof com.trtr.town.StandpipeBlockEntity pipe) {
                if (pipe.volume() > 0 && pipe.clean()) tap = true;
                else if (pipe.volume() > 0) foulTap = pos.immutable();
            } else if (state.is(SettlerModule.INFIRMARY_SIGN.get())) {
                if (lacking(level, pos).isEmpty()) infirmary = true; else idle.add(pos.immutable());
            } else if (state.getBlock() instanceof com.trtr.electric.LampBlock) {
                int shines = state.getValue(com.trtr.electric.LampBlock.LEVEL);
                if (shines > 0) lamps.put(pos.immutable(), shines);
            } else if (state.is(SettlerModule.SCHOOL_SIGN.get())) {
                if (lacking(level, pos).isEmpty()) school = true; else idle.add(pos.immutable());
            } else if (state.is(SettlerModule.MARKET_STALL.get())) {
                stall = true;
            } else if (state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource() && level.getBlockState(pos.above()).isAir()) {
                cells++;
                brook = pos.immutable();
            }
        }
        int homes = 0;
        int lit = 0;
        int electric = 0;
        int enclosedBeds = 0;
        for (BlockPos bed : beds) {
            for (BlockPos door : doors) {
                if (Math.abs(door.getX() - bed.getX()) <= DOOR_RANGE && Math.abs(door.getZ() - bed.getZ()) <= DOOR_RANGE
                        && Math.abs(door.getY() - bed.getY()) <= 2) {
                    homes++;
                    break;
                }
            }
            if (level.getBrightness(LightLayer.BLOCK, bed.above()) >= LIT_LEVEL) {
                lit++;
                // light falls off by one a block, whatever it goes round
                if (lamps.entrySet().stream().anyMatch(lamp -> lamp.getValue() - lamp.getKey().distManhattan(bed.above()) >= LIT_LEVEL)) electric++;
            }
            if (enclosed(level, bed, center, radius)) enclosedBeds++;
        }
        boolean open = cells >= com.trtr.process.SettlerRules.OPEN_WATER_CELLS && !com.trtr.water.Waters.salty(level, brook)
                && !com.trtr.life.Provisions.foul(level, brook);
        BlockPos bad = bad(level, wells);
        if (bad != null && (open || tap) && foulWell(level, bad)) bad = null; // they fetch it from the brook rather than drink that
        boolean foul = bad != null && foulWell(level, bad);
        if (wells.isEmpty() && !open && !tap && foulTap != null) { // nothing but a tap, and what comes out of it is not water alone
            bad = foulTap;
            foul = true;
        }
        Survey survey = new Survey(beds.size(), homes, lit, electric, enclosedBeds, open || tap || !wells.isEmpty() && bad == null, infirmary, school, idle, stall,
                bad, foul, bad == null || bad == foulTap ? 0 : mercuryInWell(level, bad));
        settlement.cacheSurvey(survey, level.getGameTime());
        return survey;
    }

    /** 最近一次清点；{@value #CACHE_TICKS} 刻之内清点过就用那一次的。 */
    public static Survey recent(ServerLevel level, Settlement settlement) {
        Survey cached = settlement.cachedSurvey(level.getGameTime(), CACHE_TICKS);
        return cached != null ? cached : survey(level, settlement);
    }

    private Facilities() {}
}
