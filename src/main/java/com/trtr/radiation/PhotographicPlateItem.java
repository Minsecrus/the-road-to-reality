package com.trtr.radiation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.RadiationRules;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 包在黑纸里的干版（贝克勒尔 1896）。另一只手拿着石头右键，把它压在版上，放着；过一会儿再右键冲洗：
 * 有放射性的石头隔着黑纸留下自己的影子。压了多久、那块石头多强，冲洗时才算（docs/023 惰性求值）。
 */
public class PhotographicPlateItem extends Item {
    /** 压在版上的样品：什么、多强、从什么时候起。 */
    public record Laid(String sample, double strength, long since) {
        public static final Codec<Laid> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("sample").forGetter(Laid::sample),
                Codec.DOUBLE.fieldOf("strength").forGetter(Laid::strength),
                Codec.LONG.fieldOf("since").forGetter(Laid::since)).apply(instance, Laid::new));
    }

    /** 样品紧贴着版，比放在口袋里近得多。 */
    private static final double CONTACT = 20;

    public PhotographicPlateItem(Properties properties) {
        super(properties);
    }

    /** 压到此刻的黑度，0～5。 */
    public static int fogging(Laid laid, long now) {
        return RadiationRules.fogging(laid.strength * CONTACT * (now - laid.since) / 20.0 * RadiationRules.HOURS_PER_SECOND);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack plate = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResultHolder.success(plate);
        Laid laid = plate.get(RadiationModule.LAID.get());
        if (laid == null) {
            ItemStack sample = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (sample.isEmpty()) {
                player.displayClientMessage(Component.translatable("message.trtr.plate.needs_sample"), true);
                return InteractionResultHolder.consume(plate);
            }
            ItemStack one = plate.copyWithCount(1);
            one.set(RadiationModule.LAID.get(), new Laid(sample.getDescriptionId(), Radioactivity.of(sample.copyWithCount(1)), level.getGameTime()));
            plate.consume(1, player);
            KnappingMenu.give(player, one);
            player.displayClientMessage(Component.translatable("message.trtr.plate.laid", sample.getHoverName()), true);
        } else {
            int fog = fogging(laid, level.getGameTime());
            ItemStack print = new ItemStack(RadiationModule.DEVELOPED_PLATE.get());
            print.set(RadiationModule.FOG.get(), fog);
            print.set(RadiationModule.LAID.get(), laid);
            plate.consume(1, player);
            KnappingMenu.give(player, print);
            level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.6F, 1.2F);
            player.displayClientMessage(Component.translatable("message.trtr.plate.fog." + fog, Component.translatable(laid.sample)), true);
            if (fog > 0 && player instanceof ServerPlayer server) com.trtr.knowledge.Milestones.award(server, "nuclear/becquerel");
        }
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Laid laid = stack.get(RadiationModule.LAID.get());
        if (laid != null) lines.add(Component.translatable("tooltip.trtr.plate.laid", Component.translatable(laid.sample)).withStyle(ChatFormatting.GRAY));
    }

    /** 冲洗过的版：看得见影子有多深。 */
    public static class Developed extends Item {
        public Developed(Properties properties) {
            super(properties);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            Laid laid = stack.get(RadiationModule.LAID.get());
            Integer fog = stack.get(RadiationModule.FOG.get());
            if (laid != null && fog != null) {
                lines.add(Component.translatable("message.trtr.plate.fog." + fog, Component.translatable(laid.sample)).withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
