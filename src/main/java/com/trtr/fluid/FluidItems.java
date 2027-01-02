package com.trtr.fluid;

import java.util.Comparator;

import com.trtr.TRTRComponents;
import com.trtr.bronze.BronzeModule;
import com.trtr.bronze.JarItem;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.component.Composition;
import com.trtr.process.ProductForm;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * 手里的液体容器（陶罐、釉陶罐、木桶）：容量、读写里面的溶液。
 * 陶罐是青铜模块的物品：清水仍记在它自己的 jar_water 组件里（泼水、淬冷照常），
 * 其他液体记在 trtr:fluid 里。
 */
public final class FluidItems {
    private static final double EMPTY_BELOW_MB = 0.5;

    /** 这件物品能装多少 mB；不是液体容器返回 0。 */
    public static int capacity(ItemStack stack) {
        if (stack.is(BronzeModule.JAR.get())) {
            return JarItem.CAPACITY_MB;
        }
        // 铸铁锅是 ironworks 的铸件（普通物品）：潜行放下成一口锅，手持也能舀和倒（docs/035 第 4 节：铸铁锅没有用途）。
        if (stack.is(com.trtr.ironworks.IronworksModule.CAST_IRON_POT.get())) {
            return VesselKind.CAST_IRON_POT.capacityMb();
        }
        if (stack.getItem() instanceof BlockItem item && item.getBlock() instanceof VesselBlock vessel && vessel.kind().portable()) {
            return vessel.kind().capacityMb();
        }
        return 0;
    }

    public static Solution content(ItemStack stack) {
        FluidContent content = stack.get(FluidModule.FLUID.get());
        Solution solution = content == null ? Solution.EMPTY : content.toSolution();
        if (stack.is(BronzeModule.JAR.get()) && JarItem.water(stack) > 0) {
            solution = solution.plus(Solution.water(JarItem.water(stack)));
        }
        return solution;
    }

    /** 写入内容；装了东西的容器不堆叠。 */
    public static void setContent(ItemStack stack, Solution solution) {
        boolean empty = com.trtr.process.ContainerRounding.empty(solution);
        boolean jar = stack.is(BronzeModule.JAR.get());
        if (jar) {
            boolean plainWater = !empty && com.trtr.process.WaterQuality.natural(solution);
            JarItem.setWater(stack, plainWater ? (int) Math.round(solution.waterMb()) : 0);
            if (plainWater || empty) {
                stack.remove(FluidModule.FLUID.get());
                return;
            }
        }
        if (empty) {
            stack.remove(FluidModule.FLUID.get());
            stack.set(DataComponents.MAX_STACK_SIZE, stack.getItem().getDefaultMaxStackSize());
        } else {
            stack.set(FluidModule.FLUID.get(), FluidContent.of(solution));
            stack.set(DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    /**
     * 手里的热溶液在 ambientK 的空气里凉 seconds 秒，快慢与放在地上的容器相同。凉过了饱和点，析出来的晶体浮在液里，倒出来时一起走。
     * 凉透了记成标称的 {@link com.trtr.chem.Heat#AMBIENT_K}，意思是"和周围一样"，同样的两罐才叠得起来。返回是否改动了物品。
     */
    public static boolean cool(ItemStack stack, int seconds, double ambientK) {
        FluidContent held = stack.get(FluidModule.FLUID.get());
        double cold = Math.max(ambientK, com.trtr.chem.Heat.AMBIENT_K);
        if (held == null || held.temperatureK() <= com.trtr.chem.Heat.AMBIENT_K) return false;
        double temperature = held.temperatureK();
        double heat = com.trtr.process.Solutions.heatCapacity(held.toSolution()) + CUP_J_PER_K, loss = VesselKind.lossWattsPerK(capacity(stack));
        temperature = ambientK + (temperature - ambientK) * Math.pow(heat / (heat + loss), seconds);
        boolean cooled = temperature < cold + 2;
        com.trtr.process.Solutions.Separation crop = com.trtr.process.Solutions.chill(held.toSolution(), cooled ? cold : temperature);
        Solution left = crop.solution().withSuspended(crop.solution().suspended().plusAll(crop.solids()));
        setContent(stack, cooled ? left.atTemperature(com.trtr.chem.Heat.AMBIENT_K) : left);
        return true;
    }

    /** 罐子自己的陶、铁，J/K。 */
    private static final double CUP_J_PER_K = 300;

    /** 一件晶体物品：成分就是这批固体，名字取其中最多的那种物质。 */
    public static ItemStack crystals(Mixture solids) {
        ItemStack stack = new ItemStack(FluidModule.CRYSTALS.get());
        stack.set(TRTRComponents.COMPOSITION.get(), Composition.of(solids));
        Substance main = solids.asMap().entrySet().stream()
                .max(Comparator.comparingDouble(java.util.Map.Entry::getValue)).map(java.util.Map.Entry::getKey).orElse(null);
        if (main != null) {
            stack.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.form." + ProductForm.ofLoose(solids).id(),
                    Component.translatable("substance.trtr." + main.id())));
        }
        return stack;
    }

    private FluidItems() {}
}
