package com.trtr.lime;

import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.component.DataComponents;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 陶缸（docs/013 石灰："生石灰是危险品……要用陶罐或桶装"）：密封的干货容器。
 * 蹲下右键把背包里的生石灰装进去（至多 16 份），封在缸里的生石灰淋雨、泡水都不消化；再右键倒出来。
 */
public class CrockItem extends Item {
    public static final int CAPACITY = 16;

    public CrockItem(Properties properties) {
        super(properties);
    }

    public static int lime(ItemStack crock) {
        return crock.getOrDefault(LimeModule.CROCK_LIME.get(), 0);
    }

    public static void setLime(ItemStack crock, int count) {
        if (count <= 0) {
            crock.remove(LimeModule.CROCK_LIME.get());
            crock.set(DataComponents.MAX_STACK_SIZE, crock.getItem().getDefaultMaxStackSize());
        } else {
            crock.set(LimeModule.CROCK_LIME.get(), Math.min(CAPACITY, count));
            crock.set(DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    /** 把背包里的生石灰装进一只空缸，返回装了几份。 */
    public static int pack(Player player, ItemStack crock) {
        int packed = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize() && packed < CAPACITY; slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(LimeModule.QUICKLIME.get())) {
                int moved = Math.min(CAPACITY - packed, stack.getCount());
                stack.shrink(moved);
                packed += moved;
            }
        }
        setLime(crock, packed);
        return packed;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        int inside = lime(held);
        if (inside == 0 && !player.isSecondaryUseActive()) {
            return InteractionResultHolder.pass(held);
        }
        if (level.isClientSide()) {
            return InteractionResultHolder.success(held);
        }
        if (inside > 0) {
            setLime(held, 0);
            KnappingMenu.give(player, new ItemStack(LimeModule.QUICKLIME.get(), inside));
        } else {
            ItemStack one = held.split(1);
            if (pack(player, one) == 0) {
                held.grow(1);
                return InteractionResultHolder.pass(held);
            }
            if (held.isEmpty()) {
                player.setItemInHand(hand, one);
            } else {
                KnappingMenu.give(player, one);
            }
        }
        level.playSound(null, player.blockPosition(), SoundEvents.DECORATED_POT_INSERT, SoundSource.PLAYERS, 0.8F, 1.0F);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
