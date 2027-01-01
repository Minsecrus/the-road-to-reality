package com.trtr.process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToDoubleBiFunction;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;

/**
 * 河水的账（docs/058）：谁取走多少、放回多少，水里有什么、多热。纯 Java；水系由 {@link Network} 给出。
 *
 * <p>按区块大小的格子记。取水和放水记成“谁、在哪一段、每秒多少”，某一段的流量就是天然流量减去它上游和本段的净取水。
 * 倒进河里的东西溶着的随水走：一份倒进去，在 {@link #TRANSIT_SECONDS} 这个时间尺度上从下游各段流过，
 * 各段的浓度 = 上游流来的量 ÷ 当时的流量，从河口流出去的总量正好等于倒进去的。泥渣和重金属大半沉在附近的河底，慢慢才散。
 *
 * <p>全部按经过的时间惰性结算，不看区块加载没加载：下游没有人的时候账照记，人来了读到的就是这一刻该有的。
 */
public final class WaterLedger {
    /** 没有下游，或者下游还没勘察到。 */
    public static final long NOWHERE = Long.MIN_VALUE;

    /** 水系：每一格往哪流，眼下天然有多少水。 */
    public interface Network {
        long next(long cell);

        Drainage.Ground ground(long cell);

        /** 没有人取水时这一格眼下的流量，mB/秒。 */
        double naturalMb(long cell);
    }

    /** 一份脏水从河里流过去要的时间尺度，秒。河水每秒走好几格，一条河几分钟就换一遍。 */
    public static final double TRANSIT_SECONDS = 60;
    /** 流水里的泥渣有这么多一直浮着，其余沉下去。 */
    private static final double AFLOAT = 0.2;
    /**
     * 溶着的重金属粘在泥上、结成氢氧化物和碳酸盐，很快就有这么多沉到排污口一带的河底，别的才随水走。铅、汞粘得多，镉、锌少，
     * 取偏少的（美国环保局 2005 年汇总的分配系数，在每升几十毫克泥的河水里颗粒态占四到九成；这里只算当场沉下的）。
     */
    private static final double SORBED = 0.3;
    /** 沉在本段和下游两段的份额；倒在陆地上的也这样一路渗下去。 */
    private static final double[] SHARES = {0.60, 0.25, 0.15};
    /** 每桶里少于这么多的溶质不随水取走，留在原处：清水里的痕量不该让一桶水算不得清水。 */
    private static final double TRACE_MOL_PER_BUCKET = 2e-4;
    /** 用水的设备这么多刻没有再报，就是停了或者卸载了。 */
    private static final int USE_EXPIRES = 50;
    private static final double TICKS_PER_SECOND = 20;
    /** 海和港湾的水换得很快：当作一条很大的河。 */
    private static final double SEA_MB = WaterScale.mbPerSecond(3000);
    /** 污染程度按这么大一片水里的总量衡量：一格 16×16、三格深的水。和从前按区块记的阈值是同一把尺。 */
    public static final double REFERENCE_MB = Drainage.CELL * Drainage.CELL * 3 * WaterScale.BLOCK_MB;

    /** 一格里的东西。standing 是留在这里的（死水里溶着的、沉在底下的），passing 是正随河水流走的。 */
    public static final class Cell {
        public Mixture dissolved = Mixture.empty(Heat.AMBIENT_K);
        public Mixture solids = Mixture.empty(Heat.AMBIENT_K);
        public double nutrients;
        /** 比天然水温多出来的热，J。 */
        public double heat;
        /** 死水的平均水深，格：越深凉得越慢。 */
        public double depth = 1;
        /** 有泉的池子每秒换掉几成水：流走的带着溶质和热一起走。 */
        public double renewal;

        public Mixture passing = Mixture.empty(Heat.AMBIENT_K);
        public Mixture silt = Mixture.empty(Heat.AMBIENT_K);
        public double passingNutrients;
        public double passingHeat;
        /** 在这一段随水取走的：下面各段流过的要少这么多，和 passing 一样慢慢流完。 */
        public Mixture drawn = Mixture.empty(Heat.AMBIENT_K);
        public Mixture drawnSilt = Mixture.empty(Heat.AMBIENT_K);
        public double drawnHeat;
        public long stamp;

