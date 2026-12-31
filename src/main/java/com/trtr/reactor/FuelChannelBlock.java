package com.trtr.reactor;

import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** 燃料孔道：打了一排横孔的石墨。从一头的孔口推进新棒，最里头的旧棒就从另一头掉出去。 */
public class FuelChannelBlock extends Block implements EntityBlock, Looks.Source {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

    public FuelChannelBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(AXIS, Direction.Axis.Z).setValue(Looks.FILL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, Looks.FILL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof FuelChannelBlockEntity channel ? state.setValue(Looks.FILL, Looks.fill(channel.slugs().size(), com.trtr.process.PileRules.SLUGS_PER_CHANNEL)) : state;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FuelChannelBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!Fuel.isSlug(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server) {
            if (hit.getDirection().getAxis() != state.getValue(AXIS)) {
                player.displayClientMessage(Component.translatable("message.trtr.fuel_channel.mouth"), true);
            } else {
                push(server, pos, hit.getDirection().getOpposite(), stack.copyWithCount(1));
                stack.consume(1, player);
                level.playSound(null, pos, net.minecraft.sounds.SoundEvents.GRINDSTONE_USE, net.minecraft.sounds.SoundSource.BLOCKS, 0.4F, 1.6F);
                player.displayClientMessage(row(server, pos, hit.getDirection().getOpposite()), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            Direction way = hit.getDirection().getAxis() == state.getValue(AXIS) ? hit.getDirection().getOpposite()
                    : Direction.get(Direction.AxisDirection.POSITIVE, state.getValue(AXIS));
            player.displayClientMessage(row(server, pos, way), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 这一排装了几根，平均烧了多少。 */
    private static Component row(ServerLevel level, BlockPos pos, Direction way) {
        int slugs = 0, room = 0;
        double burned = 0;
        for (BlockPos at = pos; channel(level, at, way) != null; at = at.relative(way)) {
            for (FuelChannelBlockEntity.Slug slug : channel(level, at, way).slugs()) {
                slugs++;
                burned += slug.burned;
            }
            room += com.trtr.process.PileRules.SLUGS_PER_CHANNEL;
        }
        return Component.translatable("message.trtr.fuel_channel", slugs, room, Math.round(slugs == 0 ? 0 : 100 * burned / slugs / com.trtr.process.PileRules.SLUG_LIFE));
    }

    static FuelChannelBlockEntity channel(ServerLevel level, BlockPos pos, Direction way) {
        return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FuelChannelBlockEntity channel
                && channel.getBlockState().getValue(AXIS) == way.getAxis() ? channel : null;
    }

    /** 从 mouth 朝 way 推进一根：满了的一格把最老的那根顶进下一格，最后一格顶出来的掉到堆外——落进水池里的架子，或者掉在地上。 */
    public static void push(ServerLevel level, BlockPos mouth, Direction way, ItemStack slug) {
        FuelChannelBlockEntity.Slug moving = FuelChannelBlockEntity.Slug.of(slug, level.random);
        BlockPos at = mouth;
        while (channel(level, at, way) != null) {
            moving = channel(level, at, way).take(moving);
            if (moving == null) return;
            at = at.relative(way);
        }
        discharge(level, at, moving.stack(level.getGameTime()));
    }

    private static void discharge(ServerLevel level, BlockPos out, ItemStack slug) {
        FuelRackBlockEntity rack = rackBelow(level, out);
        if (rack == null || !rack.add(slug)) Block.popResource(level, out, slug);
    }

    /** 堆外 out 那一格往下六格以内接着的燃料架，还装得下的。 */
    static FuelRackBlockEntity rackBelow(ServerLevel level, BlockPos out) {
        for (int depth = 0; depth <= 6; depth++) {
            BlockPos at = out.below(depth);
            if (!level.isLoaded(at)) return null;
            if (level.getBlockEntity(at) instanceof FuelRackBlockEntity rack && !rack.cask() && rack.slugs().size() < rack.capacity()) return rack;
            if (!level.getBlockState(at).getCollisionShape(level, at).isEmpty() && !(level.getBlockEntity(at) instanceof FuelRackBlockEntity)) return null;
        }
        return null;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FuelChannelBlockEntity channel) channel.spill();
        super.onRemove(state, level, pos, newState, moved);
    }
}
