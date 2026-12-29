package com.trtr.bloomery;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;

/**
 * 沼铁矿壳（docs/013 铁矿）：沼泽浅水底下的一层针铁矿。挖走的是矿，留下的泥底（rich = false）
 * 在水下靠随机刻慢慢长回来；再挖一次才真的挖掉这一格。
 */
public class BogIronBlock extends Block {
    public static final BooleanProperty RICH = BooleanProperty.create("rich");
    /**
     * 每次随机刻长回来的概率的倒数。默认随机刻速度下一格约 68 秒抽中一次，
     * 期望 68 × 140 ≈ 9600 秒 = 8 个游戏日，暂作一个游戏年。
     */
    public static final int REGROW_ODDS = 140;

    public BogIronBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(RICH, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(RICH);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !state.getValue(RICH);
    }

    public static boolean underWater(Level level, BlockPos pos) {
        return level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(RICH) && underWater(level, pos) && random.nextInt(REGROW_ODDS) == 0) {
            level.setBlock(pos, state.setValue(RICH, true), 3);
        }
    }

    /** 挖有矿的壳：掉出矿，方块留下变成泥底。 */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
            FluidState fluid) {
        if (!state.getValue(RICH) || player.hasInfiniteMaterials()) {
            return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        if (!level.isClientSide()) {
            if (willHarvest) {
                Block.dropResources(state, level, pos, null, player, player.getMainHandItem());
            }
            level.setBlock(pos, state.setValue(RICH, false), 3);
        }
        return false;
    }
}
