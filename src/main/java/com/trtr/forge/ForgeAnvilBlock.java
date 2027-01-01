package com.trtr.forge;

import com.trtr.TRTRItems;
import com.trtr.block.FacingShapes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.Forging.Strike;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 石砧与铁砧（docs/013 锻打·操作）。火钳右键放上、夹下工件（凉的可以空手）。拿锤右键锤击，落点决定锤法：
 *
 *   砧面中部 → 拔长；砧面边缘（距边 4 像素以内，即砧角）→ 弯折；砧的侧面 → 镦粗；
 *   另一只手拿冲子 → 冲孔；蹲下 → 定形。
 */
public class ForgeAnvilBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OCCUPIED = BlockStateProperties.OCCUPIED;
    /** 砧面上离边缘这么近算砧角。 */
    public static final double EDGE = 0.25;
    public static final int STRIKE_COOLDOWN = 30;
    /** 一锤累多少：一斤半到三斤的手锤抡到每秒十米上下，六十焦。 */
    private static final float BLOW_EXHAUSTION = com.trtr.process.Muscle.exhaustion(60, com.trtr.process.Muscle.Limb.ARMS);

    private static final VoxelShape STONE_SHAPE = Block.box(1, 0, 1, 15, 12, 15);
    /** 朝北时砧角在西、砧跟在东。 */
    private static final FacingShapes IRON_SHAPE = FacingShapes.of(Shapes.or(Block.box(2, 0, 2, 14, 4, 14),
            Block.box(4, 4, 4, 13, 11, 12), Block.box(4, 11, 3, 16, 16, 13), Block.box(0, 12, 5, 4, 15, 11)));

    private final boolean stone;

    public ForgeAnvilBlock(Properties properties, boolean stone) {
        super(properties);
        this.stone = stone;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OCCUPIED, false));
    }

    public boolean isStone() {
        return stone;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OCCUPIED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (stone) {
            return STONE_SHAPE;
        }
        return IRON_SHAPE.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ForgeAnvilBlockEntity(pos, state);
    }

    public static boolean isHammer(ItemStack stack) {
        return stack.is(ToolKind.HAMMER.tool()) || stack.is(TRTRItems.STONE_HAMMER.get());
    }

    /** 落点 → 锤法（见类注释）。 */
    public static Strike strikeFor(BlockPos pos, Direction face, Vec3 location, boolean punch, boolean sneaking) {
        if (sneaking) return Strike.FINISH;
        if (punch) return Strike.PUNCH;
        if (face != Direction.UP) return Strike.UPSET;
        double x = Math.abs(location.x - pos.getX() - 0.5);
        double z = Math.abs(location.z - pos.getZ() - 0.5);
        return Math.max(x, z) > 0.5 - EDGE ? Strike.BEND : Strike.DRAW;
    }

    /** 拿锤的玩家锤一下砧上的工件。 */
    public static void hammer(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return;
        }
        ItemStack hammer = player.getItemInHand(hand);
        if (player.getCooldowns().isOnCooldown(hammer.getItem())) {
            return;
        }
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        boolean punch = other.is(ForgeModule.PUNCH.get());
        Strike strike = strikeFor(pos, hit.getDirection(), hit.getLocation(), punch, player.isSecondaryUseActive());
        ForgeAnvilBlockEntity.Blow blow = anvil.strike(player, hammer, hand, strike);
        if (blow.landed()) {
            if (strike == Strike.PUNCH) {
                other.hurtAndBreak(1, player, LivingEntity.getSlotForHand(otherHand));
            }
            player.getCooldowns().addCooldown(hammer.getItem(), STRIKE_COOLDOWN);
            player.causeFoodExhaustion(BLOW_EXHAUSTION);
        }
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
        if (!(level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean hammer = isHammer(stack);
        boolean tongs = TongsItem.isTongs(stack);
        boolean piece = Workpieces.isPiece(stack);
        if (!hammer && !tongs && !piece) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        long now = level.getGameTime();
        if (hammer) {
            hammer(level, pos, player, hand, hit);
            return ItemInteractionResult.CONSUME;
        }
        if (tongs) {
            ItemStack held = TongsItem.held(stack);
            if (!held.isEmpty()) {
                if (!anvil.place(held.copyWithCount(1))) {
                    say(player, "anvil_occupied");
                    return ItemInteractionResult.CONSUME;
                }
                held.shrink(1);
                TongsItem.setHeld(stack, held);
            } else if (anvil.piece().isEmpty()) {
                say(player, "anvil_empty");
                return ItemInteractionResult.CONSUME;
            } else if (TongsItem.grab(stack, player, hand, anvil.piece(), now)) {
                anvil.take();
            } else {
                say(player, "tongs_burnt");
                return ItemInteractionResult.CONSUME;
            }
        } else {
            if (Workpieces.tooHotToTouch(Workpieces.temperature(stack, now))) {
                say(player, "too_hot");
                return ItemInteractionResult.CONSUME;
            }
            if (!anvil.place(stack.copyWithCount(1))) {
                say(player, "anvil_occupied");
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(1, player);
        }
        level.playSound(null, pos, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 0.9F);
        if (!anvil.piece().isEmpty()) {
            player.displayClientMessage(anvil.describe(), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) {
            if (anvil.piece().isEmpty() && !stone) {
                com.trtr.arms.RepairMenu.open(player, level, pos);
            } else if (anvil.piece().isEmpty()) {
                say(player, "anvil_empty");
            } else if (Workpieces.tooHotToTouch(Workpieces.temperature(anvil.piece(), level.getGameTime()))) {
                player.displayClientMessage(anvil.describe(), true);
            } else {
                ItemStack taken = anvil.take();
                taken.remove(ForgeComponents.TEMPERATURE.get());
                KnappingMenu.give(player, taken);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof ForgeAnvilBlockEntity anvil) {
            anvil.dropContents();
        }
        super.onRemove(state, level, pos, newState, moved);
    }
}
