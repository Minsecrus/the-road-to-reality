package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/** 搅炼炉里的铁：装进去的那一池，和搅了多少秒。每秒一步 {@link #second}，方块实体和试算（{@link SteelTrial}）走同一步。 */
public final class PuddleBath {
    public static final double CAPACITY_FE_MOL = Steelmaking.PUDDLE_INGOTS * Steelmaking.INGOT_FE_MOL;

    private Mixture bath = Mixture.empty(Heat.AMBIENT_K);
    private double stirred;

    public PuddleBath copy() {
        PuddleBath out = new PuddleBath();
        out.restore(bath, stirred);
        return out;
    }

    public void restore(Mixture bath, double stirred) {
        this.bath = bath;
        this.stirred = stirred;
    }

    /** 装进来的成分，搅掉的还没算。 */
    public Mixture bath() { return bath; }
    public double stirred() { return stirred; }

    public double progress() {
        double needed = Steelmaking.puddleSeconds(bath);
        return needed <= 0 ? 0 : Math.min(1, stirred / needed);
    }

    /** 搅到此刻，里头是什么。 */
    public Steelmaking.Puddled now() {
        return Steelmaking.puddled(bath, progress());
    }

    /** 收不收这一份生铁：开始搅了、装满了不收。 */
    public boolean takes(Mixture pig) {
        return stirred <= 0 && Steelmaking.ironMol(bath) + IronProperties.ironMol(pig) <= CAPACITY_FE_MOL + 1e-6;
    }

    public void charge(Mixture pig) {
        bath = bath.plusAll(pig);
    }

    /** 这么热搅不搅得动。 */
    public boolean fluid(double furnaceK) {
        return !bath.isEmpty() && furnaceK >= Steelmaking.PUDDLE_MIN_K;
    }

    /** 一秒；stirring 是有人正拿搅棒搅。 */
    public void second(double furnaceK, boolean stirring) {
        if (stirring && fluid(furnaceK) && progress() < 1) stirred++;
    }

    public void clear() {
        restore(Mixture.empty(Heat.AMBIENT_K), 0);
    }
}
