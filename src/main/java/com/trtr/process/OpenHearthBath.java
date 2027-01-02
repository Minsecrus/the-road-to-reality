package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.multiblock.Cell;

/** 平炉的熔池，和化平以后炼了几秒。每秒一步 {@link #second}，方块实体和试算（{@link SteelTrial}）走同一步。 */
public final class OpenHearthBath {
    public static final double CAPACITY_FE_MOL = Steelmaking.OPEN_HEARTH_INGOTS * Steelmaking.INGOT_FE_MOL;

    private Mixture bath = Mixture.empty(Heat.AMBIENT_K);
    private int seconds;

    public OpenHearthBath copy() {
        OpenHearthBath out = new OpenHearthBath();
        out.restore(bath, seconds);
        return out;
    }

    public void restore(Mixture bath, int seconds) {
        this.bath = bath;
        this.seconds = seconds;
    }

    public Mixture bath() { return bath; }
    public int seconds() { return seconds; }

    /** 舀走一勺、又装进一件以后的。 */
    public void setBath(Mixture now) {
        bath = now;
    }

    /** 料化平了没有：够热才炼得动，也才倒得出。 */
    public static boolean hot(double furnaceK) {
        return furnaceK >= Steelmaking.OPEN_HEARTH_MIN_K;
    }

    /** 走一秒，返回废钢带进来的锌沸腾跑掉了多少，mol。 */
    public double second(double furnaceK, Cell.Lining lining) {
        if (Steelmaking.ironMol(bath) <= 0 || !hot(furnaceK)) return 0;
        bath = Steelmaking.openHearthSecond(bath.atTemperature(furnaceK), lining);
        double zinc = Steelmaking.zincFume(bath);
        if (zinc > 0) bath = bath.plus(LeadSilverSubstances.ZINC, -zinc);
        seconds++;
        return zinc;
    }

    public void clear() {
        restore(Mixture.empty(Heat.AMBIENT_K), 0);
    }
}
