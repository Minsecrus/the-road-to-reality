package com.trtr.power;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.process.Shafting;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

/** 接轴的东西，物品提示里写着算临界转速要的三个数：一格有多硬，多大的惯量，活塞一转推几下（{@link com.trtr.process.Torsion}）。装之前就好估。 */
final class ShaftNumbers {
    private static final Map<Item, Optional<List<Component>>> KNOWN = new ConcurrentHashMap<>();

    static List<Component> of(Item item) {
        return KNOWN.computeIfAbsent(item, ShaftNumbers::read).orElse(List.of());
    }

    private static Optional<List<Component>> read(Item item) {
        if (!(item instanceof BlockItem block) || !(block.getBlock() instanceof MechBlock mech)) return Optional.empty();
        if (!(mech.newBlockEntity(BlockPos.ZERO, mech.defaultBlockState()) instanceof MechanicalBlockEntity part)) return Optional.empty();
        boolean carries = mech instanceof ShaftBlock || mech instanceof GearboxBlock;
        if (!carries && part.inertia() <= Shafting.MACHINE_INERTIA) return Optional.empty(); // any small machine: it hardly counts
        Component numbers = Component.translatable("tooltip.trtr.shaft_numbers", String.format(Locale.ROOT, "%.0f", part.stiffness() / 1000), short_(part.inertia())).withStyle(ChatFormatting.DARK_GRAY);
        double[] pulses = part.pulses();
        if (pulses.length == 0) return Optional.of(List.of(numbers));
        return Optional.of(List.of(numbers, Component.translatable("tooltip.trtr.pulses", short_(pulses[0])).withStyle(ChatFormatting.DARK_GRAY)));
    }

    private static String short_(double value) {
        return value >= 10 || value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value) : String.format(Locale.ROOT, "%.1f", value);
    }

    private ShaftNumbers() {}
}
