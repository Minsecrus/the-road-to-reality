package com.trtr.forge;

import com.trtr.block.FacingShapes;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.crafting.KnappingMenu;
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
 * 锻炉（docs/013）。木炭右键加燃料，火把点火；火钳右键放入或夹出工件（夹最热的一件）；
 * 凉的工件可以空手放、空手取；空手右键看火色和工件颜色。风箱出风口对着它鼓风。
 */
public class ForgeHearthBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    private static final FacingShapes SHAPE =
            FacingShapes.of(Shapes.or(Block.box(0, 0, 0, 16, 12, 16), Block.box(0, 12, 13, 16, 16, 16)));

    public ForgeHearthBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, com.trtr.block.FireGlow.GLOW);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ForgeHearthBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != ForgeModule.FORGE_HEARTH_ENTITY.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<ForgeHearthBlockEntity>) com.trtr.multiblock.FurnaceBlockEntity::serverTick;
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.trtr.forge." + key), true);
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
        if (!(level.getBlockEntity(pos) instanceof ForgeHearthBlockEntity hearth)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        com.trtr.process.FurnaceFuel fuel = SmallFurnaceBlockEntity.smallFuelOf(stack);
        boolean torch = FirewoodStackBlock.isTorch(stack);
        boolean tongs = TongsItem.isTongs(stack);
        boolean piece = Workpieces.isPiece(stack);
        ItemStack foreign = fuel == null && !torch && !tongs && !piece ? Workpieces.stockFrom(stack) : ItemStack.EMPTY;
        if (fuel == null && !torch && !tongs && !piece && foreign.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        long now = level.getGameTime();
        if (torch) {
            if (hearth.ignite()) {
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            } else if (!hearth.isLit()) {
                say(player, "needs_charcoal");
                return ItemInteractionResult.CONSUME;
            }
        } else if (fuel != null) {
            if (fuel != com.trtr.process.FurnaceFuel.CHARCOAL) {
                say(player, "needs_charcoal");
                return ItemInteractionResult.CONSUME;
            }
            if (!hearth.addFuel(fuel)) {
                say(player, "fuel_full");
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        } else if (tongs) {
            ItemStack held = TongsItem.held(stack);
            if (!held.isEmpty()) {
                if (!hearth.insert(held)) {
                    say(player, "hearth_full");
                    return ItemInteractionResult.CONSUME;
                }
                TongsItem.setHeld(stack, ItemStack.EMPTY);
            } else {
                int slot = hearth.hottestSlot();
                if (slot < 0) {
                    say(player, "hearth_empty");
                    return ItemInteractionResult.CONSUME;
                }
                if (TongsItem.grab(stack, player, hand, hearth.getPiece(slot), now)) {
                    hearth.take(slot);
                } else {
                    say(player, "tongs_burnt");
                    return ItemInteractionResult.CONSUME;
                }
            }
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 1.2F);
        } else if (!foreign.isEmpty()) {
            // 别的模块的钢锭（合金钢锭）：进炉就是一根条料，之后照常烧红、锻打。
            if (!hearth.insert(foreign)) {
                say(player, "hearth_full");
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 1.0F);
        } else {
            if (Workpieces.tooHotToTouch(Workpieces.temperature(stack, now))) {
                say(player, "too_hot");
                return ItemInteractionResult.CONSUME;
            }
            if (!hearth.insert(stack.copyWithCount(1))) {
                say(player, "hearth_full");
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 1.0F);
        }
        player.displayClientMessage(hearth.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof ForgeHearthBlockEntity hearth) {
            // An empty hand takes a piece only when everything in the hearth is cool enough to touch.
            int slot = hearth.hottestSlot();
            if (slot >= 0 && !Workpieces.tooHotToTouch(Workpieces.temperature(hearth.getPiece(slot), level.getGameTime()))) {
                ItemStack taken = hearth.take(slot);
                taken.remove(ForgeComponents.TEMPERATURE.get());
                KnappingMenu.give(player, taken);
            }
            player.displayClientMessage(hearth.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ForgeHearthBlockEntity hearth) {
            hearth.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(LIT)) {
            return;
        }
        double x = pos.getX() + 0.3 + random.nextDouble() * 0.4;
        double z = pos.getZ() + 0.3 + random.nextDouble() * 0.4;
        level.addParticle(ParticleTypes.FLAME, x, pos.getY() + 0.8, z, 0, 0.01, 0);
        level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 0.9, z, 0, 0.04, 0);
        if (random.nextInt(8) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.8F, 1.0F, false);
        }
    }
}
