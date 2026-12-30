package com.trtr.rockbreak;

import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 带炮眼的岩石（docs/019 一、爆破）：装黑火药 1～4 份，塞炮泥（黏土），插引线（每根烧一秒），点火。
 * 没塞炮泥的药等于摊在表面，只有五分之一的效果。原来的岩石记在方块实体里。
 */
public class DrillHoleBlock extends Block implements EntityBlock {
    public static final BooleanProperty TAMPED = BooleanProperty.create("tamped");
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** 炮眼开在哪一面。 */
    public static final DirectionProperty FACING = BlockStateProperties.FACING;

    public DrillHoleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TAMPED, false).setValue(LIT, false).setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TAMPED, LIT, FACING);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DrillHoleBlockEntity(pos, state);
    }

    public static boolean isIgniter(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        boolean powder = stack.is(RockBreakModule.BLACK_POWDER.get());
        boolean clay = stack.is(Items.CLAY_BALL);
        boolean fuse = stack.is(RockBreakModule.FUSE.get());
        boolean igniter = isIgniter(stack);
        boolean drill = RockBreakModule.isDrill(stack);
        boolean wedge = stack.is(RockBreakModule.IRON_WEDGES);
        if (wedge) {
            if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole) {
                if (hole.charge() > 0) {
                    player.displayClientMessage(Component.translatable("message.trtr.drill_hole_full"), true);
                } else {
                    RockBreak.splitRow(server, pos);
                    if (stack.isDamageableItem()) stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
                    level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5F, 1.5F);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (!powder && !clay && !fuse && !igniter && !drill) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (!(level instanceof ServerLevel server) || !(level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole)) {
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        if (state.getValue(LIT)) {
            return ItemInteractionResult.CONSUME;
        }
        if (hole.dudIsLive(server) && (igniter || drill || powder || fuse)) {
            // Poking at a fresh misfire sets it off.
            hole.explode(server);
            return ItemInteractionResult.CONSUME;
        }
        if (powder) {
            if (!hole.addCharge()) {
                player.displayClientMessage(Component.translatable(hole.tamped()
                        ? "message.trtr.drill_hole_tamped" : "message.trtr.drill_hole_full"), true);
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.7F, 1.2F);
        } else if (clay) {
            if (!hole.tamp()) {
                player.displayClientMessage(Component.translatable("message.trtr.drill_hole_empty"), true);
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.MUD_PLACE, SoundSource.BLOCKS, 0.7F, 1.0F);
        } else if (fuse) {
            if (!hole.addFuse()) {
                player.displayClientMessage(Component.translatable(hole.charge() == 0
                        ? "message.trtr.drill_hole_empty" : "message.trtr.drill_hole_full"), true);
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.7F, 1.4F);
        } else if (igniter) {
            if (!hole.light(server)) {
                player.displayClientMessage(Component.translatable("message.trtr.drill_hole_no_fuse"), true);
                return ItemInteractionResult.CONSUME;
            }
            if (stack.isDamageableItem()) stack.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
            level.playSound(null, pos, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.2F);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.drill_hole_state", hole.charge(), hole.fuse()), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(LIT) && level.getBlockEntity(pos) instanceof DrillHoleBlockEntity hole) {
            hole.detonate(level, random.nextDouble());
        }
    }

    /** 挖掉炮眼岩石：按原来的岩石掉落，没炸的药退回来。 */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof DrillHoleBlockEntity hole) {
            List<ItemStack> drops = new java.util.ArrayList<>(hole.original().getDrops(params));
            if (hole.charge() > 0) drops.add(new ItemStack(RockBreakModule.BLACK_POWDER.get(), hole.charge()));
            return drops;
        }
        return List.of();
    }
}
