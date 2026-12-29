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
        return TradeRules.sellPrice(Prices.base(offer.stack(), Settlements.civLevel(level, settlement)), offer.freight());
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

    static void interact(ServerLevel level, Settlement settlement, SettlerEntity trader, Player player, ItemStack held) {
        if (!held.isEmpty()) {
            Component name = held.getHoverName();
            int count = held.getCount();
            double value = sell(level, settlement, held);
            say(player, Double.isNaN(value) ? Component.translatable("message.trtr.trader_refuses")
                    : Component.translatable("message.trtr.trader_bought", name, count, number(value), number(settlement.credit())));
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
