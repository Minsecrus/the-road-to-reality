package com.trtr.synthesis;

import java.util.Locale;

import com.trtr.TRTR;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.life.LifeModule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 合成模块的事件接线：氢氟酸的迟发灼伤（docs/016 危险物）、把氮肥晶体装成化肥、物品提示。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class SynthesisEvents {
    /** 沾上氢氟酸到发作的时间：一分钟。 */
    public static final int HF_DELAY_TICKS = 1200;
    /** 每一份剂量（手拿着氢氟酸容器一秒，或站在漏酸的设备旁一秒）的伤害。 */
    public static final float HF_DAMAGE_PER_DOSE = 0.5F;
    public static final float HF_MAX_DAMAGE = 16;
    /** 手里的液体含氢氟酸超过这个量（mol）才算。 */
    public static final double HF_TRACE_MOL = 0.01;
    /** 晶体里氮肥的纯度到这个数才装得成化肥。 */
    public static final double FERTILIZER_PURITY = 0.9;
    private static final String DOSE = "trtr_hf_dose";
    private static final String DUE = "trtr_hf_due";

    /** 沾上氢氟酸：当时没有感觉，剂量记下来，一分钟后发作。 */
    public static void exposeToHf(net.minecraft.world.entity.LivingEntity player, double dose) {
        exposeToHf(player, dose, player.level().getGameTime());
    }

    /** 同上，now 是当前的游戏刻（测试用它跳过等待）。 */
    public static void exposeToHf(net.minecraft.world.entity.LivingEntity player, double dose, long now) {
        if (player.level().isClientSide() || dose <= 0) {
            return;
        }
        CompoundTag data = player.getPersistentData();
        data.putDouble(DOSE, data.getDouble(DOSE) + dose);
        if (data.getLong(DUE) <= 0) {
            data.putLong(DUE, now + HF_DELAY_TICKS);
        }
    }

    /** 还没发作的剂量。 */
    public static double pendingHfDose(Player player) {
        return player.getPersistentData().getDouble(DOSE);
    }

    /** 手里拿着装氢氟酸的容器吗。 */
    public static boolean holdsHf(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (FluidItems.capacity(stack) > 0
                    && FluidItems.content(stack).solutes().amountOf(SynthesisSubstances.HYDROFLUORIC_ACID) > HF_TRACE_MOL) {
                return true;
            }
        }
        return false;
    }

    /**
     * 每秒一次：手里有氢氟酸就记一份剂量；到了发作的时刻结算伤害。返回这一次结算的伤害（没有发作为 0）。
     */
    public static float tickHf(Player player) {
        return tickHf(player, player.level().getGameTime());
    }

    public static float tickHf(net.minecraft.world.entity.LivingEntity player, long now) {
        if (player instanceof Player holder && holdsHf(holder)) {
            exposeToHf(player, 1, now);
        }
        CompoundTag data = player.getPersistentData();
        long due = data.getLong(DUE);
        if (due <= 0 || now < due) {
            return 0;
        }
        float damage = Math.min(HF_MAX_DAMAGE, (float) data.getDouble(DOSE) * HF_DAMAGE_PER_DOSE);
        data.remove(DOSE);
        data.remove(DUE);
        if (!(player instanceof Player)) damage = Math.min(damage, player.getHealth() - 1); // a settler falls ill of it, and lives
        if (damage > 0) {
            player.hurt(player.damageSources().magic(), damage);
            if (player instanceof Player burnt) burnt.displayClientMessage(Component.translatable("message.trtr.hf_burn"), true);
        }
        return damage;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player instanceof ServerPlayer && player.tickCount % 20 == 0
                && player.level().getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS)) {
            tickHf(player);
        }
    }

    /** 一份氮肥晶体装得成哪种化肥；不够纯或不是氮肥返回 null。 */
    public static Item fertilizerOf(Mixture crystals) {
        if (crystals.purityOf(SynthesisSubstances.AMMONIUM_NITRATE) >= FERTILIZER_PURITY) {
            return SynthesisModule.AMMONIUM_NITRATE.get();
        }
        if (crystals.purityOf(SynthesisSubstances.AMMONIUM_SULFATE) >= FERTILIZER_PURITY) {
            return LifeModule.AMMONIUM_SULFATE.get();
        }
        return null;
    }

    /** 把一件氮肥晶体装成化肥：每 mol 一份，不足 1 mol 的零头丢掉。不是氮肥返回空。 */
    public static ItemStack pack(ItemStack crystals) {
        if (!crystals.is(FluidModule.CRYSTALS.get())) {
            return ItemStack.EMPTY;
        }
        Mixture mixture = Compositions.of(crystals);
        Item fertilizer = fertilizerOf(mixture);
        if (fertilizer == null) {
            return ItemStack.EMPTY;
        }
        Substance main = fertilizer == SynthesisModule.AMMONIUM_NITRATE.get() ? SynthesisSubstances.AMMONIUM_NITRATE
                : SynthesisSubstances.AMMONIUM_SULFATE;
        int count = (int) Math.min(64, Math.floor(mixture.amountOf(main) + 1e-6));
        return count <= 0 ? ItemStack.EMPTY : new ItemStack(fertilizer, count);
    }

    /** 手持氮肥晶体右键（不对着方块）：装成化肥。 */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        ItemStack held = event.getItemStack();
        if (!held.is(FluidModule.CRYSTALS.get())) {
            return;
        }
        ItemStack packed = pack(held);
        if (packed.isEmpty()) {
            return;
        }
        Player player = event.getEntity();
        if (!player.level().isClientSide()) {
            held.shrink(1);
            if (!player.getInventory().add(packed)) {
                player.drop(packed, false);
            }
            player.level().playSound(null, player.blockPosition(), SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.8F, 1.0F);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(player.level().isClientSide()));
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(TRTR.MODID)) {
            return;
        }
        if (SynthesisModule.HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        if (stack.is(SynthesisModule.SHIFT_CATALYST.get()) || stack.is(SynthesisModule.IRON_CATALYST.get())
                || stack.has(SynthesisModule.CATALYST_ACTIVITY.get()) && !stack.is(SynthesisModule.PLATINUM_GAUZE.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.catalyst_activity",
                    percent(SynthesisModule.activity(stack) * 100)).withStyle(ChatFormatting.GRAY));
        } else if (stack.is(SynthesisModule.PLATINUM_GAUZE.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.gauze_left",
                    String.format(Locale.ROOT, "%.2f", SynthesisModule.activity(stack) * 100)).withStyle(ChatFormatting.GRAY));
        } else if (stack.is(SynthesisModule.ALLOY_STEEL_INGOT.get()) || stack.is(SynthesisModule.THERMITE_REGULUS.get())
                || stack.is(com.trtr.ironworks.IronworksModule.JAW_PLATE.get())
                && !com.trtr.process.JawPlates.castIron(Compositions.of(stack))) {
            Mixture steel = Compositions.of(stack);
            if (steel.isEmpty()) {
                return;
            }
            event.getToolTip().add(Component.translatable("tooltip.trtr.alloy_steel", percent(IronProperties.carbonPercent(steel)),
                    percent(AlloySteel.chromium(steel)), percent(AlloySteel.nickel(steel)), percent(AlloySteel.tungsten(steel)),
                    percent(AlloySteel.manganese(steel)), percent(AlloySteel.vanadium(steel))).withStyle(ChatFormatting.GRAY));
            event.getToolTip().add(Component.translatable("tooltip.trtr.alloy_steel_hardness",
                    percent(AlloySteel.hardness(steel, IronProperties.Treatment.NONE, 0))).withStyle(ChatFormatting.GRAY));
            if (AlloySteel.isStainless(steel)) {
                event.getToolTip().add(Component.translatable("tooltip.trtr.alloy_steel_stainless").withStyle(ChatFormatting.AQUA));
            }
            if (AlloySteel.isHighSpeed(steel)) {
                event.getToolTip().add(Component.translatable("tooltip.trtr.alloy_steel_high_speed").withStyle(ChatFormatting.GOLD));
            }
        }
    }

    private SynthesisEvents() {}
}
