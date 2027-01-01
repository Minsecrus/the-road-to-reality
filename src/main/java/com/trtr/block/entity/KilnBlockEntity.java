package com.trtr.block.entity;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.chem.Heat;
import com.trtr.crafting.KilnRecipes;
import com.trtr.process.FurnaceParams;
import com.trtr.process.KilnRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 陶窑（docs/012）：四个格位，每格最多 16 件；窑温够了并保温 30 秒后转变。 */
public class KilnBlockEntity extends SmallFurnaceBlockEntity {
    public static final int SLOTS = 4;
    public static final int SLOT_LIMIT = 16;
    /** 高过这个窑温用手掏砖，细泥砖急冷开裂（docs/017）。 */
    public static final double FINE_CLAY_SHOCK_K = 800;
    public static final TagKey<Block> CHIMNEY = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "chimney"));

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final int[] soak = new int[SLOTS];

    public KilnBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.KILN.get(), pos, state);
    }

    /** 砌到这么高就看得出烟囱的好处了（进度树）；再高还有用，只是一节不如一节。 */
    public static final int TALL_CHIMNEY = 3;

    /** 窑正上方连续的烟囱方块数。 */
    public int chimneyHeight() {
        if (level == null) return 0;
        int height = 0;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable().move(0, 1, 0);
        while (level.getBlockState(cursor).is(CHIMNEY)) {
            height++;
            cursor.move(0, 1, 0);
        }
        return height;
    }

    @Override
    public FurnaceParams params() {
        return FurnaceParams.potteryKiln(chimneyHeight());
    }

    /** 陶窑靠烟囱抽风，没有进风口：风箱对着它等于没有炉子。 */
    @Override
    public boolean takesBlast() {
        return false;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return com.trtr.component.HeatLoad.of(items);
    }

    @Override
    protected void process() {
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack result = result(items.get(slot), temperature());
            if (result == null) {
                soak[slot] = 0;
            } else if (++soak[slot] >= com.trtr.lime.KilnHearthBlockEntity.soakSeconds(items.get(slot))) {
                KilnRecipes.notifyFired(level, worldPosition, items.get(slot), result);
                items.set(slot, result);
                soak[slot] = 0;
            }
        }
    }

    private ItemStack result(ItemStack stack, double temperatureK) {
        return smothered() ? KilnRecipes.smotheredResult(stack, temperatureK) : KilnRecipes.result(stack, temperatureK);
    }

    /** 烧成了，可以取走。闷着烧的窑里，等着还原的矿还不算。 */
    public boolean finished(ItemStack stack) {
        return KilnRecipes.finished(stack) && !(smothered() && KilnRecipes.smotheredResult(stack, FINE_CLAY_SHOCK_K) != null);
    }

    /** 装入尽可能多的件数，返回装入了多少。 */
    public int insert(ItemStack stack) {
        if (!KilnRecipes.accepts(stack)) {
            return 0;
        }
        int moved = 0;
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int slot = 0; slot < SLOTS && !stack.isEmpty(); slot++) {
                ItemStack present = items.get(slot);
                boolean merge = pass == 0 && !present.isEmpty() && ItemStack.isSameItemSameComponents(present, stack);
                boolean fresh = pass == 1 && present.isEmpty();
                if (!merge && !fresh) continue;
                int room = Math.min(SLOT_LIMIT, stack.getMaxStackSize()) - present.getCount();
                int count = Math.min(room, stack.getCount());
                if (count <= 0) continue;
                if (fresh) {
                    items.set(slot, stack.split(count));
                    soak[slot] = 0;
                } else {
                    present.grow(count);
                    stack.shrink(count);
                }
                moved += count;
            }
        }
        if (moved > 0) setChanged();
        return moved;
    }

    /** 取出一格：先取已完成的。 */
    public ItemStack takeOut() {
        int chosen = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (items.get(slot).isEmpty()) continue;
            if (finished(items.get(slot))) {
                chosen = slot;
                break;
            }
            chosen = slot;
        }
        if (chosen < 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = items.get(chosen);
        items.set(chosen, ItemStack.EMPTY);
        soak[chosen] = 0;
        setChanged();
        return taken;
    }

    /** 此刻装不装得下这一件（漏斗先问再给）。 */
    public boolean hasRoomFor(ItemStack stack) {
        int limit = Math.min(SLOT_LIMIT, stack.getMaxStackSize());
        return KilnRecipes.accepts(stack) && items.stream().anyMatch(present -> present.isEmpty()
                || present.getCount() < limit && ItemStack.isSameItemSameComponents(present, stack));
    }

    /** 从一格里取走至多 max 件（漏斗用）。 */
    public ItemStack takeOut(int slot, int max) {
        ItemStack taken = items.get(slot).split(max);
        if (items.get(slot).isEmpty()) {
            items.set(slot, ItemStack.EMPTY);
            soak[slot] = 0;
        }
        setChanged();
        return taken;
    }

    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    // ---- 从窑口看见的坯

    /** 客户端上次收到的四格：每格一件，只为画出来（{@code client.FurnaceContents}）。 */
    private final NonNullList<ItemStack> shown = NonNullList.withSize(SLOTS, ItemStack.EMPTY);

    public java.util.List<ItemStack> shown() {
        return java.util.Collections.unmodifiableList(shown);
    }

    /** 记下此刻每格装的是什么，返回和上次是不是不一样。件数不算。 */
    private boolean showWare() {
        boolean changed = false;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (ItemStack.isSameItemSameComponents(items.get(slot), shown.get(slot))) continue;
            shown.set(slot, items.get(slot).copyWithCount(1));
            changed = true;
        }
        return changed;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide() || isRemoved()) return;
        com.trtr.block.Looks.refresh(this);
        if (showWare()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        NonNullList<ItemStack> now = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        for (int slot = 0; slot < SLOTS; slot++) now.set(slot, items.get(slot).copyWithCount(1));
        return ContainerHelper.saveAllItems(new CompoundTag(), now, registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        shown.clear();
        ContainerHelper.loadAllItems(tag, shown, registries);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override
    public Component status() {
        int count = items.stream().mapToInt(ItemStack::getCount).sum();
        return Component.translatable("message.trtr.kiln_status", fireColorText(), fuelCount(), count);
    }

    public void dropContents() {
        items.forEach(this::drop);
        items.clear();
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putIntArray("soak", soak);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        ContainerHelper.loadAllItems(tag, items, registries);
        int[] saved = tag.getIntArray("soak");
        for (int slot = 0; slot < SLOTS; slot++) {
            soak[slot] = slot < saved.length ? saved[slot] : 0;
        }
    }
}
