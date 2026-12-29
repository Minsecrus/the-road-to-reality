package com.trtr.chemworks;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

import com.trtr.process.CementRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 刚浇的混凝土（docs/014 M4b 水泥）。只能浇在模板围住、有底的地方；硬化前拆模就塌成碎石。
 * 只记浇筑时刻，10 分钟后变成硬化的混凝土：计划刻或玩家查看时结算，区块卸载期间也照样算时间。
 */
public class FreshConcreteBlock extends Block implements EntityBlock {
    private final Supplier<? extends Block> hardened;

    public FreshConcreteBlock(Properties properties, Supplier<? extends Block> hardened) {
        super(properties);
        this.hardened = hardened;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FreshConcreteBlockEntity(pos, state);
    }

    /** 混凝土能流进去的格子：空的，或还没硬的混凝土。 */
    private static boolean flowable(LevelReader level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof FreshConcreteBlock || state.canBeReplaced()
                || state.getCollisionShape(level, pos).isEmpty();
    }

    /** 从 pos 沿水平方向漫开，四面都被挡住、每一格下面都有实底，才浇得住。 */
    public static boolean contained(LevelReader level, BlockPos pos) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        seen.add(pos.immutable());
        queue.add(pos.immutable());
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            BlockPos below = cell.below();
            if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) {
                return false;
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = cell.relative(side);
                if (seen.contains(next) || !flowable(level, next)) {
                    continue;
                }
                if (seen.size() >= CementRules.POUR_LIMIT) {
                    return false;
                }
                seen.add(next);
                queue.add(next);
            }
        }
        return true;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return contained(level, pos);
    }

    /** 模板拆早了：塌掉，战利品表只给碎石。 */
    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        return direction != Direction.UP && !contained(level, pos) ? Blocks.AIR.defaultBlockState()
                : super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, (int) CementRules.HARDEN_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        settle(level, pos);
    }

    /** 结算：到时候了就变成硬混凝土，否则排下一次计划刻。返回还差多少刻。 */
    public long settle(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof FreshConcreteBlockEntity concrete)) {
            return 0;
        }
        long left = CementRules.ticksLeft(concrete.pouredAt(), level.getGameTime());
        if (left <= 0) {
            level.setBlock(pos, hardened.get().defaultBlockState(), 3);
        } else if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
            level.scheduleTick(pos, this, (int) left);
        }
        return left;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            long left = settle(server, pos);
            player.displayClientMessage(left <= 0 ? Component.translatable("message.trtr.concrete_hard")
                    : Component.translatable("message.trtr.concrete_setting", (left + 19) / 20), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
