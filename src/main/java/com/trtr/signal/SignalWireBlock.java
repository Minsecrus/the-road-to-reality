package com.trtr.signal;

import java.util.Map;

import com.trtr.block.Reconnecting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 仪表线（docs/052）：两根包着胶皮的细铜芯绞在一起，一格一格接上去。同色的才相连，几路线可以并排走；端子不挑颜色。
 *
 * <p>线记在 {@link SignalLines} 里，不靠区块：中间一段没加载，信号照样过去。芯子断在胶皮里头、皮子烤化了两根碰在一起，
 * 从外面看不出来，要拿表笔去找（{@link TestLeadsItem}）；挖掉重放一格就好了。
 */
public class SignalWireBlock extends Block implements Reconnecting {
    public static final Map<Direction, BooleanProperty> SIDES = PipeBlock.PROPERTY_BY_DIRECTION;
    public static final EnumProperty<DyeColor> COLOUR = EnumProperty.create("color", DyeColor.class);
    /** 牛马和车从地上的线碾过去，每刻有这么大的机会把芯子压断。为玩而定：走过去一趟约有一成，够让人把线走墙上。 */
    private static final float CRUSHED = 1 / 150F;

    private static final VoxelShape[] SHAPES = new VoxelShape[1 << 6];

    static {
        for (int mask = 0; mask < SHAPES.length; mask++) {
            VoxelShape shape = Block.box(6, 6, 6, 10, 10, 10);
            for (Direction side : Direction.values()) {
                if ((mask >> side.get3DDataValue() & 1) == 0) continue;
                double x = side.getStepX() * 6, y = side.getStepY() * 6, z = side.getStepZ() * 6;
                shape = Shapes.or(shape, Block.box(6 + Math.min(0, x), 6 + Math.min(0, y), 6 + Math.min(0, z),
                        10 + Math.max(0, x), 10 + Math.max(0, y), 10 + Math.max(0, z)));
            }
            SHAPES[mask] = shape;
        }
    }

    public SignalWireBlock(Properties properties) {
        super(properties.randomTicks());
        BlockState bare = stateDefinition.any().setValue(COLOUR, DyeColor.GRAY);
        for (BooleanProperty side : SIDES.values()) bare = bare.setValue(side, false);
        registerDefaultState(bare);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        SIDES.values().forEach(builder::add);
        builder.add(COLOUR);
    }

    /** 这卷线是什么颜色的。 */
    public static DyeColor colour(ItemStack stack) {
        DyeColor colour = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(COLOUR);
        return colour == null ? DyeColor.GRAY : colour;
    }

    private static boolean joins(LevelAccessor level, BlockPos pos, Direction side, DyeColor colour) {
        BlockState next = level.getBlockState(pos.relative(side));
        return next.getBlock() instanceof SignalWireBlock ? next.getValue(COLOUR) == colour
                : next.getBlock() instanceof SignalPort device && device.port(next, side.getOpposite());
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return reconnected(defaultBlockState().setValue(COLOUR, colour(context.getItemInHand())), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        return state.setValue(SIDES.get(side), joins(level, pos, side, state.getValue(COLOUR)));
    }

    @Override
    public boolean unconnected(BlockState state) {
        return SIDES.values().stream().noneMatch(state::getValue);
    }

    @Override
    public BlockState reconnected(BlockState state, LevelAccessor level, BlockPos pos) {
        for (Direction side : Direction.values()) state = state.setValue(SIDES.get(side), joins(level, pos, side, state.getValue(COLOUR)));
        return state;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        return dyed(state.getValue(COLOUR));
    }

    /** 一格这种颜色的线。 */
    public static ItemStack dyed(DyeColor colour) {
        ItemStack stack = new ItemStack(SignalModule.SIGNAL_WIRE.get());
        if (colour != DyeColor.GRAY) stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(COLOUR, colour));
        return stack;
    }

    // ---- 记进线路图

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        if (level instanceof ServerLevel server && (!old.is(this) || old.getValue(COLOUR) != state.getValue(COLOUR))) {
            SignalLines.get(server).lay(pos, state.getValue(COLOUR));
        }
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (level instanceof ServerLevel server && !now.is(this)) SignalLines.get(server).take(pos);
        super.onRemove(state, level, pos, now, moved);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Reconnecting.repair(state, level, pos);
    }

    // ---- 线怎么坏

    /** 贴着明火、岩浆的胶皮慢慢烤化，两根芯碰到一起。 */
    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        for (Direction side : Direction.values()) {
            BlockState next = level.getBlockState(pos.relative(side));
            if (!(next.getBlock() instanceof BaseFireBlock || next.getFluidState().is(FluidTags.LAVA) || CampfireBlock.isLitCampfire(next))) continue;
            SignalLines.get(level).spoil(pos, SignalLines.Fault.SHORT);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.1, 0.1, 0.1, 0.01);
            return;
        }
    }

    /** 拖在地上的线经不起牛马踩、车轮碾。 */
    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!(level instanceof ServerLevel server) || !heavy(entity) || !entity.onGround() && !(entity instanceof VehicleEntity)) return;
        double moved = Math.hypot(entity.getX() - entity.xOld, entity.getZ() - entity.zOld);
        if (moved > 0.01 && level.random.nextFloat() < CRUSHED) crush(server, pos);
    }

    /** 压断一格里的芯子，只听见轻轻一声。 */
    public static void crush(ServerLevel level, BlockPos pos) {
        SignalLines.get(level).spoil(pos, SignalLines.Fault.OPEN);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BAMBOO_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 0.25F, 1.8F);
    }

    /** 比人重得多的：牛马、劫掠兽，和各种车。 */
    private static boolean heavy(Entity entity) {
        return entity instanceof VehicleEntity || entity instanceof LivingEntity && entity.getBbWidth() * entity.getBbWidth() * entity.getBbHeight() > 1;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int mask = 0;
        for (Direction side : Direction.values()) if (state.getValue(SIDES.get(side))) mask |= 1 << side.get3DDataValue();
        return SHAPES[mask];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
