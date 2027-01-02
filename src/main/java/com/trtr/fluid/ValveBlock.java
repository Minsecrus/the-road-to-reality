package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 阀门（docs/018）：手动的停得住任意开度（{@link Hand}）；红石的有信号才开，只有开和关。关着时管路在这里断开。 */
public class ValveBlock extends ConnectedBlock implements net.minecraft.world.level.block.EntityBlock {
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    /** 手轮（红石阀是执行器）装在第一个没接管的面上，从顶面数起；方块状态文件里的顺序与此相同。 */
    private static final Direction[] CONTROL = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.DOWN};

    private final boolean redstone;

    public ValveBlock(Properties properties, boolean redstone) {
        super(properties, box(4, 4, 4, 12, 12, 12), side -> arm(side, 4));
        this.redstone = redstone;
        registerDefaultState(defaultBlockState().setValue(OPEN, false));
    }

    @Override
    public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new com.trtr.steel.ThreadedBlockEntity(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(OPEN, redstone && context.getLevel().hasNeighborSignal(context.getClickedPos()));
    }

    /** 法兰接的铸铁阀承十个大气压（公称压力 1.0 兆帕）；丝扣的和丝扣钢管一样。 */
    private static final int FLANGE_HEAD = 100;
    private static final String FLANGED = "trtr_flanged";

    /** 这只阀承得住多少格水头。 */
    public static int maxHead(net.minecraft.world.item.ItemStack valve) {
        return com.trtr.steel.Threading.threads(valve).isEmpty() ? FLANGE_HEAD : com.trtr.steel.Threading.MAX_HEAD;
    }

    /** 同上，装好的。旧存档里装好的没记是哪种接法，从前阀门不分承多少，照旧。 */
    public static int maxHead(Level level, BlockPos pos) {
        if (com.trtr.steel.Threading.threaded(level, pos)) return com.trtr.steel.Threading.MAX_HEAD;
        var valve = level.getBlockEntity(pos);
        return valve != null && valve.getPersistentData().getBoolean(FLANGED) ? FLANGE_HEAD : Integer.MAX_VALUE;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.LivingEntity placer,
            net.minecraft.world.item.ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        var valve = level.getBlockEntity(pos);
        if (level.isClientSide() || valve == null || com.trtr.steel.Threading.threaded(level, pos)) return;
        valve.getPersistentData().putBoolean(FLANGED, true);
        valve.setChanged();
    }

    /** 开着几成。电磁的只有全开和关死。 */
    public static double opening(Level level, BlockPos pos, BlockState state) {
        if (!state.getValue(OPEN)) return 0;
        return level.getBlockEntity(pos) instanceof ValveBlockEntity valve && valve.opening() > 0 ? valve.opening() : 1;
    }

    /**
     * 手轮阀：右键拧到底，开和关来回换；蹲下右键一次拧四分之一圈，停在中间。电动执行机构贴上去，就停得住任意开度
     * （{@link com.trtr.control.Throttled}）。
     */
    public static class Hand extends ValveBlock {
        public Hand(Properties properties) {
            super(properties, false);
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new ValveBlockEntity(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ValveBlockEntity valve) {
                double now = opening(level, pos, state);
                double next = !player.isShiftKeyDown() ? now > 0 ? 0 : 1 : now >= 1 ? 0 : Math.min(1, (Math.floor(now * 4 + 1e-6) + 1) / 4);
                valve.setOpening(next);
                level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.6F, next < now ? 0.8F : 1.1F);
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.valve.at", Math.round(100 * next)), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        if (redstone && !level.isClientSide()) {
            boolean powered = level.hasNeighborSignal(pos);
            if (powered != state.getValue(OPEN)) {
                level.setBlock(pos, state.setValue(OPEN, powered), 3);
            }
        }
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        VoxelShape shape = super.getShape(state, level, pos, context);
        for (Direction side : CONTROL) {
            if (!state.getValue(SIDES.get(side))) {
                return Shapes.or(shape, arm(side, 4));
            }
        }
        return shape;
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        return PipeBlock.carriesLiquid(neighbour, side);
    }
}
