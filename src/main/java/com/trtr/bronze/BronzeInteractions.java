package com.trtr.bronze;

import java.util.List;
import java.util.Map;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.BronzeSmelting;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 青铜模块的事件接线（docs/012 第六节）：
 * 筛子淘砂锡、石锤碎砷黝铜矿与按合金上限冷锻、含砷矿焙烧的毒烟、物品提示。
 * 石锤和筛子是公共物品，这里在它们自己的逻辑之前接管本模块关心的情形，其余情形原样放行。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class BronzeInteractions {
    private static final int COOLDOWN = 10;
    private static final int POISON_TICKS = 100;
    private static final int FUME_INTERVAL = 20;
    /** 河床可以隔着这么深的水。 */
    private static final int BED_DEPTH = 3;
    private static final String COPPER_KEY = "tooltip.trtr.copper.";
    private static final String WORK_KEY = "tooltip.trtr.work_hardening";

    private static final Map<String, String> HINTS = Map.ofEntries(
            Map.entry("tin_concentrate", "tin_concentrate"), Map.entry("tin_ingot", "tin_ingot"),
            Map.entry("bronze_ingot", "bronze_ingot"), Map.entry("tennantite_chunk", "tennantite_chunk"),
            Map.entry("tennantite_ore", "tennantite_chunk"), Map.entry("raw_jar", "raw_jar"), Map.entry("jar", "jar"),
            Map.entry("sieve", "sieve_placer"), Map.entry("wood_tar", "wood_tar"),
            Map.entry("bell_wax_model", "bell_wax_model"), Map.entry("dull_bell", "dull_bell"));

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack held = event.getItemStack();
        InteractionResult result = null;
        if (held.is(TRTRItems.STONE_HAMMER.get())) {
            result = hammer(event.getLevel(), event.getEntity(), event.getHand());
        } else if (held.is(TRTRItems.SIEVE.get())) {
            result = pan(event.getLevel(), event.getEntity(), event.getHand());
        }
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    /**
     * 准星落在水边的湿沙砾上时，这次点击先到 RightClickBlock，被地质模块的"看重砂"接走，筛子淘不到东西。
     * 抢在它前面：河床是沙砾就按淘砂办（产出仍由 Prospecting.panSample 决定），顺带把它要说的重砂提示也说了。
     */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGH)
    public static void onPanBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(TRTRItems.SIEVE.get())) {
            return;
        }
        InteractionResult result = pan(event.getLevel(), event.getEntity(), event.getHand());
        if (result != null) {
            event.setCanceled(true);
            event.setCancellationResult(result);
        }
    }

    private static InteractionHand other(InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
    }

    /**
     * 石锤：另一只手拿砷黝铜矿块则碎矿；拿合金工具头则按合金的冷锻上限锻打。
     * 返回 null 表示不归本模块管（普通铜头、孔雀石等走石锤自己的逻辑）。
     */
    public static InteractionResult hammer(Level level, Player player, InteractionHand hand) {
        ItemStack hammer = player.getItemInHand(hand);
        InteractionHand otherHand = other(hand);
        ItemStack held = player.getItemInHand(otherHand);
        boolean ore = held.is(BronzeModule.TENNANTITE_CHUNK.get());
        boolean head = false;
        Mixture metal = null;
        if (!ore && TRTRItems.CastShape.ofHead(held) != null) {
            metal = Compositions.of(held);
            head = CopperAlloy.workLimit(metal) != MaterialProperties.copperWorkLimit(metal);
        }
        if (!ore && !head) {
            return null;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(hammer.getItem())) {
            return InteractionResult.CONSUME;
        }
        if (ore) {
            Mixture composition = Compositions.of(held);
            held.consume(1, player);
            KnappingMenu.give(player, Compositions.with(TRTRItems.CRUSHED_ORE.get(), composition));
            level.playSound(null, player.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8F, 0.9F);
        } else {
            int worked = Compositions.workHardening(held);
            int limit = CopperAlloy.workLimit(metal);
            if (worked >= limit) {
                // Brittle high-tin bronze cracks sooner than copper. The metal goes back to the crucible.
                player.setItemInHand(otherHand, Compositions.with(TRTRItems.CRUDE_COPPER.get(), metal));
                level.playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8F, 0.8F);
                player.displayClientMessage(Component.translatable("message.trtr.forge_cracked"), true);
            } else {
                held.set(TRTRComponents.WORK_HARDENING.get(), worked + 1);
                level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.3F, 1.6F);
                player.displayClientMessage(Component.translatable("message.trtr.forge_progress", worked + 1, limit), true);
            }
        }
        hammer.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(hammer.getItem(), COOLDOWN);
        return InteractionResult.CONSUME;
    }

    /** 这格水的河床是不是沙砾：正下方（可隔几格水）或水平相邻。 */
    public static boolean overPlacerBed(Level level, BlockPos water) {
        BlockPos.MutableBlockPos cursor = water.mutable();
        for (int depth = 0; depth < BED_DEPTH; depth++) {
            cursor.move(Direction.DOWN);
            if (level.getBlockState(cursor).is(BronzeModule.PLACER_BED)) {
                return true;
            }
            if (!level.getFluidState(cursor).is(FluidTags.WATER)) {
                break;
            }
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(water.relative(side)).is(BronzeModule.PLACER_BED)) {
                return true;
            }
        }
        return false;
    }

    /** 这一筛淘出了什么（可以是空物品）。地质模块接上后由上游矿床决定（Prospecting.panSample）。 */
    @FunctionalInterface
    public interface PlacerSampler {
        ItemStack pan(net.minecraft.server.level.ServerLevel level, BlockPos water, net.minecraft.util.RandomSource random);
    }

    private static volatile PlacerSampler placerSampler;

    /** 扩展点：淘砂的产出由谁决定。传 null 回到本模块自己的固定 4% 砂锡。 */
    public static void setPlacerSampler(PlacerSampler sampler) {
        placerSampler = sampler;
    }

    public static PlacerSampler placerSampler() {
        return placerSampler;
    }

    /**
     * 筛子淘砂：另一只手没有碎矿，对着沙砾河床上的水右键。每次耗 1 点耐久。
     * 淘出什么由 {@link #setPlacerSampler} 接上的规则决定（上游有矿床才有重砂）；没接时 4% 出一份砂锡。
     * 返回 null 表示不归本模块管（洗碎矿、没对着水、河床不是沙砾）。
     */
    public static InteractionResult pan(Level level, Player player, InteractionHand hand) {
        ItemStack sieve = player.getItemInHand(hand);
        if (player.getItemInHand(other(hand)).is(TRTRItems.CRUSHED_ORE.get())) {
            return null;
        }
        BlockHitResult hit = Item.getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)
                || !overPlacerBed(level, hit.getBlockPos())) {
            return null;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(sieve.getItem())) {
            return InteractionResult.CONSUME;
        }
        PlacerSampler sampler = placerSampler;
        ItemStack panned = sampler == null
                ? (BronzeSmelting.placerFind(player.getRandom().nextDouble()) ? new ItemStack(BronzeModule.TIN_CONCENTRATE.get()) : ItemStack.EMPTY)
                : sampler.pan((net.minecraft.server.level.ServerLevel) level, hit.getBlockPos(), player.getRandom());
        boolean found = !panned.isEmpty();
        if (found) {
            KnappingMenu.give(player, panned);
            player.displayClientMessage(Component.translatable("message.trtr.placer_found"), true);
        } else {
            // 没淘出东西时照旧说一句筛底的重砂（地质模块的提示），不然这次点击把它盖掉了。
            var minerals = com.trtr.geology.Prospecting.heavyMinerals((net.minecraft.server.level.ServerLevel) level, hit.getBlockPos());
            var text = Component.empty().append(com.trtr.geology.GeologyEvents.panMessage(minerals));
            if (!minerals.isEmpty() && com.trtr.geology.Prospecting.trap(level, hit.getBlockPos())) {
                text.append(" · ").append(Component.translatable("message.trtr.placer_trap"));
            }
            player.displayClientMessage(text, true);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.5F, found ? 1.6F : 1.1F);
        sieve.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(sieve.getItem(), COOLDOWN);
        return InteractionResult.CONSUME;
    }

    /** 这座窑此刻是否在往外冒毒烟：点着、正在焙烧含砷矿，而且烟囱不到三节。 */
    public static boolean fuming(KilnBlockEntity kiln) {
        if (!kiln.isLit()) {
            return false;
        }
        double fume = 0;
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack stack = kiln.getItem(slot);
            if (!stack.isEmpty()) {
                fume += BronzeSmelting.arsenicFume(Compositions.of(stack), kiln.temperature());
            }
        }
        return BronzeSmelting.fumesReachPeople(fume, kiln.chimneyHeight());
    }

    public static boolean fumingKilnNear(Level level, BlockPos center) {
        int radius = BronzeSmelting.FUME_RADIUS;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            if (level.getBlockEntity(pos) instanceof KilnBlockEntity kiln && fuming(kiln)) {
                return true;
            }
        }
        return false;
    }

    /** 玩家站在冒毒烟的窑四格之内就中毒几秒。返回是否中毒。 */
    public static boolean applyFumes(Player player) {
        if (!fumingKilnNear(player.level(), player.blockPosition())) {
            return false;
        }
        player.addEffect(new MobEffectInstance(MobEffects.POISON, POISON_TICKS, 0));
        player.displayClientMessage(Component.translatable("message.trtr.arsenic_fumes"), true);
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % FUME_INTERVAL != 0
                || player.isCreative() || player.isSpectator()) {
            return;
        }
        applyFumes(player);
    }

    private static boolean isKey(Component line, String prefix) {
        return line.getContents() instanceof TranslatableContents contents && contents.getKey().startsWith(prefix);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void tooltips(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(TRTR.MODID)) {
            return;
        }
        List<Component> lines = event.getToolTip();
        int at = Math.min(1, lines.size());
        String hint = HINTS.get(id.getPath());
        if (hint != null) {
            lines.add(at++, Component.translatable("tooltip.trtr." + hint).withStyle(ChatFormatting.GRAY));
        }
        if (stack.is(BronzeModule.JAR.get())) {
            lines.add(at++, Component.translatable("tooltip.trtr.jar_water", JarItem.water(stack), JarItem.CAPACITY_MB)
                    .withStyle(ChatFormatting.BLUE));
        }
        boolean shaped = TRTRItems.CastShape.ofMetalItem(stack) != null;
        if (stack.is(BronzeModule.BRONZE_INGOT.get())) {
            lines.add(at, appearance(Compositions.of(stack)));
        } else if (shaped || stack.is(TRTRItems.CRUDE_COPPER.get())) {
            // The shared tooltip describes every copper item as copper; restate those lines for the alloy.
            Mixture metal = Compositions.of(stack);
            for (int index = 0; index < lines.size(); index++) {
                if (isKey(lines.get(index), COPPER_KEY)) {
                    lines.set(index, appearance(metal));
                } else if (shaped && isKey(lines.get(index), WORK_KEY)) {
                    lines.set(index, Component.translatable(WORK_KEY, Compositions.workHardening(stack),
                            CopperAlloy.workLimit(metal)).withStyle(ChatFormatting.GRAY));
                }
            }
        }
    }

    private static Component appearance(Mixture metal) {
        return Component.translatable(COPPER_KEY + CopperAlloy.appearance(metal)).withStyle(ChatFormatting.GOLD);
    }

    private BronzeInteractions() {}
}
