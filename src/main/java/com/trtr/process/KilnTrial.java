package com.trtr.process;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.DoublePredicate;

/**
 * 陶窑的试算（docs/054 第 17 条）：照现在的装料、余温、烟囱、风门和燃料，把这一窑一秒一秒推到火灭窑凉。
 * 炉温走 {@link FurnaceModel#step}，坯料走 {@link #soak}，和方块实体每秒做的是同一件事，这里没有另外的公式。
 * W 是窑里一格东西，游戏里是一叠物品，测试里随便什么都行。
 */
public final class KilnTrial<W> {
    /** 找"多热才烧得成"时看到这么热为止：砌筑的大窑也就烧到这里。 */
    public static final double HOTTEST_K = 1750;
    private static final double COLDEST_K = 300, SCAN_STEP_K = 25;
    /** 在同一个温度下还一轮一轮变下去的，没有"烧到头"（渗碳箱）。 */
    private static final int ROUNDS = 8;

    /** 窑里的东西怎么变。实烧和试算问的是同一份。 */
    public interface Wares<W> {
        /** 在这个窑温下保温够了会变成什么；不变返回 null。smothered 是风门关死、闷着烧。 */
        W fired(W ware, double temperatureK, boolean smothered);

        int soakSeconds(W ware);

        /** 烧到头了，可以取走。 */
        boolean finished(W ware, boolean smothered);

        boolean same(W a, W b);
    }

    /** 一秒的保温：够热的那几格各记一秒，记满就变。实烧和试算都走这里。空格给 null 或者规则不认的东西。 */
    public static <W> boolean soak(List<W> load, int[] soaked, double temperatureK, boolean smothered, Wares<W> wares, BiConsumer<W, W> changed) {
        boolean any = false;
        for (int slot = 0; slot < load.size(); slot++) {
            W ware = load.get(slot);
            W result = ware == null ? null : wares.fired(ware, temperatureK, smothered);
            if (result == null) {
                soaked[slot] = 0;
            } else if (++soaked[slot] >= wares.soakSeconds(ware)) {
                changed.accept(ware, result);
                load.set(slot, result);
                soaked[slot] = 0;
                any = true;
            }
        }
        return any;
    }

    /** 炉膛此刻的样子：接着往下推要知道的全部。 */
    public record Fire(double temperatureK, Map<FurnaceFuel, Integer> bed, FurnaceFuel burning, int burnLeft, double burnShare, boolean lit) {
        public static Fire of(FurnaceModel furnace) {
            return new Fire(furnace.temperature(), Map.copyOf(furnace.fuelBed()), furnace.burning(), furnace.burnLeft(), furnace.burnShare(), furnace.isLit());
        }

        public int fuelCount() {
            return bed.values().stream().mapToInt(Integer::intValue).sum();
        }

        /** 还有东西可烧：点得着，或者正烧着。 */
        public boolean fuelled() {
            return burning != null || fuelCount() > 0;
        }

        Fire with(FurnaceFuel fuel, int extra) {
            if (extra == 0) return this;
            Map<FurnaceFuel, Integer> more = new LinkedHashMap<>(bed);
            more.merge(fuel, extra, Integer::sum);
            return new Fire(temperatureK, more, burning, burnLeft, burnShare, lit);
        }

        FurnaceModel model() {
            FurnaceModel furnace = new FurnaceModel();
            furnace.restore(temperatureK, burning, burnLeft, lit, 0, 0);
            furnace.setBurnShare(burnShare);
            bed.forEach(furnace::setFuel);
            return furnace;
        }
    }

    /**
     * 一格东西要的火候。
     *
     * @param needK   最低烧到多热才到得了头，取整到 1 K
     * @param airless 这一步要空气，而风门关死的窑里没有
     * @param endless 没有"烧成"，一直热着就一直变
     */
    public record Goal(double needK, boolean airless, boolean endless) {}

