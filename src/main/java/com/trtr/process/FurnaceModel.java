package com.trtr.process;

import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 通用炉窑模型（docs/018、025）。可变状态：温度、燃料层、内容物、鼓风余量、炉衬损耗。
 * 每秒调用一次 {@link #step}，参数由设备给出；方块实体只负责保存状态、调用它、把结果变成物品。
 *
 * <pre>
 * 1 供气    自然抽风（烟囱格数）+ 鼓风
 * 2 燃烧    燃料层按份烧，最热的先烧
 * 3 热平衡  T 向目标温度弛豫
 * 4 化学    内容物在 T 和进入的 O2 下求解到稳态
 * 5 相分离  气体排走（密闭设备留存）；固、液按熔点分相
 * 6 炉衬    超过耐温按超温幅度损耗；渣与炉衬酸碱相克时再损耗
 * </pre>
 */
public final class FurnaceModel {
    public static final int BLAST_PER_PUMP = 5;
    public static final int BLAST_LIMIT = 10;

    public enum Atmosphere { OXIDIZING, NEUTRAL, REDUCING }

    private double temperature = Heat.AMBIENT_K;
    private final Map<FurnaceFuel, Integer> fuelBed = new LinkedHashMap<>();
    private final Map<FurnaceFuel, Integer> burnt = new LinkedHashMap<>();
    private FurnaceFuel burning;
    private int burnLeft;
    /** 还没凑够一秒的那点燃烧：风门开大开小，一份燃料烧得快或慢。 */
    private double burnShare;
    private double air = 1;
    private boolean lit;
    private int blastSeconds;
    private Mixture contents = Mixture.empty(Heat.AMBIENT_K);
    private Mixture offGas = Mixture.empty(Heat.AMBIENT_K);
    private double liningWear;
    private Atmosphere atmosphere = Atmosphere.NEUTRAL;

    // ---- fuel bed

    public int fuelCount() {
        return fuelBed.values().stream().mapToInt(Integer::intValue).sum();
    }

    public int fuelCount(FurnaceFuel fuel) {
        return fuelBed.getOrDefault(fuel, 0);
    }

    public Map<FurnaceFuel, Integer> fuelBed() {
        return Collections.unmodifiableMap(fuelBed);
    }

    public boolean addFuel(FurnaceFuel fuel, FurnaceParams params) {
        if (fuelCount() >= params.fuelCapacity()) {
            return false;
        }
        fuelBed.merge(fuel, 1, Integer::sum);
        return true;
    }

    public void setFuel(FurnaceFuel fuel, int count) {
        if (count <= 0) fuelBed.remove(fuel); else fuelBed.put(fuel, count);
    }

    /** 点火；没有燃料时点不着。 */
    public boolean ignite() {
        if (lit || (fuelCount() == 0 && burning == null)) {
            return false;
        }
        if (burning == null && fuelBed.keySet().stream().noneMatch(fuel -> FurnaceFuel.kindlingK(fuel) <= temperature)) {
            return false; // nothing in the bed that a torch can light (anthracite on a cold hearth)
        }
        lit = true;
        return true;
    }

    public void extinguish() {
        lit = false;
    }

    public boolean isLit() {
        return lit;
    }

    public FurnaceFuel burning() {
        return burning;
    }

    public int burnLeft() {
        return burnLeft;
    }

    /** 已经烧完的份数（草木灰等副产物由设备据此结算，结算后用 {@link #takeBurnt} 清掉）。 */
    public int burntCount(FurnaceFuel fuel) {
        return burnt.getOrDefault(fuel, 0);
    }

    public int takeBurnt(FurnaceFuel fuel, int count) {
        int taken = Math.min(count, burntCount(fuel));
        if (taken > 0) {
            burnt.merge(fuel, -taken, Integer::sum);
        }
        return taken;
    }

    /** 点着过的份数：烧完的加上正在烧的那一份（小炉的草木灰按这个算，木柴一着就算数）。 */
    public int litCount(FurnaceFuel fuel) {
        return burntCount(fuel) + (burning == fuel ? 1 : 0);
    }

    /** 从点着过的里结掉几份。正在烧的那一份可以先结，烧完时 {@link #burntCount} 从 −1 回到 0。 */
    public void takeLit(FurnaceFuel fuel, int count) {
        setBurnt(fuel, burntCount(fuel) - Math.min(count, litCount(fuel)));
    }

    /** 风箱压一次：5 秒鼓风，最多积累 10 秒。 */
    public void pump() {
        blastSeconds = Math.min(BLAST_LIMIT, blastSeconds + BLAST_PER_PUMP);
    }

    public int blastSeconds() {
        return blastSeconds;
    }

    /** 上一步供燃烧的风量（1 = 没有风门的平常风量）。 */
    public double air() {
        return air;
    }

    // ---- contents

    public double temperature() {
        return temperature;
    }

    /** 冷炉子和周围一样凉：新砌的炉子、试算的起点。 */
    public void startAt(double temperatureK) {
        temperature = temperatureK;
    }

    public Mixture contents() {
        return contents;
    }

    public void setContents(Mixture contents) {
        this.contents = contents;
    }

    public boolean fits(Mixture charge, FurnaceParams params) {
        return contents.totalMoles() + charge.totalMoles() <= params.contentsCapacityMol() + 1e-9;
    }

    public boolean charge(Mixture charge, FurnaceParams params) {
        if (!fits(charge, params)) {
            return false;
        }
        contents = contents.plusAll(charge);
        return true;
    }

    /** 取走一部分内容物（成分按比例），返回取走的那份（常温）。 */
    public Mixture take(double mol) {
        double total = contents.totalMoles();
        if (total <= 1e-9 || mol <= 0) {
            return Mixture.empty(Heat.AMBIENT_K);
        }
        double fraction = Math.min(1.0, mol / total);
        Mixture taken = contents.scaled(fraction).atTemperature(Heat.AMBIENT_K);
        contents = fraction >= 1.0 ? Mixture.empty(Heat.AMBIENT_K) : contents.scaled(1.0 - fraction);
        return taken;
    }

    public Mixture dump() {
        Mixture all = contents.atTemperature(Heat.AMBIENT_K);
        contents = Mixture.empty(Heat.AMBIENT_K);
        return all;
    }

    /** 当前炉温下某一相的内容物。 */
    public Mixture phase(Substance.Phase phase) {
        return contents.filter(substance -> substance.phaseAt(temperature) == phase);
    }

    public Mixture matching(Predicate<Substance> filter) {
        return contents.filter(filter);
    }

    /** 上一步排出的气体（烟气里来自炉料的部分），供排放、回收用。 */
    public Mixture offGas() {
        return offGas;
    }

    public Atmosphere atmosphere() {
        return atmosphere;
    }

    // ---- lining

    public double liningWear() {
        return liningWear;
    }

    /** 炉衬余量 0～1。 */
    public double liningLeft(FurnaceParams params) {
        return Math.max(0, 1 - liningWear / params.liningCapacity());
    }

    public boolean liningFailed(FurnaceParams params) {
        return liningWear >= params.liningCapacity();
    }

    public void reline() {
        liningWear = 0;
    }

    // ---- step

    /**
     * 一步 = 一秒。open：炉盖或炉门开着（决定进入炉料的空气量）。
     */
    public void step(FurnaceParams params, boolean open) {
        // 1-2 air and combustion
        if (lit) {
            if (burning == null) {
                burning = fuelBed.keySet().stream().filter(fuel -> FurnaceFuel.kindlingK(fuel) <= temperature)
                        .max(Comparator.comparingDouble(FurnaceFuel::flameK)).orElse(null);
                if (burning != null) {
                    setFuel(burning, fuelCount(burning) - 1);
                    burnLeft = burning.burnSeconds();
                } else {
                    burnLeft = 0;
                }
            }
            if (burning == null) {
                lit = false;
            }
        }
        // 3 heat balance
        air = params.air(blastSeconds > 0);
        double target = params.targetK(lit ? burning : null, blastSeconds > 0);
        double rate = target > temperature ? params.heatingRate() : params.coolingRate();
        temperature = temperature + (target - temperature) * rate;
        if (burning != null) {
            burnShare += air;
            int seconds = (int) (burnShare + 1e-9);
            burnShare -= seconds;
            burnLeft -= seconds;
            if (burnLeft <= 0) {
                burnt.merge(burning, 1, Integer::sum);
                burning = null;
            }
        }
        if (blastSeconds > 0) {
            blastSeconds--;
        }
        // 4-5 chemistry and phase separation
        react(params, temperature, open);
        // 6 lining
        if (temperature > params.ratingK()) {
            liningWear += temperature - params.ratingK();
        }
        if (temperature >= params.slagAttackK()) {
            liningWear += params.slagWearPerMol() * SlagChemistry.attackMol(contents, params.lining());
        }
    }

    /** 第 4、5 步单独做一次：给定温度下进空气、反应到稳态、排走气体。算例和配方查看器用它看"这个温度下一秒会怎样"。 */
    public void react(FurnaceParams params, double temperature, boolean open) {
        double oxygen = params.chargeOxygenMol(open);
        atmosphere = oxygen > 0 ? Atmosphere.OXIDIZING
                : lit && params.smothered() || contents.contains(TRTRSubstances.CARBON) || contents.contains(TRTRSubstances.CARBON_MONOXIDE)
                        ? Atmosphere.REDUCING : Atmosphere.NEUTRAL;
        if (params.reactions() != null) {
            Mixture hot = contents.atTemperature(temperature);
            if (oxygen > 0 && !hot.isEmpty()) {
                hot = hot.plus(TRTRSubstances.OXYGEN, oxygen);
            }
            Mixture settled = params.reactions().settle(hot);
            if (params.sealed()) {
                contents = settled;
                offGas = Mixture.empty(temperature);
            } else {
                Mixture spent = settled.filter(substance -> substance != TRTRSubstances.OXYGEN);
                contents = spent.withoutGases();
                offGas = spent.filter(substance -> substance.phaseAt(temperature) == Substance.Phase.GAS);
            }
        }
    }

    /** 原样抄一份：试算（{@link FurnaceTrial}）从此刻接着往下推，不动真的那座。 */
    public FurnaceModel copy() {
        FurnaceModel copy = new FurnaceModel();
        copy.temperature = temperature;
        copy.fuelBed.putAll(fuelBed);
        copy.burnt.putAll(burnt);
        copy.burning = burning;
        copy.burnLeft = burnLeft;
        copy.burnShare = burnShare;
        copy.air = air;
        copy.lit = lit;
        copy.blastSeconds = blastSeconds;
        copy.contents = contents;
        copy.offGas = offGas;
        copy.liningWear = liningWear;
        copy.atmosphere = atmosphere;
        return copy;
    }

    // ---- persistence (plain values; the block entity maps them to NBT)

    public void restore(double temperature, FurnaceFuel burning, int burnLeft, boolean lit, int blastSeconds, double liningWear) {
        this.temperature = temperature;
        this.burning = burning;
        this.burnLeft = burnLeft;
        this.lit = lit;
        this.blastSeconds = blastSeconds;
        this.liningWear = liningWear;
    }

    public void setBurnt(FurnaceFuel fuel, int count) {
        if (count == 0) burnt.remove(fuel); else burnt.put(fuel, count);
    }

    /** 正在烧的那份里还没凑够一秒的零头。 */
    public double burnShare() {
        return burnShare;
    }

    public void setBurnShare(double share) {
        this.burnShare = share;
    }

    public Map<FurnaceFuel, Integer> burntCounts() {
        return Collections.unmodifiableMap(burnt);
    }
}
