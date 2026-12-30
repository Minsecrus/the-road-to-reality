package com.trtr.mineworks;

import com.trtr.component.Compositions;
import com.trtr.life.LifeBlocks;
import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 井巷后期装备里不接机械动力的方块。外形与 scripts/generate_x_mineworks_data.py 里的模型一致。 */
public final class MineGearBlocks {
    /**
     * 电石灯（docs/019 照明：亮度 14）。拿含电石的料（电弧炉出的电石渣）右键添进去，灯里的水滴上去放出乙炔，
     * 每 mol 电石烧 15 分钟，一次最多添一小时的量。明火：耗氧，会引爆瓦斯。
     */
    public static final class CarbideLampBlock extends LifeBlocks.SmallBlock {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        public static final int MAX_BURN_TICKS = 72000;

        public CarbideLampBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(5, 0, 5, 11, 7, 11), Block.box(6, 7, 6, 10, 12, 10)));
            registerDefaultState(stateDefinition.any().setValue(LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        /** 这件料里的电石，mol。 */
        public static double carbide(ItemStack stack) {
            return stack.isEmpty() ? 0 : Compositions.of(stack).amountOf(MineGearChemistry.CALCIUM_CARBIDE);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            double carbide = carbide(stack);
            if (state.getValue(LIT) || carbide < 0.05) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if (level instanceof ServerLevel server) {
                if (!MineAtmosphere.canBurn(server, pos)) {
                    player.displayClientMessage(Component.translatable("message.trtr.no_air_to_burn"), true);
                    return ItemInteractionResult.CONSUME;
                }
                stack.consume(1, player);
                level.setBlock(pos, state.setValue(LIT, true), 3);
                level.scheduleTick(pos, this, (int) Math.min(MAX_BURN_TICKS, carbide * MineGearChemistry.BURN_TICKS_PER_MOL));
                level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.4F, 1.6F);
                com.trtr.integration.ReactionWatch.near(server, pos,
                        MineGearChemistry.ACETYLENE_GENERATION, MineGearChemistry.ACETYLENE_COMBUSTION);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, false), 3);
        }
    }

    /** 储气罐：存压缩空气 200 mol。空压机贴着它打气，风钻在 16 格内从它取气，弗拉施井贴着它取气。 */
    public static final class AirReceiverBlock extends Block implements EntityBlock {
        private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);

        public AirReceiverBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new MineGearEntities.AirReceiverBlockEntity(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof MineGearEntities.AirReceiverBlockEntity receiver) {
                player.displayClientMessage(Component.translatable("message.trtr.air_receiver",
                        String.format(java.util.Locale.ROOT, "%.0f", receiver.air()),
                        String.format(java.util.Locale.ROOT, "%.0f", com.trtr.process.MineWater.AIR_RECEIVER_MOL)), true);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override
        protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
            return com.trtr.block.OpenModel.SHADE;
        }
    }

    /**
     * 斜井绞车（docs/019 提升：斜井 = 矿车 + 绞车）。放在斜坡顶上，FACING 朝着坡下；转着的时候把坡下轨道上
     * 最近的一辆矿车拉上来。有红石信号时松闸，车自己溜下去。
     */
    public static final class InclineWinderBlock extends MachineBlock {
        public InclineWinderBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(0, 0, 1, 2, 14, 15), Block.box(14, 0, 1, 16, 14, 15), Block.box(2, 3, 3, 14, 13, 13)),
                    MineGearEntities.InclineWinderBlockEntity::new);
        }
    }

    private MineGearBlocks() {}
}