    /** 推到底的结果：烧成没有、最热到多少、多少秒后烧成、多少秒后窑凉到 coolK 以下。 */
    public record Outcome(boolean fired, double peakK, int firedAfter, int coolAfter) {}

    public enum State {
        /** 窑里没有要烧的。 */
        IDLE,
        /** 现有的燃料够了。 */
        READY,
        /** 同样的燃料再加几份就够。 */
        SHORT,
        /** 这种燃料加满也到不了。 */
        TOO_COOL,
        /** 热是够热，可是过了头：有的矿只在一段窑温里焙得动，有的焙好了再热就跑掉。 */
        TOO_HOT,
        /** 陶窑怎么改都到不了，要用砌筑的大窑。 */
        BEYOND
    }

    /**
     * @param goals   和装料一格一格对着，没有要烧的是 null
     * @param fuel    按哪种燃料算的
     * @param missing 还缺几份（只在 SHORT 时不是 0）
     * @param outcome 加够以后这一窑的结果；到不了时是加满的结果
     * @param coolNow 照现在这样放着（不另外点火）多少秒后凉到 coolK 以下
     */
    public record Plan(List<Goal> goals, State state, FurnaceFuel fuel, int missing, Outcome outcome, int coolNow) {
        /** 标尺上要标的火色，由低到高。 */
        public double[] needs() {
            return goals.stream().filter(goal -> goal != null).mapToDouble(Goal::needK).sorted().distinct().toArray();
        }

        public boolean airless() {
            return goals.stream().anyMatch(goal -> goal != null && goal.airless());
        }

        public boolean endless() {
            return goals.stream().anyMatch(goal -> goal != null && goal.endless());
        }
    }

    /** 这座窑现在的参数，和改到最好（烟囱砌满、风门全开）的参数。 */
    public record Kiln(FurnaceParams now, FurnaceParams best, FurnaceFuel hottest) {}

    private final Wares<W> rules;
    private final double coolK;
    private final Wares<W> wares = new Wares<>() {
        @Override
        public W fired(W ware, double temperatureK, boolean smothered) {
            return KilnTrial.this.fired(ware, temperatureK, smothered);
        }

        @Override
        public int soakSeconds(W ware) {
            return rules.soakSeconds(ware);
        }

        @Override
        public boolean finished(W ware, boolean smothered) {
            return KilnTrial.this.known(ware).finished(smothered);
        }

        @Override
        public boolean same(W a, W b) {
            return rules.same(a, b);
        }
    };

    /** @param coolK 窑凉到多少以下算可以放心取（细泥砖不怕急冷） */
    public KilnTrial(Wares<W> rules, double coolK) {
        this.rules = rules;
        this.coolK = coolK;
    }

