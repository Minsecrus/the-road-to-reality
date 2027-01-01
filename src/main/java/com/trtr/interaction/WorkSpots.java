package com.trtr.interaction;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 能下手的部位（docs/056「让玩家找到下一个动作」）：手里拿着合适的东西，够得着的那个部位显出轮廓，不弹字。
 * 这里只说哪里能下手，客户端每刻问一遍，由 {@code com.trtr.client.WorkSpotClient} 画。
 * <p>
 * 接入：方块实现 {@link Source}；还没有方块的空处（矿往石面上放）和原版的方块用 {@link #registerTarget}，只认准星指着的地方。
 * 都在客户端运行，只能读已经同步到客户端的状态；该不该显示要和真正动手时用同一个判断。
 */
public final class WorkSpots {
    @FunctionalInterface
    public interface Source {
        /**
         * 玩家手里的东西此刻能在这一格的哪个部位下手。
         *
         * @param aim 准星落在这一格上的点，按方块内坐标 0～1；没指着这一格是 null
         * @return 部位的外形（方块内坐标）；没有可做的返回 null 或空外形
         */
        @Nullable
        VoxelShape workSpot(BlockState state, Level level, BlockPos pos, Player player, @Nullable Vec3 aim);
    }

    /** 手里的东西能放到准星指着的哪一处。 */
    @FunctionalInterface
    public interface Target {
        /** @param hit 准星指着的方块；指着空处或实体是 null */
        @Nullable
        Spot aim(Level level, Player player, @Nullable BlockHitResult hit);
    }

    /** 一处轮廓：哪一格，方块内的什么形状。 */
    public record Spot(BlockPos pos, VoxelShape shape) {}

    private static final List<Target> TARGETS = new CopyOnWriteArrayList<>();

    public static void registerTarget(Target target) {
        TARGETS.add(target);
    }

    @Nullable
    public static Spot aim(Level level, Player player, @Nullable BlockHitResult hit) {
        for (Target target : TARGETS) {
            Spot spot = target.aim(level, player, hit);
            if (spot != null) return spot;
        }
        return null;
    }

    private WorkSpots() {}
}
