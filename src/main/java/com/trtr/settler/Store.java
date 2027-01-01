package com.trtr.settler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * 一处仓库（docs/021 五）：仓库旗周围 {@link #RADIUS} 格内的容器，原版容器或任何提供物品能力的方块。
 *
 * <p>聚落里的旗合起来是一处，聚落外面的旗每面自成一处工地仓库。东西不会自己从一处跑到另一处，要有人搬，所以动仓库以前先要说清是哪一处：
 * 整个聚落的账用 {@link Settlement#store}，工人用他走得到的那几处 {@link SettlerEntity#stores}。
 */
public final class Store {
    public static final int RADIUS = 4;
    private static final int HEIGHT = 2;
    /** 不是原版式容器、但应算作仓库的方块。 */
    public static final TagKey<Block> STORAGE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("trtr", "settler/storage"));

    private final ServerLevel level;
    private final Settlement settlement;
    private final boolean home;
    @Nullable
    private final BlockPos flag;
    private final List<IItemHandler> chests = new ArrayList<>();
    private final List<BlockEntity> holders = new ArrayList<>();

    /** flag 在聚落里，或者是 null：公共仓库。seen 里的容器已经算在别处了。 */
    Store(ServerLevel level, Settlement settlement, @Nullable BlockPos flag, Set<BlockPos> seen) {
        this.level = level;
        this.settlement = settlement;
        this.flag = flag;
        home = flag == null || settlement.contains(flag);
        for (BlockPos each : home ? settlement.homeFlags() : List.of(flag)) read(each, seen);
    }

    /** 顺手清掉已经被拆掉的旗。 */
    private void read(BlockPos flag, Set<BlockPos> seen) {
        if (!level.isAreaLoaded(flag, RADIUS)) return; // reading a chest across the edge would pull a stopped chunk in
        if (!level.getBlockState(flag).is(SettlerModule.STORAGE_FLAG.get())) {
            settlement.removeStorage(flag);
            return;
        }
        // Nearest container first: goods go into the chest beside the flag before one at the edge of its reach.
        List<BlockPos> cells = BlockPos.betweenClosedStream(flag.offset(-RADIUS, -HEIGHT, -RADIUS), flag.offset(RADIUS, HEIGHT, RADIUS))
                .map(BlockPos::immutable).sorted(Comparator.comparingDouble(cell -> cell.distSqr(flag))).toList();
        for (BlockPos pos : cells) {
            if (!seen.add(pos)) continue;
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity == null) continue;
            // A container is wrapped directly so that the two halves of a double chest are not counted twice.
            // Only real storage counts: a furnace or machine that happens to expose an item handler
            // must not swallow the settlement's goods. Other mods' containers opt in through the tag.
            IItemHandler handler = entity instanceof Container container ? new InvWrapper(container)
                    : level.getBlockState(pos).is(STORAGE) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null)
                    : null;
            if (handler == null) continue;
            chests.add(handler);
            holders.add(entity);
        }
    }

    /** 去这里要走到哪面旗跟前；只有 {@link SettlerEntity#stores} 给的才有。 */
    public BlockPos flag() {
        return flag;
    }

    /** 同一处，箱子重新看一遍。 */
    Store again() {
        return settlement.store(level, flag);
    }

    List<IItemHandler> chests() {
        return chests;
    }

    /** 每一叠的样子；要拿走用 {@link #take}。 */
    public Stream<ItemStack> stacks() {
        return chests.stream().flatMap(chest -> IntStream.range(0, chest.getSlots()).mapToObj(chest::getStackInSlot)).filter(stack -> !stack.isEmpty());
    }

    public int count(Predicate<ItemStack> filter) {
        return stacks().filter(filter).mapToInt(ItemStack::getCount).sum();
    }

    public int count(Item item) {
        return count(stack -> stack.is(item));
    }

    public boolean has(Predicate<ItemStack> filter) {
        return stacks().anyMatch(filter);
    }

    /** 第一叠符合条件的，抄一份，不取出；没有返回空。 */
    public ItemStack peek(Predicate<ItemStack> filter) {
        return stacks().filter(filter).findFirst().map(ItemStack::copy).orElse(ItemStack.EMPTY);
    }

    /** 取出最多 count 件符合条件的物品（保留各自的组件）。从公共仓库取走的记入聚落的消耗，工地上用掉的不算：价格只看公共仓库。 */
    public List<ItemStack> take(Predicate<ItemStack> filter, int count) {
        List<ItemStack> taken = draw(filter, count);
        if (home) for (ItemStack out : taken) settlement.recordConsumption(id(out), out.getCount());
        return taken;
    }

    /** 同上，卖出去、付出去的：不是自己用掉的，不算消耗，也就不抬价。 */
    List<ItemStack> draw(Predicate<ItemStack> filter, int count) {
        List<ItemStack> taken = new ArrayList<>();
        int left = count;
        for (IItemHandler chest : chests) {
            for (int slot = 0; slot < chest.getSlots() && left > 0; slot++) {
                ItemStack stack = chest.getStackInSlot(slot);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                ItemStack out = chest.extractItem(slot, left, false);
                if (out.isEmpty()) continue;
                left -= out.getCount();
                taken.add(out);
            }
        }
        return taken;
    }

    /** 取一件符合条件的，照 order 排在最前面的那一叠里取。 */
    List<ItemStack> takeFirst(Predicate<ItemStack> filter, Comparator<ItemStack> order) {
        ItemStack first = stacks().filter(filter).min(order).map(ItemStack::copy).orElse(ItemStack.EMPTY);
        return first.isEmpty() ? List.of() : take(stack -> ItemStack.isSameItemSameComponents(stack, first), 1);
    }

    /** 仓库停过一阵再打开：先把这些天食物的变化算上。 */
    void settleFood() {
        for (BlockEntity holder : holders) com.trtr.life.Larder.visit(level, holder);
    }

    /** 放进去，返回放不下的部分。 */
    public ItemStack insert(ItemStack stack) {
        return insert(stack, false);
    }

    /** 放得下哪怕一件。 */
    public boolean takes(ItemStack stack) {
        return !stack.isEmpty() && insert(stack.copy(), true).getCount() < stack.getCount();
    }

    private ItemStack insert(ItemStack stack, boolean simulate) {
        ItemStack rest = stack;
        for (IItemHandler chest : chests) {
            if (rest.isEmpty()) break;
            rest = ItemHandlerHelper.insertItemStacked(chest, rest, simulate);
        }
        return rest;
    }

    public static int nutrition(ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food == null ? 0 : food.nutrition();
    }

    public static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }
}
