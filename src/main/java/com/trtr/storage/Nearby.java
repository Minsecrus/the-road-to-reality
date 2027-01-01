package com.trtr.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import com.trtr.haulage.Carried;
import com.trtr.settler.Store;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 在台子前干活，用得上的料：先是随身的（{@link Carried}），然后是台子四周架上、箱里的。和工人同一套规矩（{@link Store}）：
 * 别人的聚落、上了锁的、贴着别人名字的、别人留着的都拿不到。
 *
 * <p>{@link #of} 给出的是一份抄本，用法和 {@code Carried.of} 一样：取走、用掉、磨损了，调 {@code setChanged()} 才真的从箱子里扣，
 * 并告诉玩家从哪儿拿的。服务端一次只做一件事，抄本当场用当场扣，所以同一份料不会给两个人。不要留着下一刻再用。
 */
public final class Nearby implements Container {
    private static final Map<Class<?>, Function<AbstractContainerMenu, BlockPos>> BENCHES = new ConcurrentHashMap<>(Map.of(
            CraftingMenu.class, menu -> ((CraftingMenu) menu).access.evaluate((level, pos) -> pos).orElse(null)));

    /** 扩展点：这种界面后面是一张台子，配料的时候用得上旁边的存货。at 说出台子在哪儿。 */
    public static <M extends AbstractContainerMenu> void bench(Class<M> menu, Function<M, BlockPos> at) {
        BENCHES.put(menu, each -> at.apply(menu.cast(each)));
    }

    /** 这个界面后面的台子；不是台子返回 null。 */
    @Nullable
    static BlockPos benchOf(AbstractContainerMenu menu) {
        Function<AbstractContainerMenu, BlockPos> at = BENCHES.get(menu.getClass());
        return at == null ? null : at.apply(menu);
    }

    private final Player player;
    private final List<Store.Free> from;
    private final List<ItemStack> before = new ArrayList<>(), now = new ArrayList<>();
    private final MutableComponent taken = Component.empty();

    private Nearby(Player player, List<Store.Free> from) {
        this.player = player;
        this.from = from;
        for (Store.Free free : from) {
            before.add(free.stack().copyWithCount(free.count()));
            now.add(free.stack().copyWithCount(free.count()));
        }
    }

    /** 随身的，加上 bench 四周存着的。居民的替身只用自己手里的：他的料是从仓库领来的。 */
    public static Container of(Player player, @Nullable BlockPos bench) {
        Container carried = Carried.of(player);
        if (bench == null || player instanceof FakePlayer) return carried;
        if (!(player.level() instanceof ServerLevel level)) {
            return StockNotes.Seen.notes().menu() == player.containerMenu.containerId ? new CompoundContainer(carried, StockNotes.Seen.materials()) : carried;
        }
        List<Store.Free> from = around(level, player, bench);
        return from.isEmpty() ? carried : new CompoundContainer(carried, new Nearby(player, from));
    }

    static List<Store.Free> around(ServerLevel level, Player player, BlockPos bench) {
        return Store.around(level, bench, Store.RADIUS, Store.HEIGHT, player.getUUID(), settlement -> settlement.canManage(player),
                holder -> !(holder instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity chest)
                        || chest.lockKey.unlocksWith(player.getMainHandItem()), false);
    }

    /** 抄本里少了的，从箱子里扣掉；磨损了的工具，放回去的是磨损后的样子。 */
    @Override
    public void setChanged() {
        boolean more = false;
        for (int slot = 0; slot < now.size(); slot++) {
            ItemStack was = before.get(slot), is = now.get(slot);
            if (ItemStack.matches(was, is)) continue;
            Store.Free source = from.get(slot);
            boolean same = is.isEmpty() || ItemStack.isSameItemSameComponents(was, is);
            source.chest().extractItem(source.slot(), same ? was.getCount() - is.getCount() : was.getCount(), false);
            if (!same) {
                ItemStack rest = source.chest().insertItem(source.slot(), is.copy(), false);
                if (!rest.isEmpty()) Carried.give(player, rest);
            } else {
                note(taken, was, was.getCount() - is.getCount(), source);
                more = true;
            }
            before.set(slot, is.copy());
        }
        if (more) tell(player, taken);
    }

    private static void note(MutableComponent taken, ItemStack stack, int count, Store.Free source) {
        if (!taken.getSiblings().isEmpty()) taken.append(Component.translatable("message.trtr.list_comma"));
        BlockPos at = source.pos();
        taken.append(Component.translatable("message.trtr.nearby.taken_one", stack.getHoverName(), count,
                source.name(), at.getX(), at.getY(), at.getZ()));
    }

    private static void tell(Player player, MutableComponent taken) {
        if (taken.getSiblings().isEmpty() || !(player instanceof ServerPlayer server) || player instanceof FakePlayer) return;
        PacketDistributor.sendToPlayer(server, new StockNotes.Taken(Component.translatable("message.trtr.nearby.taken", taken)));
    }

    // ---- 工作台的配方书

    /**
     * 在配方书里点了一张配方：自己身上不够的那几样，先从架上、箱里拿到身上，然后照原版摆进格子。正好拿这一次要的，不多拿。
     * 认料的办法和原版配方书一样：看是什么东西，用旧了的、起了名字的不算。
     */
    public static void fetch(ServerPlayer player, RecipeBookMenu<?, ?> menu, RecipeHolder<?> recipe, boolean all) {
        BlockPos bench = benchOf(menu);
        if (bench == null || player instanceof FakePlayer || player.hasInfiniteMaterials() || !player.getRecipeBook().contains(recipe)) return;
        List<Store.Free> from = around(player.serverLevel(), player, bench);
        if (from.isEmpty()) return;
        StackedContents have = new StackedContents();
        player.getInventory().fillStackedContents(have);
        menu.fillCraftSlotsStackedContents(have);
        java.util.Set<Integer> around = new java.util.HashSet<>();
        StackedContents both = new StackedContents();
        player.getInventory().fillStackedContents(both);
        menu.fillCraftSlotsStackedContents(both);
        for (Store.Free free : from) both.accountSimpleStack(free.stack().copyWithCount(Math.min(free.count(), free.stack().getMaxStackSize())));
        int times = all ? Math.max(1, both.getBiggestCraftableStack(recipe, null)) : laid(menu, recipe) + 1;
        IntList wanted = new IntArrayList();
        if (!both.canCraft(recipe.value(), wanted, times)) return;
        MutableComponent taken = Component.empty();
        for (int id : wanted) {
            if (id == 0 || !around.add(id)) continue;
            int missing = (int) wanted.intStream().filter(each -> each == id).count() * times - have.contents.get(id);
            Predicate<ItemStack> plain = stack -> StackedContents.getStackingIndex(stack) == id && !stack.isDamaged() && !stack.isEnchanted()
                    && !stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME);
            for (Store.Free free : from) {
                ItemStack there = free.stack();
                if (missing <= 0 || there.isEmpty() || !plain.test(there)) continue;
                if (player.getInventory().getFreeSlot() < 0 && player.getInventory().getSlotWithRemainingSpace(there) < 0) return;
                ItemStack got = free.chest().extractItem(free.slot(), Math.min(missing, free.count()), false);
                if (got.isEmpty()) continue;
                missing -= got.getCount();
                note(taken, got, got.getCount(), free);
                Carried.give(player, got);
            }
        }
        tell(player, taken);
    }

    /** 格子里已经摆好了几份这张配方的料；再点一下是每格添一件。 */
    private static <I extends net.minecraft.world.item.crafting.RecipeInput, R extends net.minecraft.world.item.crafting.Recipe<I>> int laid(RecipeBookMenu<I, R> menu, RecipeHolder<?> recipe) {
        @SuppressWarnings("unchecked")
        RecipeHolder<R> same = (RecipeHolder<R>) recipe;
        if (!menu.recipeMatches(same)) return 0;
        int least = Integer.MAX_VALUE;
        for (int slot = 0; slot < menu.getSize(); slot++) {
            if (slot != menu.getResultSlotIndex() && menu.getSlot(slot).hasItem()) least = Math.min(least, menu.getSlot(slot).getItem().getCount());
        }
        return least == Integer.MAX_VALUE ? 0 : least;
    }

    // ---- 容器

    @Override
    public int getContainerSize() {
        return now.size();
    }

    @Override
    public boolean isEmpty() {
        return now.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return now.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        setChanged(); // what was used in place comes off first
        ItemStack wanted = now.get(slot);
        Store.Free source = from.get(slot);
        if (wanted.isEmpty() || count <= 0 || !ItemStack.isSameItemSameComponents(source.stack(), wanted)) return ItemStack.EMPTY;
        ItemStack taken = source.chest().extractItem(source.slot(), Math.min(count, wanted.getCount()), false);
        if (taken.isEmpty()) return ItemStack.EMPTY;
        wanted.shrink(taken.getCount());
        before.set(slot, wanted.copy());
        note(this.taken, taken, taken.getCount(), source);
        tell(player, this.taken);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return removeItem(slot, Integer.MAX_VALUE);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        now.set(slot, stack);
        setChanged();
    }

    @Override
    public boolean stillValid(Player who) {
        return who == player;
    }

    /** 不往别处的箱子里收东西。 */
    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return false;
    }

    @Override
    public void clearContent() {
        now.replaceAll(stack -> ItemStack.EMPTY);
        setChanged();
    }
}
