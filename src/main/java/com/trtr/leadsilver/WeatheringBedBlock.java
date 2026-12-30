package com.trtr.leadsilver;

import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 风化床（docs/013 M3 支线：绿矾油、胆水炼铜）：露天的木框，堆上黄铁矿或黄铜矿，日晒雨淋慢慢长出矾来。
 * 右键堆矿；空手收矾；蹲下空手把矿渣清走。只在看得见天的地方风化，下雨快三倍。
 */
public class WeatheringBedBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 7, 16), Block.box(3, 7, 3, 13, 9, 13));

    public WeatheringBedBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.Looks.FILL, 0));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WeatheringBedBlockEntity(pos, state);
    }

    /** 露天：正上方直到天空没有挡雨的方块。 */
    public static boolean exposed(Level level, BlockPos pos) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ())
                <= pos.getY() + 1;
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof WeatheringBedBlockEntity bed && exposed(level, pos)) {
            bed.weather(level.isRainingAt(pos.above()));
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !WeatheringBedBlockEntity.accepts(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof WeatheringBedBlockEntity bed) {
            if (bed.pile(stack)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.6F, 0.9F);
            }
            player.displayClientMessage(bed.status(), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof WeatheringBedBlockEntity bed) {
            (player.isShiftKeyDown() ? bed.clear() : bed.gather()).forEach(stack -> KnappingMenu.give(player, stack));
            player.displayClientMessage(bed.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof WeatheringBedBlockEntity bed) {
            bed.gather().forEach(stack -> Block.popResource(level, pos, stack));
            bed.clear().forEach(stack -> Block.popResource(level, pos, stack));
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(com.trtr.block.Looks.FILL);
    }

    /** 外观（docs/033）。 */
    @Override
    public net.minecraft.world.level.block.state.BlockState look(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BlockEntity entity) {
        return entity instanceof WeatheringBedBlockEntity bed ? state.setValue(com.trtr.block.Looks.FILL,
                com.trtr.block.Looks.fill(bed.pieces(), com.trtr.process.Weathering.CAPACITY_ITEMS)) : state;
    }
}
