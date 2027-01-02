package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.trtr.component.Compositions;
import com.trtr.component.Weights;
import com.trtr.haulage.Carried;
import com.trtr.process.Freight;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import com.trtr.process.Way;
import com.trtr.storage.ToteItem;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/**
 * 买卖（docs/021 四）。两家对手：
 *
 * <p><b>行商</b>是从世上别处来的人。他的货从远处驮来，卖价 = 基准价值加一点毛利，再加这一件的运费；收的货要运走，出价 = 基准价值减毛利减运费
 * （{@link TradeRules}、{@link Freight}）。卖给他的折成余额，是他欠聚落的；他付得出的只有带着的货和钱袋里的东西，欠到那么多就不再收。
 *
 * <p><b>邻镇</b>（{@link Towns}）是真的一家人：要什么、付得出多少看它自己的账。自己的商队上门（{@link #caravan}）或者玩家亲自去，
 * 价钱里都没有运费，路上的花费是自己的。
 */
public final class Trading {
    // ---- 行商的运费

    /** 从外头到这处聚落这一段路，最省的走法。行商经过邻镇来。 */
    private static Freight.Caravan lastLeg(Settlement settlement) {
        Freight.Caravan land = Freight.cheapest(settlement.landWay());
        Way water = settlement.waterWay(settlement.neighbour());
        if (water == null) return land;
        Freight.Caravan boat = Freight.cheapest(water);
        return boat.perKg() < land.perKg() ? boat : land;
    }

    /** 一件货从 distance 格外运来要花多少。远处那一段没有你修的路，只能驮着走。 */
    private static double carriage(Settlement settlement, ItemStack stack, double distance) {
        return Weights.kgEach(stack) * (Freight.cheapest(Way.untrodden(distance)).perKg() + lastLeg(settlement).perKg());
    }

    /** 值不值得他跑这一趟：你们拿得出来和付得起的，够不够他一路的花费。 */
    static boolean worthCalling(ServerLevel level, Settlement settlement) {
        return TradeRules.worthTheTrip(means(level, settlement), lastLeg(settlement).tripCost());
    }

    /** 聚落拿得出多少东西来换：账上的，加上仓库里他肯收的（口粮不算）。 */
    private static double means(ServerLevel level, Settlement settlement) {
        int civ = Settlements.civLevel(level, settlement);
        double perKg = lastLeg(settlement).perKg();
        return settlement.credit() + settlement.store(level).spare().stacks().filter(stack -> Store.nutrition(stack) == 0)
                .mapToDouble(stack -> bidEach(stack, civ, perKg) * stack.getCount()).filter(value -> value > 0).sum();
    }

    /**
     * 他这一趟带什么：世上有的货里，先带这里的人一直在用的，再轮着带别的；价钱你们付得起，牲口（修了路就是大车，通了水就是船）驮得动。
     */
    static List<SettlerEntity.Offer> pack(ServerLevel level, Settlement settlement) {
        int civ = Settlements.civLevel(level, settlement);
        double purse = Math.max(TradeRules.SMALL_WARES, means(level, settlement));
        List<TradeRules.Good> goods = new ArrayList<>(TradeRules.existing(TraderGoods.all(), civ));
        if (goods.isEmpty()) return List.of();
        java.util.Collections.rotate(goods, -(int) Math.floorMod(settlement.lastTraderDay() / SettlerRules.TRADER_INTERVAL_DAYS * 5, (long) goods.size()));
        goods.sort(java.util.Comparator.comparing(good -> settlement.consumption(good.item()) <= 0));
        List<SettlerEntity.Offer> offers = new ArrayList<>();
        double room = lastLeg(settlement).capacityKg();
        for (TradeRules.Good good : goods) {
            ItemStack stack = stackOf(good);
            if (stack.isEmpty()) continue;
            double kg = Weights.kgEach(stack), carriage = carriage(settlement, stack, good.distance());
            double price = TradeRules.ask(Prices.base(stack, civ), carriage);
            if (!(price <= purse)) continue;
            int count = (int) Math.min(good.count(), Math.floor(room / Math.max(1e-6, kg)));
            if (count <= 0) continue;
            stack.setCount(count);
            room -= count * kg;
            offers.add(new SettlerEntity.Offer(stack, carriage));
        }
        return offers;
    }

