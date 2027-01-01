package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.mixin.MenuAccessor;
import com.trtr.mixin.SlotAccessor;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 背包的一格。原版和本模组的界面只要带着随身 36 格，打开时就自动接上（{@link #attach}），摆在右边，什么都不用写。
 * 要自己安排位置的界面，在两端的菜单构造里写 {@code PackSlot.all(player).forEach(this::addSlot)}，
 * 客户端用 {@code client.ScrollSlots} 摆出来，就不再自动接。没摆出来的格子不画、点不到。
 * 格数恒为 {@link PackItem#largest()}，超出当前背包容量的几格不可用，换包不用重开界面。
 */
public class PackSlot extends Slot {
    private boolean shown = true;

    public PackSlot(Container pack, int index, int x, int y) {
        super(pack, index, x, y);
    }

    /** 玩家背着的那只背包的全部格子，跟着换包走。 */
    public static List<PackSlot> all(Player player) {
        Container inside = new WornPack.Inside(player);
        List<PackSlot> slots = new ArrayList<>();
        for (int index = 0; index < PackItem.largest(); index++) {
            PackSlot slot = new PackSlot(inside, index, 0, 0);
            slot.shown = !player.level().isClientSide();
            slots.add(slot);
        }
        return slots;
    }

    /**
     * 打开一个界面时把背包接在后面。两端各调一次，认的条件相同，所以格子对得上。
     * 别的模组的菜单不碰：它们常按格子总数认位置，要带背包由它们自己加。
     */
    public static void attach(AbstractContainerMenu menu, Player player) {
        int main = 0;
        for (Slot slot : menu.slots) {
            if (slot.container instanceof PackContainer || slot.container instanceof WornPack.Inside) return;
            if (isMain(slot, player)) main++;
        }
        String kind = menu.getClass().getName();
        if (main != 36 || !kind.startsWith("net.minecraft.") && !kind.startsWith(TRTR.class.getPackageName())) return;
        for (PackSlot slot : all(player)) ((MenuAccessor) menu).trtr$addSlot(slot);
    }

    /** 随身 36 格之一。 */
    public static boolean isMain(Slot slot, Player player) {
        return slot.container == player.getInventory() && slot.getContainerSlot() < 36;
    }

    /** 随身 36 格从第几格开始；没有是 -1。 */
    public static int firstMain(List<Slot> slots, Player player) {
        for (int index = 0; index < slots.size(); index++) if (isMain(slots.get(index), player)) return index;
        return -1;
    }

    /** 这一段里第一个背包格子；没有是 -1。 */
    public static int firstIn(List<Slot> slots, int from, int to) {
        for (int index = from; index < to; index++) {
            if (slots.get(index) instanceof PackSlot && !(slots.get(index) instanceof BackSlot)) return index;
        }
        return -1;
    }

    /** 把同类的补进背包里已有的堆。 */
    public boolean topUp(ItemStack stack) {
        return container instanceof WornPack.Inside inside && PackContainer.of(inside.player()).take(stack, false) > 0;
    }

    /** Shift 快移搬走以后的收尾，和原版各菜单末尾那几行一样。 */
    public static ItemStack taken(Slot slot, ItemStack left, ItemStack before, Player player) {
        slot.setByPlayer(left.isEmpty() ? ItemStack.EMPTY : left, before);
        slot.onTake(player, left);
        return before;
    }

    /** 当前背包有没有这一格。 */
    public boolean exists() {
        return getContainerSlot() < container.getContainerSize();
    }

    /** 客户端摆位置。滚出视野、界面不画它的时候 {@code shown} 为假。 */
    public void place(int x, int y, boolean shown) {
        ((SlotAccessor) this).trtr$setX(x);
        ((SlotAccessor) this).trtr$setY(y);
        this.shown = shown;
    }

    @Override
    public boolean isActive() {
        return shown && exists();
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return exists() && stack.canFitInsideContainerItems() && container.canPlaceItem(getContainerSlot(), stack);
    }

    /** 创造模式的物品栏只在客户端结算双击归拢，看不见的格子不能让它拿。 */
    @Override
    public boolean mayPickup(Player player) {
        return exists() && (shown || !player.hasInfiniteMaterials());
    }
}
