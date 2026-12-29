package com.trtr.life;

import com.trtr.bronze.JarItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 往锅、池、坑里倒水时认哪些容器：皮囊、葫芦、陶罐、水桶。每次倒一罐的量。 */
public final class WaterVessels {
    public static final int PORTION_MB = 250;

    public static boolean holdsWater(ItemStack stack) {
        if (stack.getItem() instanceof LifeItems.WaterVesselItem) return LifeItems.WaterVesselItem.water(stack) >= PORTION_MB;
        if (stack.getItem() instanceof JarItem) return JarItem.water(stack) >= PORTION_MB;
        return stack.is(Items.WATER_BUCKET);
    }

    /** 从手里的容器倒出一份水。倒不出返回 false，不改动任何东西。 */
    public static boolean drain(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!holdsWater(stack)) {
            return false;
        }
        if (player.hasInfiniteMaterials()) {
            return true;
        }
        if (stack.getItem() instanceof LifeItems.WaterVesselItem) {
            LifeItems.WaterVesselItem.setWater(stack, LifeItems.WaterVesselItem.water(stack) - PORTION_MB);
        } else if (stack.getItem() instanceof JarItem) {
            JarItem.setWater(stack, JarItem.water(stack) - PORTION_MB);
        } else {
            player.setItemInHand(hand, new ItemStack(Items.BUCKET));
        }
        return true;
    }

    private WaterVessels() {}
}
