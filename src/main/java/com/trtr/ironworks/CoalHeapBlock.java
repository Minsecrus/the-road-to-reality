package com.trtr.ironworks;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.knowledge.Milestones;
import com.trtr.process.Coking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 堆焦（docs/014 焦炭）：五块烟煤码成一堆，上面和四周用土盖严，火把点着闷烧三分钟，得三块焦炭。
 * 没盖严的煤堆烧光什么也不剩。副产全丢，煤里跑掉的硫成了 SO2。
 */
public class CoalHeapBlock extends Block {
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    public CoalHeapBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LIT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Outlines.HEAP;
    }

    /** 上面和四周都是完整的、烧不着的方块才算盖严。 */
    public static boolean covered(Level level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            BlockPos next = pos.relative(side);
            BlockState state = level.getBlockState(next);
            if (state.getBlock() instanceof CoalHeapBlock || state.is(IronworksModule.COKED_HEAP.get())) continue;
            if (!state.isCollisionShapeFullBlock(level, next) || state.isFlammable(level, next, side.getOpposite())) {
                return false;
            }
        }
        return true;
    }

    /** 点火；返回是否点着。 */
    public static boolean ignite(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CoalHeapBlock) || state.getValue(LIT)) {
            return false;
        }
        level.setBlock(pos, state.setValue(LIT, true), 3);
        level.scheduleTick(pos, state.getBlock(), Coking.HEAP_SECONDS * 20);
        return true;
    }

    /** 闷烧结束：盖严的成焦，没盖严的烧光。 */
    public static void finish(ServerLevel level, BlockPos pos) {
        if (!(level.getBlockState(pos).getBlock() instanceof CoalHeapBlock)) {
            return;
        }
        boolean covered = covered(level, pos);
        Coking.Batch batch = Coking.batch(Coking.HEAP_COAL, Coking.Method.HEAP);
        level.setBlock(pos, covered ? IronworksModule.COKED_HEAP.get().defaultBlockState() : Blocks.AIR.defaultBlockState(), 3);
        Atmosphere.release(level, pos.above(2), TRTRSubstances.SULFUR_DIOXIDE, batch.sulfurToAirMol());
        if (covered) {
            Milestones.awardNear(level, pos, 16, "steam/coke");
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT)) {
            finish(level, pos);
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!FirewoodStackBlock.isTorch(stack) || state.getValue(LIT)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide() && ignite(level, pos)) {
            level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.LARGE_SMOKE, pos.getX() + random.nextDouble(), pos.getY() + 1.1,
                    pos.getZ() + random.nextDouble(), 0, 0.03, 0);
        }
    }
}
