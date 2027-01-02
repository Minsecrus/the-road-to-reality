package com.trtr.block;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRItems;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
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
 * 坩埚炉（docs/012）。侧面是炉膛：加燃料、点火、看炉况。顶面是炉口：开合盖、装料、扒渣、浇铸。
 * 同一块木炭，从侧面进去是燃料，从顶面进去是还原剂。空手点侧面打开界面（{@link com.trtr.scene.CrucibleMenu}）。
 * 炉体多热、炉膛里有没有炭在方块状态里；揭开盖看见的炉料由 {@code client.FurnaceContents} 照成分画
 * （见 {@link com.trtr.process.ChargeLook}）。
 */
public class CrucibleFurnaceBlock extends Block implements EntityBlock, Looks.Source {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    /** 砖身高 14 像素，上面是盖或坩埚口。口里不挖空：对着口点到的都算顶面。 */
    private static final double BODY = 14 / 16.0;
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 14, 16), Block.box(2, 14, 2, 14, 15, 14));

    public CrucibleFurnaceBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false).setValue(OPEN, false)
                .setValue(Looks.HEAT, 0).setValue(Looks.FUEL, Looks.Fuel.NONE));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT, OPEN, Looks.HEAT, Looks.FUEL);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return !(entity instanceof CrucibleFurnaceBlockEntity furnace) ? state
                : state.setValue(Looks.HEAT, com.trtr.process.SensoryCues.heatStep(furnace.temperature()))
                        .setValue(Looks.FUEL, Looks.Fuel.in(furnace.furnace()));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        return state.rotate(mirror.getRotation(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 点的是炉口还是炉膛：顶面，以及高出砖身的盖沿、坩埚沿的侧面，都算炉口。 */
    private static boolean onTop(BlockPos pos, BlockHitResult hit) {
        return hit.getDirection() == Direction.UP || hit.getLocation().y - pos.getY() > BODY + 1e-4;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrucibleFurnaceBlockEntity(pos, state);
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != TRTRBlockEntities.CRUCIBLE_FURNACE.get() ? null
                : (BlockEntityTicker<T>) (BlockEntityTicker<CrucibleFurnaceBlockEntity>) com.trtr.multiblock.FurnaceBlockEntity::serverTick;
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("message.trtr." + key), true);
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
        if (!(level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean top = onTop(pos, hit);
        boolean open = state.getValue(OPEN);
        com.trtr.process.FurnaceFuel fuel = SmallFurnaceBlockEntity.smallFuelOf(stack);
        TRTRItems.CastShape mold = TRTRItems.CastShape.ofMold(stack);
        boolean torch = FirewoodStackBlock.isTorch(stack);
        boolean shovel = stack.getItem() instanceof ShovelItem;
        boolean chargeable = CrucibleFurnaceBlockEntity.chargeable(stack);
        // 用火钳夹走热坩埚，或者把钳上的坩埚坐进炉里（docs/056 第三步）。
        if (top && open && com.trtr.forge.TongsItem.isTongs(stack)) {
            ItemStack gripped = com.trtr.forge.TongsItem.held(stack);
            if (gripped.isEmpty() && furnace.hasCrucible() && !furnace.cracked()) {
                if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
                ItemStack lifted = furnace.liftCrucible();
                if (!com.trtr.forge.TongsItem.grab(stack, player, hand, lifted, level.getGameTime())) {
                    furnace.seatCrucible(lifted);
                } else {
                    level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.1F);
                }
                player.displayClientMessage(furnace.status(), true);
                return ItemInteractionResult.CONSUME;
            }
            if (gripped.is(TRTRItems.CRUCIBLE.get())) {
                if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
                if (!furnace.hasCrucible()) {
                    furnace.seatCrucible(gripped);
                    com.trtr.forge.TongsItem.setHeld(stack, ItemStack.EMPTY);
                } else if (furnace.cracked()) {
                    ItemStack rest = furnace.replaceCrucible(gripped);
                    com.trtr.forge.TongsItem.setHeld(stack, ItemStack.EMPTY);
                    if (!rest.isEmpty()) KnappingMenu.give(player, rest);
                    KnappingMenu.give(player, com.trtr.handwork.Sherds.crucible());
                } else {
                    ItemStack prev = furnace.liftCrucible();
                    furnace.seatCrucible(gripped);
                    if (!com.trtr.forge.TongsItem.grab(stack, player, hand, prev, level.getGameTime())) {
                        KnappingMenu.give(player, prev);
                    }
                }
                level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
                player.displayClientMessage(furnace.status(), true);
                return ItemInteractionResult.CONSUME;
            }
        }
        if (stack.is(TRTRItems.CRUCIBLE.get()) && (furnace.cracked() || (top && open))) {
            if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
            if (!furnace.hasCrucible()) {
                furnace.seatCrucible(stack.copyWithCount(1));
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
                player.displayClientMessage(furnace.status(), true);
                return ItemInteractionResult.CONSUME;
            }
            if (furnace.cracked()) {
                ItemStack rest = furnace.replaceCrucible(stack.copyWithCount(1));
                if (!rest.isEmpty()) KnappingMenu.give(player, rest);
                KnappingMenu.give(player, com.trtr.handwork.Sherds.crucible());
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
                player.displayClientMessage(furnace.status(), true);
                return ItemInteractionResult.CONSUME;
            }
            if (com.trtr.forge.Workpieces.tooHotToTouch(furnace.temperature())
                    && !com.trtr.life.Protection.canHandle(player, furnace.temperature()) && !player.hasInfiniteMaterials()) {
                player.displayClientMessage(Component.translatable("message.trtr.forge.too_hot"), true);
                return ItemInteractionResult.CONSUME;
            }
            ItemStack lifted = furnace.liftCrucible();
            furnace.seatCrucible(stack.copyWithCount(1));
            stack.consume(1, player);
            KnappingMenu.give(player, lifted);
            level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
            player.displayClientMessage(furnace.status(), true);
            return ItemInteractionResult.CONSUME;
        }
        if (fuel == null && mold == null && !torch && !shovel && !chargeable) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!furnace.hasCrucible() && (mold != null || shovel || (chargeable && top))) {
            say(player, "no_crucible");
            return ItemInteractionResult.CONSUME;
        }
        if (furnace.cracked() && (mold != null || shovel || (chargeable && top))) {
            say(player, "crucible_cracked");
            return ItemInteractionResult.CONSUME;
        }
        if (torch) {
            if (furnace.ignite()) {
                level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            } else if (!furnace.isLit()) {
                say(player, "needs_fuel");
                return ItemInteractionResult.CONSUME;
            }
        } else if (mold != null) {
            if (!open) {
                say(player, "lid_closed");
                return ItemInteractionResult.CONSUME;
            }
            if (!furnace.crucible().molten(furnace.temperature())) {
                say(player, "not_molten");
                return ItemInteractionResult.CONSUME;
            }
            if (!furnace.canCast(mold)) {
                say(player, "not_enough_metal");
                return ItemInteractionResult.CONSUME;
            }
            ItemStack cast = furnace.cast(mold);
            com.trtr.handwork.Sherds.wearMold(stack, player, hand);
            KnappingMenu.give(player, cast);
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.7F, 1.2F);
            com.trtr.life.Protection.hotWork(player);
        } else if (shovel) {
            if (!top) {
                say(player, "skim_from_top");
                return ItemInteractionResult.CONSUME;
            }
            if (!open) {
                say(player, "lid_closed");
                return ItemInteractionResult.CONSUME;
            }
            ItemStack slag = furnace.skim();
            if (slag.isEmpty()) {
                say(player, "nothing_to_skim");
                return ItemInteractionResult.CONSUME;
            }
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            KnappingMenu.give(player, slag);
            level.playSound(null, pos, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.7F, 0.8F);
        } else if (fuel != null && !top) {
            if (!furnace.addFuel(fuel)) {
                say(player, "fuel_full");
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        } else if (chargeable && top) {
            if (!open) {
                say(player, "lid_closed");
                return ItemInteractionResult.CONSUME;
            }
            ItemStack one = stack.copyWithCount(1);
            if (!furnace.chargeFrom(player, stack)) {
                int charcoal = furnace.charcoalWantedFor(one);
                if (charcoal > 0) {
                    player.displayClientMessage(Component.translatable("message.trtr.crucible_needs_charcoal", charcoal), true);
                } else {
                    say(player, "crucible_full");
                }
                return ItemInteractionResult.CONSUME;
            }
            level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.6F, 1.1F);
        } else {
            // Firewood on the mouth, or ore against the firebox: tell the player which side takes it.
            say(player, top ? "fuel_goes_in_side" : "charge_goes_on_top");
            return ItemInteractionResult.CONSUME;
        }
        player.displayClientMessage(furnace.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace) {
            if (onTop(pos, hit)) {
                if (player.isShiftKeyDown() && state.getValue(OPEN) && furnace.hasCrucible() && !furnace.cracked()) {
                    if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
                    if (com.trtr.forge.Workpieces.tooHotToTouch(furnace.temperature())
                            && !com.trtr.life.Protection.canHandle(player, furnace.temperature()) && !player.hasInfiniteMaterials()) {
                        player.displayClientMessage(Component.translatable("message.trtr.forge.too_hot"), true);
                        return InteractionResult.CONSUME;
                    }
                    KnappingMenu.give(player, furnace.liftCrucible());
                    level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.1F);
                } else {
                    level.setBlock(pos, state.cycle(OPEN), 3);
                    level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.7F, state.getValue(OPEN) ? 0.8F : 1.1F);
                }
            } else if (player.isShiftKeyDown()) {
                if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
                if (state.getValue(LIT)) {
                    say(player, "cannot_turn_lit");
                    return InteractionResult.CONSUME;
                }
                level.setBlock(pos, state.setValue(FACING, state.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
                level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
                return InteractionResult.CONSUME;
            } else {
                com.trtr.scene.CrucibleMenu.open(player, pos); // 空手点侧面：凑近了看，装料、鼓风、浇铸、掏灰都在里面
                return InteractionResult.CONSUME;
            }
            player.displayClientMessage(furnace.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    /** 炉里没坐坩埚时拆掉，只掉三块砖，免得凭空多出一只坩埚。 */
    @Override
    protected java.util.List<ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder builder) {
        if (builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY)
                instanceof CrucibleFurnaceBlockEntity furnace && !furnace.hasCrucible()) {
            return java.util.List.of(new ItemStack(net.minecraft.world.item.Items.BRICK, 3));
        }
        return super.getDrops(state, builder);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace) {
            furnace.dropContents();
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
        level.addParticle(ParticleTypes.FLAME, x, pos.getY() + 0.2 + random.nextDouble() * 0.2, z, 0, 0, 0);
        if (state.getValue(OPEN)) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 0, 0.04, 0);
        }
        if (random.nextInt(8) == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.FURNACE_FIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.8F, 1.0F, false);
        }
    }
}
