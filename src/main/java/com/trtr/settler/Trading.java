package com.trtr.settler;

import java.util.Locale;

import com.trtr.crafting.KnappingMenu;
import com.trtr.process.TradeRules;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 与行商以物易物（docs/021 行商与商路）。没有界面，账记在聚落名下：
 *
 * <ul>
 * <li>拿着东西右键行商：整叠卖给他，按本地价格（基准价值 × 稀缺系数）记入余额；币按金属含量，成色不足的折价。</li>
 * <li>空手潜行右键：换看下一种货。</li>
 * <li>空手右键：买一件当前这种货，卖价 = 基准价值 × 运费系数，从余额里扣；余额不够不卖。</li>
 * </ul>
 * 换出去的总值永远不超过换进来的：找零就是留在账上的余额（设计里用盐、布、铜环找零，这些物品还没有）。
 */
public final class Trading {
    /** 卖一叠东西给行商。返回记入余额的价值；他不收（没人知道值多少）返回 NaN，东西不动。 */
    public static double sell(ServerLevel level, Settlement settlement, ItemStack stack) {
        if (stack.isEmpty()) return Double.NaN;
        double unit = stack.is(SettlerModule.COIN.get()) ? Coins.value(stack, Settlements.civLevel(level, settlement))
                : Prices.local(level, settlement, stack);
        if (!Double.isFinite(unit) || unit <= 0) {
            return Double.NaN;
        }
        double total = unit * stack.getCount();
        settlement.addCredit(total);
        stack.setCount(0);
        return total;
    }

    /** 行商这种货的单价（含运费）。 */
    public static double price(ServerLevel level, Settlement settlement, SettlerEntity.Offer offer) {
        return TradeRules.sellPrice(Prices.base(offer.stack(), Settlements.civLevel(level, settlement)), freight(level, settlement, offer));
    }

    /** 这种货到这个聚落的运费系数：货物表里的系数是没有路时的，道路和码头把它降下来（docs/021"修路、建码头降低运费"）。 */
    public static double freight(ServerLevel level, Settlement settlement, SettlerEntity.Offer offer) {
        Facilities.Survey survey = Facilities.recent(level, settlement);
        return com.trtr.process.RoadRules.freight(offer.freight(), survey.roadQuality(), survey.dock());
    }

    /** 买一件第 index 种货。余额不够、卖完了返回空。 */
    public static ItemStack buy(ServerLevel level, Settlement settlement, SettlerEntity trader, int index) {
        if (index < 0 || index >= trader.offers().size()) return ItemStack.EMPTY;
        SettlerEntity.Offer offer = trader.offers().get(index);
        double price = price(level, settlement, offer);
        if (offer.stack().isEmpty() || !TradeRules.canAfford(settlement.credit(), price)) {
            return ItemStack.EMPTY;
        }
        settlement.addCredit(-price);
        return offer.stack().split(1);
    }

    /**
     * 一趟商队在邻近聚落做的买卖（docs/021 邻近聚落）：工人身上的货按基准价值卖掉（没人知道值多少的原样带回），
     * 没卖过的配料单按技术卖（{@link Neighbours#SHEET_VALUE}，并让对方产量上升、价格下降），
     * 所得尽量换成对方的专长货带回，换不完的零头记在聚落账上。
     *
     * @return 带回了多少件专长货
     */
    public static int caravan(ServerLevel level, Settlement settlement, SettlerEntity worker) {
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (neighbour == null) return 0;
        int civ = Settlements.civLevel(level, settlement);
        double proceeds = 0;
        var inventory = worker.inventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            ChargeSheet sheet = stack.get(SettlerModule.SHEET.get());
            if (sheet != null) {
                // Technology: a sheet they do not have yet. One they already know is not worth carrying over again.
                if (neighbour.learn(Neighbours.sheetHash(sheet))) {
                    proceeds += Neighbours.SHEET_VALUE;
                    settlement.setDirty();
                    inventory.setItem(slot, ItemStack.EMPTY);
                }
                continue;
            }
            double unit = stack.is(SettlerModule.COIN.get()) ? Coins.value(stack, civ) : Prices.base(stack, civ);
            if (!Double.isFinite(unit) || unit <= 0) continue;
            proceeds += unit * stack.getCount();
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        double price = Neighbours.price(level, settlement);
        int bought = 0;
        if (Double.isFinite(price) && price > 0) {
            ItemStack good = Neighbours.goodOf(neighbour);
            int wanted = (int) Math.min(Neighbours.stock(neighbour.technology()), Math.floor(proceeds / price + 1e-9));
            for (; bought < wanted; bought++) {
                if (!inventory.canAddItem(good)) break;
                inventory.addItem(good.copy());
            }
            proceeds -= bought * price;
        }
        settlement.addCredit(proceeds);
        return bought;
    }

    static void interact(ServerLevel level, Settlement settlement, SettlerEntity trader, Player player, ItemStack held) {
        if (!held.isEmpty()) {
            Component name = held.getHoverName();
            int count = held.getCount();
            double value = sell(level, settlement, held);
            say(player, Double.isNaN(value) ? Component.translatable("message.trtr.trader_refuses")
                    : Component.translatable("message.trtr.trader_bought", name, count, number(value), number(settlement.credit())));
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
        if (bought.isEmpty()) {
            say(player, offer.stack().isEmpty() ? Component.translatable("message.trtr.trader_sold_out")
                    : Component.translatable("message.trtr.trader_too_dear", number(settlement.credit()), number(price)));
        } else {
            KnappingMenu.give(player, bought);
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
