package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;

import com.trtr.haulage.Carried;
import com.trtr.semiconductor.Chip;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 电工台上摆着的两样东西：正在做的板子，和旁边的图纸。人走了还在台上；装配工照着图纸做。 */
public class BenchBlockEntity extends BlockEntity {
    public static final int BOARD = 0, BLUEPRINT = 1;

    public final SimpleContainer items = new SimpleContainer(2) {
        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return accepts(slot, stack);
        }

        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && player.canInteractWithBlock(worldPosition, 4);
        }

        @Override
        public void setChanged() {
            super.setChanged();
            BenchBlockEntity.this.setChanged();
        }
    };

    public BenchBlockEntity(BlockPos pos, BlockState state) {
        super(CircuitModule.BENCH_ENTITY.get(), pos, state);
    }

    static boolean accepts(int slot, ItemStack stack) {
        return slot == BOARD ? stack.getItem() instanceof BoardItem : stack.is(CircuitModule.CIRCUIT_BLUEPRINT.get()) || stack.is(Items.PAPER);
    }

    public Board design() {
        return CircuitBlueprintItem.design(items.getItem(BLUEPRINT));
    }

    // ---- a board out of a blueprint

    /** 身上这件能不能顶图纸上的那一件：同一类元件，做法一样，或者数值相差不到两成半。 */
    public static boolean matches(ItemStack wanted, ItemStack held) {
        Part a = Parts.of(wanted), b = Parts.of(held);
        if (a == null || b == null || a.kind() != b.kind() || Parts.adjustable(wanted) != Parts.adjustable(held)) return false;
        Making.Recipe recipe = wanted.get(CircuitModule.MADE.get());
        if (recipe != null) return recipe.equals(held.get(CircuitModule.MADE.get()));
        if (a.kind() == Part.Kind.CHIP) return wanted.get(Chip.CHIP.get()).design().equals(held.get(Chip.CHIP.get()).design());
        return near(a.a(), b.a()) && (a.kind() != Part.Kind.TRIODE || near(a.b(), b.b()));
    }

    private static boolean near(double wanted, double held) {
        return wanted == 0 ? held == 0 : Math.abs(held / wanted - 1) < 0.25;
    }

    /** 图纸画在这种板子上放不放得下。 */
    public static boolean suits(Board design, Board.Kind kind) {
        if (kind == Board.Kind.COPPER_CLAD) return design.kind().columns <= kind.columns && design.kind().rows <= kind.rows && !design.wires().isEmpty();
        return design.kind().columns <= kind.columns && design.kind().rows <= kind.rows && design.parts().size() <= kind.most;
    }

    /** 图纸上的线搬到另一种板子上：接线柱的编号跟着格子的宽窄变，端子还是那个端子。 */
    public static List<Board.Wire> wires(Board design, Board blank) {
        List<Board.Wire> wires = new ArrayList<>();
        for (Board.Wire wire : design.wires()) wires.add(new Board.Wire(moved(design, blank, wire.a()), moved(design, blank, wire.b())));
        return wires;
    }

    private static int moved(Board from, Board to, int point) {
        Board.Terminal terminal = from.terminal(point);
        return terminal != null ? to.point(terminal) : to.point(point % from.kind().columns, point / from.kind().columns);
    }

    /** 图纸还差哪一件；齐了返回空。对每一件找背包里一件没派过用场的。 */
    public static ItemStack missing(Board design, Container carried) {
        int[] left = counts(carried);
        for (Board.Placed placed : design.parts()) {
            int found = find(placed.stack(), carried, left);
            if (found < 0) return placed.stack();
            left[found]--;
        }
        return ItemStack.EMPTY;
    }

    private static int[] counts(Container carried) {
        int[] left = new int[carried.getContainerSize()];
        for (int slot = 0; slot < left.length; slot++) left[slot] = carried.getItem(slot).getCount();
        return left;
    }

    private static int find(ItemStack wanted, Container carried, int[] left) {
        for (int slot = 0; slot < left.length; slot++) if (left[slot] > 0 && matches(wanted, carried.getItem(slot))) return slot;
        return -1;
    }

    /**
     * 照图纸在一块空板子上装齐，元件从 maker 身上拿。覆铜板只描线（整叠一起描）。
     * 印刷板的线是蚀好的，不改；图纸对不上就由它去。
     */
    public static ItemStack assemble(Board design, ItemStack blank, Player maker) {
        return assemble(design, blank, maker, Carried.of(maker));
    }

    /** 同上，元件从 carried 里拿：随身的，加上台子旁边架上箱里的。 */
    static ItemStack assemble(Board design, ItemStack blank, Player maker, Container carried) {
        Board board = Board.of(blank);
        if (board == null || !board.parts().isEmpty() || !suits(design, board.kind())) return ItemStack.EMPTY;
        ItemStack made = blank.copyWithCount(board.kind() == Board.Kind.COPPER_CLAD ? blank.getCount() : 1);
        List<Board.Wire> wires = board.kind() == Board.Kind.PRINTED ? board.wires() : wires(design, board);
        List<Board.Placed> parts = new ArrayList<>();
        if (board.kind() != Board.Kind.COPPER_CLAD) {
            boolean free = maker.hasInfiniteMaterials();
            if (!free && !missing(design, carried).isEmpty()) return ItemStack.EMPTY;
            for (Board.Placed placed : design.parts()) {
                ItemStack part = placed.stack().copyWithCount(1);
                if (!free) part = carried.removeItem(find(placed.stack(), carried, counts(carried)), 1);
                parts.add(new Board.Placed(part, placed.x(), placed.y(), placed.turn(), placed.setting()));
            }
        }
        made.set(CircuitModule.BOARD.get(), new Board(board.kind(), design.volts(), parts, wires));
        blank.shrink(made.getCount());
        return made;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("board", items.getItem(BOARD).saveOptional(registries));
        tag.put("blueprint", items.getItem(BLUEPRINT).saveOptional(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.setItem(BOARD, ItemStack.parseOptional(registries, tag.getCompound("board")));
        items.setItem(BLUEPRINT, ItemStack.parseOptional(registries, tag.getCompound("blueprint")));
    }
}
