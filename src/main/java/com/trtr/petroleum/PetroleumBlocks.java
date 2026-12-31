package com.trtr.petroleum;

import java.util.function.BiFunction;

import com.trtr.block.FacingShapes;
import com.trtr.block.OpenModel;
import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 石油模块的方块类。行为在方块实体里，这里只有外形、属性和交互的转发。 */
public final class PetroleumBlocks {

    /** 井的相：钻进中、自喷、衰竭、装了磕头机、井喷、井喷着火。外观用，规则在方块实体。 */
    public enum WellPhase implements StringRepresentable {
        DRILLING, FLOWING, DEAD, JACKED, BLOWING, BURNING;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 钻塔（兼井口）。着火的井是一根火柱。 */
    public static final class DerrickBlock extends MachineBlock {
        public static final EnumProperty<WellPhase> WELL = EnumProperty.create("well", WellPhase.class);

        public DerrickBlock(Properties properties, VoxelShape shape,
                BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
            super(properties, shape, factory);
            registerDefaultState(defaultBlockState().setValue(WELL, WellPhase.DRILLING));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(WELL);
        }

        @Override
        protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
            if (state.getValue(WELL) == WellPhase.BURNING) {
                entity.igniteForSeconds(4);
                entity.hurt(level.damageSources().inFire(), 3.0F);
            }
        }
    }

    /** 不带动力的工艺设备：分离器、裂化釜、加氢精制器、燃油喷嘴、塔段。每秒一步，按位置错开。 */
    public interface Device {
        default boolean wants(ItemStack held) {
            return false;
        }

        default void use(Player player, InteractionHand hand, ItemStack held) {}

        default void useEmpty(Player player) {}

        void stepSecond();

        default void dropContents() {}
    }

    public static class DeviceBlock extends Block implements EntityBlock {
        private final BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory;
        private final FacingShapes shapes;

        public DeviceBlock(Properties properties, VoxelShape shape,
                BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
            super(properties);
            this.factory = factory;
            this.shapes = FacingShapes.of(shape);
            registerDefaultState(defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(MachineBlock.FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(MachineBlock.FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shapes.get(state.getValue(MachineBlock.FACING));
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return factory.apply(pos, state);
        }

        @Override
        public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
            if (level.isClientSide()) return null;
            return (tickLevel, pos, tickState, entity) -> {
                if (entity instanceof Device device && Math.floorMod(tickLevel.getGameTime() + pos.hashCode(), 20) == 0) {
                    com.trtr.integration.ReactionWatch.step(entity, device::stepSecond);
                }
            };
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof Device device) || !device.wants(stack)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                device.use(player, hand, stack);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!player.getMainHandItem().isEmpty()) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            if (level.getBlockEntity(pos) instanceof Device device) {
                device.useEmpty(player);
            }
            return InteractionResult.CONSUME;
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof Device device) {
                device.dropContents();
            }
            super.onRemove(state, level, pos, newState, moved);
        }

        @Override
        protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return OpenModel.SHADE;
        }
    }

    /**
     * 气苗：从裂缝里渗天然气的地面，油气藏的地表标志之一（最古老的"长明火"，吕西亚的喀迈拉火）。
     * 打火石点着就一直烧；不点着时偶尔放出一点甲烷，在洞里积得起来。
     */
    public static final class GasSeepBlock extends Block {
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty LIT = BlockStateProperties.LIT;
        /** 没点着时每次随机刻放出的甲烷，mol。 */
        public static final double SEEP_MOL = 0.5;

        public GasSeepBlock(Properties properties) {
            super(properties);
            registerDefaultState(defaultBlockState().setValue(LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        @Override
        protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            if (!state.getValue(LIT) && (stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE) || stack.is(Items.TORCH))) {
                if (!level.isClientSide()) {
                    level.setBlockAndUpdate(pos, state.setValue(LIT, true));
                    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.FLINTANDSTEEL_USE,
                            net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                    if (stack.is(Items.FLINT_AND_STEEL)) stack.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND
                            ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
            if (!state.getValue(LIT)) {
                com.trtr.fluid.Atmosphere.release(level, pos, com.trtr.chem.PetroleumSubstances.METHANE, SEEP_MOL);
            }
        }

        @Override
        protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
            if (state.getValue(LIT)) {
                entity.hurt(level.damageSources().inFire(), 1.0F);
            }
        }
    }

    private PetroleumBlocks() {}
}
