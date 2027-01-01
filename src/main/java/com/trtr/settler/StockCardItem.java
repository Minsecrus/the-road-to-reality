package com.trtr.settler;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * 常备牌（{@link Stockroom}）：写着一样东西和一个数，挂在仓库旗上。另一只手拿着那样东西右键写上；接着点，数目加上手里那一叠的件数，
 * 潜行右键减。挂：拿着它右键仓库旗；摘：潜行空手右键仓库旗。
 */
public class StockCardItem extends Item {
    /** 牌上写的。样品用成分比较得了的容器组件装着。 */
    public record Written(ItemContainerContents sample, int keep) {
        public static final Codec<Written> CODEC = RecordCodecBuilder.create(fields -> fields.group(ItemContainerContents.CODEC.fieldOf("sample").forGetter(Written::sample),
                Codec.INT.fieldOf("keep").forGetter(Written::keep)).apply(fields, Written::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Written> STREAM_CODEC = StreamCodec.composite(ItemContainerContents.STREAM_CODEC, Written::sample,
                ByteBufCodecs.VAR_INT, Written::keep, Written::new);

        public ItemStack stack() {
            return sample.copyOne();
        }
    }

    public StockCardItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(ItemStack sample, int keep) {
        ItemStack card = new ItemStack(SettlerModule.STOCK_CARD.get());
        card.set(SettlerModule.WRITTEN.get(), new Written(ItemContainerContents.fromItems(List.of(sample.copyWithCount(1))), keep));
        return card;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack card = player.getItemInHand(hand);
        ItemStack shown = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (shown.isEmpty() || shown.getItem() instanceof StockCardItem) return InteractionResultHolder.pass(card);
        if (level.isClientSide()) return InteractionResultHolder.success(card);
        Written written = card.get(SettlerModule.WRITTEN.get());
        int before = written != null && Stockroom.same(written.stack(), shown) ? written.keep() : 0;
        int keep = Math.max(0, before + (player.isSecondaryUseActive() ? -shown.getCount() : shown.getCount()));
        ItemStack one = card.split(1);
        if (keep == 0) one.remove(SettlerModule.WRITTEN.get());
        else one = of(shown, keep);
        player.displayClientMessage(keep == 0 ? Component.translatable("tooltip.trtr.stock_card.blank")
                : Component.translatable("tooltip.trtr.stock_card", shown.getHoverName(), keep), true);
        if (card.isEmpty()) return InteractionResultHolder.consume(one);
        com.trtr.haulage.Carried.give(player, one);
        return InteractionResultHolder.consume(card);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Written written = stack.get(SettlerModule.WRITTEN.get());
        lines.add((written == null ? Component.translatable("tooltip.trtr.stock_card.blank")
                : Component.translatable("tooltip.trtr.stock_card", written.stack().getHoverName(), written.keep())).withStyle(ChatFormatting.GRAY));
        if (written != null) lines.add(Component.translatable("tooltip.trtr.stock_card.hang").withStyle(ChatFormatting.GRAY));
    }
}
