package com.trtr.showcase;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** The working installations of every hall. Each one is assembled and charged the way a player would do it. */
public final class Rigs {
    private static final Map<Hall, List<Rig.Spec>> RIGS = new EnumMap<>(Hall.class);

    static {
        EarlyRigs.register();
        MidRigs.register();
        LateRigs.register();
        NewRigs.register();
        PetroleumRigs.register();
        FinalRigs.register();
        WorksRigs.register();
        TailRigs.register();
        CraftRigs.register();
        CircuitRigs.register();
        ValveRigs.register();
        OrganicRigs.register();
        PharmaRigs.register();
        GridRigs.register();
        PowerLineRigs.register();
        EngineRigs.register();
        PolymerRigs.register();
        SemiconductorRigs.register();
        NuclearRigs.register();
        ArmsRigs.register();
        ColdRigs.register();
        ControlRigs.register();
        HeatRigs.register();
        LandRigs.register();
        YardRigs.register();
        TownRigs.register();
    }

    static void add(Hall hall, String name, int width, int deep, Rig.Recipe recipe) {
        RIGS.computeIfAbsent(hall, key -> new ArrayList<>()).add(new Rig.Spec(name, width, deep, false, false, recipe));
    }

    static void hazard(Hall hall, String name, int width, int deep, Rig.Recipe recipe) {
        RIGS.computeIfAbsent(hall, key -> new ArrayList<>()).add(new Rig.Spec(name, width, deep, true, false, recipe));
    }

    /** A hazard that explodes: walled in obsidian. */
    static void blast(Hall hall, String name, int width, int deep, Rig.Recipe recipe) {
        RIGS.computeIfAbsent(hall, key -> new ArrayList<>()).add(new Rig.Spec(name, width, deep, true, true, recipe));
    }

    public static List<Rig.Spec> of(Hall hall) {
        return RIGS.getOrDefault(hall, List.of());
    }

    private Rigs() {}
}
