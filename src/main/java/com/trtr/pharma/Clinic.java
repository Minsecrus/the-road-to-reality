package com.trtr.pharma;

import com.trtr.process.MedicineRules;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import net.minecraft.server.level.ServerLevel;

/**
 * 聚落的医馆（docs/050）。原来挂上医馆牌只是让伤病好得快一倍——人还是得躺着等。
 * 仓库里备着药，管家晚上就按最省的办法用：先一包磺胺少躺一天；还要躺两天以上的，一支青霉素下去全好。
 * 阿司匹林不在这里用，它压不住病根，只是居民在集市上买的日用品。
 */
public final class Clinic {
    /**
     * 居民过夜时结算一次（接在 {@code SettlerEntity.registerNightCare} 上）：返回这一晚替他好掉的天数。
     * infirmary 是这个聚落此刻算不算有医馆（有牌、有顶、文明等级够）。
     */
    public static int treat(ServerLevel level, SettlerEntity settler, boolean infirmary) {
        int left = settler.offWorkDays();
        Settlement settlement = settler.settlement();
        if (!infirmary || left <= 0 || settlement == null) {
            return 0;
        }
        Store store = settlement.store(level);
        boolean penicillin = left >= MedicineRules.PENICILLIN_MIN_DAYS
                && !store.take(stack -> stack.is(PharmaModule.PENICILLIN.get()) && !com.trtr.life.Perishables.spoiled(stack, level), 1).isEmpty();
        boolean sulfanilamide = !penicillin
                && !store.take(stack -> stack.is(PharmaModule.SULFANILAMIDE.get()) && !com.trtr.life.Perishables.spoiled(stack, level), 1).isEmpty();
        int after = MedicineRules.afterTreatment(left, sulfanilamide, penicillin);
        settler.setOffWorkDays(after);
        return left - after;
    }

    private Clinic() {}
}
