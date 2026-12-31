package com.trtr.settler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import com.trtr.process.SettlerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * 公共仓库（docs/021 五）：聚落里每面仓库旗周围 {@link #RADIUS} 格内的容器。
 * 工人从这里取料、交货，居民从这里吃饭。容器是原版容器或任何提供物品能力的方块。
 */
public final class Store {
    public static final int RADIUS = 4;
    /** 不是原版式容器、但应算作仓库的方块。 */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> STORAGE = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("trtr", "settler/storage"));
    private static final int HEIGHT = 2;

    /** 这个聚落的全部仓库容器。顺手清掉已经被拆掉的旗。 */
    public static List<IItemHandler> handlers(ServerLevel level, Settlement settlement) {
        if (settlement.openStore != null) return settlement.openStore;
        List<IItemHandler> handlers = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos flag : List.copyOf(settlement.storageFlags())) {
            if (!level.isAreaLoaded(flag, RADIUS)) continue; // reading a chest across the edge would pull a stopped chunk in
            if (!level.getBlockState(flag).is(SettlerModule.STORAGE_FLAG.get())) {
                settlement.removeStorage(flag);
                continue;
            }
            // Nearest container first: goods go into the chest beside the flag before one at the edge of its reach.
            List<BlockPos> cells = new ArrayList<>();
            for (BlockPos cell : BlockPos.betweenClosed(flag.offset(-RADIUS, -HEIGHT, -RADIUS), flag.offset(RADIUS, HEIGHT, RADIUS))) {
                cells.add(cell.immutable());
            }
            cells.sort(java.util.Comparator.comparingDouble(cell -> cell.distSqr(flag)));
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
                if (handler != null) handlers.add(handler);
            }
        }
        return handlers;
    }

    /** 仓库旗够得着的那几个区块。 */
    static Set<ChunkPos> chunks(Settlement settlement) {
        Set<ChunkPos> chunks = new HashSet<>();
        for (BlockPos flag : settlement.storageFlags()) {
            ChunkPos.rangeClosed(new ChunkPos(flag.offset(-RADIUS, 0, -RADIUS)), new ChunkPos(flag.offset(RADIUS, 0, RADIUS))).forEach(chunks::add);
        }
        return chunks;
    }

    /** 整个仓库都加载着，现在去看不会漏了哪只箱子。 */
    static boolean loaded(ServerLevel level, Settlement settlement) {
        return chunks(settlement).stream().allMatch(chunk -> level.hasChunk(chunk.x, chunk.z));
    }

    public static boolean exists(ServerLevel level, Settlement settlement) {
        return !handlers(level, settlement).isEmpty();
    }

    /** 离某处最近的仓库旗；没有返回 null。 */
    @Nullable
    public static BlockPos nearestFlag(Settlement settlement, BlockPos from) {
        BlockPos best = null;
        for (BlockPos flag : settlement.storageFlags()) {
            if (best == null || flag.distSqr(from) < best.distSqr(from)) best = flag;
        }
        return best;
    }

    public static int count(ServerLevel level, Settlement settlement, Predicate<ItemStack> filter) {
        int total = 0;
        for (IItemHandler handler : handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.isEmpty() && filter.test(stack)) total += stack.getCount();
            }
        }
        return total;
    }

    public static int count(ServerLevel level, Settlement settlement, Item item) {
        return count(level, settlement, stack -> stack.is(item));
    }

    public static boolean has(ServerLevel level, Settlement settlement, TagKey<Item> tag) {
        return count(level, settlement, stack -> stack.is(tag)) > 0;
    }

    /** 取出最多 count 件符合条件的物品（保留各自的组件）。取走的记入聚落的消耗。 */
    public static List<ItemStack> take(ServerLevel level, Settlement settlement, Predicate<ItemStack> filter, int count) {
        List<ItemStack> taken = new ArrayList<>();
        int left = count;
        for (IItemHandler handler : handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots() && left > 0; slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                ItemStack out = handler.extractItem(slot, left, false);
                if (out.isEmpty()) continue;
                left -= out.getCount();
                settlement.recordConsumption(id(out), out.getCount());
                taken.add(out);
            }
            if (left <= 0) break;
        }
        return taken;
    }

    /** 仓库里第一件符合条件的物品的样子（不取出，数量 1）；没有返回空。 */
    public static ItemStack peek(ServerLevel level, Settlement settlement, Predicate<ItemStack> filter) {
        for (IItemHandler handler : handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.isEmpty() && filter.test(stack)) return stack.copyWithCount(1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** 取出第一叠符合条件的物品（整叠，保留组件）；没有返回空。 */
    public static ItemStack takeStack(ServerLevel level, Settlement settlement, Predicate<ItemStack> filter) {
        for (IItemHandler handler : handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (stack.isEmpty() || !filter.test(stack)) continue;
                ItemStack out = handler.extractItem(slot, stack.getCount(), false);
                if (!out.isEmpty()) {
                    settlement.recordConsumption(id(out), out.getCount());
                    return out;
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** 放进仓库，返回放不下的部分。 */
    public static ItemStack insert(ServerLevel level, Settlement settlement, ItemStack stack) {
        ItemStack rest = stack;
        for (IItemHandler handler : handlers(level, settlement)) {
            if (rest.isEmpty()) break;
            rest = ItemHandlerHelper.insertItemStacked(handler, rest, false);
        }
        return rest;
    }

    public static int nutrition(ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food == null ? 0 : food.nutrition();
    }

    /** 仓库里的余粮，按人·日。 */
    public static double rationDays(ServerLevel level, Settlement settlement) {
        int total = settlement.foodBuffer();
        for (IItemHandler handler : handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                total += nutrition(stack) * stack.getCount();
            }
        }
        return SettlerRules.rationDays(total);
    }

    /** 仓库里有几种食物。 */
    public static int foodKinds(ServerLevel level, Settlement settlement) {
        Set<Item> kinds = new HashSet<>();
        for (IItemHandler handler : handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (nutrition(stack) > 0) kinds.add(stack.getItem());
            }
        }
        return kinds.size();
    }

    /** 吃掉一份口粮：一件一件取食物，凑够 {@link SettlerRules#RATION_NUTRITION} 点，多出的留给下一份。 */
    public static boolean eatRation(ServerLevel level, Settlement settlement) {
        int buffer = settlement.foodBuffer();
        while (buffer < SettlerRules.RATION_NUTRITION) {
            List<ItemStack> food = take(level, settlement, stack -> nutrition(stack) > 0, 1);
            if (food.isEmpty()) {
                settlement.setFoodBuffer(buffer);
                return false;
            }
            buffer += nutrition(food.get(0));
        }
        settlement.setFoodBuffer(buffer - SettlerRules.RATION_NUTRITION);
        return true;
    }

    public static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private Store() {}
}
