package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.fluid.Atmosphere;
import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.TownRules;
import com.trtr.town.Stakes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

/** 镇上过日子的几样还够几天、哪样已经断了（docs/021 过日子）。告示牌照着写。 */
public final class Supplies {
    public static final int GOOD = 0x7BC96F, SHORT = 0xF0C04A, OUT = 0xE04030, PLAIN = 0xE8E4D8;

    /** 一行：说什么，什么颜色，有多急（0 好，1 该补了，2 断了）。 */
    public record Line(Component text, int urgency) {
        public int colour() {
            return urgency == 0 ? GOOD : urgency == 1 ? SHORT : OUT;
        }
    }

    private static Line line(String key, int urgency, Object... args) {
        return new Line(Component.translatable("town.trtr." + key, args), urgency);
    }

    private static int urgency(double days) {
        return days < TownRules.URGENT_DAYS ? 2 : days < TownRules.SHORT_DAYS ? 1 : 0;
    }

    private static String days(double days) {
        return days > 99 ? "99+" : days < 10 ? String.format(Locale.ROOT, "%.1f", days) : String.valueOf(Math.round(days));
    }

    /** 眼下的情形，一样一行：水、粮、柴、灯、药、电，和几个人遇到了难处。 */
    public static List<Line> lines(ServerLevel level, Settlement settlement) {
        List<Line> lines = new ArrayList<>();
        int people = settlement.population();
        int civ = Settlements.civLevel(level, settlement);
        lines.add(line("people", 0, people, Amenities.of(level, settlement).beds().size()));
        if (people == 0) return lines;

        Amenities places = Amenities.of(level, settlement);
        int ready = (int) places.water().stream().filter(point -> point.ready(level, TownRules.WATER_MB)).count();
        int thirsty = (int) Settlements.residents(level, settlement).stream().filter(SettlerEntity::thirsty).count();
        boolean clean = places.water().stream().anyMatch(point -> point.clean(level) && point.ready(level, TownRules.WATER_MB));
        if (places.water().isEmpty()) lines.add(line("water_none", 1));
        else if (ready == 0 || thirsty > 0) lines.add(line("water_dry", 2, thirsty));
        else lines.add(line(clean ? "water" : "water_foul", clean ? 0 : 1, ready, Math.round(people * TownRules.WATER_MB)));

        double food = settlement.rationDays(level) / people;
        lines.add(line("food", urgency(food), days(food)));
        double outdoorK = Atmosphere.meanK(level, settlement.center());
        Store store = settlement.store(level);
        for (Need need : new Need[] {Need.WARMTH, Need.LIGHT, Need.MEDICINE}) {
            double a_day = people * Uses.perPersonDay(need, outdoorK, civ);
            double held = store.stacks().mapToDouble(stack -> stack.getCount() * Uses.worth(stack, need, civ)).sum();
            if (need == Need.WARMTH && a_day <= 1e-6) {
                lines.add(line("warmth_no_need", 0));
                continue;
            }
            double left = a_day <= 0 ? 999 : held / a_day;
            // Medicine is for whoever falls ill: none in the cupboard matters on the day somebody does.
            int urgent = need == Need.MEDICINE ? held > 0 ? 0 : ill(level, settlement) > 0 ? 2 : 1 : urgency(left);
            lines.add(need == Need.WARMTH ? line("warmth", urgent, days(left), Math.round(outdoorK - 273.15)) : line(need.key(), urgent, days(left)));
        }
        List<Stakes.Dark> dark = Stakes.dark(level, settlement);
        if (!dark.isEmpty()) {
            Stakes.Dark worst = dark.getFirst();
            lines.add(line("power_out", worst.stake().weight() == Stakes.Weight.LIFE ? 2 : 1, dark.size(), worst.name(), worst.stake().why()));
        }
        java.util.EnumMap<Plight, Integer> troubles = new java.util.EnumMap<>(Plight.class);
        for (SettlerEntity one : Settlements.residents(level, settlement)) if (one.plight() != Plight.NONE) troubles.merge(one.plight(), 1, Integer::sum);
        troubles.forEach((plight, count) -> lines.add(line("plight", plight == Plight.DARK ? 1 : 2, count, plight.text())));
        return lines;
    }

    private static long ill(ServerLevel level, Settlement settlement) {
        return Settlements.residents(level, settlement).stream().filter(one -> one.offWorkDays() > 0).count();
    }

    private Supplies() {}
}
