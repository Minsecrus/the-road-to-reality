package com.trtr.circuit;

import java.util.function.Predicate;

import com.trtr.civ.Milestone;
import com.trtr.crafting.KnappingMenu;
import com.trtr.settler.Hands;
import com.trtr.settler.Profession;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 装配工：工位是一张电工台，台上那张图纸就是他的活。从仓库取一块空板子和图上的元件，装好交回仓库，一块接一块，直到缺料。
 * 缺哪一件，他会说。"带徒弟"的凭据：主人手里有过一块装了元件的板子。
 */
public final class AssemblerJob extends Profession {
    /** 装一块板子玩家要多久，刻。 */
    private static final int TICKS = 200;

    AssemblerJob() {
        super("assembler", Milestone.ELECTROLYSIS.level());
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(CircuitModule.ELECTRICIAN_BENCH.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        Board board = Board.of(stack);
        return board != null && board.parts().size() >= 3;
    }

    /** 装得下这张图的空板子；印刷板的线要正好是图上的线。 */
    private static Predicate<ItemStack> blank(Board design) {
        return stack -> {
            Board board = Board.of(stack);
            return board != null && board.kind() != Board.Kind.COPPER_CLAD && board.parts().isEmpty() && BenchBlockEntity.suits(design, board.kind())
                    && (board.kind() != Board.Kind.PRINTED || new java.util.HashSet<>(board.wires()).equals(new java.util.HashSet<>(BenchBlockEntity.wires(design, board))));
        };
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof BenchBlockEntity bench)) return null;
        Board design = bench.design();
        if (design == null) return deposit(worker, level, stack -> false);
        Predicate<ItemStack> blank = blank(design);
        Predicate<ItemStack> useful = blank.or(stack -> design.parts().stream().anyMatch(placed -> BenchBlockEntity.matches(placed.stack(), stack)));
        if (worker.carried(useful.negate()) > 0) {
            Task away = deposit(worker, level, useful);
            if (away != null) return away;
        }
        Settlement settlement = worker.settlement();
        if (settlement == null) return null;
        // Everything for one board has to be there before he takes the first piece.
        String lacking = worker.carried(blank) + Store.count(level, settlement, blank) == 0 ? "message.trtr.assembler_no_board" : null;
        Task fetch = worker.carried(blank) == 0 ? fetch(worker, level, blank, 1) : null;
        for (Board.Placed placed : design.parts()) {
            Predicate<ItemStack> same = stack -> BenchBlockEntity.matches(placed.stack(), stack);
            int needed = (int) design.parts().stream().filter(other -> BenchBlockEntity.matches(placed.stack(), other.stack())).count();
            int missing = needed - worker.carried(same);
            if (missing <= 0) continue;
            if (Store.count(level, settlement, same) < missing) lacking = "message.trtr.assembler_no_part";
            if (fetch == null) fetch = fetch(worker, level, same, missing);
        }
        if (lacking != null) {
            report(worker, level, lacking);
            return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
        }
        if (fetch != null) return fetch;
        settled(worker);
        return new Task(station, TICKS, () -> Hands.with(worker, level, hands -> {
            for (int slot = 0; slot < worker.inventory().getContainerSize(); slot++) {
                hands.getInventory().add(worker.inventory().removeItemNoUpdate(slot));
            }
            assemble(hands, design, blank);
        }));
    }

    private static void assemble(Player hands, Board design, Predicate<ItemStack> blank) {
        for (ItemStack stack : hands.getInventory().items) {
            if (stack.isEmpty() || !blank.test(stack)) continue;
            ItemStack made = BenchBlockEntity.assemble(design, stack, hands);
            if (!made.isEmpty()) KnappingMenu.give(hands, made);
            return;
        }
    }
}
