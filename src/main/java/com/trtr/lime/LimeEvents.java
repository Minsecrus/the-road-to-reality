package com.trtr.lime;

import java.util.List;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.BellowsBlock;
import com.trtr.chem.Mixture;
import com.trtr.crafting.KnappingMenu;
import com.trtr.haulage.Carried;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.GlassRules;
import com.trtr.process.LimeRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** M3a 的事件接线：风箱对着新炉窑鼓风、石锤碾熟料、未退火玻璃炸裂、水玻璃遇雨溶解、物品提示。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LimeEvents {
    private static final int HAMMER_COOLDOWN = 10;
    private static final Set<String> HINTS = Set.of("limestone", "marly_limestone", "fireclay", "tabby", "refractory_bricks",
            "mortared_bricks", "mortared_refractory_bricks", "kiln_hearth", "glass_furnace", "annealing_oven", "slaking_pit",
            "quicklime", "hydraulic_lime", "slaked_lime", "fresh_lime_putty", "lime_putty", "lime_mortar", "hydraulic_mortar",
            "limewash", "fireclay_ball", "chamotte", "grog", "raw_refractory_brick", "refractory_brick", "wood_ash", "potash",
            "glass_batch", "blowpipe", "glass_cylinder", "ash_glaze", "lead_glaze", "raw_crock", "crock",
            "raw_lime_mortar", "barilla", "borax", "glassmakers_soap", "magnifier", "whitewashed_bricks", "whitewashed_stone",
            "whitewashed_planks");

    /** 一手石锤、一手熟料块：碾成熟料（docs/013 耐火材料）。 */
    @SubscribeEvent
    public static void onHammer(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        ItemStack hammer = event.getItemStack();
        if (!hammer.is(TRTRItems.STONE_HAMMER.get())) {
            return;
        }
        InteractionHand otherHand = event.getHand() == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (!other.is(LimeModule.CHAMOTTE.get())) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (event.getLevel().isClientSide() || player.getCooldowns().isOnCooldown(hammer.getItem())) {
            return;
        }
        other.consume(1, player);
        KnappingMenu.give(player, new ItemStack(LimeModule.GROG.get()));
        hammer.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        player.getCooldowns().addCooldown(hammer.getItem(), HAMMER_COOLDOWN);
        event.getLevel().playSound(null, player.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8F, 1.1F);
    }

    /** 未退火的制品放着会炸；水玻璃制品淋雨会溶（docs/013 玻璃）。每 5 秒检查一次背包。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % GlassRules.SHATTER_CHECK_TICKS != 0 || player.isCreative()) {
            return;
        }
        checkGlass(player, player.level().random.nextDouble(), player.isInWaterOrRain());
    }

    /** roll 小于炸裂概率时，背包里第一件未退火的制品炸掉一件；wet 时水玻璃制品溶掉一件。返回是否有损失。 */
    public static boolean checkGlass(Player player, double roll, boolean wet) {
        Container carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (stack.isEmpty()) continue;
            if (Glassware.unannealed(stack) && roll < GlassRules.SHATTER_CHANCE) {
                carried.removeItem(slot, 1);
                player.level().playSound(null, player.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8F, 1.0F);
                player.displayClientMessage(Component.translatable("message.trtr.glass_shattered"), true);
                return true;
            }
            Mixture glass = wet ? Glassware.glassOf(stack) : null;
            if (glass != null && GlassRules.type(glass).waterSoluble()) {
                carried.removeItem(slot, 1);
                player.displayClientMessage(Component.translatable("message.trtr.glass_dissolved"), true);
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            lines.add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        LimeRules.Glaze glaze = LimeModule.glazeOf(stack);
        if (glaze != null) {
            lines.add(Component.translatable("tooltip.trtr.glaze." + glaze.key()).withStyle(ChatFormatting.AQUA));
        }
        if (CrockItem.lime(stack) > 0) {
            lines.add(Component.translatable("tooltip.trtr.crock_lime", CrockItem.lime(stack), CrockItem.CAPACITY).withStyle(ChatFormatting.YELLOW));
        }
        if (stack.is(LimeModule.MAGNIFIER.get()) && stack.getOrDefault(LimeModule.FLINT_LENS.get(), false)) {
            lines.add(Component.translatable("tooltip.trtr.flint_lens").withStyle(ChatFormatting.AQUA));
        }
        if (stack.is(LimeModule.BLOWPIPE.get())) {
            lines.add(Component.translatable("message.trtr.blowpipe_shape",
                    Component.translatable("glass.trtr.shape." + BlowpipeItem.shape(stack).key())).withStyle(ChatFormatting.GRAY));
            if (BlowpipeItem.hasGather(stack)) {
                lines.add(Component.translatable("tooltip.trtr.blowpipe_loaded").withStyle(ChatFormatting.GOLD));
            }
        }
        GlassRules.Wall wall = Glassware.wall(stack);
        if (wall != null) {
            lines.add(Component.translatable("tooltip.trtr.glass_wall", Component.translatable("glass.trtr.wall." + wall.key()),
                    wall.uses()).withStyle(ChatFormatting.GRAY));
            Mixture glass = Glassware.glassOf(stack);
            if (glass != null) {
                lines.add(Component.translatable("tooltip.trtr.glass_kind",
                        Component.translatable("glass.trtr.type." + GlassRules.type(glass).key()),
                        Component.translatable("glass.trtr.color." + GlassRules.color(glass).key())).withStyle(ChatFormatting.GRAY));
            }
        }
        if (Glassware.unannealed(stack)) {
            lines.add(Component.translatable("tooltip.trtr.unannealed").withStyle(ChatFormatting.RED));
        }
    }

    private LimeEvents() {}
}
