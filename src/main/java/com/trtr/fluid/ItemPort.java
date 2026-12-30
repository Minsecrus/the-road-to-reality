package com.trtr.fluid;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 设备的固体料口（漏斗、溜槽用）：把一台设备的"投一件料""取一件成品"包成物品处理器。
 * 0 号格只进不出，1 号格只出不进；设备自己不存物品栈，进来的料当场折成成分。
 * 各模块在 RegisterCapabilitiesEvent 里登记：
 * {@code event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, 类型, (entity, side) -> new ItemPort(entity))}。
 */
public final class ItemPort implements IItemHandler {
    /** 设备一侧的两件事。 */
    public interface Device {
        /** 投一件料。simulate 时回答此刻装不装得下，不改状态；答应了就必须真的收（漏斗不看第二次的返回值）。 */
        boolean insertItem(ItemStack one, boolean simulate);

        /** 取成品，绝不多过 max 件（漏斗只记一件，多给的就没了）。simulate 时只回答有什么，不改状态。没有成品返回空。 */
        default ItemStack extractItem(int max, boolean simulate) {
            return ItemStack.EMPTY;
        }
    }

    private final Device device;

    public ItemPort(Device device) {
        this.device = device;
    }

    @Override
    public int getSlots() {
        return 2;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 1 ? device.extractItem(64, true) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot != 0 || stack.isEmpty()) {
            return stack;
        }
        // 一次一件：每件料的成分可以不同，收下几件由设备的余量决定。
        if (!device.insertItem(stack.copyWithCount(1), simulate)) {
            return stack;
        }
        return stack.copyWithCount(stack.getCount() - 1);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return slot == 1 && amount > 0 ? device.extractItem(amount, simulate) : ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && device.insertItem(stack.copyWithCount(1), true);
    }
}
