package com.trtr.life;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 生活模块的方块实体：只保存状态，不逐刻运行；随时间推进的过程都是惰性求值（docs/023）。 */
public final class LifeBlockEntities {
    /** 树皮盒（5 格）、藤筐（9 格）。界面借用原版漏斗、发射器的。 */
    public static final class StorageBlockEntity extends BaseContainerBlockEntity {
        private NonNullList<ItemStack> items;

        public StorageBlockEntity(BlockPos pos, BlockState state) {
            super(LifeModule.STORAGE.get(), pos, state);
            items = NonNullList.withSize(state.getBlock() instanceof LifeBlocks.StorageBlock box ? box.slots() : 9, ItemStack.EMPTY);
        }

        @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
        @Override protected NonNullList<ItemStack> getItems() { return items; }
        @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
        @Override public int getContainerSize() { return items.size(); }

        /** 树皮盒只装干货（docs/020 容器）：不收装着水、奶的容器，也不收会坏的食物。藤筐、冰窖不限。 */
        public boolean barkBox() {
            return getBlockState().is(LifeModule.BARK_BOX.get());
        }

        @Override
        public boolean canPlaceItem(int slot, ItemStack stack) {
            return !barkBox() || LifeFinal.dryGoods(stack);
        }

        @Override
        protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
            if (items.size() == 5) {
                HopperMenu menu = new HopperMenu(id, inventory, this);
                // 原版漏斗界面的格子什么都收：换成问 canPlaceItem 的格子，手放、Shift 点都挡得住。
                for (int i = 0; i < items.size(); i++) {
                    net.minecraft.world.inventory.Slot old = menu.slots.get(i);
                    net.minecraft.world.inventory.Slot checked = new net.minecraft.world.inventory.Slot(this, i, old.x, old.y) {
                        @Override
                        public boolean mayPlace(ItemStack stack) {
                            return canPlaceItem(getContainerSlot(), stack);
                        }
                    };
                    checked.index = old.index;
                    menu.slots.set(i, checked);
                }
                return menu;
            }
            return new DispenserMenu(id, inventory, this);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            items = NonNullList.withSize(items.size(), ItemStack.EMPTY);
            ContainerHelper.loadAllItems(tag, items, registries);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ContainerHelper.saveAllItems(tag, items, registries);
        }
    }

    /**
     * 锅、鞣池、牲畜圈、晾架共用的状态：几件物品、一个起始时刻、几个整数、一个模式名。
     * 各方块自己解释这些字段。
     */
    public static final class VatBlockEntity extends BlockEntity {
        public static final int SLOTS = 4;
        private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        private long start;
        private int a;
        private int b;
        private int c;
        private String mode = "";

        public VatBlockEntity(BlockPos pos, BlockState state) {
            super(LifeModule.VAT.get(), pos, state);
        }

        public NonNullList<ItemStack> items() { return items; }
        public long start() { return start; }
        public int a() { return a; }
        public int b() { return b; }
        public int c() { return c; }
        public String mode() { return mode; }

        /** 状态变了就把外观属性对上（docs/033）；只在档位变化时写方块。 */
        @Override
        public void setChanged() {
            super.setChanged();
            com.trtr.block.Looks.refresh(this);
        }

        public void setStart(long start) { this.start = start; setChanged(); }
        public void setA(int a) { this.a = a; setChanged(); }
        public void setB(int b) { this.b = b; setChanged(); }
        public void setC(int c) { this.c = c; setChanged(); }
        public void setMode(String mode) { this.mode = mode; setChanged(); }

        /** 把起始时刻往前拨，相当于已经过了这么久。命令、测试用。 */
        public void advance(long ticks) {
            setStart(start - ticks);
        }

        public long elapsed() {
            return level == null ? 0 : level.getGameTime() - start;
        }

        public int count() {
            int count = 0;
            for (ItemStack stack : items) count += stack.getCount();
            return count;
        }

        /** 放进一件；满了返回 false。 */
        public boolean add(ItemStack one) {
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).isEmpty()) {
                    items.set(i, one);
                    setChanged();
                    return true;
                }
            }
            return false;
        }

        public void clear() {
            items.clear();
            setChanged();
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            items.clear();
            ContainerHelper.loadAllItems(tag, items, registries);
            start = tag.getLong("Start");
            a = tag.getInt("A");
            b = tag.getInt("B");
            c = tag.getInt("C");
            mode = tag.getString("Mode");
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            ContainerHelper.saveAllItems(tag, items, registries);
            tag.putLong("Start", start);
            tag.putInt("A", a);
            tag.putInt("B", b);
            tag.putInt("C", c);
            tag.putString("Mode", mode);
        }
    }

    private LifeBlockEntities() {}
}
