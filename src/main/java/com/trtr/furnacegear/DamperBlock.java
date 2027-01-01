package com.trtr.furnacegear;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 风门（docs/018 高炉附件）：砖框里一块可以提放的铁闸板。贴着单方块炉子的侧面放是进风口的门，
 * 叠进炉顶的烟囱里是烟道的闸；自由砌筑的窑和高炉砌在炉壁上。炉子自己来找它（{@code FurnaceBlockEntity.air}）。
 */
public class DamperBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<DamperBlock> CODEC = simpleCodec(DamperBlock::new);
    /** 0 封火，1 半开，2 平常（同没装一样），3 全开。 */
    public static final IntegerProperty SETTING = IntegerProperty.create("setting", 0, 3);
    public static final int WIDE_OPEN = 3;
    /** 各档的进风量，以没装风门时为 1。 */
    private static final double[] AIR = {0.35, 0.7, 1, 1.25};

    public DamperBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SETTING, 2));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SETTING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（{@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }

    /** 这一格风门放进来的风；不是风门返回 NaN。 */
    public static double air(BlockState state) {
        return state.getBlock() instanceof DamperBlock ? air(state.getValue(SETTING)) : Double.NaN;
    }

    /** 开到这一档放进来的风，没装风门是 1。 */
    public static double air(int setting) {
        return AIR[setting];
    }

    /** 用手把闸板摆到这一档，返回摆成了哪一档：接着红石信号的归信号管，手摆不动。 */
    public static int set(Level level, BlockPos pos, int setting) {
        int moved = wanted(level, pos, Math.clamp(setting, 0, AIR.length - 1));
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof DamperBlock && state.getValue(SETTING) != moved) {
            level.setBlock(pos, state.setValue(SETTING, moved), 3);
            level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.5F, 0.7F + 0.15F * moved);
        }
        return moved;
    }

    /** 红石信号摆闸板：信号分四段对应四档；没有信号时停在原处，由手来调。 */
    private static int wanted(Level level, BlockPos pos, int now) {
        int signal = level.getBestNeighborSignal(pos);
        return signal == 0 ? now : Math.min(AIR.length - 1, (signal - 1) / 4);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        int setting = wanted(level, pos, state.getValue(SETTING));
        if (!level.isClientSide() && setting != state.getValue(SETTING)) {
            level.setBlock(pos, state.setValue(SETTING, setting), 3);
        }
    }

    /** 空手右键开大一档，蹲下右键关小一档。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) {
            int setting = set(level, pos, Math.floorMod(state.getValue(SETTING) + (player.isShiftKeyDown() ? -1 : 1), AIR.length));
            player.displayClientMessage(Component.translatable("message.trtr.damper." + setting), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