    private static ItemStack stackOf(TradeRules.Good good) {
        ResourceLocation id = ResourceLocation.tryParse(good.item());
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR || good.contents().isEmpty()) return new ItemStack(item);
        com.trtr.chem.Mixture mixture = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        for (var part : good.contents().entrySet()) {
            com.trtr.chem.Substance substance = com.trtr.chem.TRTRSubstances.byId(part.getKey());
            if (substance != null) mixture = mixture.plus(substance, part.getValue());
        }
        return mixture.isEmpty() ? ItemStack.EMPTY : Compositions.with(item, mixture); // the substance may not be in this game
    }

    // ---- 和行商做买卖

    /** 他收一件出多少；铸币是钱，按金属值多少就是多少。 */
    private static double bidEach(ItemStack stack, int civ, double perKg) {
        if (stack.is(SettlerModule.COIN.get())) return Coins.value(stack, civ);
        double base = Prices.base(stack, civ);
        return Double.isFinite(base) ? TradeRules.bid(base, Weights.kgEach(stack) * perKg) : 0;
    }

    /** 他还付得出多少：货架上的、钱袋里的，减去已经欠着的。 */
    private static double owing(ServerLevel level, Settlement settlement, SettlerEntity trader) {
        int civ = Settlements.civLevel(level, settlement);
        double worth = 0;
        for (SettlerEntity.Offer offer : trader.offers()) {
            double price = price(level, settlement, offer);
            if (Double.isFinite(price)) worth += price * offer.stack().getCount();
        }
        for (int slot = 0; slot < trader.till().getContainerSize(); slot++) {
            ItemStack stack = trader.till().getItem(slot);
            double base = stack.isEmpty() ? 0 : Prices.base(stack, civ);
            if (Double.isFinite(base)) worth += base * stack.getCount();
        }
        return Math.max(0, worth - settlement.credit());
    }

    /** 他肯收几件、一共出多少。 */
    record Bid(int count, double total) {
        static final Bid NONE = new Bid(0, 0);
    }

    static Bid bid(ServerLevel level, Settlement settlement, SettlerEntity trader, ItemStack stack) {
        if (stack.isEmpty() || stack.is(SettlerModule.NOT_TRADEABLE)) return Bid.NONE;
        double each = bidEach(stack, Settlements.civLevel(level, settlement), lastLeg(settlement).perKg());
        if (!(each > 0)) return Bid.NONE;
        int count = stack.is(SettlerModule.COIN.get()) ? stack.getCount() // he can always hand those back
                : (int) Math.min(stack.getCount(), Math.floor(owing(level, settlement, trader) / each + 1e-9));
        return count <= 0 ? Bid.NONE : new Bid(count, count * each);
    }

    /** 卖一叠东西给行商：收下的从这一叠里扣掉。返回记入余额的价值；他不收（没人知道值多少，或者他付不出了）返回 NaN，东西不动。 */
    public static double sell(ServerLevel level, Settlement settlement, SettlerEntity trader, ItemStack stack) {
        Bid bid = bid(level, settlement, trader, stack);
        if (bid.count() == 0) return Double.NaN;
        int count = bid.count();
        if (stack.is(SettlerModule.COIN.get())) count -= trader.till().addItem(stack.copyWithCount(count)).getCount(); // as many as his purse holds
        if (count == 0) return Double.NaN;
        stack.shrink(count);
        double value = bid.total() * count / bid.count();
        settlement.addCredit(value);
        return value;
    }

    /** 行商这种货的单价（含运费）。 */
    public static double price(ServerLevel level, Settlement settlement, SettlerEntity.Offer offer) {
        int civ = Settlements.civLevel(level, settlement);
        var animal = Livestock.typeOf(offer.stack());
        return TradeRules.ask(animal != null ? Livestock.value(animal, civ) : Prices.base(offer.stack(), civ), offer.carriage());
    }

    /** 买一头牲口，钱从账上扣。钱不够、没有了返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static net.minecraft.world.entity.Mob buyAnimal(ServerLevel level, Settlement settlement, SettlerEntity trader,
            SettlerEntity.Offer offer, Player buyer) {
        double price = price(level, settlement, offer);
        if (offer.stack().isEmpty() || !TradeRules.canAfford(settlement.credit(), price)) return null;
        var animal = Livestock.hand(level, trader, offer, buyer);
        if (animal != null) settlement.addCredit(-price);
        return animal;
    }

    /** 买一件第 index 种货（牲口不归这里，见 {@link #buyAnimal}）。余额不够、卖完了返回空。 */
    public static ItemStack buy(ServerLevel level, Settlement settlement, SettlerEntity trader, int index) {
        if (index < 0 || index >= trader.offers().size()) return ItemStack.EMPTY;
        SettlerEntity.Offer offer = trader.offers().get(index);
        double price = price(level, settlement, offer);
        if (offer.stack().isEmpty() || Livestock.typeOf(offer.stack()) != null || !TradeRules.canAfford(settlement.credit(), price)) {
            return ItemStack.EMPTY;
        }
        settlement.addCredit(-price);
        return offer.stack().split(1);
    }

    // ---- 商队

    /** 车夫替你买货，肯出到基准价值的这么多倍；再贵就不如等他们多做些。 */
    private static final double FETCH = 1.5;

    /** 车夫眼下买得着、也不算贵的出产。 */
    private static boolean worthBuying(ServerLevel level, Town town, String good) {
        double price = Towns.ask(level, town, good);
        return price <= FETCH * Prices.base(Towns.stackOf(good), com.trtr.civ.Civilization.level(level));
    }

    /** 该不该装上车：他们缺的、没见过的配料单；有货可买时还有铸币。 */
    static boolean worthCarrying(ServerLevel level, Town town, ItemStack stack) {
        return stack.is(SettlerModule.COIN.get()) ? town.goods().stream().anyMatch(good -> worthBuying(level, town, good)) : Towns.wants(level, town, stack);
    }

    /**
     * 一趟商队在 town 做的买卖（docs/021 邻近聚落）：inventory（工人身上、牛车或驳船）里他们用得上的卖掉，没见过的配料单也卖；
     * 所得和车上带的铸币先换成他们的出产，几样轮着各买一件；剩下的对方付铸币，找不开的零头记在主人名下。
     * 不要的、没花掉的原样带回。家里缺的没买够，就留话订下（{@link Town#order}），他们先做这个，下一趟来取。
     *
     * @param crates 买来的装不装进车上的周转箱
     * @return 带回了多少件出产
     */
    public static int caravan(ServerLevel level, Settlement settlement, Town town, Container inventory, boolean crates) {
        UUID owner = settlement.owner();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) { // crates are unpacked on their counter
            if (!ToteItem.open(inventory.getItem(slot))) continue;
            ToteItem.rewrite(inventory.getItem(slot), stack -> {
                if (!stack.isEmpty()) Towns.sell(level, town, owner, stack);
                return stack;
            });
        }
        // The money goes on the counter too, or it would stand in the cart where the goods are to go; what is over he gets back at the end.
        for (boolean sheets : new boolean[] {true, false}) { // a sheet is worth more to them than one more bar of metal
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.isEmpty() || stack.has(SettlerModule.SHEET.get()) != sheets) continue;
                if (Towns.sell(level, town, owner, stack) > 0) inventory.setItem(slot, stack.isEmpty() ? ItemStack.EMPTY : stack);
            }
        }
        InvWrapper hold = new InvWrapper(inventory);
        int bought = 0;
        // What the store at home runs short of comes before what is merely cheap here.
        for (String good : town.goods()) {
            int lacking = settlement.store(level).shortOf(Towns.stackOf(good));
            for (; lacking > 0 && fetch(level, town, owner, good, inventory, crates); lacking--) bought++;
            order(level, settlement, town, good, lacking);
        }
        for (boolean any = true; any;) {
            any = false;
            for (String good : town.goods()) {
                if (!fetch(level, town, owner, good, inventory, crates)) continue;
                bought++;
                any = true;
            }
        }
        for (ItemStack coins : Towns.payOut(level, town, owner)) {
            ItemStack rest = ItemHandlerHelper.insertItemStacked(hold, coins, false);
            if (!rest.isEmpty()) Towns.sell(level, town, owner, rest); // no room on the cart: they go on owing it
        }
        Towns.bringNews(level, settlement, town);
        Towns.hear(level, settlement, town, Integer.MAX_VALUE);
        return bought;
    }

    /** 还差的这么多件留话订下；头一回订的告诉主人。 */
    private static void order(ServerLevel level, Settlement settlement, Town town, String good, int lacking) {
        if (!town.order(settlement.id(), good, lacking, Settlements.day(level) + com.trtr.process.SupplyContract.DAYS)) return;
        Settlements.notify(level, settlement, Component.translatable("message.trtr.town_ordered", Towns.name(town), Towns.stackOf(good).getHoverName(), lacking));
    }

    /** 空着车也值得去一趟：家里缺的东西听说那边有，他们欠着的钱够买。 */
    static boolean worthFetching(ServerLevel level, Settlement settlement, Town town) {
        double lacking = 0;
        for (Towns.Shelf shelf : Towns.heard(settlement, town)) {
            lacking += Math.min(settlement.store(level).shortOf(Towns.stackOf(shelf.good())), shelf.count()) * shelf.price();
        }
        return lacking > 0 && TradeRules.worthTheTrip(Math.min(lacking, town.owed(settlement.owner())), Freight.cheapest(settlement.landWay(town)).tripCost());
    }

    /** 买一件装上车。太贵、买不起、装不下返回 false。 */
    private static boolean fetch(ServerLevel level, Town town, UUID owner, String good, Container inventory, boolean crates) {
        if (!worthBuying(level, town, good) || !Haul.stow(inventory, Towns.stackOf(good), crates, true).isEmpty()) return false;
        ItemStack goods = Towns.buy(level, town, owner, good);
        return !goods.isEmpty() && Haul.stow(inventory, goods, crates, false).isEmpty();
    }

    // ---- 手里拿着东西找行商

    static void interact(ServerLevel level, Settlement settlement, SettlerEntity trader, Player player, ItemStack held) {
        if (!held.isEmpty()) {
            Component name = held.getHoverName();
            int before = held.getCount();
            double value = sell(level, settlement, trader, held);
            say(player, Double.isNaN(value) ? Component.translatable("message.trtr.trader_refuses")
                    : Component.translatable("message.trtr.trader_bought", name, before - held.getCount(), number(value), number(settlement.credit())));
            return;
        }
        if (player instanceof net.minecraft.server.level.ServerPlayer server && !player.isShiftKeyDown()
                && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) {
            TradeMenu.openTrader(server, settlement, trader); // empty hand: the trading screen
            return;
        }
        int index = trader.selectedOffer();
        if (index < 0) {
            say(player, Component.translatable("message.trtr.trader_sold_out"));
            return;
        }
        if (player.isShiftKeyDown()) {
            trader.selectNextOffer();
            SettlerEntity.Offer offer = trader.offers().get(trader.selectedOffer());
            say(player, Component.translatable("message.trtr.trader_offer", offer.stack().getHoverName(), offer.stack().getCount(),
                    number(price(level, settlement, offer)), number(settlement.credit())));
            return;
        }
        SettlerEntity.Offer offer = trader.offers().get(index);
        double price = price(level, settlement, offer);
        Component name = offer.stack().getHoverName();
        ItemStack bought = buy(level, settlement, trader, index);
        if (Livestock.typeOf(offer.stack()) != null && buyAnimal(level, settlement, trader, offer, player) != null) {
            say(player, Component.translatable("message.trtr.trader_sold", name, number(price), number(settlement.credit())));
        } else if (bought.isEmpty()) {
            say(player, offer.stack().isEmpty() ? Component.translatable("message.trtr.trader_sold_out")
                    : Component.translatable("message.trtr.trader_too_dear", number(settlement.credit()), number(price)));
        } else {
            Carried.give(player, bought);
            say(player, Component.translatable("message.trtr.trader_sold", name, number(price), number(settlement.credit())));
        }
    }

    static String number(double value) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.2f", value) : "?";
    }

    private static void say(Player player, Component message) {
        player.displayClientMessage(message, true);
    }

    private Trading() {}
}
