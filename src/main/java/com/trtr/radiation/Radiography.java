package com.trtr.radiation;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

import com.trtr.component.Compositions;
import com.trtr.haulage.Carried;
import com.trtr.ordnance.OrdnanceModule;
import com.trtr.process.Gunnery;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 射线照相：源在一边，干版在另一边，件里的气孔、夹渣挡得少，版上就是一块黑。用掉一张干版。
 * X 光管也可以直接调 {@link #expose}。
 */
public final class Radiography {
    private record Subject(Predicate<ItemStack> piece, BiFunction<Player, ItemStack, Component> finding) {}

    private static final List<Subject> SUBJECTS = new ArrayList<>();

    /** 扩展点：这种工件照出来看得见什么。 */
    public static synchronized void register(Predicate<ItemStack> piece, Function<ItemStack, Component> finding) {
        SUBJECTS.add(new Subject(piece, (player, stack) -> finding.apply(stack)));
    }

    /** 扩展点：一次照一整叠，把坏的挑出来（燃料棒的焊口）。finding 可以改这一叠。 */
    public static synchronized void registerSorting(Predicate<ItemStack> piece, BiFunction<Player, ItemStack, Component> finding) {
        SUBJECTS.add(new Subject(piece, finding));
    }

    static void init() {
        // Holes show black on the plate wherever they are; what the metal is made of does not, except that mottled iron breaks the picture up.
        register(stack -> stack.is(OrdnanceModule.CANNON_CASTING.get()) || stack.is(OrdnanceModule.CANNON_BARREL.get()), stack -> {
            double burst = Gunnery.burstChance(Gunnery.FULL_CHARGE, Gunnery.weakness(Compositions.of(stack), com.trtr.ironworks.Castings.flaw(stack).voids()));
            return burst <= 0 ? com.trtr.ironworks.Castings.radiograph(stack) : com.trtr.ironworks.Castings.radiograph(stack).copy()
                    .append(Component.translatable("message.trtr.radiograph.gun", Math.max(1, Math.round(burst * 100))));
        });
        register(com.trtr.ironworks.Castings::isCast, com.trtr.ironworks.Castings::radiograph);
    }

    public static boolean canExpose(ItemStack piece) {
        return SUBJECTS.stream().anyMatch(subject -> subject.piece.test(piece));
    }

    /** 照一张：从身上用掉一张干版，告诉他看见了什么。照不了、没有版返回 false。 */
    public static boolean expose(Player player, ItemStack piece) {
        for (Subject subject : SUBJECTS) {
            if (!subject.piece.test(piece)) continue;
            Container carried = Carried.of(player);
            for (int slot = 0; slot < carried.getContainerSize(); slot++) {
                ItemStack plate = carried.getItem(slot);
                if (!plate.is(RadiationModule.PHOTOGRAPHIC_PLATE.get()) || plate.has(RadiationModule.LAID.get())) continue;
                plate.consume(1, player);
                carried.setChanged();
                player.displayClientMessage(subject.finding.apply(player, piece), false);
                return true;
            }
            player.displayClientMessage(Component.translatable("message.trtr.radiograph.no_plate"), true);
            return false;
        }
        return false;
    }

    private Radiography() {}
}
