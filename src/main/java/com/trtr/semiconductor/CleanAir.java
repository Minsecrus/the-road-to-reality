package com.trtr.semiconductor;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import com.trtr.compat.api.ProtectiveSlots;
import com.trtr.environment.Pollution;
import com.trtr.fluid.Atmosphere;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * 空气里的灰，粒/m³（0.5 µm 以上）。
 *
 * <p>一间围得住的屋里，滤风机不停地把空气抽过滤纸：灰的多少 = 人和火每秒撒出来的 ÷ 风量，与屋子大小无关。
 * 围不住的地方就是外面的空气。人是最大的来源：穿便服每分钟撒五百万粒，穿上洁净服少两个数量级（Austin 1966）。
 */
public final class CleanAir {
    /** 普通空气：ISO 14644 第 9 级，三千五百万粒。 */
    public static final double OUTDOORS = 3.5e7;
    /** 一台滤风机每秒过滤的空气，m³；高效滤纸留得住 99.97%。 */
    public static final double FAN_FLOW = 0.5;
    public static final double PASSES = 3e-4;
    private static final double PERSON = 8e4;
    private static final double GOWNED = 8e2;
    private static final double FLAME = 1e7;
    /** 围墙总有缝。风机开着屋里是正压，缝里往外漏；只有开门那一下带进来一点，摊成每秒 m³。 */
    private static final double LEAK = 5e-4;
    /** 屋子最大多少格。 */
    private static final int ROOM_LIMIT = 1500;
    /** 灰落到片子上的速度，cm/s；每次操作片子敞着放多少秒。 */
    private static final double FALL = 0.03;
    private static final double EXPOSED_SECONDS = 600;

    private static double outside(ServerLevel level, BlockPos pos) {
        return OUTDOORS * (1 + 9 * com.trtr.process.PollutionRules.dustSeverity(Pollution.at(level, pos)));
    }

    /** 屋里有没有人造出来的风；pos 是设备自己的位置。 */
    public static double particles(Level world, BlockPos pos) {
        if (!(world instanceof ServerLevel level)) return OUTDOORS;
        double dirty = outside(level, pos);
        Set<BlockPos> room = room(level, pos);
        if (room == null) return dirty;
        double flow = 0;
        double shed = dirty * LEAK;
        Set<BlockPos> seen = new HashSet<>();
        AABB bounds = new AABB(pos);
        for (BlockPos cell : room) {
            bounds = bounds.minmax(new AABB(cell));
            for (Direction side : Direction.values()) {
                BlockPos wall = cell.relative(side);
                if (room.contains(wall) || !seen.add(wall)) continue;
                BlockState state = level.getBlockState(wall);
                if (level.getBlockEntity(wall) instanceof AirFilterBlockEntity filter && filter.blowing()) {
                    flow += FAN_FLOW;
                    shed += dirty * FAN_FLOW * PASSES;
                } else if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) {
                    shed += FLAME;
                }
            }
        }
        if (flow <= 0) return dirty;
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
            if (!room.contains(body.blockPosition())) continue;
            boolean gowned = body instanceof Player player && gowned(player);
            if (body instanceof Player || body instanceof SettlerEntity) shed += gowned ? GOWNED : PERSON;
            else shed += 5 * PERSON; // an animal in the clean room
        }
        return Math.min(dirty, shed / flow);
    }

    public static boolean gowned(Player player) {
        for (ItemStack stack : ProtectiveSlots.worn(player)) if (stack.is(SemiconductorModule.CLEAN_SUIT.get())) return true;
        return false;
    }

    /** 从设备四周的空格洪泛；围不住返回 null。 */
    private static Set<BlockPos> room(ServerLevel level, BlockPos device) {
        for (Direction side : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos seed = device.relative(side);
            if (!Atmosphere.passable(level, seed)) continue;
            Set<BlockPos> cells = new HashSet<>();
            ArrayDeque<BlockPos> queue = new ArrayDeque<>();
            cells.add(seed);
            queue.add(seed);
            while (!queue.isEmpty()) {
                BlockPos cell = queue.poll();
                for (Direction way : Direction.values()) {
                    BlockPos next = cell.relative(way);
                    if (cells.contains(next) || !level.isLoaded(next) || !Atmosphere.passable(level, next)) continue;
                    if (cells.size() >= ROOM_LIMIT) return null;
                    cells.add(next);
                    queue.add(next);
                }
            }
            return cells;
        }
        return null;
    }

    /** 片子在这样的空气里过一道手，每平方厘米落几粒灰。 */
    public static double fallout(double particles) {
        return particles / 1e6 * FALL * EXPOSED_SECONDS;
    }

    /** 洁净度的说法：美国联邦标准 209（1963），每立方英尺多少粒。 */
    public static int feetClass(double particles) {
        double perFoot = particles / 35.3;
        int grade = 1;
        while (grade < 1_000_000 && grade < perFoot) grade *= 10;
        return grade;
    }

    private CleanAir() {}
}
