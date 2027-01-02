package com.trtr.settler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.trtr.mineworks.MineWorksModule;
import com.trtr.storage.StockNotes;
import com.trtr.storage.ToteBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.Nameable;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.Hopper;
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
 *
 * <p>箱子里的东西不全是谁见了都能拿的：别人预留的（{@link Stockroom}）、贴着别人名字的周转箱里的，在这里看不见也取不出。
 * 以谁的名义来取用 {@link #as}；往外卖、往外运的用 {@link #spare}，常备牌上写的数要留下。
 */
public final class Store {
    public static final int RADIUS = 4;
    public static final int HEIGHT = 2;
    /** 不是原版式容器、但应算作仓库的方块。 */
    public static final TagKey<Block> STORAGE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("trtr", "settler/storage"));

    private final ServerLevel level;
    private final Settlement settlement;
    private final boolean home;
    @Nullable
    private final BlockPos flag;
    /** 一只箱子；owner 是周转箱上贴的名字，没贴是 null。 */
    private record Chest(IItemHandler items, BlockEntity holder, @Nullable UUID owner) {}

    private final List<Chest> chests;
    /** 以谁的名义来取：他自己留的拿得到，别人留的拿不到。null 是谁的名义也不是。 */
    @Nullable
    private final UUID taker;
    private final boolean spare;
    /** 来提合同的货：给合同留着的正是要提的。 */
    private final boolean shipping;

    /** flag 在聚落里，或者是 null：公共仓库。seen 里的容器已经算在别处了。 */
    Store(ServerLevel level, Settlement settlement, @Nullable BlockPos flag, Set<BlockPos> seen) {
        this.level = level;
        this.settlement = settlement;
        this.flag = flag;
        home = flag == null || settlement.contains(flag);
        taker = null;
        spare = false;
        shipping = false;
        chests = new ArrayList<>();
        for (BlockPos each : home ? settlement.homeFlags() : List.of(flag)) read(each, seen);
    }

    private Store(Store same, @Nullable UUID taker, boolean spare, boolean shipping) {
        level = same.level;
        settlement = same.settlement;
        flag = same.flag;
        home = same.home;
        chests = same.chests;
        this.taker = taker;
        this.spare = spare;
        this.shipping = shipping;
    }

    /** 同一处，以 taker 的名义来取。 */
    public Store as(@Nullable UUID taker) {
        return new Store(this, taker, spare, shipping);
    }

    /** 同一处，只看拿得出去的：谁也没留着，也不在常备的数以内。 */
    Store spare() {
        return new Store(this, taker, true, shipping);
    }

    /** 同一处，来提合同的货。 */
    Store shipping() {
        return new Store(this, taker, true, true);
    }

    /** 簿子上怎么称呼这一处：家里是 null，外面的是那面旗。 */
    @Nullable
    BlockPos site() {
        return home ? null : flag;
    }

    /**
     * 这个方块是不是拿来存东西的：箱、桶、架子、周转箱，和别的模组贴了标签的。炉子、漏斗、酿造台里的东西正在用，封着的周转箱要整箱走，都不算。
     */
    @Nullable
    public static IItemHandler storage(ServerLevel level, BlockPos pos, BlockEntity entity) {
        if (entity instanceof AbstractFurnaceBlockEntity || entity instanceof Hopper || entity instanceof BrewingStandBlockEntity
                || entity instanceof ToteBlockEntity tote && tote.sealed()
                || entity instanceof RandomizableContainer chest && chest.getLootTable() != null) {
            return null;
        }
        // A container is wrapped directly so that the two halves of a double chest are not counted twice.
        // Only real storage counts: a furnace or machine that happens to expose an item handler
        // must not swallow the settlement's goods. Other mods' containers opt in through the tag.
        return entity instanceof Container container ? new InvWrapper(container)
                : level.getBlockState(pos).is(STORAGE) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) : null;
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
            IItemHandler handler = storage(level, pos, entity);
            if (handler != null) chests.add(new Chest(handler, entity, entity instanceof ToteBlockEntity tote ? tote.owner() : null));
        }
    }

    /** 去这里要走到哪面旗跟前；只有 {@link SettlerEntity#stores} 给的才有。 */
    public BlockPos flag() {
        return flag;
    }

    /** 同一处，箱子重新看一遍。 */
    Store again() {
        return new Store(settlement.store(level, flag), taker, spare, shipping);
    }

    /** 收得进东西的箱子；贴了名字的周转箱不往里乱放。 */
    List<IItemHandler> chests() {
        return chests.stream().filter(chest -> chest.owner() == null).map(Chest::items).toList();
    }

    /** 一格里拿得到的件数；name 是这只箱子叫什么。 */
    public record Free(IItemHandler chest, int slot, int count, BlockPos pos, Component name) {
        public ItemStack stack() {
            return chest.getStackInSlot(slot);
        }
    }

    private static Component name(BlockEntity holder) {
        return holder instanceof Nameable named ? named.getDisplayName() : holder.getBlockState().getBlock().getName();
    }

    /**
     * 一格一格看：别人留着的先扣掉；常备的数以内归自家用，再往上的先给签了的合同，剩下的才往外拿。自己名下的周转箱排在最前。
     */
    private List<Free> free() {
        Stockroom room = settlement.stockroom();
        List<Stockroom.Claim> claims = room.others(site(), taker, level.getGameTime());
        List<Contracts.Deal> deals = home && !shipping ? Contracts.signed(settlement) : List.of();
        List<Stockroom.Card> cards = spare || !deals.isEmpty() ? room.cards(site()) : List.of();
        int[] held = claims.stream().mapToInt(Stockroom.Claim::count).toArray();
        int[] kept = cards.stream().mapToInt(Stockroom.Card::keep).toArray();
        double[] promised = deals.stream().mapToDouble(deal -> deal.terms().remaining()).toArray();
        List<Free> free = new ArrayList<>();
        for (boolean own : new boolean[] {true, false}) {
            for (Chest chest : chests) {
                if (own != (chest.owner() != null) || own && !chest.owner().equals(taker)) continue;
                for (int slot = 0; slot < chest.items().getSlots(); slot++) {
                    ItemStack stack = chest.items().getStackInSlot(slot);
                    int count = stack.getCount();
                    if (stack.isEmpty()) continue;
                    for (int i = 0; i < held.length && count > 0 && !own; i++) {
                        if (held[i] <= 0 || !Stockroom.same(claims.get(i).sample(), stack)) continue;
                        int part = Math.min(held[i], count);
                        held[i] -= part;
                        count -= part;
                    }
                    int stays = 0;
                    for (int i = 0; i < kept.length && count > stays && !own; i++) {
                        if (kept[i] <= 0 || !cards.get(i).matches(stack)) continue;
                        int part = Math.min(kept[i], count - stays);
                        kept[i] -= part;
                        stays += part;
                    }
                    for (int i = 0; i < promised.length && count > stays && !own; i++) {
                        double each = promised[i] <= 1e-6 ? 0 : deals.get(i).standard(level, stack);
                        if (each <= 0) continue;
                        int part = (int) Math.min(count - stays, Math.ceil(promised[i] / each - 1e-9));
                        promised[i] -= part * each;
                        count -= part;
                    }
                    if (spare) count -= stays;
                    if (count > 0) free.add(new Free(chest.items(), slot, count, chest.holder().getBlockPos(), name(chest.holder())));
                }
            }
        }
        return free;
    }

    /** 这处箱子里留着的：谁的工具箱、谁预留的、常备的、合同要的。写给人看。 */
    private List<StockNotes.Held> held() {
        List<StockNotes.Held> held = new ArrayList<>();
        Stockroom room = settlement.stockroom();
        for (Stockroom.Claim claim : room.others(site(), null, level.getGameTime())) held.add(new StockNotes.Held(claim.sample(), claim.count(), claim.name()));
        for (Stockroom.Card card : room.cards()) {
            if (!java.util.Objects.equals(card.site(), site())) continue;
            ItemStack sample = card.sample();
            held.add(new StockNotes.Held(sample, card.keep(), Component.translatable("message.trtr.store.card", card.keep(), all(card::matches))));
        }
        for (Stockroom.Want want : room.wants(site())) held.add(new StockNotes.Held(want.sample(), want.count(), Component.translatable("message.trtr.store.wanted", want.why())));
        if (home) for (Contracts.Deal deal : Contracts.signed(settlement)) held.add(new StockNotes.Held(deal.sample(), (int) Math.ceil(deal.terms().remaining()), deal.text(level)));
        return held;
    }

    /** pos 这只箱子所在的仓库里留着的；不是仓库返回空表。 */
    public static List<StockNotes.Held> held(ServerLevel level, BlockPos pos) {
        Place place = covering(level, pos);
        return place == null ? List.of() : place.settlement().store(level, place.flag()).held();
    }

    /** 一处仓库：哪个聚落的，外面的还有哪面旗；家里的旗合起来是一处，flag 是 null。 */
    private record Place(Settlement settlement, @Nullable BlockPos flag) {}

    /** 哪处仓库管着 pos 这只箱子；没有返回 null。 */
    @Nullable
    private static Place covering(ServerLevel level, BlockPos pos) {
        for (Settlement settlement : SettlementData.get(level).all()) {
            for (BlockPos flag : settlement.storageFlags()) {
                if (Math.abs(flag.getX() - pos.getX()) <= RADIUS && Math.abs(flag.getZ() - pos.getZ()) <= RADIUS && Math.abs(flag.getY() - pos.getY()) <= HEIGHT
                        && level.isLoaded(flag)) {
                    return new Place(settlement, settlement.contains(flag) ? null : flag);
                }
            }
        }
        return null;
    }

    /**
     * center 四周 reach 格内，taker 拿得走的。在仓库里的照仓库的规矩（别人留着的、贴着别人名字的不算），不在仓库里的有多少算多少；
     * 在别人的地界里、allowed 不点头的，一件也不算。usable 再挑一遍箱子（上了锁的）。shipped 为真是往外运：常备的数留下，封着的周转箱整箱拿。
     */
    public static List<Free> around(ServerLevel level, BlockPos center, int reach, int height, UUID taker, Predicate<Settlement> allowed,
            Predicate<BlockEntity> usable, boolean shipped) {
        List<Free> found = new ArrayList<>();
        Map<Place, Store> stores = new HashMap<>();
        Map<Place, Map<BlockPos, List<Free>>> shelves = new HashMap<>();
        List<BlockPos> cells = BlockPos.betweenClosedStream(center.offset(-reach, -height, -reach), center.offset(reach, height, reach))
                .map(BlockPos::immutable).sorted(Comparator.comparingDouble(cell -> cell.distSqr(center))).toList();
        for (BlockPos pos : cells) {
            BlockEntity entity = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
            if (entity == null || !usable.test(entity)) continue;
            Place place = covering(level, pos);
            Settlement owner = place != null ? place.settlement() : SettlementData.get(level).at(pos);
            if (owner != null && !allowed.test(owner)) continue;
            if (shipped && entity instanceof ToteBlockEntity tote && tote.sealed()) {
                found.add(new Free(new WholeTote(level, tote), 0, 1, pos, name(entity)));
                continue;
            }
            IItemHandler items = storage(level, pos, entity);
            if (items == null && level.getBlockState(pos).is(MineWorksModule.WHEELBARROW.get())) items = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            if (items == null) continue;
            Store store = place == null ? null : stores.computeIfAbsent(place, each -> {
                Store whole = owner.store(level, each.flag()).as(taker);
                return shipped ? whole.spare() : whole;
            });
            if (store == null || store.chests.stream().noneMatch(chest -> chest.holder() == entity)) { // a barrow standing there is no part of the store
                if (entity instanceof ToteBlockEntity tote && tote.owner() != null && !tote.owner().equals(taker)) continue;
                for (int slot = 0; slot < items.getSlots(); slot++) {
                    int count = items.getStackInSlot(slot).getCount();
                    if (count > 0) found.add(new Free(items, slot, count, pos, name(entity)));
                }
                continue;
            }
            found.addAll(shelves.computeIfAbsent(place, each -> store.free().stream().collect(java.util.stream.Collectors.groupingBy(Free::pos))).getOrDefault(pos, List.of()));
        }
        return found;
    }

    /** center 四周 {@link #RADIUS} 格内收得进货的箱子，近的在前；封着的、贴着别人名字的周转箱不收。 */
    public static List<IItemHandler> room(ServerLevel level, BlockPos center) {
        return BlockPos.betweenClosedStream(center.offset(-RADIUS, -HEIGHT, -RADIUS), center.offset(RADIUS, HEIGHT, RADIUS)).map(BlockPos::immutable)
                .sorted(Comparator.comparingDouble(cell -> cell.distSqr(center))).filter(level::isLoaded)
                .map(pos -> level.getBlockEntity(pos) instanceof BlockEntity entity && !(entity instanceof ToteBlockEntity tote && tote.owner() != null) ? storage(level, pos, entity) : null)
                .filter(java.util.Objects::nonNull).toList();
    }

    /** 封着的周转箱：当作一件东西整只拿走，地上就没有这只箱子了。 */
    private record WholeTote(ServerLevel level, ToteBlockEntity tote) implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return tote.isRemoved() ? ItemStack.EMPTY : tote.boxed();
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack whole = amount <= 0 ? ItemStack.EMPTY : getStackInSlot(slot);
            if (!simulate && !whole.isEmpty()) level.removeBlock(tote.getBlockPos(), false);
            return whole;
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return false;
        }
    }

    /** 拿得到的每一格，连同在哪只箱子里。 */
    public List<Free> shelves() {
        return free();
    }

    /** 每一叠的样子；要拿走用 {@link #take}。 */
    public Stream<ItemStack> stacks() {
        return free().stream().map(free -> free.stack().getCount() == free.count() ? free.stack() : free.stack().copyWithCount(free.count()));
    }

    /** 箱子里一共有多少件，不管谁留着。 */
    int all(Predicate<ItemStack> filter) {
        int total = 0;
        for (Chest chest : chests) {
            for (int slot = 0; slot < chest.items().getSlots(); slot++) {
                ItemStack stack = chest.items().getStackInSlot(slot);
                if (!stack.isEmpty() && filter.test(stack)) total += stack.getCount();
            }
        }
        return total;
    }

    /** 还差几件才够常备牌上的数；没挂牌是 0。 */
    int shortOf(ItemStack sample) {
        return settlement.stockroom().cards(site()).stream().filter(card -> card.matches(sample))
                .mapToInt(card -> Math.max(0, card.keep() - all(card::matches))).max().orElse(0);
    }

    /** 这处仓库缺着的常备牌。 */
    List<Stockroom.Card> lacking() {
        return settlement.stockroom().cards(site()).stream().filter(card -> all(card::matches) < card.keep()).toList();
    }

    /**
     * 以 taker 的名义留下 count 件合 filter 的：原来留的同类先作废，再从拿得到的里面记。返回留到了几件。
     */
    int reserve(Component name, Predicate<ItemStack> filter, int count) {
        Stockroom room = settlement.stockroom();
        List<Stockroom.Claim> mine = new ArrayList<>(room.claims().stream()
                .filter(claim -> claim.who().equals(taker) && !(java.util.Objects.equals(claim.site, site()) && filter.test(claim.sample()))).toList());
        int left = count;
        for (Free free : free()) {
            if (left <= 0) break;
            if (!filter.test(free.stack())) continue;
            int part = Math.min(left, free.count());
            if (chests.stream().anyMatch(chest -> chest.items() == free.chest() && chest.owner() != null)) {
                left -= part; // in his own box: nobody else gets at it anyway
                continue;
            }
            mine.add(new Stockroom.Claim(taker, name, site(), free.stack(), part, level.getGameTime() + Stockroom.HOLD));
            left -= part;
        }
        room.claim(taker, mine);
        return count - left;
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
        for (Free free : free()) {
            if (left <= 0) break;
            if (!filter.test(free.stack())) continue;
            ItemStack out = free.chest().extractItem(free.slot(), Math.min(left, free.count()), false);
            if (out.isEmpty()) continue;
            left -= out.getCount();
            taken.add(out);
            if (taker != null) settlement.stockroom().taken(taker, site(), out, out.getCount());
            for (Chest chest : chests) if (chest.items() == free.chest() && chest.owner() != null && chest.holder() instanceof ToteBlockEntity tote) tote.issued(out);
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
        for (Chest chest : chests) com.trtr.life.Larder.visit(level, chest.holder());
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
        for (Chest chest : chests) { // what he had out of his own box goes back into it
            if (taker != null && taker.equals(chest.owner()) && chest.holder() instanceof ToteBlockEntity tote && !rest.isEmpty()) rest = tote.giveBack(rest, simulate);
        }
        for (IItemHandler chest : chests()) {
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
