package com.trtr.storage;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 放着的周转箱。贴了某个工人名字的是他的工具箱：只有他从这里领，领走几件记着，用完的还回这里（{@link #giveBack}），
 * 他做出来的别的东西照旧交公。封着的谁也不动，整箱搬走才算数。
 */
public class ToteBlockEntity extends BaseContainerBlockEntity {
    private NonNullList<ItemStack> items = NonNullList.withSize(ToteItem.SLOTS, ItemStack.EMPTY);
    @Nullable
    private ToteLabel label;
    /** 主人领出去、还没还的。 */
    private final Map<Item, Integer> out = new HashMap<>();

    public ToteBlockEntity(BlockPos pos, BlockState state) {
        super(StorageModule.TOTE_ENTITY.get(), pos, state);
    }

    @Nullable
    public ToteLabel label() {
        return label;
    }

    public void setLabel(@Nullable ToteLabel label) {
        this.label = label;
        out.clear();
        setChanged();
        if (level == null) return;
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(ToteBlock.LABELLED, label != null));
        invalidateCapabilities(); // a sealed box opens for nobody
    }

    public boolean sealed() {
        return label != null && label.sealed();
    }

    /** 归谁用；没写名字是 null。 */
    @Nullable
    public UUID owner() {
        return label == null ? null : label.holder().orElse(null);
    }

    /** 主人从这里领走了这些。 */
    public void issued(ItemStack stack) {
        out.merge(stack.getItem(), stack.getCount(), Integer::sum);
        setChanged();
    }

    /** 主人拿回来的东西里，从这里领走的放回这里；返回剩下的。 */
    public ItemStack giveBack(ItemStack stack, boolean simulate) {
        int owed = Math.min(stack.getCount(), out.getOrDefault(stack.getItem(), 0));
        if (owed <= 0) return stack;
        ItemStack rest = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(new net.neoforged.neoforge.items.wrapper.InvWrapper(this),
                stack.copyWithCount(owed), simulate);
        int back = owed - rest.getCount();
        if (!simulate && back > 0) {
            out.computeIfPresent(stack.getItem(), (item, count) -> count > back ? count - back : null);
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - back);
    }

    /** 连箱带货的一件物品，和拆下来的一样。 */
    public ItemStack boxed() {
        ItemStack stack = new ItemStack(StorageModule.TOTE_ITEM.get());
        stack.applyComponents(collectComponents());
        return stack;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return !sealed() && stack.canFitInsideContainerItems();
    }

    @Override
    public boolean canTakeItem(net.minecraft.world.Container into, int slot, ItemStack stack) {
        return !sealed();
    }

    @Override
    public int getContainerSize() {
        return ToteItem.SLOTS;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("block.trtr.tote");
    }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new ShulkerBoxMenu(id, inventory, this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        label = input.get(StorageModule.TOTE_LABEL.get());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        components.set(StorageModule.TOTE_LABEL.get(), label);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("label");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        if (label != null) ToteLabel.CODEC.encodeStart(RegistryOps.create(NbtOps.INSTANCE, registries), label).result().ifPresent(saved -> tag.put("label", saved));
        CompoundTag lent = new CompoundTag();
        out.forEach((item, count) -> lent.putInt(BuiltInRegistries.ITEM.getKey(item).toString(), count));
        tag.put("out", lent);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        label = tag.contains("label") ? ToteLabel.CODEC.parse(RegistryOps.create(NbtOps.INSTANCE, registries), tag.get("label")).result().orElse(null) : null;
        out.clear();
        CompoundTag lent = tag.getCompound("out");
        for (String item : lent.getAllKeys()) out.put(BuiltInRegistries.ITEM.get(ResourceLocation.parse(item)), lent.getInt(item));
    }
}