        private void settle(long now) {
            if (now <= stamp) {
                stamp = now;
                return;
            }
            double seconds = (now - stamp) / TICKS_PER_SECOND;
            double days = (now - stamp) / (double) PollutionRules.TICKS_PER_DAY;
            stamp = now;
            dissolved = decay(dissolved, days);
            solids = decay(solids, days);
            nutrients = PollutionRules.decay(nutrients, PollutionRules.NUTRIENT_HALF_LIFE_DAYS, days);
            heat *= Math.exp(-seconds * WaterScale.SURFACE_W_PER_M2_K / (WaterScale.HEAT_J_PER_MB_K * WaterScale.BLOCK_MB * Math.max(0.25, depth)));
            if (renewal > 0) {
                dissolved = dissolved.scaled(Math.exp(-seconds * renewal));
                heat *= Math.exp(-seconds * renewal);
            }
            double left = Math.exp(-seconds / TRANSIT_SECONDS);
            if (left < 1e-9) left = 0;
            passing = passing.scaled(left);
            silt = silt.scaled(left);
            passingNutrients *= left;
            passingHeat *= left;
            drawn = drawn.scaled(left);
            drawnSilt = drawnSilt.scaled(left);
            drawnHeat *= left;
        }

        /** 酸碱、有机物几天就散了；重金属不会分解，只慢慢被新泥埋掉、被水带走，和汞一样。 */
        private static Mixture decay(Mixture mixture, double days) {
            if (mixture.isEmpty()) return mixture;
            Mixture quick = mixture.filter(substance -> !heavy(substance));
            Mixture slow = mixture.filter(WaterLedger::heavy);
            return quick.scaled(Math.pow(0.5, days / PollutionRules.WATER_HALF_LIFE_DAYS))
                    .plusAll(slow.scaled(Math.pow(0.5, days / PollutionRules.MERCURY_HALF_LIFE_DAYS)));
        }

        private boolean flowing() {
            return !passing.isEmpty() || !silt.isEmpty() || passingNutrients > 1e-6 || Math.abs(passingHeat) > 1
                    || !drawn.isEmpty() || !drawnSilt.isEmpty() || Math.abs(drawnHeat) > 1;
        }

        public boolean blank() {
            return !flowing() && dissolved.totalMoles() < 1e-6 && solids.totalMoles() < 1e-6 && nutrients < 1e-4 && Math.abs(heat) < 1;
        }
    }

    /** 某个设备在 cell 每秒取走 rate mB（负数是放回来）。 */
    public record Use(long cell, double rate, long at, int lasts) {
        public Use(long cell, double rate, long at) {
            this(cell, rate, at, USE_EXPIRES);
        }
    }

    /** 一处水里有什么，折成 {@link #REFERENCE_MB} 那么大一片水里的量；warmerK 是比天然水温高几度。 */
    public record Reading(Mixture dissolved, Mixture solids, double nutrients, double warmerK) {}

    private final Network network;
    private final Map<Long, Cell> cells = new HashMap<>();
    private final Map<Long, Use> uses = new HashMap<>();
    /** 各段被上游和本段取走的净水量之和。 */
    private final Map<Long, Double> taken = new HashMap<>();
    /** 各段在本段被取走的（不算放回的）。 */
    private final Map<Long, Double> intakes = new HashMap<>();
    private final Map<Long, Set<Long>> paths = new HashMap<>();
    /** 眼下有东西随水流走的格子。 */
    private final Set<Long> loaded = new LinkedHashSet<>();
    private long sweptAt = Long.MIN_VALUE;

    public WaterLedger(Network network) {
        this.network = network;
    }

    public static boolean mercury(Substance substance) {
        return substance.formula().atoms().containsKey(Element.HG);
    }

    /** 含重金属的物质。 */
    public static boolean heavy(Substance substance) {
        return HEAVY.computeIfAbsent(substance, each -> each.formula().atoms().keySet().stream().anyMatch(element -> PollutionRules.HEAVY_METALS.contains(element.name())));
    }

