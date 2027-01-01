package com.trtr.life;

import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.module.Module;
import com.trtr.power.PowerRecipes;
import com.trtr.process.Freshness;
import com.trtr.process.ProtectionRules.Gear;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * docs/020 里"设计里有、没有做的"那一批：捕鱼、新作物与水田、打谷、水磨、灌渠、毡与帆布、石棉布、纺车、
 * 奶制品、皮褥、冰窖、封存与煎炒、防护装备、金属犁镰。每样都取最简单而合乎正文数值的做法；正文没给的数写在 034。
 */
@Module
public final class LifeGaps {
    private static final net.neoforged.neoforge.registries.DeferredRegister.Items I = TRTRItems.ITEMS;
    private static final net.neoforged.neoforge.registries.DeferredRegister.Blocks B = TRTRBlocks.BLOCKS;

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    /** 鞣池浸灰用的石灰：农用石灰，加上石灰模块的石灰浆、石灰膏、熟石灰。 */
    public static final TagKey<Item> TANNING_LIME = itemTag("tanning_lime");
    /** 能进楔式榨机的油料：亚麻籽、油菜籽、芝麻。 */
    public static final TagKey<Item> OIL_SEEDS = itemTag("oil_seeds");
    /** 带壳的谷物：连枷、捣矿机脱粒，磨盘磨粉。 */
    public static final TagKey<Item> GRAIN = itemTag("grain");
    public static final TagKey<Item> COOKED_MEAT = itemTag("cooked_meat");

    private static DeferredItem<Item> item(String name) {
        return I.registerItem(name, Item::new);
    }

