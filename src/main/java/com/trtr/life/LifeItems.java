package com.trtr.life;

import com.trtr.TRTRItems;
import com.trtr.bronze.JarItem;
import com.trtr.crafting.KnappingMenu;
import com.trtr.item.FireDrillItem;
import com.trtr.process.ProtectionRules.Gear;
import com.trtr.process.StoneAge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Equipable;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.SimpleTier;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** 生活模块的物品行为（docs/020）。 */
public final class LifeItems {
    // TieredItem takes its durability from the tier, whatever Properties.durability says: one tier per tool.
    private static Tier tier(net.minecraft.tags.TagKey<Block> incorrect, int uses, float speed) {
        return new SimpleTier(incorrect, uses, speed, 0.0F, 0, () -> Ingredient.EMPTY);
    }

    public static final Tier HAND_AXE_TIER = tier(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 60, 1.5F);
    public static final Tier SPEAR_TIER = tier(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 48, 2.0F);
    public static final Tier ROUGH_STONE_TIER = tier(BlockTags.INCORRECT_FOR_STONE_TOOL, StoneAge.ROUGH_AXE_DURABILITY,
            StoneAge.ROUGH_AXE_SPEED);
    public static final Tier GROUND_STONE_TIER = tier(BlockTags.INCORRECT_FOR_STONE_TOOL, StoneAge.GROUND_AXE_DURABILITY,
            StoneAge.GROUND_AXE_SPEED);
    public static final Tier DIGGING_STICK_TIER = tier(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 40, 1.5F);
    public static final Tier SICKLE_TIER = tier(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 64, 2.0F);
    /** 骨铲：比挖掘棒耐用、快一点（docs/020 骨器）。 */
    public static final Tier BONE_SHOVEL_TIER = tier(BlockTags.INCORRECT_FOR_WOODEN_TOOL, 90, 2.0F);