    private static final Map<Substance, Boolean> HEAVY = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 排进河里的水先贴着自己这边的岸走，走出一段才匀到对岸：下游第 distance 格时匀开了河面的几成。
     * 河宽随流量的平方根长（Leopold、Maddock），横向匀开的宽度随路程的平方根长（Fischer 1979），所以小溪当场就匀，大河要走几里。
     */
    public static double mixed(int distance, double flowMb) {
        return Math.min(1, 0.5 * Math.sqrt((distance + 1) / Math.max(0.01, WaterScale.cubicMetresPerSecond(flowMb))));
    }

    /** from 倒进来的东西到了下游的 to，那里的岸边比匀开了浓几倍。 */
    private double crowded(long from, long to) {
        double flow = network.naturalMb(to);
        int distance = 0;
        for (long reach : path(from)) {
            double mixed = mixed(distance++, flow);
            if (reach == to) return 1 / mixed;
            if (mixed >= 1) return 1;
        }
        return 1;
    }

    // ---- 水系

    /** 从 cell（含）一路到海（或已勘察的尽头）。 */
    public Set<Long> path(long cell) {
        Set<Long> known = paths.get(cell);
        if (known != null) return known;
        Set<Long> path = new LinkedHashSet<>();
        long at = cell;
        // 两块勘察图的接缝处万一对不上，走回头路就停：那里当作尽头。
        while (at != NOWHERE && path.add(at)) at = network.next(at);
        paths.put(cell, path);
        return path;
    }

    /** from 的水会不会流过 to（同一格也算）。 */
    public boolean upstream(long from, long to) {
        return from == to || path(from).contains(to);
    }

    /** 又勘察好了一块：各条路可以接着往下走了，重新加总。 */
    public void networkGrew() {
        paths.clear();
        taken.clear();
        intakes.clear();
        for (Use use : uses.values()) spread(use.cell(), 0, use.rate());
    }

    private boolean running(long cell) {
        return network.ground(cell) != Drainage.Ground.LAND;
    }

    // ---- 水量

    /** 一处的取水从 before 变成 after（负数是放水），下面各段跟着改。 */
    private void spread(long cell, double before, double after) {
        if (before == after) return;
        for (long reach : path(cell)) taken.merge(reach, after - before, Double::sum);
        intakes.merge(cell, Math.max(0, after) - Math.max(0, before), Double::sum);
    }

    private void expire(long now) {
        if (now >= sweptAt && now < sweptAt + 20) return;
        sweptAt = now;
        for (Iterator<Use> iterator = uses.values().iterator(); iterator.hasNext();) {
            Use use = iterator.next();
            if (now > use.at() + use.lasts() || now < use.at()) {
                spread(use.cell(), use.rate(), 0);
                iterator.remove();
            }
        }
        if (uses.isEmpty()) { // no rounding left behind
            taken.clear();
            intakes.clear();
        }
    }

    /** 记下 who 此刻在 cell 每秒取走 rate mB（负数是放回）；同一个 who 再报就是改数，不是再加一份。 */
    public void use(long who, long cell, double rate, long now) {
        use(who, cell, rate, USE_EXPIRES, now);
    }

    /** 同上，不再报也算到 lasts 刻以后：一天结一次账的（浇地）用它。 */
    public void use(long who, long cell, double rate, int lasts, long now) {
        expire(now);
        Use before = rate == 0 ? uses.remove(who) : uses.put(who, new Use(cell, rate, now, lasts));
        if (before != null && before.cell() == cell) {
            spread(cell, before.rate(), rate);
        } else {
            if (before != null) spread(before.cell(), before.rate(), 0);
            spread(cell, 0, rate);
        }
    }

    /** cell 这一段此刻的流量，mB/秒。who 自己正用着的那一份算还在（它要知道的是自己能用多少）；不认人就传 {@link #NOWHERE}。 */
    public double flow(long cell, long who, long now) {
        expire(now);
        if (network.ground(cell) == Drainage.Ground.SEA) return SEA_MB;
        double flow = network.naturalMb(cell) - taken.getOrDefault(cell, 0.0);
        Use mine = who == NOWHERE ? null : uses.get(who);
        if (mine != null && mine.rate() > 0 && upstream(mine.cell(), cell)) flow += mine.rate();
        return Math.max(0, flow);
    }

    // ---- 水里的东西

