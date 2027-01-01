package com.trtr.block;

import com.trtr.TRTRBlockEntities;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.SensoryCues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 陶窑（docs/012）：没有界面，全部是世界内交互。正面下边是添柴的炉膛，上边是看得见坯的窑口。
 * 窑体多热、炉膛里有没有柴和灰在方块状态里；装着什么坯由 {@code client.FurnaceContents} 照实物画（见 {@link KilnBlockEntity#shown()}）。
 */
public class KilnBlock extends Block implements EntityBlock, Looks.Source {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    /** 热砖硬掏出来，几块里裂一块。 */
    private static final int HOT_BRICK_CRACKS = 4;

    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 12, 16), Block.box(1, 12, 1, 15, 14, 15),
            Block.box(2, 14, 2, 14, 16, 14));

    public KilnBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false)
                .setValue(Looks.HEAT, 0).setValue(Looks.FUEL, Looks.Fuel.NONE).setValue(Looks.ASH, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, Looks.HEAT, Looks.FUEL, Looks.ASH);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return !(entity instanceof KilnBlockEntity kiln) ? state : state.setValue(Looks.HEAT, SensoryCues.heatStep(kiln.temperature()))
                .setValue(Looks.FUEL, Looks.Fuel.in(kiln.furnace())).setValue(Looks.ASH, kiln.ash() > 0);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new KilnBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != TRTRBlockEntities.KILN.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<KilnBlockEntity>) com.trtr.multiblock.FurnaceBlockEntity::serverTick;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (!(level.getBlockEntity(pos) instanceof KilnBlockEntity kiln)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        com.trtr.process.FurnaceFuel fuel = SmallFurnaceBlockEntity.smallFuelOf(stack);
        boolean torch = FirewoodStackBlock.isTorch(stack);
        if (fuel == null && !torch && !KilnRecipes.accepts(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (fuel != null) {
            if (kiln.addFuel(fuel)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
            } else {
                player.displayClientMessage(Component.translatable("message.trtr.fuel_full"), true);
                return ItemInteractionResult.CONSUME;
            }
        } else if (torch) {
            if (kiln.ignite()) {
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            } else if (!kiln.isLit()) {
                player.displayClientMessage(Component.translatable("message.trtr.needs_fuel"), true);
                return ItemInteractionResult.CONSUME;
            }
        } else if (kiln.insert(stack) == 0) {
            player.displayClientMessage(Component.translatable("message.trtr.kiln_full"), true);
            return ItemInteractionResult.CONSUME;
        }
        // 点火时窑里有砖坯：先说清楚热砖不能掏。
        player.displayClientMessage(torch && holdsBricks(kiln)
                ? Component.translatable("message.trtr.kiln_bricks_lit", kiln.status()) : kiln.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof KilnBlockEntity kiln) {
            // docs/017 抗热震：没掺砂的细泥砖急冷即裂。窑还通红先拦一下；潜行硬掏，四块里裂一块；凉透了再掏就没事。
            boolean hot = kiln.temperature() > KilnBlockEntity.FINE_CLAY_SHOCK_K;
            if (hot && !player.isShiftKeyDown() && brickNext(kiln)) {
                player.displayClientMessage(Component.translatable("message.trtr.bricks_still_hot"), true);
                return InteractionResult.CONSUME;
            }
            ItemStack taken = kiln.takeOut();
            if (taken.isEmpty()) {
                taken = kiln.takeAsh(); // 窑空了再掏灰
            }
            if (hot && taken.is(net.minecraft.world.item.Items.BRICK)) {
                int cracked = 0;
                for (int i = 0; i < taken.getCount(); i++) {
                    if (level.random.nextInt(HOT_BRICK_CRACKS) == 0) cracked++;
                }
                if (cracked > 0) {
                    taken.shrink(cracked);
                    level.playSound(null, pos, SoundEvents.DECORATED_POT_SHATTER, SoundSource.BLOCKS, 0.8F, 1.2F);
                    if (!taken.isEmpty()) KnappingMenu.give(player, taken);
                    KnappingMenu.give(player, com.trtr.handwork.Sherds.pottery(cracked));
                    player.displayClientMessage(Component.translatable("message.trtr.bricks_cracked", cracked), true);
                    return InteractionResult.CONSUME;
                }
            }
            if (!taken.isEmpty()) {
                KnappingMenu.give(player, taken);
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.0F);
            }
            player.displayClientMessage(kiln.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    /** 下一把掏出来的是不是砖（{@link KilnBlockEntity#takeOut()} 先取烧成的）。 */
    private static boolean brickNext(KilnBlockEntity kiln) {
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            if (KilnRecipes.finished(kiln.getItem(slot))) return kiln.getItem(slot).is(net.minecraft.world.item.Items.BRICK);
        }
        return false;
    }

    private static boolean holdsBricks(KilnBlockEntity kiln) {
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack stack = kiln.getItem(slot);
            if (stack.is(net.minecraft.world.item.Items.CLAY_BALL) || stack.is(net.minecraft.world.item.Items.BRICK)) return true;
        }
        return false;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof KilnBlockEntity kiln) {
            kiln.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        Direction facing = state.getValue(FACING);
        double x = pos.getX() + 0.5 + facing.getStepX() * 0.52 + (random.nextDouble() - 0.5) * 0.4 * Math.abs(facing.getStepZ());
        double z = pos.getZ() + 0.5 + facing.getStepZ() * 0.52 + (random.nextDouble() - 0.5) * 0.4 * Math.abs(facing.getStepX());
        level.addParticle(ParticleTypes.FLAME, x, pos.getY() + 0.25 + random.nextDouble() * 0.2, z, 0, 0, 0);
        level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 0, 0.03, 0);
        if (random.nextInt(8) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.8F, 1.0F, false);
        }
    }
}