    static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    static boolean isLitCampfire(BlockState state) {
        return state.is(BlockTags.CAMPFIRES) && state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT);
    }

    /** 只有耐久的工具：刮削器。 */
    public static class PlainTool extends Item {
        public PlainTool(Properties properties) {
            super(properties);
        }

        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }

    /** 手斧：不需柄的万用工具，砍、挖、割都行但都慢。 */
    public static final class HandAxeItem extends AxeItem {
        public static final float SPEED = 1.5F;

        public HandAxeItem(Properties properties) {
            super(HAND_AXE_TIER, properties);
        }

        private static boolean works(BlockState state) {
            return state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL)
                    || state.is(BlockTags.MINEABLE_WITH_HOE) || state.is(BlockTags.SWORD_EFFICIENT);
        }

        @Override public float getDestroySpeed(ItemStack stack, BlockState state) { return works(state) ? SPEED : 1.0F; }
        @Override public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) { return works(state); }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }

    /** 石斧（粗、磨制共用）：耐久和砍伐速度由各自的 Tier 定。 */
    public static class StoneAxeItem extends AxeItem {
        public StoneAxeItem(Tier tier, Properties properties) {
            super(tier, properties);
        }

        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }

    /** 粗石斧：在砂岩上加水打磨（按住右键）两分钟，成磨制石斧。进度记在物品上，可以分几次磨。 */
    public static final class RoughStoneAxeItem extends StoneAxeItem {
        private static final String TARGET = "trtr:grind_target";
        private static final int STEP = 20;
        public static final int WATER_RANGE = 2;

        public RoughStoneAxeItem(Properties properties) {
            super(ROUGH_STONE_TIER, properties);
        }

        public static boolean isGrindstone(BlockState state) {
            return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().contains("sandstone");
        }

        public static boolean waterNearby(Level level, BlockPos pos) {
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-WATER_RANGE, -1, -WATER_RANGE),
                    pos.offset(WATER_RANGE, 1, WATER_RANGE))) {
                if (level.getFluidState(near).is(FluidTags.WATER)) return true;
            }
            return false;
        }

        public static int progress(ItemStack stack) {
            return stack.getOrDefault(LifeModule.GRIND_PROGRESS.get(), 0);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Player player = context.getPlayer();
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            if (player == null || !isGrindstone(level.getBlockState(pos))) {
                return super.useOn(context);
            }
            if (!waterNearby(level, pos)) {
                if (!level.isClientSide()) {
                    player.displayClientMessage(Component.translatable("message.trtr.grind_needs_water"), true);
                }
                return InteractionResult.FAIL;
            }
            player.getPersistentData().putLong(TARGET, pos.asLong());
            player.startUsingItem(context.getHand());
            return InteractionResult.CONSUME;
        }

        @Override
        public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
            if (!(level instanceof ServerLevel) || !(entity instanceof Player player) || remaining % STEP != 0) {
                return;
            }
            if (!player.getPersistentData().contains(TARGET)) {
                player.stopUsingItem();
                return;
            }
            BlockPos pos = BlockPos.of(player.getPersistentData().getLong(TARGET));
            if (!isGrindstone(level.getBlockState(pos)) || !waterNearby(level, pos)
                    || !pos.closerToCenterThan(player.position(), 6)) {
                player.getPersistentData().remove(TARGET);
                player.stopUsingItem();
                return;
            }
            int progress = Math.min(StoneAge.GRIND_TICKS, progress(stack) + STEP);
            level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.3F, 0.8F);
            if (progress >= StoneAge.GRIND_TICKS) {
                player.getPersistentData().remove(TARGET);
                InteractionHand hand = player.getUsedItemHand();
                player.stopUsingItem();
                player.setItemInHand(hand, new ItemStack(LifeModule.GROUND_STONE_AXE.get()));
                player.displayClientMessage(Component.translatable("message.trtr.grind_done"), true);
                return;
            }
            stack.set(LifeModule.GRIND_PROGRESS.get(), progress);
            player.displayClientMessage(Component.translatable("message.trtr.grind_progress",
                    progress * 100 / StoneAge.GRIND_TICKS), true);
        }

        @Override
        public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
            entity.getPersistentData().remove(TARGET);
        }

        @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 72000; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.BRUSH; }

        @Override
        public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
            return slotChanged || !oldStack.is(newStack.getItem());
        }
    }

    /** 石矛：近战，右键投掷；另一只手拿投矛器时距离 ×2。 */
    public static final class SpearItem extends SwordItem {
        public SpearItem(Properties properties) {
            super(SPEAR_TIER, properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack spear = player.getItemInHand(hand);
            if (level instanceof ServerLevel) {
                boolean thrower = player.getItemInHand(other(hand)).is(LifeModule.SPEAR_THROWER.get());
                ThrownSpear thrown = new ThrownSpear(level, player, spear.copyWithCount(1));
                thrown.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                        StoneAge.spearVelocity(thrower), 1.0F);
                level.addFreshEntity(thrown);
                level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.8F, 1.0F);
                if (!player.hasInfiniteMaterials()) spear.shrink(1);
            }
            return InteractionResultHolder.sidedSuccess(spear, level.isClientSide());
        }

        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }

    /** 骨针：缝制配方里不消耗，只掉一点耐久。 */
    public static final class NeedleItem extends PlainTool {
        public NeedleItem(Properties properties) {
            super(properties);
        }

        @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return true; }

        @Override
        public ItemStack getCraftingRemainingItem(ItemStack stack) {
            ItemStack left = stack.copyWithCount(1);
            left.setDamageValue(left.getDamageValue() + 1);
            return left.getDamageValue() >= left.getMaxDamage() ? ItemStack.EMPTY : left;
        }
    }

    /** 挖掘棒：弱的锹；对着水下的泥底右键挖河泥。 */
    public static final class DiggingStickItem extends ShovelItem {
        public DiggingStickItem(Properties properties) {
            super(DIGGING_STICK_TIER, properties);
        }

        /** 骨铲：同样的用法，换一个耐久档。 */
        public DiggingStickItem(Tier tier, Properties properties) {
            super(tier, properties);
        }

        public static boolean isMudBed(Level level, BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            return (state.is(BlockTags.DIRT) || state.is(Blocks.CLAY) || state.is(Blocks.SAND) || state.is(Blocks.GRAVEL))
                    && level.getFluidState(pos.above()).is(FluidTags.WATER);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Player player = context.getPlayer();
            Level level = context.getLevel();
            if (player == null || !isMudBed(level, context.getClickedPos())) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide() && !player.getCooldowns().isOnCooldown(this)) {
                KnappingMenu.give(player, new ItemStack(LifeModule.RIVER_MUD.get()));
                context.getItemInHand().hurtAndBreak(1, player, LivingEntity.getSlotForHand(context.getHand()));
                player.getCooldowns().addCooldown(this, 20);
                level.playSound(null, context.getClickedPos(), SoundEvents.MUD_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }

        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }

    /** 木犁：一次耕一行（朝玩家面对的方向 5 格）。 */
    public static final class PloughItem extends PlainTool {
        public static final int ROW = 5;
        private final int row;

        public PloughItem(Properties properties) {
            this(properties, ROW);
        }

        /** 铜犁铧、铁犁铧一行耕得更长。 */
        public PloughItem(Properties properties, int row) {
            super(properties);
            this.row = row;
        }

        /** 手里牵着的牲口一共使得出多少瓦；一头也没牵是 0，人自己拉。 */
        public static double drawn(Level level, Player player) {
            return level.getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, player.getBoundingBox().inflate(6),
                            animal -> animal.isLeashed() && !animal.isBaby() && animal.getLeashHolder() == player).stream()
                    .map(com.trtr.power.SourceBlockEntity::beast).filter(java.util.Objects::nonNull).mapToDouble(com.trtr.process.Muscle.Beast::watts).sum();
        }

        public static boolean tillable(Level level, BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            return (state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT_PATH))
                    && level.getBlockState(pos.above()).canBeReplaced();
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Player player = context.getPlayer();
            Level level = context.getLevel();
            if (player == null || !tillable(level, context.getClickedPos())) {
                return InteractionResult.PASS;
            }
            if (level.isClientSide()) {
                return InteractionResult.SUCCESS;
            }
            Direction direction = player.getDirection();
            ItemStack plough = context.getItemInHand();
            // One man in the traces does a row; a beast does as many more as it is stronger. What he pulls himself he eats for.
            double team = drawn(level, player);
            int reach = (int) Math.round(row * (team > 0 ? team / com.trtr.process.Muscle.Beast.MAN.watts() : 1)), ploughed = 0;
            for (int step = 0; step < reach && !plough.isEmpty(); step++) {
                BlockPos pos = context.getClickedPos().relative(direction, step);
                if (!tillable(level, pos) || !level.mayInteract(player, pos)) break;
                if (!level.getBlockState(pos.above()).isAir()) level.destroyBlock(pos.above(), true, player);
                level.setBlock(pos, Blocks.FARMLAND.defaultBlockState(), 11);
                level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(player, Blocks.FARMLAND.defaultBlockState()));
                plough.hurtAndBreak(1, player, LivingEntity.getSlotForHand(context.getHand()));
                ploughed++;
            }
            if (team <= 0) player.causeFoodExhaustion(com.trtr.process.Muscle.exhaustion(ploughed * com.trtr.process.SoilRules.ARD_JOULES, com.trtr.process.Muscle.Limb.LEGS));
            level.playSound(null, context.getClickedPos(), SoundEvents.HOE_TILL, SoundSource.BLOCKS, 1.0F, 0.8F);
            return InteractionResult.CONSUME;
        }
    }

    /** 燧石镰：收一株成熟作物时把周围一圈成熟的也收了（见 SoilEvents）。 */
    public static final class SickleItem extends HoeItem {
        private final int radius;

        public SickleItem(Properties properties) {
            this(SICKLE_TIER, properties, 1);
        }

        /** 铁镰：一圈收得更大。 */
        public SickleItem(Tier tier, Properties properties, int radius) {
            super(tier, properties);
            this.radius = radius;
        }

        public int radius() {
            return radius;
        }

        @Override public InteractionResult useOn(UseOnContext context) { return InteractionResult.PASS; }
        @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
    }

    /** 皮囊、葫芦：对着水右键灌满，对着方块右键泼出一罐的量。不耐热，不能上火。 */
    public static final class WaterVesselItem extends Item {
        private static final int WATER_COLOR = 0x3F76E4;
        private final int capacity;

        public WaterVesselItem(Properties properties, int capacity) {
            super(properties);
            this.capacity = capacity;
        }

        public int capacity() {
            return capacity;
        }

        public static int water(ItemStack stack) {
            return stack.getOrDefault(LifeModule.WATER.get(), 0);
        }

        /** 写入水量。有水的不能堆叠，空的可以。 */
        public static void setWater(ItemStack stack, int milliBuckets) {
            int amount = Math.max(0, milliBuckets);
            if (amount == 0) {
                stack.remove(LifeModule.WATER.get());
                stack.set(DataComponents.MAX_STACK_SIZE, stack.getItem().getDefaultMaxStackSize());
            } else {
                stack.set(LifeModule.WATER.get(), amount);
                stack.set(DataComponents.MAX_STACK_SIZE, 1);
            }
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack vessel = player.getItemInHand(hand);
            int water = water(vessel);
            BlockHitResult hit = getPlayerPOVHitResult(level, player,
                    water < capacity ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE);
            if (hit.getType() != HitResult.Type.BLOCK) {
                return InteractionResultHolder.pass(vessel);
            }
            BlockPos pos = hit.getBlockPos();
            if (!level.mayInteract(player, pos)) {
                return InteractionResultHolder.fail(vessel);
            }
            if (water < capacity && level.getFluidState(pos).is(FluidTags.WATER)) {
                if (level.isClientSide()) {
                    return InteractionResultHolder.success(vessel);
                }
                if (!com.trtr.water.Waters.fresh((ServerLevel) level, pos)) {
                    // A skin only ever carries drinking water.
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.water_not_fresh"), true);
                    return InteractionResultHolder.fail(vessel);
                }
                int drawn = (int) Math.round(com.trtr.water.Waters.scoop((ServerLevel) level, pos, capacity - water).waterMb());
                if (drawn <= 0) return InteractionResultHolder.fail(vessel);
                ItemStack full = vessel.copyWithCount(1);
                setWater(full, water + drawn);
                level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 0.8F);
                return InteractionResultHolder.consume(ItemUtils.createFilledResult(vessel, player, full));
            }
            if (water == 0) {
                return InteractionResultHolder.pass(vessel);
            }
            if (level instanceof ServerLevel server) {
                int poured = Math.min(water, WaterVessels.PORTION_MB);
                JarItem.pourWater(server, pos, poured);
                if (!player.hasInfiniteMaterials()) setWater(vessel, water - poured);
            }
            return InteractionResultHolder.sidedSuccess(vessel, level.isClientSide());
        }

        @Override public boolean isBarVisible(ItemStack stack) { return water(stack) > 0; }
        @Override public int getBarWidth(ItemStack stack) { return Math.round(13.0F * Math.min(capacity, water(stack)) / capacity); }
        @Override public int getBarColor(ItemStack stack) { return WATER_COLOR; }
    }

    /** 火种罐：对着燃着的篝火取炭火，带着走，一个游戏日内对着没点的篝火右键即点燃。 */
    public static final class EmberJarItem extends Item {
        private final long keepsTicks;

        public EmberJarItem(Properties properties) {
            this(properties, StoneAge.EMBER_JAR_TICKS);
        }

        /** 陶罐火种罐：炭火保得更久；有耐久的每点一次火掉一点。 */
        public EmberJarItem(Properties properties, long keepsTicks) {
            super(properties);
            this.keepsTicks = keepsTicks;
        }

        public static boolean glowing(ItemStack stack, long gameTime) {
            return stack.getOrDefault(LifeModule.HOT_UNTIL.get(), 0L) > gameTime;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            BlockState state = level.getBlockState(pos);
            ItemStack jar = context.getItemInHand();
            if (isLitCampfire(state)) {
                if (!level.isClientSide()) {
                    jar.set(LifeModule.HOT_UNTIL.get(), level.getGameTime() + keepsTicks);
                    level.playSound(null, pos, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 0.6F, 1.2F);
                }
                return InteractionResult.sidedSuccess(level.isClientSide());
            }
            if (glowing(jar, level.getGameTime()) && FireDrillItem.canIgnite(level, pos)) {
                if (!level.isClientSide()) {
                    level.setBlock(pos, state.setValue(CampfireBlock.LIT, true), 3);
                    jar.remove(LifeModule.HOT_UNTIL.get());
                    if (jar.isDamageableItem() && context.getPlayer() != null) {
                        jar.hurtAndBreak(1, context.getPlayer(), LivingEntity.getSlotForHand(context.getHand()));
                    }
                    level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.7F, 1.0F);
                    level.gameEvent(context.getPlayer(), GameEvent.BLOCK_CHANGE, pos);
                }
                return InteractionResult.sidedSuccess(level.isClientSide());
            }
            return InteractionResult.PASS;
        }
    }

    /** 陶釜：能放下当锅用；对着海水右键舀一釜卤水。 */
    public static final class ClayPotItem extends BlockItem {
        public ClayPotItem(Block block, Properties properties) {
            super(block, properties);
        }

        public static boolean isSeaWater(Level level, BlockPos pos) {
            return level.getFluidState(pos).is(FluidTags.WATER) && com.trtr.water.Waters.salty(level, pos);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack pot = player.getItemInHand(hand);
            BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
            if (hit.getType() != HitResult.Type.BLOCK || !isSeaWater(level, hit.getBlockPos())) {
                return super.use(level, player, hand);
            }
            if (level.isClientSide()) {
                return InteractionResultHolder.success(pot);
            }
            level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 0.7F);
            return InteractionResultHolder.consume(ItemUtils.createFilledResult(pot, player,
                    new ItemStack(LifeModule.BRINE_POT.get())));
        }
    }

    /** 一釜卤水：放到燃着的篝火上熬干，得盐，釜还在。 */
    public static final class BrinePotItem extends Item {
        public static final int SALT_PER_POT = 2;

        public BrinePotItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            Level level = context.getLevel();
            Player player = context.getPlayer();
            if (player == null || !isLitCampfire(level.getBlockState(context.getClickedPos()))) {
                return InteractionResult.PASS;
            }
            if (!level.isClientSide()) {
                player.setItemInHand(context.getHand(), new ItemStack(LifeModule.CLAY_POT_ITEM.get()));
                KnappingMenu.give(player, new ItemStack(LifeModule.SALT.get(), SALT_PER_POT));
                level.playSound(null, context.getClickedPos(), SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.4F);
            }
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
    }

    /** 纺锤：一只手拿纺锤右键，另一只手里的纤维纺成线（麻纺成绳）。 */
    public static final class SpindleItem extends PlainTool {
        public SpindleItem(Properties properties) {
            super(properties);
        }

        /** 扩展点：别的模块的纤维（或要冷拉的丝）在锭子上出什么。 */
        private static final java.util.List<java.util.Map.Entry<java.util.function.Supplier<? extends Item>,
                java.util.function.Supplier<ItemStack>>> SPUN =
                new java.util.concurrent.CopyOnWriteArrayList<>();

        public static void registerSpun(java.util.function.Supplier<? extends Item> fiber,
                java.util.function.Supplier<ItemStack> result) {
            SPUN.add(java.util.Map.entry(fiber, result));
        }

        /** 这种纤维纺出什么；不能纺返回空。 */
        public static ItemStack spun(ItemStack fiber) {
            if (fiber.is(LifeModule.FLAX_FIBER.get())) return new ItemStack(LifeModule.THREAD.get());
            if (fiber.is(ItemTags.WOOL)) return new ItemStack(LifeModule.THREAD.get(), 2);
            if (fiber.is(LifeModule.HEMP_FIBER.get())) return new ItemStack(TRTRItems.ROPE.get());
            if (fiber.is(LifeGaps.COTTON.get())) return new ItemStack(LifeModule.THREAD.get());
            for (var entry : SPUN) {
                if (fiber.is(entry.getKey().get())) return entry.getValue().get();
            }
            return ItemStack.EMPTY;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            ItemStack spindle = player.getItemInHand(hand);
            ItemStack fiber = player.getItemInHand(other(hand));
            ItemStack result = spun(fiber);
            if (result.isEmpty()) {
                return InteractionResultHolder.pass(spindle);
            }
            if (!level.isClientSide() && !player.getCooldowns().isOnCooldown(this)) {
                fiber.consume(1, player);
                KnappingMenu.give(player, result);
                spindle.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                player.getCooldowns().addCooldown(this, 10);
            }
            return InteractionResultHolder.sidedSuccess(spindle, level.isClientSide());
        }
    }

    /** 工作防护装备：占一个护甲栏位，不加护甲值，防的是工业危害（见 Protection）。 */
    public static class GearItem extends PlainTool implements Equipable {
        private final EquipmentSlot slot;
        private final Gear gear;

        public GearItem(Properties properties, EquipmentSlot slot, Gear gear) {
            super(properties);
            this.slot = slot;
            this.gear = gear;
        }

        public Gear gear() {
            return gear;
        }

        @Override public EquipmentSlot getEquipmentSlot() { return slot; }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            return swapWithEquipmentSlot(this, level, player, hand);
        }
    }

    /** 一碗煮好的东西：吃完还碗。 */
    public static final class BowlFoodItem extends Item {
        public BowlFoodItem(Properties properties) {
            super(properties);
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            ItemStack left = super.finishUsingItem(stack, level, entity);
            if (entity instanceof Player player && !player.hasInfiniteMaterials()) {
                if (left.isEmpty()) return new ItemStack(Items.BOWL);
                if (!level.isClientSide()) KnappingMenu.give(player, new ItemStack(Items.BOWL));
            }
            return left;
        }
    }

    private LifeItems() {}
}