    /**
     * 点火前算一遍；已经点着的从这一刻接着算。
     *
     * @param wares  每格的东西，空格是 null
     * @param soaked 每格已经保温的秒数
     * @param fuel   缺燃料时按哪种补
     */
    public Plan plan(Fire fire, Kiln kiln, List<W> wares, int[] soaked, FurnaceFuel fuel) {
        if (known.size() > 256) {
            known.clear();
            byIdentity.clear();
        }
        List<W> load = new ArrayList<>(); // one object for each kind, so that the same thing is looked up once
        for (W ware : wares) load.add(ware == null ? null : known(ware).ware);
        boolean smothered = kiln.now.smothered();
        List<Goal> goals = new ArrayList<>();
        for (W ware : load) goals.add(ware == null ? null : goal(ware, smothered));
        Outcome asIs = run(fire, kiln.now, load, soaked, goals, false);
        Outcome base = run(fire, kiln.now, load, soaked, goals, true);
        if (goals.stream().allMatch(goal -> goal == null)) return new Plan(goals, State.IDLE, fuel, 0, base, asIs.coolAfter);
        if (base.fired) return new Plan(goals, State.READY, fuel, 0, base, asIs.coolAfter);
        int room = kiln.now.fuelCapacity() - fire.fuelCount();
        Outcome full = room <= 0 ? base : run(fire.with(fuel, room), kiln.now, load, soaked, goals, true);
        if (!full.fired) {
            double hottest = goals.stream().filter(goal -> goal != null).mapToDouble(Goal::needK).max().orElse(0);
            if (full.peakK >= hottest && goals.stream().noneMatch(goal -> goal != null && goal.airless)) {
                for (int few = 1; few < room; few++) { // a small fire may do what a full hearth overshoots
                    Outcome tried = run(fire.with(fuel, few), kiln.now, load, soaked, goals, true);
                    if (tried.fired) return new Plan(goals, State.SHORT, fuel, few, tried, asIs.coolAfter);
                }
                return new Plan(goals, State.TOO_HOT, fuel, 0, full, asIs.coolAfter);
            }
            Fire best = new Fire(fire.temperatureK, Map.of(kiln.hottest, kiln.best.fuelCapacity()), null, 0, 0, false);
            State state = run(best, kiln.best, load, soaked, goals, true).peakK < hottest ? State.BEYOND : State.TOO_COOL;
            return new Plan(goals, state, fuel, 0, full, asIs.coolAfter);
        }
        int few = 0, enough = room;
        Outcome outcome = full;
        while (enough - few > 1) { // as long as a full hearth is not too much, neither is anything less
            int middle = (few + enough) / 2;
            Outcome tried = run(fire.with(fuel, middle), kiln.now, load, soaked, goals, true);
            if (tried.fired) {
                enough = middle;
                outcome = tried;
            } else {
                few = middle;
            }
        }
        return new Plan(goals, State.SHORT, fuel, enough, outcome, asIs.coolAfter);
    }

    /** 从这一刻一直推到火灭窑凉。light：先点上火。 */
    private Outcome run(Fire fire, FurnaceParams params, List<W> start, int[] soaked, List<Goal> goals, boolean light) {
        FurnaceModel furnace = fire.model();
        if (light) furnace.ignite();
        List<W> load = new ArrayList<>(start);
        int[] soak = soaked.clone();
        double peak = furnace.temperature(), surroundings = params.targetK(null, false);
        int second = 0, hotUntil = furnace.temperature() > coolK ? 1 : 0, firedAfter = settled(start, load, goals, params) ? 0 : -1;
        while (furnace.isLit() || furnace.temperature() > surroundings + 1 && (furnace.temperature() > coolK || firedAfter < 0)) {
            furnace.step(params, true);
            second++;
            peak = Math.max(peak, furnace.temperature());
            if (furnace.temperature() > coolK) hotUntil = second + 1;
            boolean changed = soak(load, soak, furnace.temperature(), furnace.isLit() && params.smothered(), wares, (before, after) -> {});
            if (changed && firedAfter < 0 && settled(start, load, goals, params)) firedAfter = second;
        }
        boolean fired = firedAfter >= 0;
        for (int slot = 0; slot < load.size(); slot++) {
            Goal goal = goals.get(slot); // fired, and then over-fired: it is no longer what it was to be
            if (goal != null && !goal.endless && load.get(slot) != held(start.get(slot), goal.needK, params.smothered() && !goal.airless)) fired = false;
        }
        return new Outcome(fired, peak, Math.max(0, firedAfter), hotUntil);
    }

    private boolean settled(List<W> start, List<W> load, List<Goal> goals, FurnaceParams params) {
        for (int slot = 0; slot < load.size(); slot++) {
            Goal goal = goals.get(slot);
            if (goal == null) continue;
            W ware = load.get(slot);
            if (goal.endless ? ware == start.get(slot) : !wares.finished(ware, params.smothered() && !goal.airless)) return false;
        }
        return true;
    }

    // ---- 一件东西多热才烧得到头

