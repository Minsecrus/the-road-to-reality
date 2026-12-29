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

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(CURED) && random.nextInt(LimeRules.MORTAR_CURE_ODDS) == 0) {
            level.setBlock(pos, state.setValue(CURED, true), 3);
            com.trtr.integration.ProgressLinks.near(level, pos, "iron/mortar");
        }
    }
}
