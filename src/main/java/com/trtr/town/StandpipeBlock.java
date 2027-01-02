package com.trtr.town;

import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.Shapes;

/** 公用水龙头（{@link StandpipeBlockEntity}）：空桶右键接满一桶；空手看还有多少水、干不干净。 */
public class StandpipeBlock extends FacingBlock implements EntityBlock {
    public static final BooleanProperty WET = BooleanProperty.create("wet");

    public StandpipeBlock(Properties properties) {
        super(properties, Shapes.or(box(1, 0, 1, 15, 2, 15), box(5, 2, 6, 11, 16, 12), box(6.5, 9, 1, 9.5, 12, 6)));
        registerDefaultState(defaultBlockState().setValue(WET, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WET);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StandpipeBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.BUCKET) || !(level.getBlockEntity(pos) instanceof StandpipeBlockEntity tap)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        if (!tap.clean() || tap.volume() < StandpipeBlockEntity.CAPACITY_MB - 1) {
            tell(player, tap);
            return ItemInteractionResult.CONSUME;
        }
        tap.take(StandpipeBlockEntity.CAPACITY_MB);
        stack.consume(1, player);
        com.trtr.haulage.Carried.give(player, new ItemStack(Items.WATER_BUCKET));
        level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 1, 1);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof StandpipeBlockEntity tap) tell(player, tap);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static void tell(Player player, StandpipeBlockEntity tap) {
        player.displayClientMessage(Component.translatable(tap.volume() < 1 ? "message.trtr.standpipe.dry" : tap.clean() ? "message.trtr.standpipe.good" : "message.trtr.standpipe.foul",
                Math.round(tap.volume())), true);
    }
}