    private Cell cell(long key, long now) {
        Cell cell = cells.computeIfAbsent(key, unused -> {
            Cell fresh = new Cell();
            fresh.stamp = now;
            return fresh;
        });
        cell.settle(now);
        return cell;
    }

    /**
     * 一份东西到了 cell：水里溶着的、悬着的、肥分和多出来的热（J）。still：倒进一潭死水里，全留在那里。
     * 否则倒进河里的随水走，倒在地上的一部分留在当地，其余往低处渗，碰到河就随河走。
     */
    public void put(long cell, Solution liquid, double nutrients, double heat, boolean still, long now) {
        if (still) {
            Cell here = cell(cell, now);
            here.dissolved = here.dissolved.plusAll(liquid.solutes());
            here.solids = here.solids.plusAll(liquid.suspended());
            here.nutrients += nutrients;
            here.heat += heat;
            return;
        }
        List<Long> reaches = path(cell).stream().limit(SHARES.length).toList();
        Mixture metal = liquid.solutes().filter(WaterLedger::heavy);
        double left = 1;
        boolean afloat = false;
        for (int i = 0; i < reaches.size(); i++) {
            long reach = reaches.get(i);
            double share = i == reaches.size() - 1 ? left : SHARES[i];
            Cell here = cell(reach, now);
            if (running(reach) && !afloat) {
                // The dissolved part is the river's from here on; the mud settles on the way, and some of the metal with it.
                afloat = true;
                here.passing = here.passing.plusAll(liquid.solutes().filter(substance -> !heavy(substance)).scaled(left)).plusAll(metal.scaled((1 - SORBED) * left));
                here.silt = here.silt.plusAll(liquid.suspended().scaled(left * AFLOAT));
                here.passingNutrients += nutrients * left * AFLOAT;
                here.passingHeat += heat * left;
                loaded.add(reach);
            }
            here.solids = here.solids.plusAll(liquid.suspended().scaled(share * (afloat ? 1 - AFLOAT : 1)));
            if (afloat) here.solids = here.solids.plusAll(metal.scaled(SORBED * share));
            here.nutrients += nutrients * share * (afloat ? 1 - AFLOAT : 1);
            if (!afloat) {
                here.dissolved = here.dissolved.plusAll(liquid.solutes().scaled(share));
                here.heat += heat * share;
            }
            left -= share;
        }
    }

    /** 每 {@link #TRANSIT_SECONDS} 秒有多少东西从 cell 流过：上游和本段倒进来的，减去上游取走的。 */
    private static final class Stream {
        Mixture dissolved = Mixture.empty(Heat.AMBIENT_K);
        Mixture silt = Mixture.empty(Heat.AMBIENT_K);
        double nutrients;
        double heat;
    }

    /** own：本段自己刚取走的也减掉（治理的池子用：几只池子治的是同一股水）。取水的不减，同一段里谁舀都是一样的水。
     * ashore：近岸的水最多比匀开了浓几倍，1 是只问一共流过多少。 */
    private Stream stream(long cell, boolean own, double ashore, long now) {
        Stream stream = new Stream();
        List<Cell> intakes = new ArrayList<>();
        for (Iterator<Long> iterator = loaded.iterator(); iterator.hasNext();) {
            long from = iterator.next();
            Cell source = cells.get(from);
            if (source != null) source.settle(now);
            if (source == null || !source.flowing()) {
                iterator.remove();
            } else if (upstream(from, cell)) {
                double near = ashore <= 1 ? 1 : Math.min(ashore, crowded(from, cell));
                stream.dissolved = stream.dissolved.plusAll(near == 1 ? source.passing : source.passing.scaled(near));
                stream.silt = stream.silt.plusAll(near == 1 ? source.silt : source.silt.scaled(near));
                stream.nutrients += near * source.passingNutrients;
                stream.heat += near * source.passingHeat;
                if (own || from != cell) intakes.add(source);
            }
        }
        for (Cell intake : intakes) {
            stream.dissolved = less(stream.dissolved, intake.drawn);
            stream.silt = less(stream.silt, intake.drawnSilt);
            stream.heat -= intake.drawnHeat;
        }
        return stream;
    }

