package com.trtr.lime;

import com.trtr.multiblock.MasonryTags;
import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 砂浆砌筑的砖块（docs/013）：带 trtr:mortar_bonded 标签。cured=false 表示砂浆还没硬化，
 * 靠随机刻推进（期望约 10 分钟，见 {@link LimeRules#expectedCureSeconds}），硬化后才算砂浆砌筑。
 */
public class MortaredBlock extends Block {
    public static final BooleanProperty CURED = MasonryTags.CURED;

    public MortaredBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CURED, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CURED);
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !state.getValue(CURED);
    }

    /** 泡在水里：石灰砂浆要吸空气里的 CO2，水下不硬化（水硬砂浆勾缝时就凝结了）。 */
    public static boolean wet(net.minecraft.world.level.LevelReader level, BlockPos pos) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            if (level.getFluidState(pos.relative(side)).is(net.minecraft.tags.FluidTags.WATER)) return true;
        }
        return false;
    }

    /** 只有生灰砂浆（没陈伏的石灰膏拌的）勾缝时才排这一刻：没消化透的生石灰粒吸潮膨胀，把灰缝崩掉，砖退回干砌。 */
    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        level.setBlock(pos, (state.is(LimeModule.MORTARED_REFRACTORY_BRICKS.get()) ? LimeModule.REFRACTORY_BRICKS.get()
                : net.minecraft.world.level.block.Blocks.BRICKS).defaultBlockState(), 3);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.STONE_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 0.8F, 1.3F);
        Scald.at(level, pos);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(CURED) && !wet(level, pos) && random.nextInt(LimeRules.MORTAR_CURE_ODDS) == 0) {
            level.setBlock(pos, state.setValue(CURED, true), 3);
            com.trtr.integration.ProgressLinks.near(level, pos, "iron/mortar");
        }
    }
}
