package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 走到活跟前：手够得着（水平 {@value #REACH} 格、上下 {@value #HEIGHT} 格）而且看得见才算到，隔着墙不算——
 * 路还没走完就接着走。实在没有更近的路了（窑膛砌在墙里、东西埋在土里），够得着就动手。
 */
final class Reach {
    static final double REACH = 3.0;
    static final double HEIGHT = 4.0;
    /** 这么多刻没有走近一步就放弃。 */
    static final int GIVE_UP_TICKS = 200;
    private static final int LONGEST_WALK = 2400;
    /** 路远就多给时间：一格这么多刻，走得再慢也够。 */
    private static final int TICKS_A_BLOCK = 20;
    private static final int SETTLE_TICKS = 40;
    private static final int HOPELESS = 3;

    private final SettlerEntity settler;
    private BlockPos target = BlockPos.ZERO;
    private double best;
    private int idle;
    private int walked;
    private double allowed;
    private int standing;
    private int lastNode = -1;
    @Nullable
    private BlockPos failedAt;
    private int failures;

    Reach(SettlerEntity settler) {
        this.settler = settler;
    }

    void start(BlockPos target) {
        this.target = target;
        best = Double.MAX_VALUE;
        idle = 0;
        walked = 0;
        allowed = Math.max(LONGEST_WALK, TICKS_A_BLOCK * settler.position().distanceTo(Vec3.atBottomCenterOf(target)));
        standing = 0;
        lastNode = -1;
        if (!arrived()) walk();
    }

    private void walk() {
        settler.getNavigation().stop();
        settler.getNavigation().moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 1.0);
    }

    private boolean near() {
        double dx = settler.getX() - (target.getX() + 0.5);
        double dz = settler.getZ() - (target.getZ() + 0.5);
        return dx * dx + dz * dz <= REACH * REACH && Math.abs(settler.getY() - target.getY()) <= HEIGHT;
    }

    boolean arrived() {
        if (!near() || !(sees(target.getCenter()) || standing >= SETTLE_TICKS || seesAFace())) return false;
        failedAt = null;
        failures = 0;
        return true;
    }

    private boolean seesAFace() {
        for (Direction side : Direction.values()) {
            if (sees(target.getCenter().relative(side, 0.45))) return true;
        }
        return false;
    }

    private boolean sees(Vec3 point) {
        BlockHitResult hit = settler.level().clip(new ClipContext(settler.getEyePosition(), point,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, settler));
        if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target)) return true;
        BlockState in = settler.level().getBlockState(hit.getBlockPos());
        return in.is(BlockTags.LEAVES) || in.is(BlockTags.LOGS); // a tree does not hide its own trunk
    }

    /** 走一刻。返回 false 表示放弃。 */
    boolean step() {
        double distance = settler.position().distanceTo(Vec3.atBottomCenterOf(target));
        Path path = settler.getNavigation().getPath();
        int node = path == null ? -1 : path.getNextNodeIndex();
        if (distance < best - 0.25 || node > lastNode) idle = 0;
        best = Math.min(best, distance);
        lastNode = Math.max(lastNode, node);
        if (++idle > GIVE_UP_TICKS || ++walked > allowed) {
            failures = target.equals(failedAt) ? failures + 1 : 1;
            failedAt = target;
            return false;
        }
        if (settler.getNavigation().isDone()) {
            standing = near() ? standing + 1 : 0;
            if (idle % 20 == 1) walk();
        }
        return true;
    }

    /** 同一处接连 {@value #HOPELESS} 次走不到：该告诉主人了（只说一次）。 */
    boolean hopeless() {
        return failures == HOPELESS;
    }
}
