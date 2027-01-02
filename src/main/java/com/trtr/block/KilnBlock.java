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
 * 陶窑（docs/012）：空手打开界面；拿着燃料、火把、坯料右键，或者潜行空手取货，不用开界面。正面下边是添柴的炉膛，上边是看得见坯的窑口。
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
        // 残片垫窑（docs/055 第 54 条）：未点火时用陶片垫在窑板上，减缓坯裂。
        if (stack.is(com.trtr.civ.CivModule.POTSHERD.get()) && !state.getValue(LIT) && kiln.setters() < KilnBlockEntity.SLOTS) {
            if (!level.isClientSide() && kiln.addSetter()) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.6F, 1.1F);
                player.displayClientMessage(kiln.status(), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
        // 火钳夹放窑里的热坩埚（docs/056 第三步）。
        if (com.trtr.forge.TongsItem.isTongs(stack)) {
            ItemStack gripped = com.trtr.forge.TongsItem.held(stack);
            if (gripped.isEmpty()) {
                int potSlot = kiln.nextCrucible();
                if (potSlot >= 0) {
                    if (!level.isClientSide()) {
                        ItemStack taken = kiln.takeOut(potSlot, 1);
                        if (!com.trtr.forge.TongsItem.grab(stack, player, hand, taken, level.getGameTime())) {
                            kiln.insert(potSlot, taken, 1);
                        } else {
                            level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.1F);
                        }
                        player.displayClientMessage(kiln.status(), true);
                    }
                    return ItemInteractionResult.sidedSuccess(level.isClientSide());
                }
            } else if (com.trtr.item.CrucibleItem.isCharged(gripped)) {
                if (!level.isClientSide()) {
                    ItemStack copy = gripped.copy();
                    if (kiln.insert(copy) > 0) {
                        com.trtr.forge.TongsItem.setHeld(stack, ItemStack.EMPTY);
                        level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
                        player.displayClientMessage(kiln.status(), true);
                    } else {
                        player.displayClientMessage(Component.translatable("message.trtr.kiln_full"), true);
                    }
                }
                return ItemInteractionResult.sidedSuccess(level.isClientSide());
            }
        }
        if (stack.is(com.trtr.TRTRItems.TEMPERED_CLAY.get()) && kiln.furnace().liningWear() > 0) {
            if (!level.isClientSide()) {
                boolean mended = kiln.patch();
                if (mended) {
                    stack.consume(1, player);
                    level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.7F, 0.8F);
                }
                player.displayClientMessage(mended ? kiln.status() : Component.translatable("message.trtr.kiln_too_hot_to_patch"), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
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

    /** 空手打开界面（{@link com.trtr.scene.KilnMenu}）；潜行空手还是直接取一格，窑空了掏灰。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof KilnBlockEntity kiln)) {
            return InteractionResult.CONSUME;
        }
        if (!player.isShiftKeyDown()) {
            player.openMenu(com.trtr.scene.KilnMenu.of(kiln));
            return InteractionResult.CONSUME;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return InteractionResult.FAIL;
        }
        // 原地纠错（docs/055 第 35 条）：未点火时潜行空手点窑侧或窑背，改接窑口朝向，窑里装的料和柴留在原处。
        if (hit.getDirection().getAxis().isHorizontal() && hit.getDirection() != state.getValue(FACING)) {
            if (state.getValue(LIT)) {
                player.displayClientMessage(Component.translatable("message.trtr.cannot_turn_lit"), true);
                return InteractionResult.CONSUME;
            }
            level.setBlock(pos, state.setValue(FACING, state.getValue(FACING).getClockWise()), Block.UPDATE_ALL);
            level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
            return InteractionResult.CONSUME;
        }
        // docs/017 抗热震：没掺砂的细泥砖急冷即裂。窑还通红先拦一下；紧接着再点一次才硬掏；凉透了再掏就没事。
        int slot = kiln.nextOut();
        if (slot >= 0 && kiln.cracksIfTaken(slot)) {
            Warning before = WARNED.put(player, new Warning(pos.immutable(), level.getGameTime()));
            if (before == null || !before.kiln.equals(pos) || level.getGameTime() - before.at > SECOND_THOUGHT_TICKS) {
                player.displayClientMessage(Component.translatable("message.trtr.bricks_still_hot"), true);
                return InteractionResult.CONSUME;
            }
        }
        if (slot >= 0) {
            Pulled taken = pull(kiln, slot, kiln.getItem(slot).getCount());
            if (!taken.whole.isEmpty()) KnappingMenu.give(player, taken.whole);
            if (taken.cracked > 0) KnappingMenu.give(player, taken.sherds());
            player.displayClientMessage(taken.cracked > 0 ? Component.translatable("message.trtr.bricks_cracked", taken.cracked) : kiln.status(), true);
            return InteractionResult.CONSUME;
        }
        int lost = kiln.takeSherds();
        if (lost > 0) KnappingMenu.give(player, com.trtr.handwork.Sherds.pottery(lost));
        ItemStack ash = kiln.takeAsh();
        if (!ash.isEmpty()) {
            KnappingMenu.give(player, ash);
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.0F);
        } else if (!state.getValue(LIT) && kiln.setters() > 0) {
            KnappingMenu.give(player, com.trtr.handwork.Sherds.pottery(kiln.takeSetters()));
            level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.0F);
        }
        player.displayClientMessage(kiln.status(), true);
        return InteractionResult.CONSUME;
    }

    /** 提醒过谁、哪座窑的砖还烫；过了这么久就再提醒一次。 */
    private record Warning(BlockPos kiln, long at) {}

    private static final java.util.Map<Player, Warning> WARNED = new java.util.WeakHashMap<>();
    private static final int SECOND_THOUGHT_TICKS = 100;

    /** 掏出来的：完好的，和裂了几块（烧坏在窑里的也一起掏出来）。裂的成了陶片，捣碎掺进陶泥，和掺砂一样防裂。 */
    public record Pulled(ItemStack whole, int cracked) {
        public ItemStack sherds() {
            return com.trtr.handwork.Sherds.pottery(cracked);
        }
    }

    /** 从一格里掏出至多 max 件。窑还通红时细泥砖见冷风，几块里裂一块。界面和潜行空手走的都是这里。 */
    public static Pulled pull(KilnBlockEntity kiln, int slot, int max) {
        Level level = kiln.getLevel();
        boolean cracks = kiln.cracksIfTaken(slot);
        ItemStack taken = kiln.takeOut(slot, max);
        int cracked = 0, lost = kiln.takeSherds();
        int shockOdds = HOT_BRICK_CRACKS + kiln.setters();
        for (int i = 0; cracks && i < taken.getCount(); i++) {
            if (level.random.nextInt(shockOdds) == 0) cracked++;
        }
        taken.shrink(cracked);
        if (cracked > 0) {
            level.playSound(null, kiln.getBlockPos(), SoundEvents.DECORATED_POT_SHATTER, SoundSource.BLOCKS, 0.8F, 1.2F);
        } else {
            level.playSound(null, kiln.getBlockPos(), SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 1.0F);
        }
        return new Pulled(taken, cracked + lost);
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
