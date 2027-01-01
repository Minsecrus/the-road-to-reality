package com.trtr.electric;

import java.util.function.BiFunction;
import com.trtr.multiblock.FurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 电气方块：种类（kind）决定方块实体的行为，方块本身只管朝向、外形和把交互转给方块实体。
 * FACING 朝向放置它的人；电解槽的阴极在它的左手边、阳极在右手边。
 */
public class ElectricBlock extends Block implements EntityBlock, com.trtr.signal.SignalPort {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private final Enum<?> kind;
    private final VoxelShape shape;
    private final BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory;

    public ElectricBlock(Properties properties, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties);
        this.kind = kind;
        this.shape = shape;
        this.factory = factory;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
    }

    @SuppressWarnings("unchecked")
    public <K extends Enum<K>> K kind() {
        return (K) kind;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return factory.apply(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // Only the furnaces run by themselves; everything else works when its network settles.
        return level.isClientSide() || type != ElectricModule.FURNACE_ENTITY.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<ElectricFurnaceBlockEntity>) FurnaceBlockEntity::serverTick;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint) {
            endpoint.ensureElectricJoined();
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ElectricBlockEntity device && device.rewind(player, stack)) return ItemInteractionResult.CONSUME;
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof Handler handler) || !handler.wants(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) handler.use(player, hand, stack);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof Handler handler) {
            if (handler instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
            handler.useEmpty(player);
            if (handler instanceof ElectricBlockEntity device && !device.working() && !(device instanceof TransformerCoilBlockEntity)) {
                player.displayClientMessage(device.skin().needsWire(), true);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        java.util.List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof ElectricBlockEntity device && device.carries()) device.skin().drop(drops, this);
        return drops;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, from, moved);
        if (level.isClientSide()) return;
        ElectricNetwork.forget(level, from);
        if (level.getBlockEntity(pos) instanceof Handler handler) handler.neighbourChanged();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Handler handler) handler.dropContents();
        if (level instanceof net.minecraft.server.level.ServerLevel server && !state.is(newState.getBlock()) && contacts()) com.trtr.signal.SignalLines.get(server).detach(pos);
        super.onRemove(state, level, pos, newState, moved);
    }

    /** 有没有报动作的触点。 */
    protected boolean contacts() {
        return kind == ConductorBlockEntity.Kind.FUSE || kind == ConductorBlockEntity.Kind.RELAY || kind == ConductorBlockEntity.Kind.LEAKAGE || kind == ConductorBlockEntity.Kind.CONTACTOR;
    }

    /** 熔断器、继电器顶上有一对报动作的触点；接触器别的面还听命令。 */
    @Override
    public boolean port(BlockState state, Direction side) {
        return contacts() && (side == Direction.UP || kind == ConductorBlockEntity.Kind.CONTACTOR);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof ConductorBlockEntity conductor) conductor.shock(entity);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return kind == ApplianceBlockEntity.Kind.TELEGRAPH || kind == ConductorBlockEntity.Kind.RELAY || kind == ConductorBlockEntity.Kind.LEAKAGE;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        // The key is read from below, so nothing is sent down: the telegraph must not hear itself.
        return direction != Direction.UP && level.getBlockEntity(pos) instanceof Handler handler ? handler.signal() : 0;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Handler handler ? handler.analogSignal() : 0;
    }

    /** 方块实体接交互的一面：ElectricBlockEntity 和电炉都实现它。 */
    public interface Handler {
        boolean wants(ItemStack held);

        void use(Player player, InteractionHand hand, ItemStack held);

        void useEmpty(Player player);

        default void neighbourChanged() {
        }

        default int signal() {
            return 0;
        }

        default int analogSignal() {
            return 0;
        }

        default void dropContents() {
        }
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
