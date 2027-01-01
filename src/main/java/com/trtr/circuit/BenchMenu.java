package com.trtr.circuit;

import com.trtr.crafting.KnappingMenu;
import com.trtr.storage.Nearby;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * 电工台的菜单。板子和图纸是两个格子；板子上的每个动作——放元件、拿起元件、接线、剪线、拧旋钮——是一个按钮编号，
 * 低四位说做什么，其余是在哪里。改动都在服务端做，客户端看着格子里的板子变。
 */
public class BenchMenu extends AbstractContainerMenu {
    public static final int PLACE = 0, PICK = 1, WIRE = 2, CUT = 3, KNOB = 4, VOLTS = 5, MAKE = 6, DRAW = 7, BUILD = 8, CLEAR = 9;
    public static final int WIDTH = 320, HEIGHT = 236;

    private final Container items;
    private final Player player;
    @Nullable
    private final BenchBlockEntity bench;

    /** 客户端。 */
    public BenchMenu(int id, Inventory inventory) {
        this(id, inventory, null);
    }

    public BenchMenu(int id, Inventory inventory, @Nullable BenchBlockEntity bench) {
        super(CircuitModule.BENCH_MENU.get(), id);
        this.bench = bench;
        this.items = bench == null ? new SimpleContainer(2) : bench.items;
        this.player = inventory.player;
        for (int slot = 0; slot < 2; slot++) {
            int which = slot;
            addSlot(new Slot(items, slot, 178, 154 + 20 * slot) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return BenchBlockEntity.accepts(which, stack);
                }
            });
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 154 + row * 18));
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 212));
    }

    public ItemStack boardStack() {
        return items.getItem(BenchBlockEntity.BOARD);
    }

    /** 台上的板子；没有返回 null。 */
    @Nullable
    public Board board() {
        return Board.of(boardStack());
    }

    /** 旁边的图纸；空白纸和没有都返回 null。 */
    @Nullable
    public Board design() {
        return CircuitBlueprintItem.design(items.getItem(BenchBlockEntity.BLUEPRINT));
    }

    // ---- button numbers

    public static int place(int x, int y, int turn) {
        return PLACE | x << 4 | y << 9 | (turn & 3) << 13;
    }

    public static int wire(int a, int b) {
        return WIRE | a << 4 | b << 13;
    }

    public static int with(int what, int index) {
        return what | index << 4;
    }

    public static int knob(int part, int percent) {
        return KNOB | part << 4 | percent << 12;
    }

    private void set(Board board) {
        ItemStack stack = boardStack().copy();
        stack.set(CircuitModule.BOARD.get(), board);
        items.setItem(BenchBlockEntity.BOARD, stack);
    }

    @Override
    public boolean clickMenuButton(Player who, int button) {
        if (bench == null || !stillValid(who)) return false;
        int what = button & 15, rest = button >>> 4;
        boolean done = switch (what) {
            case MAKE -> make(rest);
            case DRAW -> draw();
            case BUILD -> build();
            default -> board() != null && change(board(), what, rest);
        };
        if (done) {
            bench.getLevel().playSound(null, bench.getBlockPos(), what == WIRE || what == CUT ? SoundEvents.COPPER_PLACE : SoundEvents.ITEM_FRAME_ADD_ITEM,
                    SoundSource.BLOCKS, 0.35F, 1.5F);
            broadcastChanges();
        }
        return done;
    }

    private boolean change(Board board, int what, int rest) {
        // A stack of identical blanks is drawn on as one; parts go on a single board.
        switch (what) {
            case PLACE -> {
                ItemStack held = getCarried();
                if (boardStack().getCount() > 1 || Parts.of(held) == null) return false;
                Board.Placed placed = new Board.Placed(held.copyWithCount(1), rest & 31, rest >> 5 & 15, rest >> 9 & 3, 0.5F);
                if (!board.fits(placed)) return false;
                if (!player.hasInfiniteMaterials()) held.shrink(1);
                set(board.with(placed));
            }
            case PICK -> {
                if (rest >= board.parts().size()) return false;
                ItemStack part = board.parts().get(rest).stack().copy();
                ItemStack held = getCarried();
                if (held.isEmpty()) setCarried(part);
                else if (ItemStack.isSameItemSameComponents(held, part) && held.getCount() < held.getMaxStackSize()) held.grow(1);
                else return false;
                set(board.without(rest));
            }
            case WIRE -> {
                Board next = board.rewirable() ? board.withWire(rest & 511, rest >> 9 & 511) : board;
                if (next == board) return false;
                set(next);
            }
            case CUT -> {
                if (!board.rewirable() || rest >= board.wires().size()) return false;
                set(board.withoutWire(rest));
            }
            case KNOB -> {
                int part = rest & 255, percent = rest >> 8 & 127;
                if (part >= board.parts().size() || !Parts.adjustable(board.parts().get(part).stack())) return false;
                set(board.set(part, percent / 100F));
            }
            case VOLTS -> {
                if (rest >= Board.TAPS.length) return false;
                set(board.withVolts(Board.TAPS[rest]));
            }
            case CLEAR -> {
                if (board.parts().isEmpty() && (!board.rewirable() || board.wires().isEmpty())) return false;
                for (Board.Placed placed : board.parts()) KnappingMenu.give(player, placed.stack().copy());
                set(new Board(board.kind(), board.volts(), java.util.List.of(), board.rewirable() ? java.util.List.of() : board.wires()));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /** 手边的料：随身的，加上台子旁边架上箱里的。 */
    public Container materials() {
        return Nearby.of(player, bench == null ? player.blockPosition() : bench.getBlockPos());
    }

    /** 台子在哪儿；客户端不知道，是 null。 */
    @Nullable
    BlockPos at() {
        return bench == null ? null : bench.getBlockPos();
    }

    private boolean make(int bits) {
        Making.Recipe recipe = Making.Recipe.unpack(bits);
        ItemStack made = recipe.kind().make(player, materials(), recipe);
        if (made.isEmpty()) return false;
        KnappingMenu.give(player, made);
        return true;
    }

    /** 照台上的板子描一张图；图纸格里要有纸或旧图。 */
    private boolean draw() {
        Board board = board();
        ItemStack paper = items.getItem(BenchBlockEntity.BLUEPRINT);
        if (board == null || paper.isEmpty() || board.parts().isEmpty() && board.wires().isEmpty()) return false;
        ItemStack drawn = CircuitBlueprintItem.of(board);
        if (paper.is(Items.PAPER) && paper.getCount() > 1) {
            paper.shrink(1);
            KnappingMenu.give(player, drawn);
            items.setChanged();
        } else {
            items.setItem(BenchBlockEntity.BLUEPRINT, drawn);
        }
        return true;
    }

    /** 照图纸装：元件从背包里拿。一叠空板子只装一块，装好的留在台上，其余退回背包。 */
    private boolean build() {
        Board design = design();
        ItemStack blank = boardStack().copy();
        if (design == null || blank.isEmpty()) return false;
        ItemStack made = BenchBlockEntity.assemble(design, blank, player, materials());
        if (made.isEmpty()) return false;
        items.setItem(BenchBlockEntity.BOARD, made);
        if (!blank.isEmpty()) KnappingMenu.give(player, blank);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem(), before = stack.copy();
        boolean moved = index < 2 ? moveItemStackTo(stack, 2, slots.size(), true) : moveItemStackTo(stack, 0, 2, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player who) {
        return items.stillValid(who);
    }
}
