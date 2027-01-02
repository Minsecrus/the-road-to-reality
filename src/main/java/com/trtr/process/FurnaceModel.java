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
 * 通用炉窑模型（docs/018、025）。可变状态：温度、燃料层、内容物、皮囊里没送完的风、炉衬损耗。
 * 每秒调用一次 {@link #step}，参数由设备给出；方块实体只负责保存状态、调用它、把结果变成物品。
 *
 * <pre>
 * 1 供气    自然抽风（炉排、烟囱、风门）+ 鼓风
 * 2 燃烧    进来多少空气烧多少燃料，最热的先烧
 * 3 热平衡  燃料放的热 − 烟气带走的 − 炉壁散的，剩下的加热炉体、炉料和装着的东西
 * 4 化学    内容物在 T 和进入的 O2 下求解到稳态
 * 5 相分离  气体排走（密闭设备留存）；固、液按熔点分相
 * 6 炉衬    超过耐温按超温幅度损耗；渣与炉衬酸碱相克时再损耗
 * </pre>
 *
 * 热按焦耳走（docs/057）：装得多，热容大，热得慢，费的燃料多；冷料放进来炉温就掉一截（{@link #setWare}）；
 * 架在火上的东西取走多少热，炉子就少多少（{@link #draw}）。
 */
public final class FurnaceModel {
    /** 皮风箱一个冲程送的空气，mol：约 0.26 m³，皮囊鼓满是一格的四分之一。 */
    public static final double STROKE_MOL = 10.7;
    /** 不紧不慢地压，一个冲程的风送这么多秒。压得更勤，风就叠起来，更急。 */
    public static final int BLAST_PER_PUMP = 5;

    public enum Atmosphere { OXIDIZING, NEUTRAL, REDUCING }

    private double temperature = Heat.AMBIENT_K;
    private final Map<FurnaceFuel, Integer> fuelBed = new LinkedHashMap<>();
    private final Map<FurnaceFuel, Integer> burnt = new LinkedHashMap<>();
    private FurnaceFuel burning;
    /** 正在烧的那一件还剩几成。 */
    private double left;
    private double air = 1;
    private boolean lit;
    /** 风箱压进来还没送完的空气。 */
    private AirBag bag = new AirBag();
    private Mixture contents = Mixture.empty(Heat.AMBIENT_K);
    private Mixture offGas = Mixture.empty(Heat.AMBIENT_K);
    private Mixture flueGas = Mixture.empty(Heat.AMBIENT_K);
    /** 装着的东西：坯、工件、坩埚里另记的料。它们和炉子一样热。 */
    private Mixture ware = Mixture.empty(Heat.AMBIENT_K);
    private double body = FurnaceParams.HEARTH_BODY_J_PER_K;
    /** 火膛以上的几层；单层的炉子没有。 */
    private KilnTiers upper = new KilnTiers();
    private double burntPieces;
    /** 别处送进来、还没算进账的热。 */
    private double given;
    private double liningWear;
    private Atmosphere atmosphere = Atmosphere.NEUTRAL;

    /** 原样抄一份：试算（{@link FurnaceTrial}）从此刻接着往下推，不动真的那座。 */
    public FurnaceModel copy() {
        FurnaceModel out = new FurnaceModel();
        out.temperature = temperature;
        out.fuelBed.putAll(fuelBed);
        out.burnt.putAll(burnt);
        out.burning = burning;
        out.left = left;
        out.air = air;
        out.lit = lit;
        out.bag = bag.copy();
        out.contents = contents;
        out.offGas = offGas;
        out.flueGas = flueGas;
        out.ware = ware;
        out.body = body;
        out.upper = upper.copy();
        out.burntPieces = burntPieces;
        out.given = given;
        out.liningWear = liningWear;
        out.atmosphere = atmosphere;
        return out;
    }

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

    /** 正在烧的那一件还剩几成。 */
    public double left() {
        return burning == null ? 0 : left;
    }

    /** 正在烧的那一件照没有烟囱的小炉子烧还有几秒；给眼睛看的，准数是 {@link #left}。 */
    public int burnLeft() {
        return burning == null ? 0 : (int) Math.ceil(left * burning.burnSeconds() - 1e-9);
    }

    /** 上一步烧掉了几件（带零头），不分哪种燃料。 */
    public double burntPieces() {
        return burntPieces;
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

    /** 风箱压一个冲程。 */
    public void pump() {
        blow(STROKE_MOL, Double.NaN);
    }

    /** 鼓进来这么多空气，mol；kelvin 是风温，NaN 是没预热过。下一步起送进炉膛。 */
    public void blow(double mol, double kelvin) {
        bag.blow(mol, kelvin);
    }

    /** 攒着的风照平常的压法还送几秒。 */
    public int blastSeconds() {
        return bag.seconds();
    }

    /** 攒着的风，mol。 */
    public double blastMol() {
        return bag.mol();
    }

    /** 上一步供燃烧的风量（1 = 这座炉子没有风门、不鼓风时的自然抽风）。 */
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
        for (int tier = 0; tier < upper.count(); tier++) upper.setKelvin(tier, temperatureK);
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

    /** 装进炉膛：料有多冷，炉温就跟着掉多少。 */
    public boolean charge(Mixture charge, FurnaceParams params) {
        if (!fits(charge, params)) {
            return false;
        }
        double heat = heat() + charge.heatCapacity() * charge.temperatureK() + charge.fusedJoules(charge.temperatureK());
        contents = contents.plusAll(charge);
        temperature = solve(heat, 0);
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

    // ---- heat in and out

    /**
     * 炉里此刻装着什么（坯、工件、炉膛内容物以外的料）；设备每步报一次。比上次多出来的是刚放进来的冷料，
     * 温度是 kelvin：炉子的热分给它，炉温掉一截。拿走的带着热走，炉温不变。
     */
    public void setWare(Mixture now, double kelvin) {
        double heat = heat(), added = Math.max(0, now.heatCapacity() - ware.heatCapacity());
        double fusedBefore = ware.fusedJoules(temperature), fusedNow = now.fusedJoules(temperature);
        ware = now;
        if (added <= 1e-9) return;
        // What was there keeps its heat; what came in brings only what it has at kelvin.
        temperature = solve(heat + Math.max(0, fusedBefore - fusedNow) + added * kelvin, 0);
    }

    // ---- 窑膛的各层：0 是火膛那一层，往上数

    public int tiers() {
        return 1 + upper.count();
    }

    /** 分成这么多层。新砌的窑膛从炉温起；步进时按参数自己分，读档、试算才要先调它。 */
    public void divide(FurnaceParams params) {
        body = params.tierBodyJoulesPerK();
        upper.resize(params.tiers() - 1, temperature, body);
    }

    public double temperature(int tier) {
        return tier <= 0 || upper.count() == 0 ? temperature : upper.kelvin(Math.min(tier, upper.count()) - 1);
    }

    /** 烟气出窑时几度：最上一层有多热就多热。 */
    public double exhaustK() {
        return temperature(upper.count());
    }

    public Mixture ware(int tier) {
        return tier <= 0 ? ware : upper.ware(tier - 1);
    }

    /** 第 tier 层此刻装着什么，同 {@link #setWare(Mixture, double)}。 */
    public void setWare(int tier, Mixture now, double kelvin) {
        if (tier <= 0) {
            setWare(now, kelvin);
            return;
        }
        int t = tier - 1;
        double here = upper.kelvin(t), stored = upper.stored(t), added = Math.max(0, now.heatCapacity() - upper.ware(t).heatCapacity());
        double fusedBefore = upper.ware(t).fusedJoules(here), fusedNow = now.fusedJoules(here);
        upper.setWare(t, now);
        if (added > 1e-9) upper.store(t, stored + Math.max(0, fusedBefore - fusedNow) + added * kelvin);
    }

    public void recallWare(int tier, Mixture now, double kelvin) {
        if (tier <= 0) {
            ware = now;
            return;
        }
        if (upper.count() < tier) upper.resize(tier, kelvin, body);
        upper.setWare(tier - 1, now);
        upper.setKelvin(tier - 1, kelvin);
    }

    /** 第 tier 层交出 joules，最多凉到 floorK；返回交出来的。 */
    public double draw(int tier, double joules, double floorK) {
        if (tier <= 0 || upper.count() == 0) return draw(joules, floorK);
        int t = Math.min(tier, upper.count()) - 1;
        double stored = upper.stored(t), spare = stored - upper.capacity(t) * floorK - upper.ware(t).fusedJoules(floorK);
        double taken = Math.min(joules, spare);
        if (taken <= 0) return 0;
        upper.store(t, stored - taken);
        return taken;
    }

    /** 第 tier 层里的东西自己放出来的热（硫化矿焙烧）。 */
    public void give(int tier, double joules) {
        if (tier <= 0 || upper.count() == 0) temperature = solve(heat() + joules, 0);
        else upper.store(Math.min(tier, upper.count()) - 1, upper.stored(Math.min(tier, upper.count()) - 1) + joules);
    }

    /** 第 tier 层交出 joules 以后会是几度。 */
    public double kelvinAfter(int tier, double joules) {
        if (tier <= 0 || upper.count() == 0) return solve(heat() - joules, 0);
        int t = Math.min(tier, upper.count()) - 1;
        return upper.ware(t).settled(upper.stored(t) - joules, upper.capacity(t));
    }

    /** 读档以后认一遍装着的东西，不当作新放进来的。 */
    public void recallWare(Mixture now) {
        ware = now;
    }

    /** 此刻记着的装料，存盘用。 */
    public Mixture ware() {
        return ware;
    }

    /** 整座炉子连料升高 1 K 要多少焦耳，不含熔化热。 */
    public double capacity() {
        return body + ware.heatCapacity() + contents.heatCapacity();
    }

    private double fused(double kelvin) {
        return contents.fusedJoules(kelvin) + ware.fusedJoules(kelvin);
    }

    /** 炉子和料里存着的热，J，从 0 K 算起。 */
    private double heat() {
        return capacity() * temperature + fused(temperature);
    }

    /** 存着 joules 的热、每热 1 K 还要漏走 conductance 时的温度。 */
    private double solve(double joules, double conductance) {
        return contents.plusAll(ware).settled(joules, capacity() + conductance);
    }

    /** 架在火上的东西取走这么多热；返回取到的。炉子最多凉到 floorK。 */
    public double draw(double joules, double floorK) {
        double stored = heat(), spare = stored - capacity() * floorK - fused(floorK);
        double taken = Math.min(joules, spare);
        if (temperature <= floorK || taken <= 0) return 0;
        temperature = solve(stored - taken, 0);
        return taken;
    }

    /**
     * 从别处进来的热，J：电流在料里、在电阻丝上变成的热，弧光，别的设备送来的余热。下一步算进炉子的账，和燃料放的热没有两样。
     * 电炉的用法（docs/057）：每秒按 {@link #wantedJoules} 向电网要电，给多少瓦就 heat 多少焦，再 step；
     * 参数用 {@code FurnaceParams.builder().grate(0).loss(炉壁每度散几瓦)}，不抽风、不烧东西。
     */
    public void heat(double joules) {
        given += Math.max(0, joules);
    }

    /** 这一秒要多少热，才能把炉子连料顶到 kelvin，炉壁散掉的也补上；已经更热了是 0。调温器照它开关。 */
    public double wantedJoules(FurnaceParams params, double kelvin) {
        divide(params);
        return Math.max(0, capacity() * kelvin + fused(kelvin)
                + (params.lossWattsPerK() + params.draughtMol() * Combustion.AIR_J_PER_K) * (kelvin - params.ambientK()) - heat());
    }

    /** 上一步燃料烧出来的烟气，氮和没用完的氧都在内，温度就是炉温。{@link #offGas} 是炉料自己放的，另算。 */
    public Mixture flueGas() {
        return flueGas;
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
        reline(0);
    }

    /** 补过内衬，还差 wear mol 没补上。 */
    public void reline(double wear) {
        liningWear = wear;
    }

    /** 补上 mol 的料。 */
    public void patch(double mol) {
        liningWear = Math.max(0, liningWear - mol);
    }

    // ---- step

    /**
     * 一步 = 一秒。open：炉盖或炉门开着（决定进入炉料的空气量）。
     */
    public void step(FurnaceParams params, boolean open) {
        divide(params);
        double unforced = params.damper() <= 0 ? 0 : params.draughtMol() / params.damper();
        double draught = params.draughtMol() * (!lit ? 1 : params.draughtKept(burning, temperature)), blast = params.blastAllowed() ? bag.release() : 0;
        air = unforced <= 0 ? 0 : (draught + blast) / unforced;
        burn(params, draught, blast);
        // 4-5 chemistry and phase separation
        react(params, temperature, open, true);
        // 6 lining
        liningWear += Wear.brick(temperature - params.ratingK(), temperature >= params.slagAttackK()
                ? params.slagWearPerMol() * SlagChemistry.attackMol(contents, params.lining()) : 0);
    }

    /** 下一件该烧的接上火；没有能接上的就灭了。 */
    private boolean feed() {
        if (burning != null) return true;
        burning = fuelBed.keySet().stream().filter(fuel -> FurnaceFuel.kindlingK(fuel) <= temperature)
                .max(Comparator.comparingDouble(FurnaceFuel::flameK)).orElse(null);
        if (burning == null) {
            lit = false;
            return false;
        }
        setFuel(burning, fuelCount(burning) - 1);
        left = 1;
        return true;
    }

    /** 火灭以后没人管的这些秒一口气算完，和一秒一秒 {@link #step} 出来的一样。只在凉到什么都不再化、不再变的时候用。 */
    public void cool(FurnaceParams params, long seconds) {
        double air = params.draughtMol() * Combustion.AIR_J_PER_K, conductance = air + params.lossWattsPerK();
        divide(params);
        for (double around = params.ambientK(); upper.count() > 0 && seconds > 0 && Math.abs(temperature - around) + Math.abs(exhaustK() - around) > 0.01; seconds--) {
            temperature = solve(heat() + conductance * around, conductance);
            upper.pass(air, temperature, params.tierLossWattsPerK(), around);
        }
        temperature = params.ambientK() + (temperature - params.ambientK()) * Math.pow(capacity() / (capacity() + conductance), seconds);
    }

    private void finishPiece() {
        burnt.merge(burning, 1, Integer::sum);
        burning = null;
        left = 0;
    }

    /** 第 1～3 步：进来的空气烧掉多少燃料，热往哪里去。 */
    private void burn(FurnaceParams params, double draught, double blast) {
        double ambient = params.ambientK();
        double drawn = draught, blown = blast, joules = given, gas = 0;
        given = 0;
        flueGas = Mixture.empty(temperature);
        burntPieces = 0;
        while (lit && drawn + blown > 1e-9 && feed()) {
            double useful = drawn + blown * burning.blastShare();
            double pieces = Math.min(left, useful / burning.airMol()), share = pieces * burning.airMol() / useful;
            gas += blown * share * (1 - burning.blastShare()) * Combustion.AIR_J_PER_K; // what slips through the gaps only cools
            drawn *= 1 - share;
            blown *= 1 - share;
            left -= pieces;
            burntPieces += pieces;
            joules += pieces * params.burntJoules(burning);
            gas += pieces * burning.gasJoulesPerK();
            flueGas = flueGas.plusAll(Combustion.flueGas(burning.made().scaled(pieces), pieces * burning.airMol(), params.monoxide()));
            if (left <= 1e-9) finishPiece();
        }
        // Air that met no fuel still goes through the kiln and cools it: this is why a dead kiln is shut up to cool slowly.
        gas += (drawn + blown) * Combustion.AIR_J_PER_K;
        // The gas leaves as hot as the kiln; what the air brought in warmer than outside is heat gained.
        joules += Combustion.AIR_J_PER_K * (draught * (params.airK() - ambient) + blast * (bag.kelvin(params.airK()) - ambient));
        double conductance = gas + params.lossWattsPerK();
        temperature = Math.max(0, Math.min(solve(heat() + joules + conductance * ambient, conductance), Math.max(params.maxTargetK(), ambient)));
        flueGas = flueGas.atTemperature(upper.pass(gas, temperature, params.tierLossWattsPerK(), ambient));
    }

    /** 第 4、5 步单独做一次：给定温度下进空气、反应到稳态、排走气体，温度由外面保着。算例和配方查看器用它看"这个温度下一秒会怎样"。 */
    public void react(FurnaceParams params, double temperature, boolean open) {
        react(params, temperature, open, false);
    }

    /** 炉料反应时从炉子里取热、往炉子里放热。 */
    private final class Hearth implements com.trtr.chem.ReactionRegistry.HeatStore {
        @Override
        public double kelvin() {
            return temperature;
        }

        @Override
        public double above(double floorK) {
            return Math.max(0, heat() - capacity() * floorK - fused(floorK));
        }

        @Override
        public void react(Mixture now, double joules) {
            contents = staying(now);
            temperature = solve(heat() - joules, 0);
        }
    }

    /**
     * 气跑了以后留在炉里的。磷是例外：单质不到三百度就沸，可它和铁抓得极紧，溶进铁里一千多度也不走（所以磷矿里有铁，
     * 磷就有一份变成磷铁出不来）。一份磷至少要两份铁才拴得住，Fe2P。
     */
    private static Mixture staying(Mixture hot) {
        Mixture condensed = hot.withoutGases();
        double phosphorus = com.trtr.chem.IronworksChemistry.PHOSPHORUS.phaseAt(hot.temperatureK()) == Substance.Phase.GAS ? hot.amountOf(com.trtr.chem.IronworksChemistry.PHOSPHORUS) : 0;
        return phosphorus <= 0 ? condensed : condensed.plus(com.trtr.chem.IronworksChemistry.PHOSPHORUS, Math.min(phosphorus, hot.amountOf(TRTRSubstances.IRON) / 8));
    }

    private void react(FurnaceParams params, double temperature, boolean open, boolean ownHeat) {
        double oxygen = params.chargeOxygenMol(open);
        atmosphere = oxygen > 0 ? Atmosphere.OXIDIZING
                : lit && params.smothered() || contents.contains(TRTRSubstances.CARBON) || contents.contains(TRTRSubstances.CARBON_MONOXIDE)
                        ? Atmosphere.REDUCING : Atmosphere.NEUTRAL;
        if (params.reactions() != null) {
            Mixture hot = contents.atTemperature(temperature);
            if (oxygen > 0 && !hot.isEmpty()) {
                hot = hot.plus(TRTRSubstances.OXYGEN, oxygen);
            }
            Mixture settled = ownHeat && !hot.isEmpty() ? params.reactions().settle(hot, new Hearth()) : params.reactions().settle(hot);
            double kelvin = ownHeat ? this.temperature : temperature;
            if (params.sealed()) {
                contents = settled;
                offGas = Mixture.empty(kelvin);
            } else {
                Mixture spent = settled.filter(substance -> substance != TRTRSubstances.OXYGEN);
                contents = staying(spent);
                offGas = spent.filter(substance -> substance.phaseAt(kelvin) == Substance.Phase.GAS).minus(contents);
            }
        }
    }

    // ---- persistence (plain values; the block entity maps them to NBT)

    /** 以前的存法：正在烧的那一件还有几秒（{@link #burnLeft}），风箱的风还有几秒（{@link #blastSeconds}）。 */
    public void restore(double temperature, FurnaceFuel burning, int burnLeft, boolean lit, int blastSeconds, double liningWear) {
        restore(temperature, burning, burning == null ? 0 : (double) burnLeft / burning.burnSeconds(), lit,
                blastSeconds * STROKE_MOL / BLAST_PER_PUMP, liningWear);
    }

    /** left：正在烧的那一件还剩几成；blastMol：皮囊里没送完的风。 */
    public void restore(double temperature, FurnaceFuel burning, double left, boolean lit, double blastMol, double liningWear) {
        this.temperature = temperature;
        upper = new KilnTiers(); // a kiln saved before it had tiers is as hot above as below
        this.burning = burning;
        this.left = burning == null ? 0 : Math.max(1e-6, Math.min(1, left));
        this.lit = lit;
        bag.set(blastMol);
        this.liningWear = liningWear;
    }

    public void setBurnt(FurnaceFuel fuel, int count) {
        if (count == 0) burnt.remove(fuel); else burnt.put(fuel, count);
    }

    public Map<FurnaceFuel, Integer> burntCounts() {
        return Collections.unmodifiableMap(burnt);
    }
}
