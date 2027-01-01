package com.trtr.settler;

import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 居民的寻路。比原版地面生物多四样：
 *
 * <ul>
 * <li><b>会爬梯子</b>：竖井、天井里的梯子是一条路（原版的生物不把梯子当路）。</li>
 * <li><b>绕开机器</b>：锻炉、铁砧、木支柱这类不满一格的方块，原版寻路当成空地，人就顶在上面走不动；
 * 这里凡是高过一步的都当墙。</li>
 * <li><b>不进停着的区块</b>：进去就站在那里动不了（{@link Awake}）。</li>
 * <li><b>走向一个实心方块就是走到它旁边</b>：原版会把目标换成它正上方的地面，井下的工人就往山顶上跑。</li>
 * </ul>
 */
final class SettlerNavigation extends GroundPathNavigation {
    /** 比原版多搜几倍的格子：绕一道长墙、从院子另一头的口子进去，原版的格数搜不到就停在墙根。 */
    private static final float SEARCH = 4;

    SettlerNavigation(Mob mob, Level level) {
        super(mob, level);
        setMaxVisitedNodesMultiplier(SEARCH);
    }

    @Override
    protected PathFinder createPathFinder(int maxVisitedNodes) {
        nodeEvaluator = new Evaluator();
        nodeEvaluator.setCanPassDoors(true);
        return new PathFinder(nodeEvaluator, maxVisitedNodes);
    }

    @Override
    protected boolean canUpdatePath() {
        return super.canUpdatePath() || mob.onClimbable();
    }

    @Override
    public Path createPath(BlockPos pos, int accuracy) {
        return level.isLoaded(pos) && level.getBlockState(pos).isSolid() ? createPath(Set.of(pos), 8, false, accuracy)
                : super.createPath(pos, accuracy);
    }

    private static final class Evaluator extends WalkNodeEvaluator {
        /** 上一格所在的区块，它在不在运转。一条路上大多数格子同在一个区块。 */
        private long chunk = ChunkPos.INVALID_CHUNK_POS;
        private boolean awake;

        @Override
        public void prepare(PathNavigationRegion region, Mob mob) {
            super.prepare(region, mob);
            chunk = ChunkPos.INVALID_CHUNK_POS;
        }

        private boolean awake(int x, int z) {
            long at = ChunkPos.asLong(x >> 4, z >> 4);
            if (at != chunk) {
                chunk = at;
                awake = !(mob.level() instanceof ServerLevel server) || Awake.at(server, new BlockPos(x, 0, z));
            }
            return awake;
        }

        private boolean ladder(int x, int y, int z) {
            return currentContext.getBlockState(new BlockPos(x, y, z)).is(BlockTags.CLIMBABLE);
        }

        @Override
        public Node getStart() {
            // Halfway up a ladder he starts from where he hangs, not from the bottom of the shaft.
            return mob.onClimbable() && !mob.onGround() ? getStartNode(mob.blockPosition()) : super.getStart();
        }

        @Override
        public int getNeighbors(Node[] neighbours, Node node) {
            int count = super.getNeighbors(neighbours, node);
            if (ladder(node.x, node.y, node.z)) count = rung(neighbours, count, node.x, node.y + 1, node.z);
            if (ladder(node.x, node.y - 1, node.z)) count = rung(neighbours, count, node.x, node.y - 1, node.z);
            return count;
        }

        private int rung(Node[] neighbours, int count, int x, int y, int z) {
            if (count >= neighbours.length || mob.getPathfindingMalus(getCachedPathType(x, y, z)) < 0) return count;
            Node next = getNode(x, y, z);
            if (next.closed) return count;
            next.type = PathType.WALKABLE;
            next.costMalus = Math.max(next.costMalus, 0);
            neighbours[count++] = next;
            return count;
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            if (!awake(x, z)) return PathType.BLOCKED;
            PathType type = super.getPathType(context, x, y, z);
            if (type != PathType.OPEN && type != PathType.WALKABLE) return type;
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = context.getBlockState(pos);
            if (state.is(BlockTags.CLIMBABLE) || context.getBlockState(pos.below()).is(BlockTags.CLIMBABLE) && state.isAir()) {
                return PathType.WALKABLE;
            }
            if (state.isAir()) return type;
            VoxelShape shape = state.getCollisionShape(context.level(), pos);
            return !shape.isEmpty() && shape.max(Direction.Axis.Y) > mob.maxUpStep() ? PathType.BLOCKED : type;
        }
    }

    /** 开门过去再随手关上；门洞里还站着人就等他走开——原版二十刻一到就关，后面的人被夹在门里动不了。 */
    static final class Door extends OpenDoorGoal {
        Door(Mob mob) {
            super(mob, true);
        }

        @Override
        public boolean canContinueToUse() {
            return super.canContinueToUse() || hasDoor && !mob.level().getEntitiesOfClass(LivingEntity.class, new AABB(doorPos).inflate(0.3, 1, 0.3)).isEmpty();
        }
    }

    /** 在梯子上按路线的下一点上下；别处和原版一样。 */
    static final class Climber extends MoveControl {
        private static final double UP = 0.2;
        private static final double DOWN = 0.15;

        Climber(Mob mob) {
            super(mob);
        }

        @Override
        public void tick() {
            double dx = getWantedX() - mob.getX();
            double dy = getWantedY() - mob.getY();
            double dz = getWantedZ() - mob.getZ();
            if ((operation == Operation.MOVE_TO || operation == Operation.JUMPING) && mob.onClimbable()
                    && dx * dx + dz * dz < 0.5 && Math.abs(dy) > 0.25) {
                operation = Operation.WAIT;
                mob.setSpeed(0);
                mob.setZza(0);
                mob.setDeltaMovement(Mth.clamp(dx, -0.1, 0.1), dy > 0 ? UP : -DOWN, Mth.clamp(dz, -0.1, 0.1));
                mob.resetFallDistance();
                return;
            }
            super.tick();
        }
    }
}
