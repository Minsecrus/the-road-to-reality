package com.trtr.settler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import com.trtr.civ.Civilization;
import com.trtr.haulage.Carried;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 交易界面（{@link TradeMenu}）对面的那一方：一位行商，自家集市背后的公共仓库，或者邻镇的摊位。 */
interface Dealer {
    /** 摆出来的货，数量是存量。 */
    List<ItemStack> shelf();

    /** 第 index 种货一件多少钱。 */
    double ask(int index);

    /** 买一件第 index 种货，钱从 buyer 的账上扣，货交到手里。没成返回 false。 */
    boolean buy(int index, Player buyer);

    /** 这一叠肯出多少；不收是 NaN。 */
    double bid(ItemStack stack);

    /** 收下这一叠（收不完的留在 stack 里），钱记在 seller 账上。一件没收返回 false。 */
    boolean sell(ItemStack stack, Player seller);

    double balance(Player player);

    /** 手头可以拿来找零的小钱。 */
    Stream<ItemStack> change();

    /** 找给他 count 件 sample 这样的小钱，从他的账上扣 value。返回真的给了几件。 */
    int pay(ItemStack sample, int count, double each, Player player);

    boolean open(Player player);

    /** 对面就是自己家：拿放都不算钱。 */
    default boolean own(Player player) {
        return false;
    }

    boolean near(Player player);

    /** 找零时这一件值多少。 */
    double worth(ItemStack stack);

    private static boolean reaches(Player player, BlockPos stall) {
        return player.level().getBlockState(stall).is(SettlerModule.MARKET_STALL.get())
                && player.distanceToSqr(stall.getX() + 0.5, stall.getY() + 0.5, stall.getZ() + 0.5) <= REACH * REACH;
    }

    double REACH = 8.0;

    // ---- 行商

    record Trader(ServerLevel level, Settlement settlement, SettlerEntity trader) implements Dealer {
        @Override
        public List<ItemStack> shelf() {
            return trader.offers().stream().map(SettlerEntity.Offer::stack).toList();
        }

        @Override
        public double ask(int index) {
            return Trading.price(level, settlement, trader.offers().get(index));
        }

        @Override
        public boolean buy(int index, Player buyer) {
            SettlerEntity.Offer offer = trader.offers().get(index);
            if (Livestock.typeOf(offer.stack()) != null) return Trading.buyAnimal(level, settlement, trader, offer, buyer) != null;
            ItemStack goods = Trading.buy(level, settlement, trader, index);
            if (goods.isEmpty()) return false;
            Carried.give(buyer, goods);
            return true;
        }

        @Override
        public double bid(ItemStack stack) {
            Trading.Bid bid = Trading.bid(level, settlement, trader, stack);
            return bid.count() == 0 ? Double.NaN : bid.total();
        }

        @Override
        public boolean sell(ItemStack stack, Player seller) {
            return Double.isFinite(Trading.sell(level, settlement, trader, stack));
        }

        @Override
        public double balance(Player player) {
            return settlement.credit();
        }

        @Override
        public Stream<ItemStack> change() {
            return IntStream.range(0, trader.till().getContainerSize()).mapToObj(trader.till()::getItem);
        }

        @Override
        public int pay(ItemStack sample, int count, double each, Player player) {
            int given = 0;
            for (int slot = 0; slot < trader.till().getContainerSize() && given < count; slot++) {
                if (ItemStack.isSameItemSameComponents(trader.till().getItem(slot), sample)) {
                    given += trader.till().removeItem(slot, count - given).getCount();
                }
            }
            settlement.addCredit(-given * each);
            return given;
        }

        @Override
        public boolean open(Player player) {
            return settlement.canManage(player);
        }

        @Override
        public boolean near(Player player) {
            return trader.isAlive() && trader.distanceToSqr(player) <= REACH * REACH;
        }

        @Override
        public double worth(ItemStack stack) {
            return Prices.base(stack, Settlements.civLevel(level, settlement));
        }
    }

    // ---- 自家集市

    /**
     * 自家的摊位卖的是公共仓库里的东西，按本地价。外人卖进来的货记成聚落欠他的，只能在这里拿货抵；
     * 聚落的主人和授权的人本来就管着仓库，拿放都不算钱，左手倒右手生不出钱来。
     */
    final class Stall implements Dealer {
        /** 集市最多摆这么多种。 */
        private static final int KINDS = 4 * TradeMenu.OFFERS;
        private final ServerLevel level;
        private final Settlement settlement;
        private final BlockPos stall;
        private List<ItemStack> goods = List.of();
        /** 听说的邻镇的单子，排在最后，白拿。 */
        private List<ItemStack> papers = List.of();

        Stall(ServerLevel level, Settlement settlement, BlockPos stall) {
            this.level = level;
            this.settlement = settlement;
            this.stall = stall;
        }

        @Override
        public List<ItemStack> shelf() {
            // The kinds of thing in the communal store that have a price.
            Map<Object, ItemStack> kinds = new LinkedHashMap<>();
            settlement.store(level).spare().stacks().filter(stack -> !stack.is(SettlerModule.COIN.get())).forEach(stack -> {
                // Books are told apart by what is written in them.
                Object kind = stack.is(Items.ENCHANTED_BOOK) ? stack.getComponentsPatch() : stack.getItem();
                ItemStack seen = kinds.get(kind);
                if (seen != null) {
                    seen.setCount(Math.min(seen.getMaxStackSize(), seen.getCount() + stack.getCount()));
                } else if (kinds.size() < KINDS && Double.isFinite(Prices.local(level, settlement, stack))) {
                    kinds.put(kind, stack.copy());
                }
            });
            goods = new ArrayList<>(kinds.values());
            papers = Contracts.heard(level, settlement).stream().map(deal -> Contracts.paper(settlement.neighbour(), deal)).toList();
            goods.addAll(papers);
            return goods;
        }

