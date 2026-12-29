package com.trtr.ironworks;

import com.trtr.process.CastIron.Casting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 木模（docs/014 铸铁）：对着空气右键换一种铸件的样子；压砂型时不消耗。 */
public class PatternItem extends Item {
    public PatternItem(Properties properties) {
        super(properties);
    }

    /** 木模的样子；新做的木模是炉篦。 */
    public static Casting kind(ItemStack stack) {
        Casting kind = IronworksModule.moldKind(stack);
        return kind == null || kind == Casting.PIG ? Casting.GRATE : kind;
    }

    public static ItemStack of(Casting casting) {
        ItemStack stack = new ItemStack(IronworksModule.WOODEN_PATTERN.get());
        stack.set(IronworksModule.MOLD_KIND.get(), casting.key());
        return stack;
    }

    /** 下一种样子（跳过生铁锭：那是不放砂型的砂沟）。 */
    public static Casting next(Casting current) {
        Casting[] all = Casting.values();
        Casting next = all[(current.ordinal() + 1) % all.length];
        return next == Casting.PIG ? all[(next.ordinal() + 1) % all.length] : next;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide()) {
            Casting next = next(kind(stack));
            stack.set(IronworksModule.MOLD_KIND.get(), next.key());
            player.displayClientMessage(Component.translatable("casting.trtr." + next.key()), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }
}
