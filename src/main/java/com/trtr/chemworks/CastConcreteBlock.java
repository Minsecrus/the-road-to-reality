package com.trtr.chemworks;

import com.trtr.process.CementRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 硬化的混凝土（docs/017 结构材料）。素混凝土只受压，下面必须有支点；配了钢筋的能架梁 12 格、悬挑 3 格。
 * 支点没了就断，掉成碎石。承重规则在 {@link CementRules#bears}。
 */
public class CastConcreteBlock extends Block {
    private static final int REACH = CementRules.BEAM_SPAN + 1;
    private static final int CHECK_DELAY = 2;

    private final boolean reinforced;

    public CastConcreteBlock(Properties properties, boolean reinforced) {
        super(properties);
        this.reinforced = reinforced;
    }

    private static boolean rests(LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    /** 沿 direction 走过同种混凝土，几格到支点（落在实处的一格，或顶着别的实心墙）；走不到返回 NO_BEARING。 */
    private int bearing(LevelReader level, BlockPos pos, Direction direction) {
        for (int distance = 1; distance <= REACH; distance++) {
            BlockPos next = pos.relative(direction, distance);
            BlockState state = level.getBlockState(next);
            if (!state.is(this)) {
                boolean wall = !(state.getBlock() instanceof CastConcreteBlock)
                        && state.isFaceSturdy(level, next, direction.getOpposite());
                return wall ? distance : CementRules.NO_BEARING;
            }
            if (rests(level, next)) {
                return distance;
            }
        }
        return CementRules.NO_BEARING;
    }

    public boolean supported(LevelReader level, BlockPos pos) {
        if (rests(level, pos)) {
            return true;
        }
        if (!reinforced) {
            return archStep(level, pos);
        }
        return CementRules.bears(true, bearing(level, pos, Direction.WEST), bearing(level, pos, Direction.EAST))
                || CementRules.bears(true, bearing(level, pos, Direction.NORTH), bearing(level, pos, Direction.SOUTH));
    }

    /**
     * 素混凝土的拱（docs/014 水泥：只受压）：一块可以蹬在斜下方的一块实心上（叠涩、拱圈都由此立起来），
     * 但不能平挑——同层的邻居不算支点。斜下方的那块塌了，传上来的这一块下一次复查也塌。
     */
    private boolean archStep(LevelReader level, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos step = pos.relative(direction).below();
            if (level.getBlockState(step).isFaceSturdy(level, step, Direction.UP)) {
                return true;
            }
        }
        return false;
    }

    /** 支点变了，影响的是整根梁：沿四个方向把同一根梁上的格子都排上复查。 */
    private void recheck(LevelAccessor level, BlockPos pos) {
        level.scheduleTick(pos, this, CHECK_DELAY);
        if (!reinforced) {
            return;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            for (int distance = 1; distance <= REACH; distance++) {
                BlockPos next = pos.relative(direction, distance);
                if (!level.getBlockState(next).is(this)) break;
                level.scheduleTick(next, this, CHECK_DELAY);
            }
        }
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, CHECK_DELAY);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        if (direction != Direction.UP) {
            recheck(level, pos);
        }
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!supported(level, pos)) {
            level.destroyBlock(pos, false);
            popResource(level, pos, new ItemStack(Items.GRAVEL));
            // 拱是斜着传力的：垮了这一块，蹬在它上面的斜上方那几块也要复查。
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                BlockPos above = pos.relative(direction).above();
                if (level.getBlockState(above).getBlock() instanceof CastConcreteBlock concrete) {
                    level.scheduleTick(above, concrete, CHECK_DELAY);
                }
            }
        }
    }
}
