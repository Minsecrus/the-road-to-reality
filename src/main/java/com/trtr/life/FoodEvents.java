package com.trtr.life;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.haulage.Carried;
import com.trtr.process.DietRules;
import com.trtr.process.Freshness;
import com.trtr.process.StoneAge;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 食物的新鲜度与饮食多样性（docs/020 第二节）。新鲜度只在物品上记制作日：掉在地上、进了背包时当场记上，
 * 别处由 {@link Larder} 记；吃的时候和看的时候才算有没有坏。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class FoodEvents {
    private static final int STAMP_INTERVAL = 40;
    public static final int SPOILED_HUNGER_TICKS = 600;
    private static final ResourceLocation DIET_BONUS = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "varied_diet");

    @SubscribeEvent
    public static void onItemEntity(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ItemEntity entity)) return;
        ItemStack stack = entity.getItem();
        if (Perishables.stamp(stack, event.getLevel())) entity.setItem(stack);
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % STAMP_INTERVAL != 0) return;
        stampInventory(player);
    }

    public static void stampInventory(Player player) {
        Container carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) Perishables.stamp(carried.getItem(slot), player.level());
        carried.setChanged();
    }

    @SubscribeEvent
    public static void onEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (MilkPails.isMilk(event.getItem()) && Perishables.spoiled(event.getItem(), player.level())) {
            // 奶桶没有食物组件，单独结算：酸败的奶喝了一样闹肚子。
            player.addEffect(new MobEffectInstance(MobEffects.HUNGER, SPOILED_HUNGER_TICKS, 1));
            player.displayClientMessage(Component.translatable("message.trtr.ate_spoiled"), true);
        }
        ate(player, event.getItem());
    }

    /** 吃下一件食物之后：腐坏的给饥饿效果；记入饮食记录并结算多样性加成。 */
    public static void ate(Player player, ItemStack food) {
        if (!food.has(DataComponents.FOOD)) return;
        if (player.level() instanceof net.minecraft.server.level.ServerLevel level) LatrineBlock.eaten(level, player.blockPosition(), food, false);
        if (Perishables.spoiled(food, player.level())) {
            player.addEffect(new MobEffectInstance(MobEffects.HUNGER, SPOILED_HUNGER_TICKS, 1));
            player.displayClientMessage(Component.translatable("message.trtr.ate_spoiled"), true);
        }
        List<String> history = DietRules.eat(player.getData(LifeModule.DIET.get()),
                BuiltInRegistries.ITEM.getKey(food.getItem()).toString());
        player.setData(LifeModule.DIET.get(), history);
        applyDiet(player, DietRules.varied(history), true);
    }

    private static void applyDiet(Player player, boolean varied, boolean justAte) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        if (varied) {
            health.addOrUpdateTransientModifier(new AttributeModifier(DIET_BONUS, DietRules.MAX_HEALTH_BONUS,
                    AttributeModifier.Operation.ADD_VALUE));
            if (justAte) player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, DietRules.REGENERATION_TICKS, 0));
        } else {
            health.removeModifier(DIET_BONUS);
        }
    }

    /** 加成是临时属性修饰，登录和重生后按饮食记录补上。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.getEntity() instanceof ServerPlayer player) {
            applyDiet(player, DietRules.varied(player.getData(LifeModule.DIET.get())), false);
        }
    }

    @SubscribeEvent
    public static void tooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if ((LifeTooltips.DESCRIBED.contains(id) || LifeGaps.DESCRIBED.contains(id) || LifeFinal.DESCRIBED.contains(id)
                || Provisions.DESCRIBED.contains(id) || LifeWorks.DESCRIBED.contains(id))
                && BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(TRTR.MODID)) {
            lines.add(Component.translatable("tooltip.trtr." + id).withStyle(ChatFormatting.GRAY));
        }
        Component strain = SoilEvents.describe(SoilEvents.strainOf(stack));
        if (strain != null) lines.add(Component.translatable("tooltip.trtr.strain", strain).withStyle(ChatFormatting.GREEN));
        Player player = event.getEntity();
        if (player == null) return;
        Freshness.Kind kind = Perishables.kind(stack);
        if (kind != null && Perishables.enabled(player.level())) {
            long made = Perishables.madeDay(stack);
            long today = Perishables.today(player.level());
            // 还能放几天按手里这地方的气温说：同一块肉，雪地里放得久，丛林里放不住。
            double pace = Freshness.rate(com.trtr.fluid.Atmosphere.meanK(player.level(), player.blockPosition()));
            lines.add(Freshness.spoiled(kind, made, today)
                    ? Component.translatable("tooltip.trtr.spoiled").withStyle(ChatFormatting.RED)
                    : Component.translatable("tooltip.trtr.fresh_days", Math.round(Freshness.daysLeft(kind, made, today) / pace))
                            .withStyle(ChatFormatting.GRAY));
        }
        if (stack.getItem() instanceof LifeItems.WaterVesselItem vessel) {
            lines.add(Component.translatable("tooltip.trtr.vessel_water", LifeItems.WaterVesselItem.water(stack), vessel.capacity())
                    .withStyle(ChatFormatting.GRAY));
        }
        if (stack.getItem() instanceof LifeItems.EmberJarItem && LifeItems.EmberJarItem.glowing(stack, player.level().getGameTime())) {
            lines.add(Component.translatable("tooltip.trtr.ember_glowing").withStyle(ChatFormatting.GOLD));
        }
        if (stack.is(LifeModule.ROUGH_STONE_AXE.get()) && LifeItems.RoughStoneAxeItem.progress(stack) > 0) {
            lines.add(Component.translatable("tooltip.trtr.grind_progress",
                    LifeItems.RoughStoneAxeItem.progress(stack) * 100 / StoneAge.GRIND_TICKS).withStyle(ChatFormatting.GRAY));
        }
        if (Soils.isFertilizer(stack) && Soils.enabled(player.level())) {
            var dose = PlantFood.dose(stack);
            int plots = (2 * Soils.CAST + 1) * (2 * Soils.CAST + 1);
            lines.add(Component.translatable("tooltip.trtr.fertilizer", mol(dose.nutrients().n()), mol(dose.nutrients().p()),
                    mol(dose.nutrients().k()), plots, String.format(java.util.Locale.ROOT, "%+.2f", dose.phShift() / plots)).withStyle(ChatFormatting.GRAY));
        }
    }

    private static String mol(double value) {
        return String.format(java.util.Locale.ROOT, value >= 0.1 || value <= 0 ? "%.1f" : "%.2f", value);
    }

    private FoodEvents() {}
}