    private static Mixture less(Mixture from, Mixture what) {
        for (Map.Entry<Substance, Double> entry : what.asMap().entrySet()) from = from.plus(entry.getKey(), -entry.getValue());
        return from;
    }

    /** cell 的水里有什么。 */
    public Reading read(long cell, long now) {
        Cell here = cells.get(cell);
        Mixture dissolved = Mixture.empty(Heat.AMBIENT_K);
        Mixture solids = dissolved;
        double nutrients = 0;
        double warmer = 0;
        if (here != null) {
            here.settle(now);
            dissolved = here.dissolved;
            solids = here.solids;
            nutrients = here.nutrients;
            warmer = WaterScale.warming(here.heat, REFERENCE_MB);
        }
        if (!loaded.isEmpty() && running(cell)) {
            double flow = carrying(cell, now);
            double parts = REFERENCE_MB / flow / TRANSIT_SECONDS;
            Stream stream = stream(cell, false, Double.MAX_VALUE, now);
            dissolved = dissolved.plusAll(stream.dissolved.scaled(parts));
            solids = solids.plusAll(stream.silt.scaled(parts));
            nutrients += stream.nutrients * parts;
            warmer = WaterScale.warming(stream.heat / TRANSIT_SECONDS, flow);
        }
        return new Reading(dissolved, solids, nutrients, warmer);
    }

    /** 流到这一段的水，还没算本段取走的：里面溶着的按它稀释。河被抽得再干，河床里总还渗着一点水。 */
    private double carrying(long cell, long now) {
        return Math.max(flow(cell, NOWHERE, now) + intakes.getOrDefault(cell, 0.0), 0.02 * Math.max(1, network.naturalMb(cell)));
    }

    /** 从河里取 milliBuckets：带着此刻流过这一段的成分和温度，取走的从账上扣掉（take 为假时只看不取）。naturalK 是天然水温。 */
    public Solution drawRunning(long cell, double milliBuckets, double naturalK, boolean take, long now) {
        if (loaded.isEmpty()) return Solution.water(milliBuckets).atTemperature(naturalK);
        double part = Math.min(1, milliBuckets / carrying(cell, now)) / TRANSIT_SECONDS;
        Stream stream = stream(cell, false, carrying(cell, now) / milliBuckets, now);
        double trace = TRACE_MOL_PER_BUCKET * milliBuckets / WaterScale.BLOCK_MB;
        Mixture dissolved = stream.dissolved.scaled(part);
        Mixture silt = stream.silt.scaled(part);
        dissolved = dissolved.filter(new Above(dissolved, trace));
        silt = silt.filter(new Above(silt, trace));
        double heat = stream.heat * part;
        if (take && !(dissolved.isEmpty() && silt.isEmpty() && Math.abs(heat) < 1)) {
            Cell here = cell(cell, now);
            here.drawn = here.drawn.plusAll(dissolved);
            here.drawnSilt = here.drawnSilt.plusAll(silt);
            here.drawnHeat += heat;
            loaded.add(cell);
        }
        return Solution.of(milliBuckets, dissolved, silt, Heat.AMBIENT_K).atTemperature(naturalK + WaterScale.warming(heat, milliBuckets));
    }

    /** 从一潭容积 volumeMb 的死水里取 milliBuckets。底下的沉渣不动。 */
    public Solution drawStill(long cell, double milliBuckets, double volumeMb, double depth, double naturalK, boolean take, long now) {
        Cell here = cells.get(cell);
        if (here == null) return Solution.water(milliBuckets).atTemperature(naturalK);
        here.settle(now);
        here.depth = depth;
        double part = Math.min(1, milliBuckets / Math.max(milliBuckets, volumeMb));
        Mixture dissolved = here.dissolved.scaled(part);
        Predicate<Substance> enough = new Above(dissolved, TRACE_MOL_PER_BUCKET * milliBuckets / WaterScale.BLOCK_MB);
        double heat = here.heat * part;
        if (take) {
            here.dissolved = without(here.dissolved, enough, part);
            here.heat -= heat;
        }
        return Solution.of(milliBuckets, dissolved.filter(enough), Heat.AMBIENT_K).atTemperature(naturalK + WaterScale.warming(heat, milliBuckets));
    }

