package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.trtr.life.Perishables;
import com.trtr.process.Freight;
import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.SupplyContract;
import com.trtr.process.TownLedger;
import com.trtr.process.TradeRules;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 和邻镇签的供货合同（docs/055 第 274 条；怎么算在 {@link SupplyContract}）。
 *
 * <p>镇子眼下缺什么，就写一张单子：按此刻肯出的最高价，包下够他们备齐的那么多，钱要付得起。去他们摊位上拿，
 * 或者等商队把消息带回来在自家集市上拿（{@link ContractItem}），到仓库旗上签字。签了以后他们给这笔钱留着，
 * 仓库里也给它留着货（{@link Store}），车夫凑够一车、或者快到日子了就送去，可以分几次。玩家自己送去也算。
 */
final class Contracts {
    /** 一份合同：签的是哪处聚落（0 还没人签）、谁签的、哪天到期。 */
    static final class Deal {
        private final Town town;
        private final SupplyContract terms;
        private int settlement;
        @Nullable
        private UUID signer;
        private long due;

        private Deal(Town town, SupplyContract terms) {
            this.town = town;
            this.terms = terms;
        }

        Town town() {
            return town;
        }

        SupplyContract terms() {
            return terms;
        }

        ItemStack sample() {
            return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(terms.good())));
        }

        /** 这一件顶样品几件；不收的是 0。 */
        double standard(ServerLevel level, ItemStack stack) {
            double worth = Uses.worth(stack, terms.need(), com.trtr.civ.Civilization.level(level));
            return worth <= 0 || Perishables.spoiled(stack, level) ? 0 : terms.standard(worth);
        }

        Component text(ServerLevel level) {
            return Component.translatable("message.trtr.contract.line", terms.count(), (int) Math.floor(terms.delivered()), due - Settlements.day(level),
                    Trading.number(terms.price()));
        }
    }

    // ---- 单子

    /** 镇子此刻想订的货，还没人签的。 */
    static List<Deal> offers(ServerLevel level, Town town) {
        TownLedger ledger = Towns.ledger(level, town);
        TownLedger.Market market = Towns.market(level, town);
        int civ = com.trtr.civ.Civilization.level(level);
        List<Need> wants = ledger.wants(market);
        town.deals.removeIf(deal -> deal.settlement == 0 && !wants.contains(deal.terms.need()));
        for (Need need : wants) {
            if (town.deals.stream().anyMatch(deal -> deal.terms.need() == need)) continue;
            ItemStack sample = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(Uses.sample(need))));
            double worth = Uses.worth(sample, need, civ), value = Prices.base(sample, civ);
            if (!(worth > 0) || town.goods().contains(Store.id(sample))) continue;
            // The price of the first piece, when they are shortest of it, for the whole lot: that is what they pay to be sure of it.
            double price = ledger.bid(new TownLedger.Use(need, worth), value, 1, Double.MAX_VALUE, com.trtr.process.Hoard.FOREVER, market).total();
            int count = price > 0 ? (int) Math.min(ledger.gap(need, market) / worth, Towns.means(level, town) / price) : 0;
            if (count < 1) continue;
            town.deals.add(new Deal(town, new SupplyContract(++town.lastDeal, need, Store.id(sample), count, worth, price, 0)));
            SettlementData.get(level).setDirty();
        }
        return town.deals.stream().filter(deal -> deal.settlement == 0).toList();
    }

    /** 聚落听说过的单子，现在还在的。 */
    static List<Deal> heard(Settlement settlement) {
        return settlement.towns().stream().flatMap(town -> heard(settlement, town).stream()).toList();
    }

    static List<Deal> heard(Settlement settlement, Town town) {
        int[] ids = settlement.news(town).getIntArray("offers");
        return ids.length == 0 ? List.of() : town.deals.stream()
                .filter(deal -> deal.settlement == 0 && java.util.Arrays.stream(ids).anyMatch(id -> id == deal.terms.id())).toList();
    }

    static ItemStack paper(Deal deal) {
        Town town = deal.town;
        ItemStack paper = new ItemStack(SettlerModule.SUPPLY_CONTRACT.get());
        SupplyContract terms = deal.terms;
        paper.set(SettlerModule.CONTRACT.get(), new ContractItem.Paper(town.id(), terms.id(), terms.good(), terms.count(), terms.price(), town.pos()));
        return paper;
    }

    /** 在 settlement 的仓库旗上签字。返回要说的话；签成了 paper 收走。 */
    static Component sign(ServerLevel level, Settlement settlement, Player player, ItemStack paper) {
        ContractItem.Paper read = paper.get(SettlerModule.CONTRACT.get());
        Town town = read == null ? null : SettlementData.get(level).towns().stream().filter(each -> each.id() == read.town()).findFirst().orElse(null);
        if (town == null || !settlement.knows(town)) return Component.translatable("message.trtr.contract.elsewhere");
        long today = Settlements.day(level);
        if (town.wary.getOrDefault(settlement.id(), 0L) > today) return Component.translatable("message.trtr.contract.wary", town.wary.get(settlement.id()) - today);
        Deal deal = town.deals.stream().filter(each -> each.settlement == 0 && each.terms.id() == read.id()).findFirst().orElse(null);
        if (deal == null || Towns.means(level, town) + 1e-9 < deal.terms.outstanding()) {
            town.deals.remove(deal); // their money has gone elsewhere: they will write another for what they can pay
            paper.shrink(1);
            return Component.translatable("message.trtr.contract.gone");
        }
        deal.settlement = settlement.id();
        deal.signer = player.getUUID();
        deal.due = today + SupplyContract.DAYS;
        paper.shrink(1);
        SettlementData.get(level).setDirty();
        return Component.translatable("message.trtr.contract.signed", deal.sample().getHoverName(), deal.terms.count(), SupplyContract.DAYS, town.pos().getX(), town.pos().getZ());
    }

    // ---- 签了的

    static List<Deal> signed(Settlement settlement) {
        return settlement.towns().stream().flatMap(town -> signed(settlement, town).stream()).toList();
    }

    static List<Deal> signed(Settlement settlement, Town town) {
        return town.deals.isEmpty() ? List.of() : town.deals.stream().filter(deal -> deal.settlement == settlement.id()).toList();
    }

    /** 签了的合同上还要付出去的钱：不拿去买别的。 */
    static double setAside(Town town) {
        return town.deals.stream().filter(deal -> deal.settlement != 0).mapToDouble(deal -> deal.terms.outstanding()).sum();
    }

    private static List<Deal> of(ServerLevel level, Town town, UUID who) {
        SettlementData data = SettlementData.get(level);
        return town.deals.stream().filter(deal -> {
            Settlement settlement = deal.settlement == 0 ? null : data.byId(deal.settlement);
            return settlement != null && settlement.canManage(who);
        }).toList();
    }

    /** who 送来的这一叠里合同要几件、付多少，只问不交。 */
    static TownLedger.Bid quote(ServerLevel level, Town town, UUID who, ItemStack stack) {
        for (Deal deal : of(level, town, who)) {
            double standard = deal.standard(level, stack);
            int pieces = standard <= 0 ? 0 : deal.terms.wants(standard * deal.terms.worth(), stack.getCount());
            if (pieces > 0) {
                return new TownLedger.Bid(deal.terms.need(), standard * deal.terms.worth(), pieces,
                        Math.min(deal.terms.remaining(), pieces * standard) * deal.terms.price(), Towns.daysLeft(level, stack));
            }
        }
        return TownLedger.Bid.NONE;
    }

    /** who 来交货：合同要的从这一叠里扣掉。返回该付多少。 */
    static double deliver(ServerLevel level, Town town, UUID who, ItemStack stack) {
        double earned = 0;
        for (Deal deal : of(level, town, who)) {
            double standard = stack.isEmpty() ? 0 : deal.standard(level, stack);
            int pieces = standard <= 0 ? 0 : deal.terms.wants(standard * deal.terms.worth(), stack.getCount());
            if (pieces == 0) continue;
            double pay = deal.terms.deliver(standard * deal.terms.worth(), pieces);
            Towns.ledger(level, town).buy(new TownLedger.Bid(deal.terms.need(), standard * deal.terms.worth(), pieces, pay, Towns.daysLeft(level, stack)));
            stack.shrink(pieces);
            earned += pay;
            if (!deal.terms.done()) continue;
            town.deals.remove(deal);
            tell(level, deal, Component.translatable("message.trtr.contract.done", deal.sample().getHoverName(), deal.terms.count()));
        }
        return earned;
    }

    /** 到了 day 这一天：过期没交齐的作废，没交的按一成从欠你的钱里扣，这么多天里也不再和你签。 */
    static void expire(ServerLevel level, Town town, long day) {
        for (Deal deal : List.copyOf(town.deals)) {
            if (deal.settlement == 0 || day <= deal.due) continue;
            town.deals.remove(deal);
            town.owe(deal.signer, -deal.terms.damages());
            town.wary.put(deal.settlement, day + SupplyContract.DAYS);
            tell(level, deal, Component.translatable("message.trtr.contract.broken", deal.sample().getHoverName(), (int) Math.ceil(deal.terms.remaining()),
                    Trading.number(deal.terms.damages()), SupplyContract.DAYS));
        }
    }

    private static void tell(ServerLevel level, Deal deal, Component message) {
        Settlement settlement = SettlementData.get(level).byId(deal.settlement);
        if (settlement != null) Settlements.notify(level, settlement, message);
    }

    // ---- 送货

    /**
     * 去 town 的这一趟该带哪些合同的货：一份一份看仓库里备着多少。够交齐、值回一趟的花费，或者再不走就赶不上交期的，才装；
     * 不然等攒够一车，省得车夫带着两只罐子走八百格。days 是单程几天。
     */
    static Haul.Order shipment(ServerLevel level, Settlement settlement, Town town, double days) {
        List<Deal> due = new ArrayList<>();
        Store store = settlement.store(level).shipping();
        double cost = Freight.cheapest(settlement.landWay(town)).tripCost();
        for (Deal deal : signed(settlement, town)) {
            double ready = store.stacks().mapToDouble(stack -> stack.getCount() * deal.standard(level, stack)).sum();
            if (ready <= 0) continue;
            if (ready + 1e-6 >= deal.terms.remaining() || TradeRules.worthTheTrip(ready * deal.terms.price(), cost) || deal.due - Settlements.day(level) <= days + 1) due.add(deal);
        }
        double[] left = due.stream().mapToDouble(deal -> deal.terms.remaining()).toArray();
        return new Haul.Order() {
            @Override
            public int wants(ItemStack stack) {
                for (int i = 0; i < left.length; i++) {
                    double each = left[i] <= 1e-6 ? 0 : due.get(i).standard(level, stack);
                    if (each > 0) return (int) Math.ceil(left[i] / each - 1e-9);
                }
                return 0;
            }

            @Override
            public void loaded(ItemStack stack) {
                for (int i = 0; i < left.length; i++) {
                    double each = left[i] <= 1e-6 ? 0 : due.get(i).standard(level, stack);
                    if (each <= 0) continue;
                    left[i] -= each * stack.getCount();
                    return;
                }
            }
        };
    }

    /** 车上的这一叠是不是合同要的。 */
    static boolean wants(ServerLevel level, Settlement settlement, Town town, ItemStack stack) {
        return signed(settlement, town).stream().anyMatch(deal -> !deal.terms.done() && deal.standard(level, stack) > 0);
    }

    // ---- 存档

    static ListTag save(Town town) {
        ListTag list = new ListTag();
        for (Deal deal : town.deals) {
            SupplyContract terms = deal.terms;
            CompoundTag each = new CompoundTag();
            each.putInt("id", terms.id());
            each.putString("need", terms.need().key());
            each.putString("good", terms.good());
            each.putInt("count", terms.count());
            each.putDouble("worth", terms.worth());
            each.putDouble("price", terms.price());
            each.putDouble("delivered", terms.delivered());
            each.putInt("settlement", deal.settlement);
            if (deal.signer != null) each.putUUID("signer", deal.signer);
            each.putLong("due", deal.due);
            list.add(each);
        }
        return list;
    }

    static void load(ListTag list, Town town) {
        for (Tag tag : list) {
            CompoundTag each = (CompoundTag) tag;
            Need need = java.util.Arrays.stream(Need.values()).filter(one -> one.key().equals(each.getString("need"))).findFirst().orElse(null);
            if (need == null) continue;
            Deal deal = new Deal(town, new SupplyContract(each.getInt("id"), need, each.getString("good"), each.getInt("count"), each.getDouble("worth"),
                    each.getDouble("price"), each.getDouble("delivered")));
            deal.settlement = each.getInt("settlement");
            deal.signer = each.hasUUID("signer") ? each.getUUID("signer") : null;
            deal.due = each.getLong("due");
            town.deals.add(deal);
        }
    }

    private Contracts() {}
}
