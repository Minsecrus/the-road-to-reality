package com.trtr.ironworks;

import com.trtr.process.CastForm;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 木模（docs/014 铸铁）：对着空气右键换一种铸件的样子，另一只手拿着样品就照着样品刻。压砂型、压陶范都不消耗，
 * 所以同一只范要做好几个、样品又舍不得或者没有的时候用它。
 */
public class PatternItem extends Item {
    public PatternItem(Properties properties) {
        super(properties);
    }

    /** 木模的样子；新做的木模是炉篦。 */
    public static CastForm kind(ItemStack stack) {
        CastForm kind = IronworksModule.moldKind(stack);
        return kind == null || !kind.sand() && !kind.open() ? CastForm.GRATE : kind;
    }

    public static ItemStack of(CastForm casting) {
        ItemStack stack = new ItemStack(IronworksModule.WOODEN_PATTERN.get());
        stack.set(IronworksModule.MOLD_KIND.get(), casting.key());
        return stack;
    }

    /** 下一种砂型铸件的样子；工具的样子照样品刻，不在里面一种一种地翻。 */
    public static CastForm next(CastForm current) {
        CastForm[] all = CastForm.values();
        int at = current.ordinal();
        do at = (at + 1) % all.length; while (!all[at].sand());
        return all[at];
    }

    /** 拿这件东西当样品，刻得出哪种木模；刻不出返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static CastForm copied(ItemStack sample) {
        if (sample.getItem() instanceof PatternItem) return null;
        CastForm cast = IronworksModule.castingOf(sample);
        if (cast != null && cast.sand()) return cast;
        com.trtr.TRTRItems.CastShape shape = com.trtr.TRTRItems.CastShape.ofPattern(sample);
        return shape == null || !shape.open() ? null : shape.form();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            CastForm sample = copied(player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND));
            CastForm next = sample == null ? next(kind(stack)) : sample;
            stack.set(IronworksModule.MOLD_KIND.get(), next.key());
            player.displayClientMessage(Component.translatable("casting.trtr." + next.key()), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