    /** 这潭水有多深、有泉的话每秒换掉几成。没有记过东西的格子不用管。 */
    public void renew(long cell, double renewal, double depth, long now) {
        Cell here = cells.get(cell);
        if (here == null) return;
        here.settle(now);
        here.renewal = renewal;
        here.depth = depth;
    }

    /** 这潭死水比天然水温高几度。 */
    public double stillWarmer(long cell, double volumeMb, long now) {
        Cell here = cells.get(cell);
        if (here == null) return 0;
        here.settle(now);
        return WaterScale.warming(here.heat, volumeMb);
    }

    private record Above(Mixture mixture, double least) implements Predicate<Substance> {
        @Override
        public boolean test(Substance substance) {
            return mixture.amountOf(substance) >= least;
        }
    }

    private static Mixture without(Mixture from, Predicate<Substance> which, double part) {
        return from.filter(which.negate()).plusAll(from.filter(which).scaled(1 - part));
    }

    /**
     * 治理：从 cell 的水里去掉 which 那几种物质，总共最多 amount（按 units 折算，溶着的和悬着的分开给）。
     * 先收留在当地的，再收这一秒流过去的。返回真正去掉的。
     */
    public double remove(long cell, Predicate<Substance> which, ToDoubleBiFunction<Mixture, Mixture> units, double amount, long now) {
        double removed = 0;
        Cell here = cells.get(cell);
        if (here != null && amount > 0) {
            here.settle(now);
            double have = units.applyAsDouble(here.dissolved.filter(which), here.solids.filter(which));
            if (have > 0) {
                double part = Math.min(1, amount / have);
                here.dissolved = without(here.dissolved, which, part);
                here.solids = without(here.solids, which, part);
                removed = have * part;
            }
        }
        if (removed < amount - 1e-12 && !loaded.isEmpty() && running(cell)) {
            Stream stream = stream(cell, true, 1, now);
            Mixture dissolved = stream.dissolved.filter(which).scaled(1 / TRANSIT_SECONDS);
            Mixture silt = stream.silt.filter(which).scaled(1 / TRANSIT_SECONDS);
            double passing = units.applyAsDouble(dissolved, silt);
            if (passing > 0) {
                double part = Math.min(1, (amount - removed) / passing);
                Cell kept = cell(cell, now);
                kept.drawn = kept.drawn.plusAll(dissolved.scaled(part));
                kept.drawnSilt = kept.drawnSilt.plusAll(silt.scaled(part));
                loaded.add(cell);
                removed += passing * part;
            }
        }
        return removed;
    }

    /** 一格里的东西全挪到另一格（两潭水连通了，或者记账的地方换了）。 */
    public void move(long from, long to, long now) {
        Cell old = cells.remove(from);
        if (old == null || from == to) return;
        old.settle(now);
        Cell here = cell(to, now);
        here.dissolved = here.dissolved.plusAll(old.dissolved);
        here.solids = here.solids.plusAll(old.solids);
        here.nutrients += old.nutrients;
        here.heat += old.heat;
        here.depth = old.depth;
    }

    public boolean empty(long cell, long now) {
        Cell here = cells.get(cell);
        if (here != null) here.settle(now);
        return here == null || here.blank();
    }

    /** 忘掉一格里的东西（命令和测试用）。 */
    public void clear(long cell) {
        cells.remove(cell);
        loaded.remove(cell);
    }

    /** 让一格多过 ticks 刻（命令和测试用）。 */
    public void age(long cell, long ticks, long now) {
        Cell here = cells.get(cell);
        if (here == null) return;
        here.settle(now);
        here.stamp -= ticks;
        here.settle(now);
    }

    // ---- 存盘

    /** 扔掉已经空了的格子。 */
    public void tidy(long now) {
        cells.values().removeIf(cell -> {
            cell.settle(now);
            return cell.blank();
        });
    }

    public Map<Long, Cell> cells() {
        return cells;
    }

    public Map<Long, Use> uses() {
        return uses;
    }

    public void restore(long key, Cell cell) {
        cells.put(key, cell);
        if (cell.flowing()) loaded.add(key);
    }

    public void restore(long who, Use use) {
        uses.put(who, use);
        spread(use.cell(), 0, use.rate());
    }
}
