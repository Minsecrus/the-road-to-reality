package com.trtr.radiation;

import com.trtr.mineworks.MineAtmosphere;
import com.trtr.process.RadiationRules;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 金箔验电器：充上电，两片金箔张开；空气被射线电离就把电放掉，箔合拢得越快，这里越强。
 * 居里夫妇就是用它从矿渣里追到镭的。放在地上，它也吸得到土里冒出来的氡：矿埋得再深一点也找得着。
 */
public class ElectroscopeBlock extends Block {
    /** 金箔张开几档：0 合拢，3 全开。 */
    public static final IntegerProperty LEAVES = IntegerProperty.create("leaves", 0, 3);
    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 15, 12);

    public ElectroscopeBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LEAVES, 0).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LEAVES, BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }

    /** 箔合拢要多少秒：空气里的射线、氡，和土里冒上来的，都算。 */
    public static double seconds(ServerLevel level, BlockPos pos) {
        return RadiationRules.leafSeconds(RadiationField.measure(level, pos) + RadiationField.emanation(level, pos.below())
                + MineAtmosphere.radonAt(level, pos) * RadiationRules.RADON_DOSE);
    }

    /** 充电：拿丝绸擦过的玻璃棒碰一下铜球。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            double seconds = seconds(server, pos);
            level.setBlock(pos, state.setValue(LEAVES, 3), UPDATE_ALL);
            server.scheduleTick(pos, this, step(seconds));
            level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.5F, 1.8F);
            String speed = seconds > 600 ? "still" : seconds > 120 ? "slow" : seconds > 20 ? "falling" : "drops";
            player.displayClientMessage(Component.translatable("message.trtr.electroscope." + speed,
                    seconds < 10 ? String.format(Locale.ROOT, "%.1f", seconds) : String.valueOf(Math.round(seconds))), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static int step(double seconds) {
        return (int) Math.max(4, Math.min(20000, seconds * 20 / 3));
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int leaves = state.getValue(LEAVES);
        if (leaves == 0) return;
        level.setBlock(pos, state.setValue(LEAVES, leaves - 1), UPDATE_ALL);
        if (leaves > 1) level.scheduleTick(pos, this, step(seconds(level, pos)));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(LEAVES) * 5;
    }
}
