package com.trtr.chemworks;

import java.util.function.Consumer;
import java.util.function.Supplier;

import com.trtr.chem.Solution;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.FluidItems;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 化工设备与手里的液体容器（水桶、陶罐、木桶）之间的倒入与舀出。 */
final class ChemFluids {
    private static final double EPS = 1e-6;

    static boolean isFluidItem(ItemStack stack) {
        return stack.is(Items.WATER_BUCKET) || FluidItems.capacity(stack) > 0;
    }

    /**
     * 用手里的容器对一台设备：水桶整桶倒入；有内容的容器倒入装得下的部分；空容器舀出。
     * 返回是否发生了转移。
     */
    static boolean useFluidItem(ItemStack stack, Player player, double capacityMb,
            Supplier<Solution> contents, Consumer<Solution> setContents) {
        Solution inside = contents.get();
        double free = Math.max(0, capacityMb - inside.volumeMb());
        if (stack.is(Items.WATER_BUCKET)) {
            if (free < 1000 - EPS) {
                return false;
            }
            setContents.accept(inside.plus(Solution.water(1000)));
            stack.shrink(1);
            KnappingMenu.give(player, new ItemStack(Items.BUCKET));
            return true;
        }
        int capacity = FluidItems.capacity(stack);
        if (capacity <= 0) {
            return false;
        }
        ItemStack one = stack.getCount() > 1 ? stack.split(1) : stack;
        Solution held = FluidItems.content(one);
        boolean moved;
        if (!held.isEmpty()) {
            double accepted = Math.min(held.volumeMb(), free);
            moved = accepted > EPS;
            if (moved) {
                Solution poured = held.portion(accepted);
                setContents.accept(inside.plus(poured));
                double volume = held.volumeMb();
                FluidItems.setContent(one, accepted >= volume - EPS
                        ? Solution.EMPTY : held.scaled(1 - accepted / volume));
            }
        } else {
            double taken = Math.min(capacity, inside.volumeMb());
            moved = taken > EPS;
            if (moved) {
                double volume = inside.volumeMb();
                FluidItems.setContent(one, inside.portion(taken));
                setContents.accept(taken >= volume - EPS
                        ? Solution.EMPTY.atTemperature(inside.temperatureK()) : inside.scaled(1 - taken / volume));
            }
        }
        if (one != stack) {
            KnappingMenu.give(player, one);
        }
        return moved;
    }

    private ChemFluids() {}
}
