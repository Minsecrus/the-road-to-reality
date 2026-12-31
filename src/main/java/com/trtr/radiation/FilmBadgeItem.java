package com.trtr.radiation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.process.RadiationRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 胶片徽章：别在胸前的一小片底片，盖着一半的铅窗，照了多少黑多少。右键冲洗，读出这一片戴上以来一共受了多少。
 * 它只记得从戴上那一刻起的差值，不用每秒写一次。
 */
public class FilmBadgeItem extends Item {
    /** @param wearer 谁戴着；start 戴上时他的累计外照射 */
    public record Worn(String wearer, double start) {
        public static final Codec<Worn> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("wearer").forGetter(Worn::wearer), Codec.DOUBLE.fieldOf("start").forGetter(Worn::start)).apply(instance, Worn::new));
    }

    public FilmBadgeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (entity instanceof ServerPlayer player && !player.getScoreboardName().equals(wearer(stack))) {
            stack.set(RadiationModule.WORN.get(), new Worn(player.getScoreboardName(), Exposure.of(player).external()));
        }
    }

    private static String wearer(ItemStack stack) {
        Worn worn = stack.get(RadiationModule.WORN.get());
        return worn == null ? "" : worn.wearer;
    }

    /** 这一片记下了多少，mSv。 */
    public static double reading(ItemStack stack, Player player) {
        Worn worn = stack.get(RadiationModule.WORN.get());
        return worn == null ? 0 : Math.max(0, Exposure.of(player).external() - worn.start);
    }

    /** 冲洗：读数，换上新的一片。 */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack badge = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            double dose = reading(badge, player);
            String verdict = dose < RadiationRules.FILM_FOGS ? "clear" : dose < RadiationRules.DAILY_LIMIT ? "fine"
                    : dose < RadiationRules.ANNUAL_LIMIT ? "high" : "over";
            player.displayClientMessage(Component.translatable("message.trtr.film_badge." + verdict, RadiationModule.dose(dose)), false);
            badge.set(RadiationModule.WORN.get(), new Worn(player.getScoreboardName(), Exposure.of(player).external()));
        }
        return InteractionResultHolder.sidedSuccess(badge, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (!wearer(stack).isEmpty()) lines.add(Component.translatable("tooltip.trtr.film_badge.worn", wearer(stack)).withStyle(ChatFormatting.DARK_GRAY));
    }
}
