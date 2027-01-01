package com.trtr.settler;

import java.util.List;

import com.trtr.process.SettlerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 管事（docs/021 聚落成长"20+：可指派管事：自动把空闲居民分配到缺人的工位，自动补仓"）。工位是一面仓库旗；
 * 聚落人口到 {@link SettlerRules#STEWARD_POPULATION} 才能指派。他替主人做两件事：
 *
 * <ul>
 * <li><b>派工</b>：聚落记得每一个指派过工人的工位。哪个工位没人了（工人走了、死了、被调走），
 * 他就把一个没活干、没在养伤的居民派过去——和主人用工牌指派过的是同一道门槛（"带徒弟"），
 * 所以他派不出主人自己不会的活。他只填空缺，不改主人的安排。</li>
 * <li><b>补仓</b>：行商在的时候，照常备牌（{@link Stockroom}）把缺的买到牌上的数；没挂牌的，按平常用掉的买够他下回来以前用的。
 * 钱从聚落账上出，买来的直接入库；余额不够就不买。</li>
 * </ul>
 */
public final class StewardJob extends Profession {
    StewardJob() {
        super("steward");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SettlerModule.STORAGE_FLAG.get()) && SettlementData.get(level).at(pos) != null; // a site store needs no steward
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return settlement.population() >= SettlerRules.STEWARD_POPULATION;
    }

    /** 缺人的工位：记得的工位里，从管家站的地方走得到、还认得出职业、而在岗的居民不够（{@link Profession#crew}）的第一个。认不出的顺手忘掉。 */
    @Nullable
    static BlockPos vacancy(ServerLevel level, BlockPos from, Settlement settlement, List<SettlerEntity> residents) {
        for (BlockPos station : List.copyOf(settlement.stations())) {
            if (!Awake.joined(level, from, station)) continue;
            Profession profession = Professions.forWorkstation(level, station, level.getBlockState(station));
            if (profession == null) {
                settlement.forgetStation(station);
                continue;
            }
            if (profession instanceof StewardJob || !profession.mastered(level, settlement) || profession.objection(level, settlement, station) != null) {
                continue;
            }
            int hands = 0;
            for (SettlerEntity resident : residents) {
                if (station.equals(resident.workstation())) hands++;
            }
            if (hands < profession.crew()) return station;
        }
        return null;
    }

    /** 该买几件：挂了常备牌的补到牌上的数；没挂牌的，照平常用掉的买够行商下回来以前用的。 */
    private static int lacking(ServerLevel level, Settlement settlement, ItemStack goods) {
        Store store = settlement.store(level);
        if (settlement.stockroom().cards(null).stream().anyMatch(card -> card.matches(goods))) return store.shortOf(goods);
        return (int) Math.ceil(settlement.consumption(Store.id(goods)) * SettlerRules.TRADER_INTERVAL_DAYS) - store.count(goods.getItem());
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null || settlement.population() < SettlerRules.STEWARD_POPULATION) return null;
        List<SettlerEntity> residents = Settlements.residents(level, settlement);
        BlockPos vacant = vacancy(level, worker.blockPosition(), settlement, residents);
        if (vacant != null) {
            for (SettlerEntity idle : residents) {
                if (idle == worker || idle.profession() != null || idle.offWorkDays() > 0) continue;
                return new Task(vacant, 40, () -> {
                    Profession profession = Professions.forWorkstation(level, vacant, level.getBlockState(vacant));
                    if (profession != null && idle.isAlive() && idle.profession() == null) idle.assign(profession, vacant);
                });
            }
        }
        // Restock from a trader who is in the settlement.
        AABB area = new AABB(settlement.center()).inflate(settlement.radius(), 8, settlement.radius());
        for (SettlerEntity trader : level.getEntitiesOfClass(SettlerEntity.class, area, SettlerEntity::isTrader)) {
            for (int index = 0; index < trader.offers().size(); index++) {
                SettlerEntity.Offer offer = trader.offers().get(index);
                if (offer.stack().isEmpty() || Livestock.typeOf(offer.stack()) != null) continue; // animals are the owner's to choose
                int short_ = lacking(level, settlement, offer.stack());
                if (short_ <= 0 || !com.trtr.process.TradeRules.canAfford(settlement.credit(), Trading.price(level, settlement, offer))) {
                    continue;
                }
                int which = index;
                return new Task(trader.blockPosition(), 40, () -> {
                    for (int bought = 0; bought < short_; bought++) {
                        ItemStack goods = Trading.buy(level, settlement, trader, which);
                        if (goods.isEmpty()) break;
                        ItemStack rest = settlement.store(level).insert(goods);
                        if (!rest.isEmpty()) worker.carry(rest);
                    }
                });
            }
        }
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }
}
