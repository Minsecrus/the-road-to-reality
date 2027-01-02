package com.trtr.life;

import java.util.function.Supplier;

import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import com.trtr.life.LifeBlockEntities.StorageBlockEntity;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.process.Freshness;
import com.trtr.process.StoneAge;
import com.trtr.process.TanningRules;
import com.trtr.process.TanningRules.Hide;
import com.trtr.process.TanningRules.Liquor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 生活模块的方块（docs/020）。全部是世界内交互，没有自定义界面。 */
public final class LifeBlocks {
    static boolean allowed(Player player, Level level, BlockPos pos) {
        return player.getAbilities().mayBuild && level.mayInteract(player, pos);
    }

    static void say(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.trtr." + key, args), true);
    }

    static InteractionResult done(Level level) {
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    static ItemInteractionResult itemDone(Level level) {
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 下面一格（或隔一格）有燃着的篝火：闷烟。 */
    public static boolean smokeBelow(Level level, BlockPos pos) {
        return LifeItems.isLitCampfire(level.getBlockState(pos.below()))
                || LifeItems.isLitCampfire(level.getBlockState(pos.below(2)));
    }

    /** 正下方有火：篝火、明火、岩浆、岩浆块。 */
    public static boolean heatedFromBelow(Level level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return LifeItems.isLitCampfire(below) || below.is(BlockTags.FIRE) || below.is(Blocks.LAVA) || below.is(Blocks.MAGMA_BLOCK);
    }

    /** 固定形状的小方块（蜡烛）。 */
    public static class SmallBlock extends Block {
        private final VoxelShape shape;

        public SmallBlock(Properties properties, VoxelShape shape) {
            super(properties);
            this.shape = shape;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }
    }

    /**
     * 割了口的云杉：新割一刀（拿刀右键），松脂几天里慢慢渗进杯里，攒够一件空手取走。一周上下割一刀最合算：
     * 割得勤一刀比一刀少，还伤树，割面干了（发灰、不出脂）就该歇，再割下去树就枯死。规则在 {@link com.trtr.process.Tapping}。
     * FACING 是割口的那一面。
     */
    public static final class TappedLogBlock extends FacingBlock {
        public static final BooleanProperty READY = BooleanProperty.create("ready");
        /** 割面干了：长势不够，割下去不出脂。 */
        public static final BooleanProperty DRY = BooleanProperty.create("dry");
        private static final com.trtr.process.Tapping.Kind KIND = com.trtr.process.Tapping.Kind.RESIN;

        public TappedLogBlock(Properties properties) {
            super(properties, Shapes.block());
            registerDefaultState(defaultBlockState().setValue(READY, false).setValue(DRY, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(READY, DRY);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (level instanceof ServerLevel server && !old.is(this)) {
                // The first cut is the one that made this face.
                if (Woodland.inCup(server, pos, KIND) <= 0) Woodland.cut(server, pos, KIND);
                level.scheduleTick(pos, this, 1);
            }
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level instanceof ServerLevel server) Woodland.removed(server, pos);
            super.onRemove(state, level, pos, newState, moved);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            Woodland.Panel panel = Woodland.look(level, pos, KIND, this, state.getValue(READY));
            BlockState now = state.setValue(READY, panel.ready()).setValue(DRY, panel.dry());
            if (now != state) level.setBlock(pos, now, 3);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!state.getValue(READY)) {
                return InteractionResult.PASS;
            }
            if (level instanceof ServerLevel server) collect(server, pos, state, player);
            return done(level);
        }

        /** 取走杯里够一件的松脂，零头留着接着攒。 */
        private void collect(ServerLevel level, BlockPos pos, BlockState state, Player player) {
            Woodland.look(level, pos, KIND, this, state.getValue(READY)); // a face cut before the ledger keeps what its cup held
            double each = Woodland.unit(KIND);
            int count = (int) Math.floor(Woodland.inCup(level, pos, KIND) / each + 1e-9);
            if (count <= 0) return;
            Woodland.take(level, pos, KIND, count * each);
            KnappingMenu.give(player, new ItemStack(LifeModule.RESIN.get(), count));
            level.playSound(null, pos, SoundEvents.HONEYCOMB_WAX_ON, SoundSource.BLOCKS, 0.8F, 0.9F);
            tick(level.getBlockState(pos), level, pos, level.random);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!LifeEvents.isCutter(stack)) {
                return state.getValue(READY) ? ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                        : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            }
            if (level instanceof ServerLevel server && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                // A fresh streak: take what the cup holds, then cut.
                collect(server, pos, state, player);
                Woodland.cut(server, pos, KIND);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                player.getCooldowns().addCooldown(stack.getItem(), 10);
                level.playSound(null, pos, SoundEvents.AXE_STRIP, SoundSource.BLOCKS, 0.8F, 1.1F);
                tick(level.getBlockState(pos), server, pos, server.random);
            }
            return itemDone(level);
        }
    }

    /** 石磨盘：拿着能碾的东西右键，一次碾一份。 */
    public static final class QuernBlock extends SmallBlock {
        public static final int COOLDOWN = 8;

        public QuernBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(1, 0, 1, 15, 5, 15), Block.box(2, 5, 2, 14, 9, 14)));
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            ItemStack result = Quern.result(stack);
            if (result.isEmpty()) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            Item input = stack.getItem();
            if (!level.isClientSide() && !player.getCooldowns().isOnCooldown(input)) {
                stack.consume(1, player);
                KnappingMenu.give(player, result);
                player.getCooldowns().addCooldown(input, COOLDOWN);
                level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.5F, 0.7F);
            }
            return itemDone(level);
        }
    }

    /** 树皮盒、藤筐。 */
    public static class StorageBlock extends Block implements EntityBlock {
        private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 11, 15);
        private final int slots;

        public StorageBlock(Properties properties, int slots) {
            super(properties);
            this.slots = slots;
        }

        public int slots() {
            return slots;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new StorageBlockEntity(pos, state);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!level.isClientSide() && level.getBlockEntity(pos) instanceof StorageBlockEntity storage) {
                player.openMenu(storage);
            }
            return done(level);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof StorageBlockEntity storage) {
                Containers.dropContents(level, pos, storage);
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /**
     * 石煮法：地坑铺皮，灌水，把烧红的石头丢进去。一只手拿热石右键，另一只手里的生食煮熟一件；
     * 每块热石煮一次，一坑水够煮四次。
     */
    public static final class BoilingPitBlock extends SmallBlock {
        public static final int FULL = 4;
        public static final IntegerProperty WATER = IntegerProperty.create("water", 0, FULL);

        public BoilingPitBlock(Properties properties) {
            super(properties, Block.box(0, 0, 0, 16, 6, 16));
            registerDefaultState(stateDefinition.any().setValue(WATER, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(WATER);
        }

        public static boolean isHot(ItemStack stone, Level level) {
            return stone.is(LifeModule.HOT_STONE.get())
                    && stone.getOrDefault(LifeModule.HOT_UNTIL.get(), 0L) > level.getGameTime();
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            int water = state.getValue(WATER);
            if (WaterVessels.holdsWater(stack) && water < FULL) {
                if (!level.isClientSide() && WaterVessels.drain(player, hand)) {
                    level.setBlock(pos, state.setValue(WATER, FULL), 3);
                    level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.2F);
                }
                return itemDone(level);
            }
            if (!stack.is(LifeModule.HOT_STONE.get())) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (level.isClientSide()) {
                return ItemInteractionResult.SUCCESS;
            }
            ItemStack food = player.getItemInHand(LifeItems.other(hand));
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CAMPFIRE_COOKING, new SingleRecipeInput(food), level);
            if (water == 0) {
                say(player, "pit_needs_water");
            } else if (!isHot(stack, level)) {
                say(player, "stone_cold");
                player.setItemInHand(hand, new ItemStack(TRTRItems.LOOSE_STONE.get()));
            } else if (recipe.isEmpty()) {
                say(player, "pit_needs_food");
            } else {
                ItemStack cooked = Perishables.made(recipe.get().value().assemble(new SingleRecipeInput(food), level.registryAccess()),
                        java.util.List.of(food));
                food.consume(1, player);
                player.setItemInHand(hand, new ItemStack(TRTRItems.LOOSE_STONE.get()));
                KnappingMenu.give(player, cooked);
                level.setBlock(pos, state.setValue(WATER, water - 1), 3);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.0F);
            }
            return ItemInteractionResult.CONSUME;
        }
    }

    /** 窝棚：木杆搭的斜顶，敞口的高边是正面。有碰撞的顶，所以下方算"遮蔽"：晾架不淋雨，草铺能睡。 */
    public static final class LeanToBlock extends FacingBlock {
        public LeanToBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(0, 13, 0, 16, 16, 5), Block.box(0, 11, 5, 16, 14, 11),
                    Block.box(0, 9, 11, 16, 12, 16), Block.box(0.5, 0, 0.5, 2.5, 13, 2.5), Block.box(13.5, 0, 0.5, 15.5, 13, 2.5),
                    Block.box(0.5, 0, 13.5, 2.5, 9, 15.5), Block.box(13.5, 0, 13.5, 15.5, 9, 15.5)));
        }
    }

    /** 草铺：能睡，不设重生点（重生点的拦截在 LifeEvents）。 */
    public static class GrassBedBlock extends Block {
        public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final BooleanProperty OCCUPIED = BedBlock.OCCUPIED;
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 3, 16);

        public GrassBedBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OCCUPIED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, OCCUPIED);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public boolean isBed(BlockState state, BlockGetter level, BlockPos pos, LivingEntity sleeper) {
            return true;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide()) {
                return InteractionResult.CONSUME;
            }
            if (state.getValue(OCCUPIED)) {
                player.displayClientMessage(Component.translatable("block.minecraft.bed.occupied"), true);
                return InteractionResult.SUCCESS;
            }
            player.startSleepInBed(pos).ifLeft(problem -> {
                if (problem.getMessage() != null) player.displayClientMessage(problem.getMessage(), true);
            });
            return InteractionResult.SUCCESS;
        }
    }

    /**
     * 晾架：挂生肉、鱼，两步晾成肉干；天干风热就快，潮就慢，下雨淋着不前进；整个过程下方有闷烧的篝火则成熏肉。
     * 挂着的那块肉存在方块实体里，拆架子时原样掉出来。
     */
    public static final class MeatRackBlock extends FacingBlock implements EntityBlock {
        public static final IntegerProperty STAGE = IntegerProperty.create("stage", 0, 3);
        public static final BooleanProperty SMOKED = BooleanProperty.create("smoked");
        public static final int STEP_TICKS = 600;

        public MeatRackBlock(Properties properties) {
            super(properties, Shapes.or(Block.box(1, 0, 2, 2.5, 8, 14), Block.box(13.5, 0, 2, 15, 8, 14),
                    Block.box(1, 8, 5, 2.5, 16, 11), Block.box(13.5, 8, 5, 15, 16, 11), Block.box(0, 13, 7, 16, 15, 9)));
            registerDefaultState(defaultBlockState().setValue(STAGE, 0).setValue(SMOKED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(STAGE, SMOKED);
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new VatBlockEntity(pos, state);
        }

        /** 这块肉晾成了什么。挂得太久、没干就臭了的，晾出来也是臭的。 */
        private static ItemStack product(BlockState state, VatBlockEntity vat) {
            return Perishables.made(new ItemStack(Freshness.rackResult(state.getValue(SMOKED)) == Freshness.Kind.SMOKED
                    ? LifeModule.SMOKED_MEAT.get() : LifeModule.DRIED_MEAT.get()), vat.items());
        }

        /** 架子上晾好的那一块；旧存档里晾好了的还记着生肉。 */
        private static ItemStack taken(BlockState state, VatBlockEntity vat) {
            ItemStack hung = vat.items().get(0);
            return hung.is(LifeModule.SMOKED_MEAT.get()) || hung.is(LifeModule.DRIED_MEAT.get()) ? hung.copy() : product(state, vat);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            int stage = state.getValue(STAGE);
            if (stage == 3) {
                if (!level.isClientSide() && level.getBlockEntity(pos) instanceof VatBlockEntity vat) {
                    ItemStack product = taken(state, vat);
                    vat.clear();
                    level.setBlock(pos, state.setValue(STAGE, 0).setValue(SMOKED, false), 3);
                    KnappingMenu.give(player, product);
                }
                return itemDone(level);
            }
            if (stage == 0 && stack.is(LifeModule.RAW_MEAT)) {
                if (!level.isClientSide() && level.getBlockEntity(pos) instanceof VatBlockEntity vat) {
                    vat.clear();
                    vat.add(stack.copyWithCount(1));
                    stack.consume(1, player);
                    level.setBlock(pos, state.setValue(STAGE, 1).setValue(SMOKED, smokeBelow(level, pos)), 3);
                    level.scheduleTick(pos, this, step(level, pos, smokeBelow(level, pos)));
                }
                return itemDone(level);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (state.getValue(STAGE) == 3) {
                return useItemOn(ItemStack.EMPTY, state, level, pos, player, InteractionHand.MAIN_HAND, hit).result();
            }
            return InteractionResult.PASS;
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int stage = state.getValue(STAGE);
            if (stage <= 0 || stage >= 3) {
                return;
            }
            boolean smoke = smokeBelow(level, pos);
            boolean wet = com.trtr.block.DryingRackBlock.wet(level, pos);
            if (!wet) {
                level.setBlock(pos, state.setValue(STAGE, ++stage).setValue(SMOKED, state.getValue(SMOKED) && smoke), 3);
                if (stage == 3 && level.getBlockEntity(pos) instanceof VatBlockEntity vat) {
                    ItemStack product = product(level.getBlockState(pos), vat);
                    vat.clear();
                    vat.add(product);
                }
            }
            if (stage < 3) level.scheduleTick(pos, this, wet ? STEP_TICKS : step(level, pos, smoke));
        }

        /** 下一步要多久：看天气；下面生着火就不会比平常慢，火烘着它。 */
        private static int step(Level level, BlockPos pos, boolean smoke) {
            int ticks = com.trtr.block.DryingRackBlock.step(level, pos, STEP_TICKS);
            return smoke ? Math.min(STEP_TICKS, ticks) : ticks;
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock())) {
                int stage = state.getValue(STAGE);
                if (stage > 0 && level.getBlockEntity(pos) instanceof VatBlockEntity vat) {
                    Block.popResource(level, pos, stage == 3 ? taken(state, vat) : vat.items().get(0));
                }
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /**
     * 陶釜（docs/020 烹饪）：放在火上。加水、放料（最多四份），煮够时间后用碗盛，一份料一碗。
     * 不加水只放生脂是熬油；加水再放上陶甑、料全是面粉则是蒸。
     * 方块实体字段：a 有水，b 有甑，c 还剩几碗，mode 盛出来的是什么。
     */
    public static final class PotBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
        public static final int COOK_TICKS = 600;
        /** 锅里这一锅是哪天煮好的。 */
        private static final String COOKED = "trtrCooked";
        /** 外观：0 空，1 清水，2 有料（在煮或煮好了）。 */
        public static final IntegerProperty CONTENTS = IntegerProperty.create("contents", 0, 2);
        public static final BooleanProperty STEAMER = BooleanProperty.create("steamer");
        private static final VoxelShape SHAPE = Shapes.or(Block.box(3, 0, 3, 13, 8, 13), Block.box(4, 8, 4, 12, 11, 12));

        public PotBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(CONTENTS, 0).setValue(STEAMER, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(CONTENTS, STEAMER);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            if (!(entity instanceof VatBlockEntity vat)) {
                return state;
            }
            int contents = vat.count() > 0 || vat.c() > 0 ? 2 : vat.a() == 1 ? 1 : 0;
            return state.setValue(CONTENTS, contents).setValue(STEAMER, vat.b() == 1);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new VatBlockEntity(pos, state);
        }

        public static boolean accepts(ItemStack stack) {
            return stack.is(LifeModule.RAW_FAT.get()) || isFlour(stack) || stack.is(LifeModule.BARLEY.get())
                    || stack.is(LifeGaps.MILLET.get()) || stack.is(LifeGaps.RICE.get())
                    || stack.is(Items.WHEAT) || (stack.has(DataComponents.FOOD) && !stack.is(LifeModule.STEW.get())
                            && !stack.is(LifeModule.PORRIDGE.get()) && !stack.is(LifeModule.STEAMED_BUN.get()));
        }

        /** 全麦粉和白面都蒸得成饼。 */
        static boolean isFlour(ItemStack stack) {
            return stack.is(LifeModule.FLOUR.get()) || stack.is(LifeWorks.WHITE_FLOUR.get());
        }

        private static boolean allFlour(VatBlockEntity vat) {
            for (ItemStack stack : vat.items()) {
                if (!stack.isEmpty() && !isFlour(stack)) return false;
            }
            return vat.count() > 0;
        }

        private static boolean all(VatBlockEntity vat, Supplier<? extends Item> item) {
            for (ItemStack stack : vat.items()) {
                if (!stack.isEmpty() && !stack.is(item.get())) return false;
            }
            return vat.count() > 0;
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof VatBlockEntity vat)) {
                return ItemInteractionResult.SUCCESS;
            }
            if (vat.c() > 0) {
                serve(vat, player, hand, level);
            } else if (WaterVessels.holdsWater(stack) && vat.a() == 0) {
                if (WaterVessels.drain(player, hand)) {
                    vat.setA(1);
                    level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.2F);
                }
            } else if (stack.is(LifeModule.STEAMER.get()) && vat.b() == 0) {
                stack.consume(1, player);
                vat.setB(1);
            } else if (accepts(stack) && vat.add(stack.copyWithCount(1))) {
                stack.consume(1, player);
                vat.setStart(level.getGameTime());
            } else {
                collect(vat, player, hand, level, pos);
            }
            return ItemInteractionResult.CONSUME;
        }

        private static void serve(VatBlockEntity vat, Player player, InteractionHand hand, Level level) {
            ItemStack bowl = player.getItemInHand(hand);
            if (!bowl.is(Items.BOWL)) {
                say(player, "pot_needs_bowl");
                return;
            }
            ItemStack serving = new ItemStack(vat.mode().equals("stew") ? LifeModule.STEW.get() : LifeModule.PORRIDGE.get());
            if (Perishables.kind(serving) != null) {
                serving.set(LifeModule.MADE_DAY.get(), vat.getPersistentData().contains(COOKED) ? vat.getPersistentData().getLong(COOKED) : Perishables.today(level));
            }
            bowl.consume(1, player);
            KnappingMenu.give(player, serving);
            vat.setC(vat.c() - 1);
            if (vat.c() == 0) {
                vat.setA(0);
                vat.setMode("");
            }
        }

        private static void collect(VatBlockEntity vat, Player player, InteractionHand hand, Level level, BlockPos pos) {
            int count = vat.count();
            if (count == 0) {
                say(player, vat.a() == 1 ? "pot_water_only" : "pot_empty");
            } else if (!heatedFromBelow(level, pos)) {
                say(player, "pot_needs_fire");
            } else if (vat.elapsed() < COOK_TICKS) {
                say(player, "pot_cooking");
            } else if (vat.a() == 0) {
                if (all(vat, LifeModule.RAW_FAT)) {
                    // 熬出来的就是下锅的那些脂，水走掉了，一点不多。牛脂、猪脂一锅熬的，熬出来的是一锅混的。
                    com.trtr.chem.Mixture fat = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
                    for (ItemStack raw : vat.items()) {
                        fat = fat.plusAll(com.trtr.chem.Fats.in(com.trtr.component.Compositions.of(raw)).scaled(raw.getCount()));
                    }
                    vat.clear();
                    ItemStack rendered = Tallow.of(LifeModule.TALLOW.get(), fat.scaled(1.0 / count));
                    rendered.setCount(count);
                    KnappingMenu.give(player, rendered);
                } else {
                    say(player, "pot_needs_water");
                }
            } else if (vat.b() == 1 && allFlour(vat)) {
                vat.clear();
                vat.setA(0);
                KnappingMenu.give(player, new ItemStack(LifeModule.STEAMED_BUN.get(), count));
            } else {
                boolean meat = false;
                for (ItemStack stack : vat.items()) meat |= Perishables.kind(stack) != null;
                vat.getPersistentData().putLong(COOKED, Perishables.madeDay(Perishables.made(new ItemStack(LifeModule.STEW.get()), vat.items())));
                vat.clear();
                vat.setMode(meat ? "stew" : "porridge");
                vat.setC(count);
                serve(vat, player, hand, level);
            }
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            return InteractionResult.PASS;
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof VatBlockEntity vat) {
                Containers.dropContents(level, pos, vat.items());
                if (vat.b() == 1) Block.popResource(level, pos, new ItemStack(LifeModule.STEAMER.get()));
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /**
     * 砖烤炉：拿着面粉右键，三件面粉揉一个面包（{@link com.trtr.process.Milling#FLOUR_PER_LOAF}），最多八个；
     * 添一份柴点着，烤好后空手取面包，外加一份草木灰。全麦粉和白面各烤各的一炉。
     */
    public static final class BrickOvenBlock extends FacingBlock {
        public static final int CAPACITY = 8;
        public static final int BAKE_TICKS = 600;
        public static final IntegerProperty LOAVES = IntegerProperty.create("loaves", 0, CAPACITY);
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        public static final BooleanProperty BAKED = BooleanProperty.create("baked");
        /** 这一炉揉的是白面。 */
        public static final BooleanProperty WHITE = BooleanProperty.create("white");
        /** 一个面团是三件面粉揉的；旧存档里放进去的是一件一个，拆炉时照那时的还。 */
        public static final BooleanProperty MEASURED = BooleanProperty.create("measured");

        public BrickOvenBlock(Properties properties) {
            super(properties, Shapes.block());
            registerDefaultState(defaultBlockState().setValue(LOAVES, 0).setValue(LIT, false).setValue(BAKED, false).setValue(WHITE, false).setValue(MEASURED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LOAVES, LIT, BAKED, WHITE, MEASURED);
        }

        private static Item flour(boolean white) {
            return white ? LifeWorks.WHITE_FLOUR.get() : LifeModule.FLOUR.get();
        }

        public static boolean isFuel(ItemStack stack) {
            return stack.is(TRTRItems.FIREWOOD.get()) || stack.is(Items.CHARCOAL);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            int loaves = state.getValue(LOAVES);
            boolean idle = !state.getValue(LIT) && !state.getValue(BAKED);
            boolean white = stack.is(LifeWorks.WHITE_FLOUR.get());
            boolean same = loaves == 0 || white == state.getValue(WHITE) && state.getValue(MEASURED);
            if (idle && (white || stack.is(LifeModule.FLOUR.get())) && loaves < CAPACITY && same) {
                if (!level.isClientSide()) {
                    int made = Math.min(CAPACITY - loaves, stack.getCount() / com.trtr.process.Milling.FLOUR_PER_LOAF);
                    if (made <= 0) {
                        say(player, "oven_needs_flour", com.trtr.process.Milling.FLOUR_PER_LOAF);
                    } else {
                        stack.consume(made * com.trtr.process.Milling.FLOUR_PER_LOAF, player);
                        level.setBlock(pos, state.setValue(LOAVES, loaves + made).setValue(WHITE, white).setValue(MEASURED, true), 3);
                    }
                }
                return itemDone(level);
            }
            if (idle && isFuel(stack) && loaves > 0) {
                if (!level.isClientSide()) {
                    stack.consume(1, player);
                    level.setBlock(pos, state.setValue(LIT, true), 3);
                    level.scheduleTick(pos, this, BAKE_TICKS);
                    level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.6F, 1.0F);
                }
                return itemDone(level);
            }
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!state.getValue(BAKED)) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide()) {
                KnappingMenu.give(player, new ItemStack(Items.BREAD, state.getValue(LOAVES)));
                KnappingMenu.give(player, new ItemStack(LifeModule.WOOD_ASH.get()));
                level.setBlock(pos, state.setValue(LOAVES, 0).setValue(BAKED, false).setValue(WHITE, false).setValue(MEASURED, false), 3);
            }
            return done(level);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(LIT)) {
                level.setBlock(pos, state.setValue(LIT, false).setValue(BAKED, true), 3);
            }
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && state.getValue(LOAVES) > 0) {
                Block.popResource(level, pos, state.getValue(BAKED) ? new ItemStack(Items.BREAD, state.getValue(LOAVES))
                        : new ItemStack(flour(state.getValue(WHITE)), state.getValue(LOAVES) * (state.getValue(MEASURED) ? com.trtr.process.Milling.FLOUR_PER_LOAF : 1)));
            }
            super.onRemove(state, level, pos, newState, moved);
        }

        /** 模型不是实心立方体：不按整块给邻面压环境光暗影（见 {@link com.trtr.block.OpenModel}）。 */
        @Override
        protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
                net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
            return com.trtr.block.OpenModel.SHADE;
        }
    }

    /** 本模块的作物：需求数据在 process.CropNeeds，掉落在战利品表。 */
    public static class LifeCropBlock extends CropBlock {
        private final Supplier<Item> seed;

        public LifeCropBlock(Properties properties, Supplier<Item> seed) {
            super(properties);
            this.seed = seed;
        }

        @Override
        protected ItemLike getBaseSeedId() {
            return seed.get();
        }
    }

    /** 牲畜圈的粪槽：拿草料右键添料，空手右键起粪。账在 {@link PenBlockEntity}。 */
    public static final class PenBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
        public static final int RANGE = 5;
        /** 槽里的料够吃多久：0 空了，1 撑不过今天，2 够几天，3 够一季。远远看一眼草有多高就知道还能过几天。 */
        public static final IntegerProperty FODDER = IntegerProperty.create("fodder", 0, 3);
        /** 攒到这么多件看上去就是一堆。 */
        private static final int HEAP = 16;
        private static final int STEP_TICKS = 200;
        private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 6, 15);

        public PenBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(com.trtr.block.Looks.FILL, 0).setValue(FODDER, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(com.trtr.block.Looks.FILL, FODDER);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            return entity instanceof PenBlockEntity pen
                    ? state.setValue(com.trtr.block.Looks.FILL, com.trtr.block.Looks.fill(pen.dung(), HEAP)).setValue(FODDER, stack(pen.daysLeft())) : state;
        }

        private static int stack(double days) {
            return days <= 0 ? 0 : days < 1 ? 1 : days < com.trtr.process.SoilRules.SEASON_DAYS ? 2 : 3;
        }

        /** 这口槽的账。旧存档里是一只桶（{@link VatBlockEntity}），只记着上次收粪的时刻：照那时的算法把攒下的粪结清，换成新的。 */
        public static PenBlockEntity pen(Level level, BlockPos pos) {
            if (level.getBlockEntity(pos) instanceof PenBlockEntity pen) return pen;
            if (!(level instanceof ServerLevel) || !(level.getBlockState(pos).getBlock() instanceof PenBlock)) return null;
            int owed = 0;
            if (level.getBlockEntity(pos) instanceof VatBlockEntity old) {
                int animals = level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(RANGE)).size();
                owed = (int) Math.min(HEAP, animals * Math.max(0, old.elapsed() / Freshness.TICKS_PER_DAY));
            }
            level.removeBlockEntity(pos);
            PenBlockEntity pen = new PenBlockEntity(pos, level.getBlockState(pos));
            level.setBlockEntity(pen);
            pen.gather(com.trtr.process.PlantMatter.DUNG.times(owed));
            return pen;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new PenBlockEntity(pos, state);
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (!state.is(old.getBlock())) level.scheduleTick(pos, this, STEP_TICKS);
        }

        /** 每十秒点一遍牲口。旧存档里的槽没有排着的刻，靠随机刻接上。 */
        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            PenBlockEntity pen = pen(level, pos);
            if (pen != null) pen.settle();
            level.scheduleTick(pos, this, STEP_TICKS);
        }

        @Override
        protected boolean isRandomlyTicking(BlockState state) {
            return true;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!level.getBlockTicks().hasScheduledTick(pos, this)) tick(state, level, pos, random);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (!PenBlockEntity.isFodder(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            PenBlockEntity pen = pen(level, pos);
            if (pen != null) {
                int added = stack.getCount() - pen.feed(stack, false).getCount();
                if (added == 0) return ItemInteractionResult.FAIL;
                stack.consume(added, player);
                level.playSound(null, pos, SoundEvents.GRASS_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
            return itemDone(level);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            PenBlockEntity pen = pen(level, pos);
            if (level.isClientSide() || pen == null) return InteractionResult.SUCCESS;
            pen.settle();
            ItemStack dung = pen.muck(Integer.MAX_VALUE, false);
            if (!dung.isEmpty()) KnappingMenu.give(player, dung);
            else if (level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(RANGE)).isEmpty()) say(player, "pen_no_animals");
            else say(player, pen.hasFodder() ? "pen_nothing_yet" : "pen_no_fodder");
            return InteractionResult.SUCCESS;
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof PenBlockEntity pen) {
                Containers.dropContents(level, pos, pen.fodder());
                Block.popResource(level, pos, pen.muck(Integer.MAX_VALUE, false));
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /**
     * 鞣池（docs/020 制革的补全）：灌水，加石灰成灰浆、加树皮成树皮液、加明矾和盐成矾液；
     * 泡皮，够天数后空手取。清水池用来脱灰。方块实体：mode 液体，items[0] 泡着的皮，start 下池的时刻。
     */
    public static final class TanningPitBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
        /** 外观：池里是什么液，有没有泡着皮。 */
        public enum Bath implements net.minecraft.util.StringRepresentable {
            NONE, WATER, LIME, BARK, ALUM, CHROME;

            @Override
            public String getSerializedName() {
                return name().toLowerCase(java.util.Locale.ROOT);
            }
        }

        public static final net.minecraft.world.level.block.state.properties.EnumProperty<Bath> LIQUOR =
                net.minecraft.world.level.block.state.properties.EnumProperty.create("liquor", Bath.class);
        public static final BooleanProperty HIDES = BooleanProperty.create("hides");
        public static final int BARK_PER_BATH = 4;
        public static final int CAPACITY = 8;
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 10, 16);

        public TanningPitBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(LIQUOR, Bath.NONE).setValue(HIDES, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIQUOR, HIDES);
        }

        @Override
        public BlockState look(BlockState state, BlockEntity entity) {
            if (!(entity instanceof VatBlockEntity vat)) {
                return state;
            }
            return state.setValue(LIQUOR, Bath.valueOf(liquor(vat).name())).setValue(HIDES, !vat.items().get(0).isEmpty());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new VatBlockEntity(pos, state);
        }

        public static Liquor liquor(VatBlockEntity vat) {
            try {
                return vat.mode().isEmpty() ? Liquor.NONE : Liquor.valueOf(vat.mode());
            } catch (IllegalArgumentException unknown) {
                return Liquor.NONE;
            }
        }

        public static Hide hideOf(ItemStack stack) {
            if (stack.is(TRTRItems.SCRAPED_HIDE.get())) return Hide.SCRAPED;
            if (stack.is(LifeModule.LIMED_HIDE.get())) return Hide.LIMED;
            if (stack.is(LifeModule.DELIMED_HIDE.get())) return Hide.DELIMED;
            if (stack.is(LifeModule.TANNED_LEATHER.get())) return Hide.TANNED;
            if (stack.is(LifeModule.TAWED_LEATHER.get())) return Hide.TAWED;
            return null;
        }

        public static Item itemOf(Hide hide) {
            return switch (hide) {
                case SCRAPED -> TRTRItems.SCRAPED_HIDE.get();
                case LIMED -> LifeModule.LIMED_HIDE.get();
                case DELIMED -> LifeModule.DELIMED_HIDE.get();
                case TANNED -> LifeModule.TANNED_LEATHER.get();
                case TAWED -> LifeModule.TAWED_LEATHER.get();
            };
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (stack.isEmpty()) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof VatBlockEntity vat)) {
                return ItemInteractionResult.SUCCESS;
            }
            Liquor liquor = liquor(vat);
            ItemStack soaking = vat.items().get(0);
            Hide hide = hideOf(stack);
            if (liquor == Liquor.NONE && WaterVessels.holdsWater(stack)) {
                if (WaterVessels.drain(player, hand)) {
                    vat.setMode(Liquor.WATER.name());
                    level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
                }
            } else if (liquor == Liquor.WATER && soaking.isEmpty() && stack.is(LifeGaps.TANNING_LIME)) {
                stack.consume(1, player);
                vat.setMode(Liquor.LIME.name());
            } else if (liquor == Liquor.WATER && soaking.isEmpty() && stack.is(LifeModule.BARK.get())) {
                if (stack.getCount() < BARK_PER_BATH) {
                    say(player, "pit_needs_bark", BARK_PER_BATH);
                } else {
                    stack.consume(BARK_PER_BATH, player);
                    vat.setMode(Liquor.BARK.name());
                }
            } else if (liquor == Liquor.WATER && soaking.isEmpty() && stack.is(com.trtr.chemworks.ChromeSalts.CHROME_SALT.get())) {
                stack.consume(1, player);
                vat.setMode(Liquor.CHROME.name());
            } else if (liquor == Liquor.WATER && soaking.isEmpty() && stack.is(LifeModule.ALUM.get())) {
                ItemStack salt = player.getItemInHand(LifeItems.other(hand));
                if (!salt.is(LifeModule.SALT.get())) {
                    say(player, "pit_needs_salt");
                } else {
                    stack.consume(1, player);
                    salt.consume(1, player);
                    vat.setMode(Liquor.ALUM.name());
                }
            } else if (hide != null && TanningRules.accepts(liquor, hide)
                    && (soaking.isEmpty() || (soaking.is(stack.getItem()) && soaking.getCount() < CAPACITY))) {
                if (soaking.isEmpty()) {
                    vat.items().set(0, stack.copyWithCount(1));
                } else {
                    soaking.grow(1);
                }
                stack.consume(1, player);
                vat.setStart(level.getGameTime());
            } else {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            return ItemInteractionResult.CONSUME;
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof VatBlockEntity vat)) {
                return InteractionResult.SUCCESS;
            }
            Liquor liquor = liquor(vat);
            ItemStack soaking = vat.items().get(0);
            Hide hide = hideOf(soaking);
            if (soaking.isEmpty() || hide == null) {
                say(player, "tanning_pit_" + liquor.name().toLowerCase(java.util.Locale.ROOT));
                return InteractionResult.SUCCESS;
            }
            Hide result = TanningRules.result(liquor, hide, vat.elapsed());
            if (result == hide && !player.isShiftKeyDown()) {
                long left = Math.max(0, liquor.ticks() - vat.elapsed());
                say(player, "pit_soaking", (left + TanningRules.TICKS_PER_DAY - 1) / TanningRules.TICKS_PER_DAY);
                return InteractionResult.SUCCESS;
            }
            KnappingMenu.give(player, new ItemStack(itemOf(result), soaking.getCount()));
            vat.clear();
            if (result != hide && liquor != Liquor.WATER) {
                vat.setMode(""); // 灰浆、鞣液用一批就乏了
            }
            return InteractionResult.SUCCESS;
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof VatBlockEntity vat) {
                Containers.dropContents(level, pos, vat.items());
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /** 凑够四份原料出一件成品的手工设备：织机（线 → 布）、榨机（亚麻籽 → 油）。 */
    public static final class BatchBlock extends FacingBlock {
        public static final int BATCH = 4;
        public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, BATCH);
        /** 这一批装的是哪种料：0 是老料（线、油籽），其余按登记次序。旧存档读入按 0。 */
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 2);
        /** 扩展点：织机也织别的纱（聚合物模块的尼龙纱、芳纶纱）。一批只装一种。 */
        private static final java.util.List<Weave> WEAVES = new java.util.concurrent.CopyOnWriteArrayList<>();

        public record Weave(Supplier<? extends Item> input, Supplier<ItemStack> output) {}

        public static void registerWeave(Supplier<? extends Item> input, Supplier<ItemStack> output) {
            if (WEAVES.size() >= KIND.getPossibleValues().size() - 1) {
                throw new IllegalStateException("the loom's kind property has no room left");
            }
            WEAVES.add(new Weave(input, output));
        }

        private final Supplier<? extends Item> input;
        private final Supplier<ItemStack> output;

        public BatchBlock(Properties properties, VoxelShape north, Supplier<? extends Item> input, Supplier<ItemStack> output) {
            super(properties, north);
            this.input = input;
            this.output = output;
            registerDefaultState(defaultBlockState().setValue(FILL, 0).setValue(KIND, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(FILL, KIND);
        }

        /** 手里的东西算第几种料；装不进返回 -1。登记的纱只有织机认。 */
        private int kindOf(ItemStack stack) {
            if (stack.is(input.get()) || (this == LifeModule.OIL_PRESS.get() && stack.is(LifeGaps.OIL_SEEDS))) return 0;
            if (this == LifeModule.HAND_LOOM.get()) {
                for (int i = 0; i < WEAVES.size(); i++) {
                    if (stack.is(WEAVES.get(i).input().get())) return i + 1;
                }
            }
            return -1;
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            int fill = state.getValue(FILL);
            int kind = kindOf(stack);
            // 开了头就得用同一种料织完
            // 榨油一格要装一把籽：十二件籽才榨得出一件油那么多（life.Tallow.PRESSED_MOL）；织机照旧一格一件。
            int each = this == LifeModule.OIL_PRESS.get() ? Tallow.SEEDS_PER_FILL : 1;
            if (fill >= BATCH || kind < 0 || (fill > 0 && kind != state.getValue(KIND)) || stack.getCount() < each) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!allowed(player, level, pos)) {
                return ItemInteractionResult.FAIL;
            }
            if (!level.isClientSide()) {
                stack.consume(each, player);
                level.setBlock(pos, state.setValue(FILL, fill + 1).setValue(KIND, kind), 3);
                level.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.5F, 1.2F);
            }
            return itemDone(level);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (state.getValue(FILL) < BATCH) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide()) {
                int kind = state.getValue(KIND);
                level.setBlock(pos, state.setValue(FILL, 0).setValue(KIND, 0), 3);
                KnappingMenu.give(player, kind == 0 ? output.get() : WEAVES.get(kind - 1).output().get());
            }
            return done(level);
        }

        @Override
        protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
            if (!state.is(newState.getBlock()) && state.getValue(FILL) > 0) {
                int kind = state.getValue(KIND);
                Item loaded = kind == 0 ? input.get() : WEAVES.get(kind - 1).input().get();
                int each = this == LifeModule.OIL_PRESS.get() ? Tallow.SEEDS_PER_FILL : 1;
                Block.popResource(level, pos, new ItemStack(loaded, state.getValue(FILL) * each));
            }
            super.onRemove(state, level, pos, newState, moved);
        }
    }

    /**
     * 油灯：添一份动物脂或植物油，烧完为止。亮多久不是写死的，是那份油的热量除以灯的功率
     * （{@link Tallow#lampTicks}）：一件牛油正好一天，别的油按它自己有多少。
     */
    public static final class OilLampBlock extends SmallBlock {
        public static final BooleanProperty LIT = BlockStateProperties.LIT;
        /** 没记成分的油（旧存档、别的模组的）按一天。 */
        public static final int BURN_TICKS = 24000;

        public OilLampBlock(Properties properties) {
            super(properties, Block.box(4, 0, 3, 12, 4, 12));
            registerDefaultState(stateDefinition.any().setValue(LIT, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(LIT);
        }

        public static boolean isOil(ItemStack stack) {
            return stack.is(LifeModule.TALLOW.get()) || stack.is(LifeModule.PLANT_OIL.get());
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                Player player, InteractionHand hand, BlockHitResult hit) {
            if (state.getValue(LIT) || !isOil(stack)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                int ticks = Tallow.lampTicks(stack);
                stack.consume(1, player);
                level.setBlock(pos, state.setValue(LIT, true), 3);
                level.scheduleTick(pos, this, Math.max(1, ticks));
            }
            return itemDone(level);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(LIT)) level.setBlock(pos, state.setValue(LIT, false), 3);
        }
    }

    private LifeBlocks() {}
}
