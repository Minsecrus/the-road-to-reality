package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 矿旗：旗面朝的方向是掘进方向；空手右键换一种掘法——平巷、下山（先凿一口竖井、挂梯子，再在井底往前掘）、
 * 上山（先凿一口天井、挂梯子，再在上头往前掘）。巷道里冒了水也冲不走它，不然水一来矿工就丢了工位。见 {@link MinerJob}。
 */
public class MineFlagBlock extends FlagBlock implements LiquidBlockContainer {
    public enum Way implements StringRepresentable {
        LEVEL(0), SINK(-1), RAISE(1);

        private final int step;

        Way(int step) {
            this.step = step;
        }

        /** 井往哪边走：−1 向下，1 向上，0 没有井。 */
        public int step() {
            return step;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Way> WAY = EnumProperty.create("way", Way.class);

    public MineFlagBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WAY, Way.LEVEL));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WAY);
    }

    @Override
    public boolean canPlaceLiquid(@Nullable Player player, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    public boolean placeLiquid(LevelAccessor level, BlockPos pos, BlockState state, FluidState fluid) {
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getAbilities().mayBuild) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            BlockState next = state.cycle(WAY);
            level.setBlock(pos, next, 3);
            player.displayClientMessage(Component.translatable("message.trtr.mine_flag." + next.getValue(WAY).getSerializedName()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
