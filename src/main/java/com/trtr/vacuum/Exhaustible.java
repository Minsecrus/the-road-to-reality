package com.trtr.vacuum;

import com.trtr.vacuum.VacuumRules.Getter;
import com.trtr.vacuum.VacuumRules.Grade;
import com.trtr.vacuum.VacuumRules.Load;
import com.trtr.vacuum.ValveRules.Cathode;
import com.trtr.vacuum.ValveRules.Kind;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 架得上排气台的一种毛坯：里面有多少气要放、要不要充气、封口以后成什么。 */
public enum Exhaustible {
    VALVE, LAMP, GAS_LAMP, FLUORESCENT;

    @Nullable
    public static Exhaustible of(ItemStack stack) {
        if (stack.is(VacuumModule.VALVE_BLANK.get())) return stack.has(VacuumModule.BUILD.get()) ? VALVE : null;
        if (stack.is(VacuumModule.TUNGSTEN_LAMP_BLANK.get())) return LAMP;
        if (stack.is(VacuumModule.GAS_LAMP_BLANK.get())) return GAS_LAMP;
        return stack.is(VacuumModule.FLUORESCENT_BLANK.get()) ? FLUORESCENT : null;
    }

    /** 有没有要单独烧红的电极：电灯只有一根丝，日光灯两头的阴极涂着碳酸钡，得先烧透。 */
    boolean electrodes() {
        return this == VALVE || this == FLUORESCENT;
    }

    boolean fill() {
        return this == GAS_LAMP || this == FLUORESCENT;
    }

    /** 日光灯靠氩起弧，氮不行。 */
    boolean argonOnly() {
        return this == FLUORESCENT;
    }

    String milestone() {
        return this == VALVE ? "electric/valve" : "electric/tungsten_light";
    }

    Load gas(ItemStack load) {
        ValveBuild build = load.get(VacuumModule.BUILD.get());
        if (this != VALVE || build == null) return Load.of(load.getCount(), this == FLUORESCENT ? 1 : 0, this == FLUORESCENT, false);
        return Load.of(load.getCount(), build.anode().highVoltage ? VacuumRules.LARGE_METAL_GAS : VacuumRules.SMALL_METAL_GAS,
                build.cathode() == Cathode.OXIDE, !build.sealed());
    }

    /** 这一批封口以后是什么。 */
    ItemStack finish(ItemStack load, Load gas) {
        if (this == VALVE) return valve(load.get(VacuumModule.BUILD.get()), gas, load.getCount());
        if (gas.burnt) return dud(null, "burnt", load.getCount());
        // The filling gas stands at almost an atmosphere: what little air was left does not matter, water does.
        if (this == LAMP && gas.sealedPa(Getter.NONE, load.getCount()) > 100) return dud(null, "blackened", load.getCount());
        if (this == FLUORESCENT && gas.coating > 0.05 * VacuumRules.COATING_GAS * load.getCount()) return dud(null, "glow", load.getCount());
        Item item = (this == LAMP ? VacuumModule.TUNGSTEN_LAMP : this == GAS_LAMP ? VacuumModule.GAS_FILLED_LAMP : VacuumModule.FLUORESCENT_LAMP).asItem();
        ItemStack lamp = new ItemStack(item, load.getCount());
        double life = LampRules.lifeLeft(gas.water / load.getCount());
        if (life < 1) lamp.set(VacuumModule.LAMP_WEAR.get(), 1 - life);
        return lamp;
    }

    private static ItemStack dud(@Nullable ValveBuild build, String fault, int count) {
        ItemStack dud = new ItemStack(VacuumModule.DUD_VALVE.get(), count);
        if (build != null) dud.set(VacuumModule.BUILD.get(), build);
        dud.set(VacuumModule.FAULT.get(), fault);
        return dud;
    }

    private static ItemStack valve(ValveBuild build, Load gas, int count) {
        if (gas.leaking) return dud(build, "leak", count);
        if (gas.burnt) return dud(build, "burnt", count);
        boolean hot = build.anode().highVoltage;
        if (hot && !build.glass().equals("borosilicate")) return dud(build, "softened", count);
        // The bulb of a big valve runs hot: a getter film would boil off again and leak current across the leads.
        double pa = gas.sealedPa(hot ? Getter.NONE : build.getter(), count);
        Grade grade = VacuumRules.grade(pa, build.anode(), build.gap());
        if (grade == Grade.DEAD) return dud(build, "glow", count);
        if (build.kind() == Kind.XRAY && build.cathode() != Cathode.TUNGSTEN) return dud(build, "stripped", count);
        double emission = VacuumRules.emissionLeft(grade, build.cathode());
        ItemStack valve = new ItemStack(VacuumModule.valve(build.kind()), count);
        valve.set(VacuumModule.BUILD.get(), build);
        if (emission < 1) valve.set(VacuumModule.EMISSION.get(), emission);
        var part = build.part(emission);
        return part == null ? valve : part.on(valve);
    }
}
