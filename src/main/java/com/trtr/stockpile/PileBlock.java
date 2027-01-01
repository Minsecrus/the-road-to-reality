package com.trtr.stockpile;

import com.mojang.serialization.MapCodec;
import com.trtr.TRTR;
import com.trtr.haulage.Carried;
import com.trtr.life.LifeFinal;
import com.trtr.process.StockpileRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 散料堆（docs/018「堆场」）：一种方块，什么料由方块实体记着。没有物品形态，倒出来就有，拿空了就没有。
 * 潜行右键地面倒一叠；拿着散料右键堆往上添；空手抓一把，拿锹铲一叠；潜行拿锹右键翻堆。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public class PileBlock extends BaseEntityBlock {
    public static final MapCodec<PileBlock> CODEC = simpleCodec(PileBlock::new);
    public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
    public static final EnumProperty<PileLooks.Form> FORM = EnumProperty.create("form", PileLooks.Form.class);
    /** 着了火。 */
    public static final BooleanProperty LIT = BlockStateProperties.LIT;
    public static final int HANDFUL = 16;
    public static final int SHOVELFUL = 64;
    /** 翻一次堆翻动周围这么远。 */
    public static final int TURN_RADIUS = 1;
    /** 翻一次：把两百公斤左右的料掀起三十厘米。 */
    private static final float TURN_EXHAUSTION = com.trtr.process.Muscle.exhaustion(com.trtr.process.Muscle.hoisting(200, 0.3, 1), com.trtr.process.Muscle.Limb.ARMS);
    private static final VoxelShape[] SHAPES = new VoxelShape[StockpileRules.LAYERS + 1];

    static {
        for (int i = 1; i < SHAPES.length; i++) SHAPES[i] = Block.box(0, 0, 0, 16, 2 * i, 16);
    }

    public PileBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAYERS, 1).setValue(FORM, PileLooks.Form.LUMPS).setValue(LIT, false));
    }

    static BlockState shown(BlockState state, PileBlockEntity pile) {
        return state.setValue(LAYERS, StockpileRules.layers(pile.count())).setValue(FORM, PileLooks.form(pile.top()))
                .setValue(LIT, pile.burning());
    }

    @Override
    protected MapCodec<PileBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LAYERS, FORM, LIT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES[state.getValue(LAYERS)];
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return type == PathComputationType.LAND && state.getValue(LAYERS) < 5;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PileBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return createTickerHelper(type, StockpileModule.PILE_ENTITY.get(), (world, pos, at, pile) -> {
            if ((world.getGameTime() + pos.asLong()) % 20 == 0) {
                long sample = com.trtr.integration.StepProbe.enter();
                pile.stepSecond();
                com.trtr.integration.StepProbe.exit(pile, sample);
            }
        });
    }

    // ---- 塌落

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        level.scheduleTick(pos, this, Piles.STEP_TICKS);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos from, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, from, moved);
        if (!level.isClientSide()) level.scheduleTick(pos, this, Piles.STEP_TICKS);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        Piles.settle(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof PileBlockEntity pile) {
            for (ItemStack stack : pile.empty()) popResource(level, pos, stack);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    // ---- 倒、取、翻

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        boolean bulk = Piles.isBulk(stack);
        if (!bulk && !isShovel(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level instanceof ServerLevel server)) return ItemInteractionResult.SUCCESS;
        if (bulk) {
            pour(server, player, pos, stack);
        } else if (server.getBlockEntity(pos) instanceof PileBlockEntity pile) {
            give(server, player, pos, pile.take(SHOVELFUL, true));
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && server.getBlockEntity(pos) instanceof PileBlockEntity pile) {
            give(server, player, pos, pile.take(HANDFUL, true));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    private static boolean isShovel(ItemStack stack) {
        return stack.is(ItemTags.SHOVELS) || LifeFinal.isDigger(stack);
    }

    private static void pour(ServerLevel level, Player player, BlockPos pos, ItemStack held) {
        ItemStack pouring = held.copy();
        int poured = Piles.pour(level, pos, pouring);
        if (poured <= 0) return;
        held.consume(poured, player);
        level.playSound(null, pos, SoundEvents.GRAVEL_PLACE, SoundSource.BLOCKS, 0.8F, 0.9F);
    }

    private static void give(ServerLevel level, Player player, BlockPos pos, ItemStack taken) {
        if (taken.isEmpty()) return;
        Component name = taken.getHoverName();
        Carried.give(player, taken);
        level.playSound(null, pos, SoundEvents.GRAVEL_HIT, SoundSource.BLOCKS, 0.8F, 1.0F);
        double hottest = 0;
        int left = 0;
        for (BlockPos cell : column(level, pos)) {
            PileBlockEntity pile = Piles.at(level, cell);
            hottest = Math.max(hottest, pile.warmth());
            left += pile.count();
        }
        player.displayClientMessage(hottest >= 1 ? Component.translatable("message.trtr.bulk_pile_burning")
                : hottest >= StockpileRules.SMOKING / 2 ? Component.translatable("message.trtr.bulk_pile_warm")
                : Component.translatable("message.trtr.bulk_pile", name, left), true);
    }

    /** 这一柱料，从底到顶。 */
    private static java.util.List<BlockPos> column(ServerLevel level, BlockPos pos) {
        BlockPos base = pos;
        while (Piles.at(level, base.below()) != null) base = base.below();
        java.util.List<BlockPos> cells = new java.util.ArrayList<>();
        for (BlockPos cell = base; Piles.at(level, cell) != null; cell = cell.above()) cells.add(cell);
        return cells;
    }

    /** 翻堆：把周围几柱的热散掉。已经着了的翻不灭。返回有没有还烧着的。 */
    public static boolean turn(ServerLevel level, BlockPos pos) {
        boolean burning = false;
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-TURN_RADIUS, 0, -TURN_RADIUS), pos.offset(TURN_RADIUS, 0, TURN_RADIUS))) {
            for (BlockPos cell : column(level, at.immutable())) {
                PileBlockEntity pile = Piles.at(level, cell);
                if (pile.burning()) burning = true;
                else if (pile.warmth() > 0) pile.setWarmth(0);
            }
        }
        return burning;
    }

    /** 泼水：浇灭这一柱，料还是温的。 */
    static void douse(ServerLevel level, BlockPos pos) {
        for (BlockPos cell : column(level, pos)) {
            PileBlockEntity pile = Piles.at(level, cell);
            if (!pile.burning()) continue;
            pile.setWarmth(StockpileRules.SMOKING / 2);
            level.playSound(null, cell, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
    }

    /**
     * 潜行右键：拿锹是翻堆，拿散料是往地上倒（潜行时方块自己的交互被跳过）。
     * 沙子这类本来就能放下的方块，另一只手拿着锹才算倒，免得抢了平常的放置。
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!player.isSecondaryUseActive() || held.isEmpty() || !level.mayInteract(player, pos)) return;
        boolean onPile = level.getBlockState(pos).is(StockpileModule.BULK_PILE.get());
        boolean turning = onPile && isShovel(held);
        InteractionHand other = event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean pouring = Piles.isBulk(held) && (onPile || event.getFace() == Direction.UP
                && level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP) && level.getBlockEntity(pos) == null
                && level.getBlockState(pos.above()).canBeReplaced()
                && (!(held.getItem() instanceof net.minecraft.world.item.BlockItem) || isShovel(player.getItemInHand(other))));
        if (!turning && !pouring) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (!(level instanceof ServerLevel server)) return;
        if (pouring) {
            pour(server, player, onPile ? pos : pos.above(), held);
            return;
        }
        boolean burning = turn(server, pos);
        held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        player.causeFoodExhaustion(TURN_EXHAUSTION);
        level.playSound(null, pos, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, 0.9F, 0.8F);
        player.displayClientMessage(Component.translatable(burning ? "message.trtr.bulk_pile_burning" : "message.trtr.bulk_pile_turned"), true);
    }

    /** 按住 Shift 才写怎么倒；散料有几十种，平时不占地方。 */
    @SubscribeEvent
    public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        if (!event.getFlags().hasShiftDown() || !Piles.isBulk(event.getItemStack())) return;
        event.getToolTip().add(Component.translatable(event.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem
                ? "tooltip.trtr.bulk_block" : "tooltip.trtr.bulk").withStyle(net.minecraft.ChatFormatting.GRAY));
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (state.getValue(LIT) && entity instanceof LivingEntity && !entity.isSteppingCarefully()) {
            entity.hurt(level.damageSources().hotFloor(), 1.0F);
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof PileBlockEntity pile ? pile.top().copy() : ItemStack.EMPTY;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return state.getValue(LAYERS) * 15 / StockpileRules.LAYERS;
    }
}