        @Override
        public double ask(int index) {
            return goods.get(index).is(SettlerModule.SUPPLY_CONTRACT.get()) ? 0 : Prices.local(level, settlement, goods.get(index));
        }

        @Override
        public boolean buy(int index, Player buyer) {
            ItemStack kind = goods.get(index);
            double price = ask(index);
            boolean own = settlement.canManage(buyer);
            if (papers.contains(kind)) {
                if (own) Carried.give(buyer, kind.copy());
                return own;
            }
            if (!own && !TradeRules.canAfford(balance(buyer), price)) return false;
            List<ItemStack> taken = settlement.store(level).spare().draw(stack -> ItemStack.isSameItemSameComponents(stack, kind), 1);
            if (taken.isEmpty()) return false;
            settlement.addBalance(buyer.getUUID(), -price);
            Carried.give(buyer, taken.getFirst());
            return true;
        }

        @Override
        public double bid(ItemStack stack) {
            double value = Prices.added(level, settlement, stack, settlement.store(level).count(stack.getItem()), stack.getCount());
            return value > 0 && Double.isFinite(value) ? value : Double.NaN;
        }

        @Override
        public boolean sell(ItemStack stack, Player seller) {
            if (Double.isNaN(bid(stack))) return false;
            Store store = settlement.store(level);
            int stock = store.count(stack.getItem());
            ItemStack rest = store.insert(stack.copy());
            int sold = stack.getCount() - rest.getCount();
            if (sold <= 0) return false;
            settlement.addBalance(seller.getUUID(), Prices.added(level, settlement, stack, stock, sold));
            stack.setCount(rest.getCount());
            return true;
        }

        @Override
        public double balance(Player player) {
            return settlement.balance(player.getUUID());
        }

        @Override
        public Stream<ItemStack> change() {
            return settlement.store(level).stacks();
        }

        @Override
        public int pay(ItemStack sample, int count, double each, Player player) {
            if (settlement.canManage(player)) return 0; // what the traders owe is not in this store
            int given = settlement.store(level).draw(stack -> ItemStack.isSameItemSameComponents(stack, sample), count).stream().mapToInt(ItemStack::getCount).sum();
            settlement.addBalance(player.getUUID(), -given * each);
            return given;
        }

        @Override
        public boolean own(Player player) {
            return settlement.canManage(player);
        }

        @Override
        public boolean open(Player player) {
            return settlement.canManage(player) || settlement.population() >= SettlerRules.MARKET_POPULATION;
        }

        @Override
        public boolean near(Player player) {
            return reaches(player, stall);
        }

        @Override
        public double worth(ItemStack stack) {
            return Prices.base(stack, Settlements.civLevel(level, settlement));
        }
    }

    // ---- 邻镇的摊位

    record Abroad(ServerLevel level, Town town, BlockPos stall, java.util.UUID visitor) implements Dealer {
        private List<String> goods() {
            return town.goods().stream().filter(good -> Towns.stock(level, town, good) > 0).toList();
        }

        @Override
        public List<ItemStack> shelf() {
            List<ItemStack> shelf = new ArrayList<>(goods().stream().map(good -> {
                ItemStack stack = Towns.stackOf(good);
                return stack.copyWithCount(Math.min(stack.getMaxStackSize(), Towns.stock(level, town, good)));
            }).toList());
            Contracts.offers(level, town).forEach(deal -> shelf.add(Contracts.paper(town, deal)));
            return shelf;
        }

        @Override
        public double ask(int index) {
            return index >= goods().size() ? 0 : Towns.ask(level, town, goods().get(index));
        }

        @Override
        public boolean buy(int index, Player buyer) {
            int papers = index - goods().size();
            List<Contracts.Deal> offers = papers < 0 ? List.of() : Contracts.offers(level, town);
            ItemStack bought = papers < 0 ? Towns.buy(level, town, buyer.getUUID(), goods().get(index))
                    : papers < offers.size() ? Contracts.paper(town, offers.get(papers)) : ItemStack.EMPTY;
            if (bought.isEmpty()) return false;
            Carried.give(buyer, bought);
            return true;
        }

        @Override
        public double bid(ItemStack stack) {
            if (stack.is(SettlerModule.COIN.get())) return worth(stack) * stack.getCount();
            if (stack.has(SettlerModule.SHEET.get())) return Towns.wants(level, town, stack) ? Towns.SHEET_VALUE : Double.NaN;
            var ordered = Contracts.quote(level, town, visitor, stack);
            var bid = Towns.bid(level, town, stack.copyWithCount(stack.getCount() - ordered.count()));
            return ordered.count() + bid.count() == 0 ? Double.NaN : ordered.total() + bid.total();
        }

        @Override
        public boolean sell(ItemStack stack, Player seller) {
            return Towns.sell(level, town, seller.getUUID(), stack) > 0;
        }

        @Override
        public double balance(Player player) {
            return town.owed(player.getUUID());
        }

        @Override
        public Stream<ItemStack> change() {
            return town.purse().coins().stream();
        }

        @Override
        public int pay(ItemStack sample, int count, double each, Player player) {
            int given = town.purse().draw(sample, count);
            town.owe(player.getUUID(), -given * each);
            SettlementData.get(level).setDirty();
            return given;
        }

        @Override
        public boolean open(Player player) {
            return true;
        }

        @Override
        public boolean near(Player player) {
            return reaches(player, stall);
        }

        @Override
        public double worth(ItemStack stack) {
            return stack.is(SettlerModule.COIN.get()) ? Coins.value(stack, Civilization.level(level)) : Double.NaN;
        }
    }
}
