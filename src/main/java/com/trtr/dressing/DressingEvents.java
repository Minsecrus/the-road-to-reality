package com.trtr.dressing;

import java.util.List;
import java.util.Set;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.item.HammerItem;
import com.trtr.item.SieveItem;
import com.trtr.process.Dressing;
import com.trtr.process.GrainSize;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 选矿模块的事件接线：筛子洗带粒度的矿料和尾矿、石锤敲别的模块登记的矿块、物品提示。
 * 筛子和石锤是公共物品：这里只在它们自己不管、或者粒度规则会给出不同结果的情形下接管，
 * 粗粒、已解离的碎矿（M2 的孔雀石、辉铜矿）仍旧走筛子自己的 95% / 15%。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class DressingEvents {
    private static final int COOLDOWN = 10;

    private static final Set<String> HINTS = Set.of("tailings", "flotation_reagent", "gold_pan", "hand_lodestone",
            "ore_sorting_table", "ore_mortar", "edge_runner_mill", "jaw_crusher", "ball_mill", "ore_sluice", "buddle",
            "ore_jig", "shaking_table", "magnetic_separator", "flotation_cell", "roast_heap", "multiple_hearth_roaster",
            "grinding_balls");

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack held = event.getItemStack();
        InteractionResult result = null;
        if (held.is(TRTRItems.SIEVE.get())) {
            result = sieve(event.getLevel(), event.getEntity(), event.getHand());
        } else if (held.is(TRTRItems.STONE_HAMMER.get())) {
            result = hammer(event.getLevel(), event.getEntity(), event.getHand());
        }
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /** 这份料用筛子洗，结果会不会和筛子自己的规则不同（或筛子根本不收）。 */
    public static boolean sieveNeedsGrainRules(ItemStack material) {
        if (Grains.isTailings(material)) {
            return true;
        }
        if (!material.is(TRTRItems.CRUSHED_ORE.get())) {
            return false;
        }
        GrainSize grain = Grains.of(material);
        return grain != GrainSize.COARSE || !Dressing.liberated(Compositions.of(material), grain);
    }

    /** 筛子按粒度规则洗一份：返回精矿（可能为空物品）。 */
    public static ItemStack sieved(ItemStack material) {
        Dressing.Feed feed = Grains.feed(material);
        return Grains.concentrate(Dressing.gravity(feed, Dressing.Gravity.SIEVE).concentrate(), feed.grain());
    }

    /** 返回 null 表示不归本模块管。 */
    public static InteractionResult sieve(Level level, Player player, InteractionHand hand) {
        ItemStack sieve = player.getItemInHand(hand);
        ItemStack ore = player.getItemInHand(other(hand));
        if (!sieveNeedsGrainRules(ore)) {
            return null;
        }
        if (!SieveItem.aimedAtWater(level, player)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.trtr.sieve_needs_water"), true);
            }
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(sieve.getItem())) {
            return InteractionResult.CONSUME;
        }
        ItemStack washed = sieved(ore);
        ore.consume(1, player);
        if (!washed.isEmpty()) {
            KnappingMenu.give(player, washed);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.5F, 1.3F);
        sieve.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(sieve.getItem(), COOLDOWN);
        return InteractionResult.CONSUME;
    }

    /** 石锤敲标签 trtr:ore_chunks 里、石锤和青铜模块都不认识的矿块：成粗粒碎矿，成分不变。 */
    public static InteractionResult hammer(Level level, Player player, InteractionHand hand) {
        ItemStack hammer = player.getItemInHand(hand);
        ItemStack chunk = player.getItemInHand(other(hand));
        if (player.isShiftKeyDown()) {
            return null; // 潜行是敲样看断口（地质模块），不敲碎
        }
        if (!chunk.is(DressingModule.ORE_CHUNKS) || HammerItem.isOreChunk(chunk) || chunk.is(BronzeModule.TENNANTITE_CHUNK.get())) {
            return null;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(hammer.getItem())) {
            return InteractionResult.CONSUME;
        }
        ItemStack crushed = Grains.crushed(chunk, GrainSize.COARSE);
        chunk.consume(1, player);
        KnappingMenu.give(player, crushed);
        level.playSound(null, player.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8F, 0.9F);
        hammer.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(hammer.getItem(), COOLDOWN);
        return InteractionResult.CONSUME;
    }

    @SubscribeEvent
    public static void tooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        int at = Math.min(1, lines.size());
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            lines.add(at++, Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        if (Grains.isMaterial(stack)) {
            lines.add(at++, Component.translatable("tooltip.trtr.grain." + Grains.of(stack).key()).withStyle(ChatFormatting.YELLOW));
        }
        if (Grains.handPicked(stack)) {
            lines.add(at, Component.translatable("tooltip.trtr.hand_picked").withStyle(ChatFormatting.YELLOW));
        }
    }

    private DressingEvents() {}
}
