package com.trtr.life;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Element;
import com.trtr.crafting.KnappingMenu;
import com.trtr.environment.Pollution;
import com.trtr.module.Module;
import com.trtr.process.Freshness;
import com.trtr.process.PollutionRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * docs/020 收尾轮的吃喝：热浸镀锡（马口铁、挂锡铜锅）、罐头、铜锅煮酸食的铜绿、喝脏水。
 * 锡从坩埚炉里来：开着盖、化着锡液，拿铁板或铜锅对着炉口蘸一下。
 */
@Module
@EventBusSubscriber(modid = TRTR.MODID)
public final class Provisions {
    /** 蘸一次带走的锡，mol（一锭 10 mol，蘸 20 件）。 */
    public static final double TIN_PER_DIP = 0.5;
    /** 锡液里锡的最低重量百分数：掺了铅的锡不能上食器。 */
    public static final double MIN_TIN_PERCENT = 95;

    public static final DeferredItem<Item> TINPLATE = TRTRItems.ITEMS.registerItem("tinplate", Item::new);
    public static final DeferredItem<Item> TIN_CAN = TRTRItems.ITEMS.registerItem("tin_can", Item::new);
    /** 封好还没煮的罐头：照熟食算，会坏。 */
    public static final DeferredItem<Item> PACKED_CAN = TRTRItems.ITEMS.registerItem("packed_can", Item::new);
    /** 封口后煮透的罐头：不坏。 */
    public static final DeferredItem<Item> CANNED_MEAT = TRTRItems.ITEMS.registerItem("canned_meat", Item::new, new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(8).saturationModifier(0.8F).build()));

    public static final DeferredItem<Item> COPPER_POT = TRTRItems.ITEMS.registerItem("copper_pot", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> TINNED_COPPER_POT = TRTRItems.ITEMS.registerItem("tinned_copper_pot", Item::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> BERRY_PRESERVE = TRTRItems.ITEMS.registerItem("berry_preserve", PreserveItem::new,
            new Item.Properties().food(new FoodProperties.Builder().nutrition(4).saturationModifier(0.6F).build()));
    /** 这份食物里溶进了铜绿。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> VERDIGRIS =
            TRTRComponents.COMPONENTS.registerComponentType("verdigris",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    public static final DeferredItem<Item> FOUL_WATER_BOTTLE = TRTRItems.ITEMS.registerItem("foul_water_bottle", FoulWaterItem::new,
            new Item.Properties().stacksTo(16));

    public static final class PreserveItem extends Item {
        public PreserveItem(Properties properties) {
            super(properties);
        }

        /** 只说看得见的：发绿。 */
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<Component> lines, TooltipFlag flag) {
            if (stack.getOrDefault(VERDIGRIS.get(), false)) {
                lines.add(Component.translatable("tooltip.trtr.verdigris").withStyle(net.minecraft.ChatFormatting.GREEN));
            }
        }
    }

    /** 从脏水里灌的一瓶水：喝了闹病。煮过、或用明矾澄清过就是干净的水。 */
    public static final class FoulWaterItem extends Item {
        public FoulWaterItem(Properties properties) {
            super(properties);
        }

        @Override public int getUseDuration(ItemStack stack, LivingEntity entity) { return 32; }
        @Override public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }

        @Override
        public net.minecraft.world.InteractionResultHolder<ItemStack> use(Level level, Player player, net.minecraft.world.InteractionHand hand) {
            return net.minecraft.world.item.ItemUtils.startUsingInstantly(level, player, hand);
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity drinker) {
            if (!level.isClientSide()) {
                drinker.addEffect(new MobEffectInstance(MobEffects.HUNGER, 900, 1));
                drinker.addEffect(new MobEffectInstance(MobEffects.POISON, 160, 0));
                if (drinker instanceof Player player) {
                    player.displayClientMessage(Component.translatable("message.trtr.drank_foul_water"), true);
                }
            }
            if (!(drinker instanceof Player player)) return stack;
            return net.minecraft.world.item.ItemUtils.createFilledResult(stack, player, new ItemStack(Items.GLASS_BOTTLE), false);
        }
    }

    /** 锅 + 两份甜浆果 + 糖或蜂蜜 → 两份果酱，锅留下。没挂锡的铜锅会溶出铜绿。 */
    public static final class Preserving extends CustomRecipe {
        public Preserving(CraftingBookCategory category) {
            super(category);
        }

        private static ItemStack pot(CraftingInput input) {
            ItemStack pot = ItemStack.EMPTY;
            int berries = 0, sweet = 0;
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (isPot(stack) && pot.isEmpty()) pot = stack;
                else if (stack.is(Items.SWEET_BERRIES)) berries++;
                else if (stack.is(Items.SUGAR) || stack.is(Items.HONEY_BOTTLE)) sweet++;
                else return ItemStack.EMPTY;
            }
            return berries == 2 && sweet == 1 ? pot : ItemStack.EMPTY;
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return !pot(input).isEmpty();
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack pot = pot(input);
            if (pot.isEmpty()) return ItemStack.EMPTY;
            ItemStack preserve = new ItemStack(BERRY_PRESERVE.get(), 2);
            if (pot.is(COPPER_POT.get())) preserve.set(VERDIGRIS.get(), true);
            return preserve;
        }

        @Override
        public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            NonNullList<ItemStack> left = NonNullList.withSize(input.size(), ItemStack.EMPTY);
            for (int slot = 0; slot < input.size(); slot++) {
                ItemStack stack = input.getItem(slot);
                if (isPot(stack)) left.set(slot, stack.copyWithCount(1));
                else if (stack.is(Items.HONEY_BOTTLE)) left.set(slot, new ItemStack(Items.GLASS_BOTTLE));
            }
            return left;
        }

        @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 4; }
        @Override public RecipeSerializer<?> getSerializer() { return PRESERVING.get(); }
    }

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Preserving>> PRESERVING =
            TRTRRecipes.SERIALIZERS.register("preserving", () -> new SimpleCraftingRecipeSerializer<>(Preserving::new));

    /** 能下厨的锅：铸铁锅、铜锅、挂锡铜锅。 */
    public static boolean isPot(ItemStack stack) {
        return stack.is(com.trtr.ironworks.IronworksModule.CAST_IRON_POT.get()) || stack.is(COPPER_POT.get())
                || stack.is(TINNED_COPPER_POT.get());
    }

    /** 蘸过锡变成什么；不能蘸的返回 null。 */
    public static Item dipped(ItemStack stack) {
        if (stack.is(com.trtr.forge.ForgeModule.IRON_PLATE.get())) return TINPLATE.get();
        if (stack.is(COPPER_POT.get())) return TINNED_COPPER_POT.get();
        return null;
    }

    /** 热浸镀锡：铁板、铜锅对着开盖、化着锡液的坩埚炉右键。 */
    @SubscribeEvent
    public static void onDip(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        Item result = dipped(held);
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        Player player = event.getEntity();
        if (result == null || !(level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace)
                || !level.mayInteract(player, pos)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (level.isClientSide()) return;
        var crucible = furnace.crucible();
        String refusal = !level.getBlockState(pos).getValue(CrucibleFurnaceBlock.OPEN) ? "lid_closed"
                : furnace.cracked() ? "crucible_cracked"
                : !crucible.molten(furnace.temperature()) ? "not_molten"
                : crucible.metal().weightPercent(Element.SN) < MIN_TIN_PERCENT ? "needs_pure_tin"
                : !crucible.canPour(furnace.temperature(), TIN_PER_DIP) ? "not_enough_metal" : null;
        if (refusal != null) {
            player.displayClientMessage(Component.translatable("message.trtr." + refusal), true);
            return;
        }
        com.trtr.chem.Mixture tin = crucible.pour(TIN_PER_DIP);
        ItemStack dipped = held.is(com.trtr.forge.ForgeModule.IRON_PLATE.get()) ? com.trtr.steel.Scrap.tinned(held, new ItemStack(result), tin) : new ItemStack(result);
        furnace.setChanged();
        held.consume(1, player);
        KnappingMenu.give(player, dipped);
        level.playSound(null, pos, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.4F, 1.6F);
    }

    /** 玻璃瓶从废水、富营养的水里灌，灌到的是脏水。 */
    @SubscribeEvent
    public static void onFillBottle(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        if (!event.getItemStack().is(Items.GLASS_BOTTLE) || level.isClientSide()) return;
        if (!(player.pick(player.blockInteractionRange(), 1.0F, true) instanceof BlockHitResult hit)) return;
        BlockPos pos = hit.getBlockPos();
        if (!level.getFluidState(pos).is(FluidTags.WATER) || !level.mayInteract(player, pos)) return;
        int mercury = PollutionRules.mercuryLevel(Pollution.at(level, pos));
        if (mercury == 0 && !foul(level, pos)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.getItemStack().consume(1, player);
        // Mercury alone leaves the water clear: it fills an ordinary bottle, and only the glint at the bottom tells.
        ItemStack filled = foul(level, pos) ? new ItemStack(FOUL_WATER_BOTTLE.get()) : PotionContents.createItemStack(Items.POTION, Potions.WATER);
        KnappingMenu.give(player, com.trtr.environment.MercuryTaint.taint(filled, mercury));
        if (mercury > 0) player.displayClientMessage(Component.translatable("message.trtr.mercury_water"), true);
        level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 0.7F);
    }

    public static boolean foul(Level level, BlockPos pos) {
        PollutionRules.Load load = Pollution.at(level, pos);
        return load.wastewater() >= PollutionRules.WATER_ONSET || load.nutrients() >= PollutionRules.ALGAE_ONSET;
    }

    @SubscribeEvent
    public static void onConsumed(LivingEntityUseItemEvent.Finish event) {
        LivingEntity eater = event.getEntity();
        ItemStack food = event.getItem();
        if (eater.level().isClientSide()) return;
        if (food.getOrDefault(VERDIGRIS.get(), false)) {
            eater.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 300, 0));
            eater.addEffect(new MobEffectInstance(MobEffects.POISON, 120, 0));
            if (eater instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.trtr.ate_verdigris"), true);
            }
        } else if (food.is(Items.POTION) && food.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY).is(Potions.WATER)) {
            // 吃坏了肚子多喝干净的水：饥饿、反胃立刻好。
            eater.removeEffect(MobEffects.HUNGER);
            eater.removeEffect(MobEffects.CONFUSION);
        }
    }

    /** 蝙蝠粪：洞里倒挂的蝙蝠不时掉一块，氮磷都足的肥（docs/020 鸟粪石）。 */
    public static final DeferredItem<Item> GUANO = TRTRItems.ITEMS.registerItem("guano", Item::new);
    /** 每只倒挂的蝙蝠每分钟掉粪的机会；附近已经有这么多就不再掉。 */
    public static final float GUANO_CHANCE = 0.25F;
    public static final int GUANO_PILE = 8;

    @SubscribeEvent
    public static void onBat(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.ambient.Bat bat) || bat.level().isClientSide()
                || bat.tickCount % 1200 != 0 || !bat.isResting() || bat.getRandom().nextFloat() >= GUANO_CHANCE) {
            return;
        }
        int lying = bat.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, bat.getBoundingBox().inflate(8, 16, 8),
                item -> item.getItem().is(GUANO.get())).stream().mapToInt(item -> item.getItem().getCount()).sum();
        if (lying >= GUANO_PILE) return;
        var dropped = bat.spawnAtLocation(GUANO.get());
        if (dropped != null) dropped.lifespan = 72000; // 积在洞底，三个游戏日才没
    }

    /** 有一行说明的物品（tooltip.trtr.&lt;id&gt;，由 generate_x_life_data.py 写）。 */
    public static final java.util.Set<String> DESCRIBED = java.util.Set.of("tinplate", "tin_can", "packed_can", "copper_pot",
            "tinned_copper_pot", "foul_water_bottle", "guano");

    public static void init(IEventBus modBus) {
        Perishables.register(PACKED_CAN, Freshness.Kind.COOKED);
        Soils.registerFertilizer(GUANO);
        // 岩盐碾碎就是盐，不必化水再熬。
        Quern.register(Provisions::rockSalt, () -> new ItemStack(LifeModule.SALT.get(), SALT_PER_BLOCK));
        com.trtr.power.PowerRecipes.registerMilling(stack -> stack.is(rockSalt()) ? new ItemStack(LifeModule.SALT.get(), SALT_PER_BLOCK) : null);
    }

    /** 一块岩盐碾出几份盐。 */
    public static final int SALT_PER_BLOCK = 4;

    private static Item rockSalt() {
        return com.trtr.geology.GeologyModule.ROCKS.get(com.trtr.process.geo.RockType.ROCK_SALT).get().asItem();
    }

    private Provisions() {}
}
