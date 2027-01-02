package com.trtr.control;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.DryCells;
import com.trtr.electric.ElectricModule;
import com.trtr.process.Registers;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;

/**
 * 柜子里的存储板和它的电池。柜子有电时存储器吃柜子的电；停了电靠板上那节干电池撑着，电池没了或者走空了，存的全没。
 * 电池搁着自己也在走，一节撑一年上下，所以要记得换。
 */
final class Memory implements DryCells.Holder {
    /** 干电池的保存期，一两年（糊式锌锰电池，室温）；游戏里一年九十六天。存储器自己吃的比这还少。 */
    private static final double SHELF_WATTS = DryCells.JOULES / (96 * 1200);
    /** 剩这么点就亮灯催人。 */
    static final int LOW = 15;

    private ItemStack board = ItemStack.EMPTY, cell = ItemStack.EMPTY;
    private double owed;
    final Registers registers = new Registers();
    /** 停电的时候忘过一回，还没有人来看。 */
    private boolean lost;

    boolean fitted() {
        return !board.isEmpty();
    }

    /** 停了电还记得住。 */
    boolean keeps() {
        return fitted() && cell.is(ElectricModule.DRY_CELL.get());
    }

    boolean lost() {
        return lost;
    }

    void seen() {
        lost = false;
    }

    /** 过一秒。返回这一秒还记得住：有电，或者电池撑着。没有板子的永远记不住。 */
    boolean second(boolean powered) {
        if (!fitted()) return false;
        if (keeps()) DryCells.draw(this, SHELF_WATTS);
        if (powered || keeps()) return true;
        if (!registers.blank()) lost = true;
        registers.clear();
        return false;
    }

    static boolean takes(ItemStack stack) {
        return stack.is(ControlModule.MEMORY_BOARD.get()) || stack.is(ElectricModule.DRY_CELL.get());
    }

    /** 插板子、换电池；换下来的给他。用不上返回 false。 */
    boolean use(Player player, ItemStack held) {
        if (held.is(ControlModule.MEMORY_BOARD.get()) && !fitted()) {
            board = held.copyWithCount(1);
            held.consume(1, player);
            return true;
        }
        if (!held.is(ElectricModule.DRY_CELL.get()) || !fitted()) return false;
        ItemStack old = cell;
        cell = held.copyWithCount(1);
        owed = 0;
        held.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        return true;
    }

    /** 先取电池，再取板子；板子拔下来，上面记的就没了。 */
    void eject(Player player) {
        if (!cell.isEmpty()) {
            KnappingMenu.give(player, cell);
            cell = ItemStack.EMPTY;
        } else if (fitted()) {
            KnappingMenu.give(player, board);
            board = ItemStack.EMPTY;
            registers.clear();
            lost = false;
        }
    }

    void fit(ItemStack board, ItemStack cell) {
        this.board = board;
        this.cell = cell;
    }

    void drop(Level level, BlockPos pos) {
        for (ItemStack part : new ItemStack[] {board, cell}) if (!part.isEmpty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), part);
        board = cell = ItemStack.EMPTY;
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (!fitted()) return;
        CompoundTag memory = new CompoundTag();
        memory.put("board", board.save(registries));
        memory.put("cell", cell.saveOptional(registries));
        memory.putDouble("owed", owed);
        memory.putIntArray("words", registers.words());
        memory.putBoolean("lost", lost);
        tag.put("memory", memory);
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag memory = tag.getCompound("memory");
        board = ItemStack.parseOptional(registries, memory.getCompound("board"));
        cell = ItemStack.parseOptional(registries, memory.getCompound("cell"));
        owed = memory.getDouble("owed");
        registers.restore(memory.getIntArray("words"));
        lost = memory.getBoolean("lost");
    }

    /** 柜面上要的：有没有板子，电池剩百分之几，没有电池是 −1，各个数。 */
    void panel(CompoundTag tag) {
        tag.putBoolean("memory", fitted());
        tag.putInt("cell", cell.isEmpty() ? -1 : DryCells.percent(cell));
        if (fitted()) tag.putIntArray("words", registers.words());
        tag.putBoolean("forgot", lost);
    }

    int percent() {
        return DryCells.percent(cell);
    }

    @Override
    public ItemStack cell() {
        return cell;
    }

    @Override
    public void setCell(ItemStack cell) {
        this.cell = cell;
    }

    @Override
    public double owed() {
        return owed;
    }

    @Override
    public void setOwed(double joules) {
        owed = joules;
    }
}