    private static DeferredItem<Item> food(String name, int nutrition, float saturation) {
        return I.registerItem(name, Item::new, new Item.Properties()
                .food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build()));
    }

    private static BlockBehaviour.Properties cropProperties() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().randomTicks().instabreak()
                .sound(SoundType.CROP).pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties wood(float strength) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(strength).sound(SoundType.WOOD).noOcclusion();
    }

    // ================= 作物 =================

    /** 水稻：只在水田里长（脚下的耕地湿透，且四邻至少一格是水）；产量最高。 */
    public static final class RiceCropBlock extends LifeBlocks.LifeCropBlock {
        public RiceCropBlock(Properties properties, Supplier<Item> seed) {
            super(properties, seed);
        }

        public static boolean paddy(LevelReader level, BlockPos crop) {
            BlockPos soil = crop.below();
            BlockState farmland = level.getBlockState(soil);
            if (!farmland.hasProperty(FarmBlock.MOISTURE) || farmland.getValue(FarmBlock.MOISTURE) < FarmBlock.MAX_MOISTURE) {
                return false;
            }
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (level.getFluidState(soil.relative(side)).is(FluidTags.WATER)) return true;
            }
            return false;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (paddy(level, pos)) super.randomTick(state, level, pos, random);
        }
    }

    /** 棉：只在暖区长。真实棉区的北界在年均温十四五度的地方；高山上也冷得长不起来。 */
    public static final class CottonCropBlock extends LifeBlocks.LifeCropBlock {
        public static final double WARM_K = 288;

        public static boolean warm(Level level, BlockPos pos) {
            return com.trtr.fluid.Atmosphere.dailyK(level, pos) >= WARM_K;
        }

        public CottonCropBlock(Properties properties, Supplier<Item> seed) {
            super(properties, seed);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (warm(level, pos)) super.randomTick(state, level, pos, random);
        }
    }

    public static final DeferredBlock<RiceCropBlock> RICE_CROP = B.register("rice",
            () -> new RiceCropBlock(cropProperties(), () -> LifeGaps.RICE.get()));
    public static final DeferredBlock<CottonCropBlock> COTTON_CROP = B.register("cotton",
            () -> new CottonCropBlock(cropProperties(), () -> LifeGaps.COTTON_SEEDS.get()));
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> MILLET_CROP = B.register("millet",
            () -> new LifeBlocks.LifeCropBlock(cropProperties(), () -> LifeGaps.MILLET.get()));
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> RAPESEED_CROP = B.register("rapeseed",
            () -> new LifeBlocks.LifeCropBlock(cropProperties(), () -> LifeGaps.RAPESEED.get()));
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> SESAME_CROP = B.register("sesame",
            () -> new LifeBlocks.LifeCropBlock(cropProperties(), () -> LifeGaps.SESAME.get()));
    public static final DeferredBlock<LifeBlocks.LifeCropBlock> SUGAR_BEET_CROP = B.register("sugar_beet",
            () -> new LifeBlocks.LifeCropBlock(cropProperties(), () -> LifeGaps.SUGAR_BEET.get()));

    private static DeferredItem<Item> seed(String name, Supplier<? extends Block> crop) {
        return I.register(name, () -> new ItemNameBlockItem(crop.get(), new Item.Properties()));
    }

    public static final DeferredItem<Item> RICE = seed("rice", RICE_CROP);
    public static final DeferredItem<Item> COTTON_SEEDS = seed("cotton_seeds", COTTON_CROP);
    public static final DeferredItem<Item> COTTON = item("cotton_fiber");
    public static final DeferredItem<Item> MILLET = seed("millet", MILLET_CROP);
    public static final DeferredItem<Item> RAPESEED = seed("rapeseed", RAPESEED_CROP);
    public static final DeferredItem<Item> SESAME = seed("sesame", SESAME_CROP);
    public static final DeferredItem<Item> SUGAR_BEET = seed("sugar_beet", SUGAR_BEET_CROP);

    // ================= 打谷、磨 =================

    /** 脱了粒的麦子：和麦穗一样重，打下来的秸秆另给一束。 */
    public static final DeferredItem<Item> THRESHED_GRAIN = item("threshed_grain");
    public static final DeferredItem<Item> FLAIL = I.registerItem("flail", LifeItems.PlainTool::new,
            new Item.Properties().durability(96));
    public static final int THRESH_PER_SWING = 4;

    /** 打谷场：拿连枷右键，另一只手里的谷物一次脱 4 份，另得一束秸秆。 */
    public static final class ThreshingFloorBlock extends Block {
        private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 2, 16);

        public ThreshingFloorBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            ItemStack grain = player.getItemInHand(LifeItems.other(hand));
            if (!stack.is(FLAIL.get()) || !grain.is(Items.WHEAT)) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide() && !player.getCooldowns().isOnCooldown(stack.getItem())) {
                int count = Math.min(THRESH_PER_SWING, grain.getCount());
                grain.consume(count, player);
                KnappingMenu.give(player, new ItemStack(THRESHED_GRAIN.get(), count));
                KnappingMenu.give(player, new ItemStack(TRTRItems.GRASS_BUNDLE.get()));
                player.getCooldowns().addCooldown(stack.getItem(), 10);
                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                level.playSound(null, pos, SoundEvents.GRASS_HIT, SoundSource.BLOCKS, 0.8F, 0.8F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
    }

    public static final DeferredBlock<ThreshingFloorBlock> THRESHING_FLOOR = B.register("threshing_floor",
            () -> new ThreshingFloorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(1.0F)
                    .sound(SoundType.PACKED_MUD).noOcclusion()));

    // ================= 捕鱼 =================

    /** 骨钩：对着水右键，五秒一竿，四成上钩（按水体污染打折）。 */
    public static final class FishHookItem extends LifeItems.PlainTool {
        public static final int COOLDOWN = 100;
        public static final double CHANCE = 0.4;

        public FishHookItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack hook = player.getItemInHand(hand);
            BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
                return InteractionResultHolder.pass(hook);
            }
            if (!level.isClientSide() && !player.getCooldowns().isOnCooldown(this)) {
                player.getCooldowns().addCooldown(this, COOLDOWN);
                if (level.random.nextDouble() < CHANCE * com.trtr.environment.Pollution.fishFactor(level, hit.getBlockPos())) {
                    KnappingMenu.give(player, com.trtr.environment.MercuryTaint.fromWater(new ItemStack(fishOf(level, hit.getBlockPos())), level, hit.getBlockPos()));
                }
                hook.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_SPLASH, SoundSource.PLAYERS, 0.4F, 1.2F);
            }
            return InteractionResultHolder.sidedSuccess(hook, level.isClientSide());
        }
    }

    static Item fishOf(Level level, BlockPos pos) {
        return level.getBiome(pos).is(BiomeTags.IS_RIVER) ? Items.SALMON : Items.COD;
    }

    /** 鱼梁：木桩插在流水里（四邻要有流动的水），鱼自己进来，至多攒 4 条，空手收。 */
    public static final class FishWeirBlock extends Block {
        public static final IntegerProperty FISH = IntegerProperty.create("fish", 0, 4);
        /** 每个随机刻进一条鱼的概率（约 4～5 分钟一条），再乘水体的鱼量。 */
        public static final double CHANCE = 0.25;
        private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 14, 15);

        public FishWeirBlock(Properties properties) {
            super(properties);
            registerDefaultState(stateDefinition.any().setValue(FISH, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FISH);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        public static boolean inStream(ServerLevel level, BlockPos pos) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (com.trtr.water.Waters.running(level, pos.relative(side))) return true;
            }
            return false;
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(FISH) < 4 && inStream(level, pos)
                    && random.nextDouble() < CHANCE * com.trtr.environment.Pollution.fishFactor(level, pos)) {
                level.setBlock(pos, state.setValue(FISH, state.getValue(FISH) + 1), 3);
            }
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            int fish = state.getValue(FISH);
            if (fish > 0 && !level.isClientSide()) {
                KnappingMenu.give(player, com.trtr.environment.MercuryTaint.fromWater(new ItemStack(fishOf(level, pos), fish), level, pos));
                level.setBlock(pos, state.setValue(FISH, 0), 3);
            }
            return fish > 0 ? InteractionResult.sidedSuccess(level.isClientSide()) : InteractionResult.PASS;
        }
    }

    public static final DeferredItem<FishHookItem> BONE_FISH_HOOK = I.registerItem("bone_fish_hook", FishHookItem::new,
            new Item.Properties().durability(32));
    public static final DeferredBlock<FishWeirBlock> FISH_WEIR = B.register("fish_weir",
            () -> new FishWeirBlock(wood(1.0F).randomTicks()));

    // ================= 灌渠 =================

    /**
     * 灌渠：从贴着它的水里引水，一格一格往前送；有水的渠算水，周围 4 格的耕地照常湿润。
     * 土渠渗漏，每格掉 3 档（引出 5 格）；三合土或陶管衬过的每格掉 1 档（15 格）。
     */
    public static class ChannelBlock extends Block {
        public static final IntegerProperty REACH = IntegerProperty.create("reach", 0, 15);
        private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(0, 3, 0, 16, 10, 2),
                Block.box(0, 3, 14, 16, 10, 16), Block.box(0, 3, 2, 2, 10, 14), Block.box(14, 3, 2, 16, 10, 14));
        private final int loss;

        public ChannelBlock(Properties properties, int loss) {
            super(properties);
            this.loss = loss;
            registerDefaultState(stateDefinition.any().setValue(REACH, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(REACH);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        protected FluidState getFluidState(BlockState state) {
            return state.getValue(REACH) > 0 ? Fluids.WATER.getFlowing(4, false) : Fluids.EMPTY.defaultFluidState();
        }

        /** 这一格该有几档水：四邻里最足的那一份减去本渠的渗漏。 */
        public int reachAt(LevelReader level, BlockPos pos) {
            int best = 0;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockState neighbour = level.getBlockState(pos.relative(side));
                if (neighbour.getBlock() instanceof ChannelBlock) {
                    best = Math.max(best, neighbour.getValue(REACH));
                } else if (neighbour.getFluidState().is(FluidTags.WATER)) {
                    best = 16;
                }
            }
            return Math.max(0, Math.min(15, best - loss));
        }

        private void settle(Level level, BlockPos pos, BlockState state) {
            int reach = reachAt(level, pos);
            if (reach != state.getValue(REACH)) {
                level.setBlock(pos, state.setValue(REACH, reach), 3);
            }
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
            if (!level.isClientSide()) settle(level, pos, state);
        }

        /** 一格渠一天漏掉的水：夯土渠底每天渗十厘米，衬过的三厘米（一格一平方米）。庄稼用掉的由 {@link Soils} 按块地取。 */
        private double lostPerDayMb() {
            return loss > 1 ? 100 : 30;
        }

        /** 平均每 68 秒轮到一次：把这些天漏掉的水从上游的水里扣掉。上游干了，渠也就干了。 */
        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (state.getValue(REACH) > 0) com.trtr.water.Waters.draw(level, pos, lostPerDayMb() * 68.27 / 1200);
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
            if (!level.isClientSide()) settle(level, pos, state);
        }
    }

    /** 分水闸：渠上的一道板。拉起来水过去，放下去那一头就断水；红石也管得动。浇哪块、歇哪块、什么时候灌，由它定。 */
    public static final class SluiceGateBlock extends ChannelBlock {
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty OPEN =
                net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        public static final net.minecraft.world.level.block.state.properties.BooleanProperty POWERED =
                net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED;

        public SluiceGateBlock(Properties properties, int loss) {
            super(properties, loss);
            registerDefaultState(defaultBlockState().setValue(OPEN, true).setValue(POWERED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(OPEN, POWERED);
        }

        @Override
        public int reachAt(LevelReader level, BlockPos pos) {
            return level.getBlockState(pos).getOptionalValue(OPEN).orElse(true) ? super.reachAt(level, pos) : 0;
        }

        private void set(Level level, BlockPos pos, BlockState state) {
            level.setBlock(pos, state, 3);
            level.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.7F, 0.8F);
            neighborChanged(state, level, pos, this, pos, false);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!LifeBlocks.allowed(player, level, pos)) return InteractionResult.PASS;
            if (!level.isClientSide()) set(level, pos, state.cycle(OPEN));
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override
        protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
            boolean powered = level.hasNeighborSignal(pos);
            if (!level.isClientSide() && powered != state.getValue(POWERED)) {
                set(level, pos, state.setValue(POWERED, powered).setValue(OPEN, powered));
                return;
            }
            super.neighborChanged(level.getBlockState(pos), level, pos, block, from, moved);
        }
    }

    public static final DeferredBlock<ChannelBlock> IRRIGATION_CHANNEL = B.register("irrigation_channel",
            () -> new ChannelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.6F).sound(SoundType.GRAVEL)
                    .randomTicks().noOcclusion(), 3));
    public static final DeferredBlock<ChannelBlock> LINED_CHANNEL = B.register("lined_irrigation_channel",
            () -> new ChannelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(1.5F).sound(SoundType.STONE)
                    .randomTicks().noOcclusion(), 1));

    public static final DeferredBlock<SluiceGateBlock> SLUICE_GATE = B.register("sluice_gate",
            () -> new SluiceGateBlock(wood(1.0F).noOcclusion().randomTicks(), 1));
    public static final DeferredBlock<DrainTileBlock> DRAIN_TILE = B.register("drain_tile",
            () -> new DrainTileBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.8F).sound(SoundType.GRAVEL)));

    // ================= 纺织 =================

    public static final DeferredItem<Item> FELT = item("felt");
    public static final DeferredItem<Item> CANVAS = item("canvas");
    /** 石棉：没有矿点，行商带来（标签 trtr:materials/asbestos 的替身）。 */
    public static final DeferredItem<Item> ASBESTOS_FIBRE = item("asbestos_fibre");
    public static final DeferredItem<Item> ASBESTOS_CLOTH = item("asbestos_cloth");

    /** 纺车：拿纤维右键，比纺锤多出一份（亚麻、棉 2 线，羊毛 3 线，麻 2 绳）。 */
    public static final class SpinningWheelBlock extends FacingBlock {
        public SpinningWheelBlock(Properties properties) {
            super(properties, Block.box(2, 0, 0, 14, 15, 16));
        }

        public static ItemStack spun(ItemStack fibre) {
            ItemStack byHand = LifeItems.SpindleItem.spun(fibre);
            return byHand.isEmpty() ? byHand : byHand.copyWithCount(byHand.getCount() + 1);
        }

        @Override
        protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                InteractionHand hand, BlockHitResult hit) {
            ItemStack result = spun(stack);
            if (result.isEmpty()) {
                return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            }
            if (!level.isClientSide()) {
                stack.consume(1, player);
                KnappingMenu.give(player, result);
                level.playSound(null, pos, SoundEvents.WOOL_HIT, SoundSource.BLOCKS, 0.6F, 1.3F);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide());
        }
    }

    public static final DeferredBlock<SpinningWheelBlock> SPINNING_WHEEL = B.register("spinning_wheel",
            () -> new SpinningWheelBlock(wood(1.0F)));

    // ================= 食物 =================

    /** 一木桶奶（{@link MilkPails}）。 */
    public static final DeferredItem<Item> WOODEN_MILK_BUCKET = I.registerItem("wooden_milk_bucket", MilkPails.MilkItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> BUTTER = food("butter", 3, 0.8F);
    public static final DeferredItem<Item> CHEESE = food("cheese", 5, 0.7F);
    /** 一件面粉烙一张，三百多克：两点饱食。 */
    public static final DeferredItem<Item> FLATBREAD = food("flatbread", 2, 0.5F);
    public static final DeferredItem<Item> FRIED_MEAT = food("fried_meat", 8, 0.9F);
    /** 油封在陶缸里的熟肉：放 200 天，吃完还缸。铅釉的缸会溶出铅。 */
    public static final DeferredItem<Item> POTTED_MEAT = I.registerItem("potted_meat", Item::new, new Item.Properties().stacksTo(16)
            .food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.8F).build()));
    /** 吃一罐铅釉缸里的肉增加的铅负荷（阈值 60）。 */
    public static final double LEAD_PER_POTTED_MEAL = 15;

    private static boolean isFat(ItemStack stack) {
        return stack.is(LifeModule.TALLOW.get()) || stack.is(LifeModule.PLANT_OIL.get());
    }

    /** 陶缸 + 熟肉 + 油脂 → 封存的肉；缸上的釉记在成品上。 */
    public static final class Potting extends CustomRecipe {
        public Potting(CraftingBookCategory category) {
            super(category);
        }

        private static ItemStack crock(CraftingInput input) {
            ItemStack crock = ItemStack.EMPTY;
            int meat = 0, fat = 0;
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (stack.is(com.trtr.lime.LimeModule.CROCK.get()) && crock.isEmpty() && com.trtr.lime.CrockItem.lime(stack) == 0) {
                    crock = stack;
                } else if (stack.is(COOKED_MEAT)) {
                    meat++;
                } else if (isFat(stack)) {
                    fat++;
                } else {
                    return ItemStack.EMPTY;
                }
            }
            return meat == 1 && fat == 1 ? crock : ItemStack.EMPTY;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !crock(input).isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack crock = crock(input);
            if (crock.isEmpty()) return ItemStack.EMPTY;
            ItemStack potted = new ItemStack(POTTED_MEAT.get());
            String glaze = crock.get(com.trtr.lime.LimeModule.GLAZE.get());
            if (glaze != null) potted.set(com.trtr.lime.LimeModule.GLAZE.get(), glaze);
            return Perishables.made(potted, input.items());
        }

        @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 3; }
        @Override public RecipeSerializer<?> getSerializer() { return POTTING.get(); }
    }

    /** 铁锅 + 生肉 + 油脂 → 煎肉；锅留下。 */
    public static final class Frying extends CustomRecipe {
        public Frying(CraftingBookCategory category) {
            super(category);
        }

        private static boolean isPot(ItemStack stack) {
            return Provisions.isPot(stack);
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            int pot = 0, meat = 0, fat = 0;
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (isPot(stack)) pot++;
                else if (stack.is(LifeModule.RAW_MEAT)) meat++;
                else if (isFat(stack)) fat++;
                else return false;
            }
            return pot == 1 && meat == 1 && fat == 1;
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return Perishables.made(new ItemStack(FRIED_MEAT.get()), input.items());
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
            for (int slot = 0; slot < input.size(); slot++) {
                if (isPot(input.getItem(slot))) left.set(slot, input.getItem(slot).copyWithCount(1));
            }
            return left;
        }

        @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 3; }
        @Override public RecipeSerializer<?> getSerializer() { return FRYING.get(); }
    }

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Potting>> POTTING =
            TRTRRecipes.SERIALIZERS.register("potting", () -> new SimpleCraftingRecipeSerializer<>(Potting::new));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Frying>> FRYING =
            TRTRRecipes.SERIALIZERS.register("frying", () -> new SimpleCraftingRecipeSerializer<>(Frying::new));

    /**
     * 冰窖（冰箱）：九格。里面有冰时是冰水的温度，食物就照那个温度变（{@link Larder}），保质期是常温的十倍；冰漏进多少热化多少。
     */
    public static final class IceBoxBlock extends LifeBlocks.StorageBlock implements Larder.Cellar {
        /** 还没化满一块的零头。 */
        private static final String THAWED = "trtrThawed";

        public IceBoxBlock(Properties properties) {
            super(properties, 9);
        }

        public static boolean isIce(ItemStack stack) {
            return stack.is(Items.ICE) || stack.is(Items.PACKED_ICE) || stack.is(Items.SNOW_BLOCK);
        }

        /** 里面还有冰。 */
        public static boolean stocked(Level level, BlockPos pos) {
            return level.getBlockEntity(pos) instanceof LifeBlockEntities.StorageBlockEntity box && ice(box) > 0;
        }

        private static int ice(LifeBlockEntities.StorageBlockEntity box) {
            int ice = 0;
            for (int slot = 0; slot < box.getContainerSize(); slot++) {
                if (isIce(box.getItem(slot))) ice += box.getItem(slot).getCount();
            }
            return ice;
        }

        /** 打开看一眼也把账结清，化了几块当场就对得上。 */
        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (level instanceof ServerLevel server && level.getBlockEntity(pos) != null) Larder.visit(server, level.getBlockEntity(pos));
            return super.useWithoutItem(state, level, pos, player, hit);
        }

        /** 这段日子化掉该化的冰；有冰的那几天里面是冰水的温度，冰不够撑满，后面的日子就是外面的气温。 */
        @Override
        public double meanRate(ServerLevel level, BlockEntity holder, double days, double outsideK) {
            double natural = Freshness.rate(outsideK);
            if (!(holder instanceof LifeBlockEntities.StorageBlockEntity box) || days <= 0) return natural;
            int ice = ice(box);
            double melt = meltPerDay(outsideK);
            double cold = ice == 0 ? 0 : melt <= 0 ? days : Math.min(days, (ice - holder.getPersistentData().getDouble(THAWED)) / melt);
            double thawed = holder.getPersistentData().getDouble(THAWED) + cold * melt;
            int melted = (int) Math.floor(thawed + 1e-9);
            holder.getPersistentData().putDouble(THAWED, Math.max(0, thawed - melted));
            for (int slot = 0; slot < box.getContainerSize() && melted > 0; slot++) {
                if (!isIce(box.getItem(slot))) continue;
                int here = Math.min(melted, box.getItem(slot).getCount());
                box.getItem(slot).shrink(here);
                melted -= here;
                box.setChanged();
            }
            double inside = Math.min(natural, Freshness.rate(com.trtr.process.Refrigeration.ICE_CELLAR_K));
            return (inside * cold + natural * (days - cold)) / days;
        }

        /** 一天化掉几块冰：漏进来的热和里外温差成正比，平原上一天一块，冰天雪地里不化。 */
        private static double meltPerDay(double outsideK) {
            double mild = com.trtr.process.AirTemperature.meanK(0.8);
            return Math.max(0, (outsideK - 273) / (mild - 273));
        }
    }

    public static final DeferredBlock<IceBoxBlock> ICE_BOX = B.register("ice_box", () -> new IceBoxBlock(wood(1.5F)));

    // ================= 住、畜牧 =================

    /** 皮褥：能睡，而且设重生点（草铺不设）。 */
    public static final class BedrollBlock extends LifeBlocks.GrassBedBlock {
        public BedrollBlock(Properties properties) {
            super(properties);
        }

        @Override
        public Optional<ServerPlayer.RespawnPosAngle> getRespawnPosition(BlockState state, EntityType<?> type, LevelReader level,
                BlockPos pos, float orientation) {
            return Optional.of(ServerPlayer.RespawnPosAngle.of(Vec3.atBottomCenterOf(pos.above()), pos));
        }
    }

    public static final DeferredBlock<BedrollBlock> BEDROLL = B.register("bedroll",
            () -> new BedrollBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(0.3F).sound(SoundType.WOOL)
                    .noOcclusion().pushReaction(PushReaction.DESTROY)));
    /** 盐块：放在圈里，5 格内的牲畜繁殖冷却减半（6000 → 3000 刻）。 */
    public static final DeferredBlock<Block> SALT_LICK = B.register("salt_lick", () -> com.trtr.block.OpenModel.plain(
            BlockBehaviour.Properties.of().mapColor(MapColor.QUARTZ).strength(0.8F).sound(SoundType.CALCITE).noOcclusion()));
    public static final int SALT_LICK_RANGE = 5;
    public static final int SALTED_BREEDING_COOLDOWN = 3000;

    // ================= 工具与防护 =================

    /** 黑曜石片：比燧石锋利（刮皮、削骨快一倍），更脆（16 次）。 */
    public static final DeferredItem<Item> OBSIDIAN_FLAKE = I.registerItem("obsidian_flake", LifeItems.PlainTool::new,
            new Item.Properties().durability(16));
    public static final DeferredItem<LifeItems.PloughItem> COPPER_PLOUGH = I.registerItem("copper_plough",
            properties -> new LifeItems.PloughItem(properties, 7), new Item.Properties().durability(180));
    public static final DeferredItem<LifeItems.PloughItem> IRON_PLOUGH = I.registerItem("iron_plough",
            properties -> new LifeItems.PloughItem(properties, 9), new Item.Properties().durability(350));
    public static final DeferredItem<LifeItems.SickleItem> IRON_SICKLE = I.register("iron_sickle",
            () -> new LifeItems.SickleItem(com.trtr.forge.ForgeModule.IRON_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(com.trtr.forge.ForgeModule.IRON_TIER, 1.0F, -2.0F)), 2));
    public static final DeferredItem<LifeItems.GearItem> FILTER_MASK = I.register("filter_mask",
            () -> new LifeItems.GearItem(new Item.Properties().durability(300), EquipmentSlot.HEAD, Gear.FILTER_MASK));
    public static final DeferredItem<LifeItems.GearItem> WAXED_APRON = I.register("waxed_apron",
            () -> new LifeItems.GearItem(new Item.Properties().durability(80), EquipmentSlot.LEGS, Gear.WAXED_APRON));
    /** 护目镜：戴在头上，进标签 trtr:protective/goggles。挡炉火和电弧的强光、碎石屑和碱液（见 {@link EyeHazards}）。 */
    public static final DeferredItem<LifeItems.GearItem> GOGGLES = I.register("goggles",
            () -> new LifeItems.GearItem(new Item.Properties().durability(120), EquipmentSlot.HEAD, Gear.GOGGLES));

    public static final DeferredItem<BlockItem> THRESHING_FLOOR_ITEM = I.registerSimpleBlockItem(THRESHING_FLOOR);
    public static final DeferredItem<BlockItem> FISH_WEIR_ITEM = I.registerSimpleBlockItem(FISH_WEIR);
    public static final DeferredItem<BlockItem> IRRIGATION_CHANNEL_ITEM = I.registerSimpleBlockItem(IRRIGATION_CHANNEL);
    public static final DeferredItem<BlockItem> LINED_CHANNEL_ITEM = I.registerSimpleBlockItem(LINED_CHANNEL);
    public static final DeferredItem<BlockItem> SLUICE_GATE_ITEM = I.registerSimpleBlockItem(SLUICE_GATE);
    public static final DeferredItem<BlockItem> DRAIN_TILE_ITEM = I.registerSimpleBlockItem(DRAIN_TILE);
    public static final DeferredItem<BlockItem> SPINNING_WHEEL_ITEM = I.registerSimpleBlockItem(SPINNING_WHEEL);
    public static final DeferredItem<BlockItem> ICE_BOX_ITEM = I.registerSimpleBlockItem(ICE_BOX);
    public static final DeferredItem<BlockItem> BEDROLL_ITEM = I.registerSimpleBlockItem(BEDROLL);
    public static final DeferredItem<BlockItem> SALT_LICK_ITEM = I.registerSimpleBlockItem(SALT_LICK);

    /** 有一行说明的物品（tooltip.trtr.&lt;id&gt;，由 generate_x_life_data.py 写）。 */
    public static final Set<String> DESCRIBED = Set.of("rice", "cotton_seeds", "millet", "rapeseed", "sesame", "sugar_beet",
            "threshed_grain", "flail", "threshing_floor", "bone_fish_hook", "fish_weir", "irrigation_channel",
            "lined_irrigation_channel", "felt", "canvas", "asbestos_fibre", "asbestos_cloth", "spinning_wheel", "wooden_milk_bucket", "butter",
            "cheese", "potted_meat", "fried_meat", "ice_box", "bedroll", "salt_lick", "obsidian_flake", "copper_plough",
            "iron_plough", "iron_sickle", "filter_mask", "waxed_apron", "goggles");

    public static void init(IEventBus modBus) {
        // 手磨、水磨都是一件麦子一件全麦粉，重量不多不少（process.Milling）；水磨快，不用人推。白面、次粉、麸皮要过筛粉箱。
        Quern.register(() -> THRESHED_GRAIN.get(), () -> new ItemStack(LifeModule.FLOUR.get()));
        PowerRecipes.registerMilling(stack -> stack.is(THRESHED_GRAIN.get()) || stack.is(Items.WHEAT) ? new ItemStack(LifeModule.FLOUR.get()) : null);
        // 水力打谷（M3c）：捣矿机的捣杆就是水碓，麦穗进去脱粒。
        PowerRecipes.registerStamping(stack -> stack.is(Items.WHEAT) ? new ItemStack(THRESHED_GRAIN.get()) : null);

        MilkPails.init();
        Perishables.register(BUTTER, Freshness.Kind.DRIED);
        Perishables.register(CHEESE, Freshness.Kind.SALTED);
        Perishables.register(FRIED_MEAT, Freshness.Kind.COOKED);
        Perishables.register(POTTED_MEAT, Freshness.Kind.POTTED);
    }

    private LifeGaps() {}
}