    /** 这一格要的火候；已经到头的、怎么烧都不变的返回 null。 */
    public Goal goal(W ware, boolean smothered) {
        if (wares.finished(ware, smothered)) return null;
        boolean airless = false;
        double need = lowest(kelvin -> settles(ware, kelvin, smothered));
        if (Double.isNaN(need) && smothered) {
            need = lowest(kelvin -> settles(ware, kelvin, false));
            airless = true;
        }
        return Double.isNaN(need) ? null : new Goal(need, airless, endless(ware, need, smothered && !airless));
    }

    /** 一直守在这个温度，最后是什么。 */
    private W held(W ware, double kelvin, boolean smothered) {
        W now = ware;
        for (int round = 0; round < ROUNDS; round++) {
            W next = fired(now, kelvin, smothered);
            if (next == null) break;
            now = next;
        }
        return now;
    }

    private boolean settles(W ware, double kelvin, boolean smothered) {
        W now = ware;
        for (int round = 0; round < ROUNDS; round++) {
            W next = fired(now, kelvin, smothered);
            if (next == null) return round > 0 && wares.finished(now, smothered);
            now = next;
        }
        return true;
    }

    private boolean endless(W ware, double kelvin, boolean smothered) {
        W now = ware;
        for (int round = 0; round < ROUNDS; round++) {
            now = fired(now, kelvin, smothered);
            if (now == null) return false;
        }
        return true;
    }

    /** holds 第一次成立的温度，取整到 1 K；到 {@link #HOTTEST_K} 都不成立是 NaN。 */
    private static double lowest(DoublePredicate holds) {
        for (double high = COLDEST_K; high <= HOTTEST_K; high += SCAN_STEP_K) {
            if (!holds.test(high)) continue;
            double low = Math.max(0, high - SCAN_STEP_K);
            while (high - low > 1) {
                double middle = Math.floor((low + high) / 2);
                if (holds.test(middle)) high = middle; else low = middle;
            }
            return high;
        }
        return Double.NaN;
    }

    // ---- 记住问过的温度：规则要解一遍化学，而一次试算要问上万次

    /** 一件东西在各个温度下变成什么。两个温度答案相同，中间的就不再问。 */
    private final class Known {
        final W ware;
        final TreeMap<Double, Known> open = new TreeMap<>(), shut = new TreeMap<>();
        private final Boolean[] finished = new Boolean[2];

        Known(W ware) {
            this.ware = ware;
        }

        boolean finished(boolean smothered) {
            int which = smothered ? 1 : 0;
            if (finished[which] == null) finished[which] = rules.finished(ware, smothered);
            return finished[which];
        }

        Known fired(double kelvin, boolean smothered) {
            TreeMap<Double, Known> seen = smothered ? shut : open;
            var below = seen.floorEntry(kelvin);
            var above = seen.ceilingEntry(kelvin);
            if (below != null && above != null && below.getValue() == above.getValue()) return below.getValue();
            W result = rules.fired(ware, kelvin, smothered);
            Known answer = result == null ? null : known(result);
            seen.put(kelvin, answer);
            // Only the two ends of a stretch with one answer are worth keeping.
            if (below != null && below.getValue() == answer) {
                var further = seen.lowerEntry(below.getKey());
                if (further != null && further.getValue() == answer) seen.remove(below.getKey());
            }
            if (above != null && above.getValue() == answer) {
                var further = seen.higherEntry(above.getKey());
                if (further != null && further.getValue() == answer) seen.remove(above.getKey());
            }
            return answer;
        }
    }

    private final List<Known> known = new ArrayList<>();
    private final Map<W, Known> byIdentity = new IdentityHashMap<>();

    private Known known(W ware) {
        Known present = byIdentity.get(ware);
        if (present != null) return present;
        for (Known other : known) {
            if (rules.same(other.ware, ware)) return other;
        }
        Known fresh = new Known(ware);
        known.add(fresh);
        byIdentity.put(ware, fresh);
        return fresh;
    }

    private W fired(W ware, double kelvin, boolean smothered) {
        Known result = known(ware).fired(kelvin, smothered);
        return result == null ? null : result.ware;
    }
}
