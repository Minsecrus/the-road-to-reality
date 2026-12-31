package com.trtr.engine;

import com.trtr.process.RoadRules;
import com.trtr.settler.Facilities;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 车夫开车时的找路：路要两格宽，能走铺了路面的就不走野地，不涉水、不轧庄稼、不下回不来的坎。
 */
public final class Chauffeur {
    public enum Progress { DRIVING, ARRIVED, STUCK }

    private static final int WIDTH = 2;
    private static final int HEIGHT = 3;
    private static final int RANGE = 96;
    private static final int MAX_NODES = 6000;
    /** 离终点这么近就算到，格；再近不了时 {@link #PARKED} 以内也算。 */
    private static final double CLOSE = 4;
    private static final double PARKED = 9;
    /** 这么多刻没往前走就重新找路，连着三次就认输。 */
    private static final int STALLED_TICKS = 60;

    private final Lorry lorry;
    private final Evaluator evaluator = new Evaluator();
    private final PathFinder finder = new PathFinder(evaluator, MAX_NODES);
    private BlockPos goal;
    private Path path;
    private Vec3 last = Vec3.ZERO;
    private int still;
    private int failures;
    private Progress progress = Progress.DRIVING;

    Chauffeur(Lorry lorry) {
        this.lorry = lorry;
    }

    Progress goal(BlockPos wanted) {
        if (!wanted.equals(goal)) {
            goal = wanted.immutable();
            path = null;
            still = failures = 0;
            progress = distance() <= CLOSE ? Progress.ARRIVED : Progress.DRIVING;
        }
        return progress;
    }

    private double distance() {
        return Math.hypot(lorry.getX() - goal.getX() - 0.5, lorry.getZ() - goal.getZ() - 0.5);
    }

    void tick(ServerLevel level, Mob driver) {
        if (goal == null || progress != Progress.DRIVING) {
            lorry.follow(lorry.position(), 0);
            return;
        }
        still = lorry.position().distanceTo(last) < 0.02 ? still + 1 : 0;
        last = lorry.position();
        if (still > STALLED_TICKS) replan();
        if (path == null) {
            path = find(level, driver);
            if (path == null || path.getNodeCount() < 2) {
                path = null;
                progress = distance() <= PARKED ? Progress.ARRIVED : Progress.STUCK;
                return;
            }
        }
        while (!path.isDone() && centre(path.getNextNode()).subtract(lorry.position()).horizontalDistance() < 0.5) path.advance();
        if (distance() <= CLOSE) {
            progress = Progress.ARRIVED;
        } else if (path.isDone()) {
            replan(); // the search only sees so far: from here it sees further
        } else {
            lorry.follow(centre(path.getNextNode()), path.getNodeCount() - path.getNextNodeIndex());
        }
    }

    private void replan() {
        path = null;
        if (still > STALLED_TICKS && ++failures >= 3) progress = distance() <= PARKED ? Progress.ARRIVED : Progress.STUCK;
        still = 0;
    }

    private static Vec3 centre(Node node) {
        return new Vec3(node.x + WIDTH / 2.0, node.y, node.z + WIDTH / 2.0);
    }

    private Path find(ServerLevel level, Mob driver) {
        BlockPos here = lorry.blockPosition();
        int reach = RANGE + 8;
        evaluator.start = BlockPos.containing(lorry.getX() - WIDTH / 2.0 + 0.5, lorry.getY() + 0.5, lorry.getZ() - WIDTH / 2.0 + 0.5);
        Path found = finder.findPath(new PathNavigationRegion(level, here.offset(-reach, -reach, -reach), here.offset(reach, reach, reach)),
                driver, Set.of(goal), RANGE, (int) CLOSE - 1, 1);
        // no nearer than where it stands: there is no way
        return found == null || found.getEndNode() == null
                || centre(found.getEndNode()).subtract(Vec3.atBottomCenterOf(goal)).horizontalDistance() > distance() - 0.5 ? null : found;
    }

    private static final class Evaluator extends WalkNodeEvaluator {
        private BlockPos start = BlockPos.ZERO;

        @Override
        public void prepare(PathNavigationRegion region, Mob driver) {
            super.prepare(region, driver);
            entityWidth = entityDepth = WIDTH;
            entityHeight = HEIGHT;
        }

        @Override
        public Node getStart() {
            Node node = getStartNode(start);
            node.costMalus = 0; // wherever it stands, it stands there
            return node;
        }

        @Override
        public int getNeighbors(Node[] neighbours, Node from) {
            int count = super.getNeighbors(neighbours, from);
            int kept = 0;
            for (int i = 0; i < count; i++) {
                Node node = neighbours[i];
                if (node.y < from.y - 1) continue; // it could not climb back
                if (road(node) == RoadRules.Surface.NONE) node.costMalus = Math.max(node.costMalus, 1.5F);
                neighbours[kept++] = node;
            }
            return kept;
        }

        private RoadRules.Surface road(Node node) {
            var own = Facilities.surface(currentContext.getBlockState(new BlockPos(node.x, node.y, node.z)));
            return own != RoadRules.Surface.NONE ? own : Facilities.surface(currentContext.getBlockState(new BlockPos(node.x, node.y - 1, node.z)));
        }

        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            PathType type = super.getPathType(context, x, y, z);
            if (type == PathType.WATER || type == PathType.WATER_BORDER) return PathType.BLOCKED;
            if (type != PathType.OPEN && type != PathType.WALKABLE) return type;
            BlockPos pos = new BlockPos(x, y, z);
            BlockState state = context.getBlockState(pos);
            if (state.isAir()) return type;
            if (state.getBlock() instanceof CropBlock) return PathType.BLOCKED;
            VoxelShape shape = state.getCollisionShape(context.level(), pos);
            return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.6 ? PathType.BLOCKED : type;
        }
    }
}
