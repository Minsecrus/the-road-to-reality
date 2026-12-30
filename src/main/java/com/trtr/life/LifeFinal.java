package com.trtr.life;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import com.trtr.module.Module;
import com.trtr.process.ProtectionRules.Gear;
import com.trtr.process.SoilRules.Fertilizer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * docs/020 收尾轮（docs/034 "仍然没做"里的石器时代各项）：骨锥、骨铲、树皮绳、石矛远距、挖根茎、陶罐火种罐、合股成缆、
 * 堆肥、木屐；树皮盒只装干货在 {@link LifeBlockEntities.StorageBlockEntity}。正文没给的数写在 034。
 */
@Module
@EventBusSubscriber(modid = TRTR.MODID)
public final class LifeFinal {
    private static final net.neoforged.neoforge.registries.DeferredRegister.Items I = TRTRItems.ITEMS;

    /** 石矛"远距近战"：比空手多够 1 格（原版 3 格）。 */
    public static final double SPEAR_REACH = 1.0;
    private static final ResourceLocation SPEAR_REACH_ID = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "spear_reach");

    /** 给一件武器的属性加上够得着的距离（拿在主手时）。 */
    public static ItemAttributeModifiers withReach(ItemAttributeModifiers base, double extra) {
        return base.withModifierAdded(Attributes.ENTITY_INTERACTION_RANGE,
                new AttributeModifier(SPEAR_REACH_ID, extra, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
    }

    // ---- 骨器

    /** 骨锥：钻孔、缝合用的尖骨，和骨针一样在缝制配方里不消耗；也能代替骨针缝皮具。 */
    public static final DeferredItem<LifeItems.NeedleItem> BONE_AWL = I.registerItem("bone_awl", LifeItems.NeedleItem::new,
            new Item.Properties().durability(48));
    /** 骨铲：肩胛骨绑在木柄上的锹，比挖掘棒耐用，也挖得出根茎和河泥。 */
    public static final DeferredItem<LifeItems.DiggingStickItem> BONE_SHOVEL = I.register("bone_shovel",
            () -> new LifeItems.DiggingStickItem(LifeItems.BONE_SHOVEL_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(LifeItems.BONE_SHOVEL_TIER, 1.0F, -3.0F))));

    // ---- 绳

    /** 树皮绳：弱绳，只够绑东西；三条合一条植物绳那么结实（配方里换算）。 */
    public static final DeferredItem<Item> BARK_ROPE = I.registerItem("bark_rope", Item::new);
    /** 缆：三股绳合成，起重、牵引用（绞车、畜力绞盘的配方另收缆）。 */
    public static final DeferredItem<Item> CABLE = I.registerItem("cable", Item::new);

    // ---- 根茎

    /** 野根茎：挖掘棒或骨铲对着草地、泥土挖出来，生吃顶饿，烤着更好。 */
    public static final DeferredItem<Item> WILD_ROOT = I.registerItem("wild_root", Item::new, new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.3F).build()));
    public static final DeferredItem<Item> ROASTED_ROOT = I.registerItem("roasted_root", Item::new, new Item.Properties()
            .food(new FoodProperties.Builder().nutrition(5).saturationModifier(0.6F).build()));
    /** 挖一次出根茎的概率。 */
    public static final float ROOT_CHANCE = 0.25F;
    public static final int ROOT_COOLDOWN = 20;

    // ---- 火种

    /** 陶罐火种罐：陶罐里装炭火，比树皮筒耐烧（两个游戏日），能用 8 次。 */
    public static final long EMBER_POT_TICKS = 48000;
    public static final DeferredItem<LifeItems.EmberJarItem> EMBER_POT = I.registerItem("ember_pot",
            properties -> new LifeItems.EmberJarItem(properties, EMBER_POT_TICKS), new Item.Properties().durability(8));

    // ---- 堆肥、木屐

    /** 堆肥：原版堆肥桶满了掏出来的是它（不再是骨粉），氮磷钾都补一点。 */
    public static final DeferredItem<Item> COMPOST = I.registerItem("compost", Item::new);
    /** 木屐：木底的鞋，和厚底靴一样踩热渣、生石灰不伤，便宜但不耐穿。 */
    public static final DeferredItem<LifeItems.GearItem> WOODEN_CLOGS = I.register("wooden_clogs",
            () -> new LifeItems.GearItem(new Item.Properties().durability(40), EquipmentSlot.FEET, Gear.BOOTS));

    /** 有一行说明的物品（tooltip.trtr.&lt;id&gt;，由 generate_x_life_data.py 写）。 */
    public static final java.util.Set<String> DESCRIBED = java.util.Set.of("bone_awl", "bone_shovel", "bark_rope", "cable",
            "wild_root", "ember_pot", "compost", "wooden_clogs");

    public static boolean isDigger(ItemStack stack) {
        return stack.is(LifeModule.DIGGING_STICK.get()) || stack.is(BONE_SHOVEL.get());
    }

    /** 挖根茎的地：草方块、泥土、灰化土、菌丝土、缠根泥土，上面是空的。 */
    public static boolean rootGround(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.PODZOL) || state.is(Blocks.ROOTED_DIRT)
                || state.is(Blocks.COARSE_DIRT)) && level.getBlockState(pos.above()).canBeReplaced();
    }

    /** 挖掘棒、骨铲蹲下右键地面挖根茎；不蹲时照旧是锹（挖河泥、开路）。 */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!isDigger(held) || !player.isShiftKeyDown() || !rootGround(level, pos) || !level.mayInteract(player, pos)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (!(level instanceof ServerLevel server) || player.getCooldowns().isOnCooldown(held.getItem())) return;
        player.getCooldowns().addCooldown(held.getItem(), ROOT_COOLDOWN);
        held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        server.playSound(null, pos, SoundEvents.ROOTED_DIRT_BREAK, SoundSource.BLOCKS, 0.8F, 1.0F);
        if (server.random.nextFloat() < ROOT_CHANCE) KnappingMenu.give(player, new ItemStack(WILD_ROOT.get()));
    }

    /** 原版堆肥桶满了（第 8 层）空手掏：给一份堆肥，代替原版的骨粉（骨粉在这里是磷肥，不是万能肥）。 */
    @SubscribeEvent
    public static void onComposter(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockState state = level.getBlockState(event.getPos());
        if (!state.is(Blocks.COMPOSTER) || state.getValue(ComposterBlock.LEVEL) != ComposterBlock.READY) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (level.isClientSide()) return;
        level.setBlock(event.getPos(), state.setValue(ComposterBlock.LEVEL, 0), 3);
        net.minecraft.world.level.block.Block.popResource(level, event.getPos().above(), new ItemStack(COMPOST.get()));
        level.playSound(null, event.getPos(), SoundEvents.COMPOSTER_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
    }

    public static void init(IEventBus modBus) {
        Soils.registerFertilizer(() -> COMPOST.get(), Fertilizer.MANURE);
        // 缆的用处（docs/020 麻绳、缆：提升、起重）：绞车、畜力绞盘可以拿一根缆代替两条绳。登记要等物品都登记完。
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) -> event.enqueueWork(() -> {
            com.trtr.power.WoodworkingRecipes.recipe("winch_cable", com.trtr.power.PowerModule.WINCH.get(), 1)
                    .needs(1, com.trtr.power.PowerModule.WOODEN_SHAFT.get()).needs(4, ItemTags.PLANKS).needs(1, CABLE.get()).register();
            com.trtr.power.WoodworkingRecipes.recipe("animal_whim_cable", com.trtr.power.PowerModule.ANIMAL_WHIM.get(), 1)
                    .needs(1, com.trtr.power.PowerModule.WOODEN_GEAR.get()).needs(2, ItemTags.LOGS).needs(1, CABLE.get()).register();
        }));
    }

    /** 能进树皮盒的干货：不是液体容器、不是会坏的东西、不是活的方块。 */
    public static boolean dryGoods(ItemStack stack) {
        if (stack.isEmpty()) return true;
        if (Perishables.kind(stack) != null) return false;
        if (stack.has(com.trtr.fluid.FluidModule.FLUID.get()) || stack.has(LifeModule.WATER.get())) return false;
        if (stack.is(Items.WATER_BUCKET) || stack.is(Items.MILK_BUCKET) || stack.is(Items.LAVA_BUCKET) || MilkPails.isMilk(stack)) {
            return false;
        }
        return !(stack.getItem() instanceof com.trtr.bronze.JarItem && com.trtr.bronze.JarItem.water(stack) > 0);
    }

    private LifeFinal() {}
}
