package com.trtr.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.DoublePredicate;
import java.util.function.ToIntFunction;
import java.util.function.UnaryOperator;

/**
 * 一件件放进炉里、够热以后保温一阵就变的东西：陶窑的坯、砌筑大窑的砖和石灰岩、退火炉的玻璃。
 * 每秒怎么变在 {@link #soak}，方块实体和试算走同一份；{@link #load} 把一炉这样的东西交给 {@link FurnaceTrial}。
 * W 是一格东西，游戏里是一叠物品，测试里随便什么都行。
 */
public final class WareFiring<W> {
    /** 找"多热才烧得成"时看到这么热为止：砌筑的大窑也就烧到这里。 */
    public static final double HOTTEST_K = 1750;
    private static final double COLDEST_K = 300, SCAN_STEP_K = 25;
    /** 在同一个温度下还一轮一轮变下去的，没有"烧到头"（渗碳箱）。 */
    private static final int ROUNDS = 8;

    /** 东西怎么变。实烧和试算问的是同一份。 */
    public interface Wares<W> {
        /** 在这个炉温下保温够了会变成什么；不变返回 null。smothered 是风门关死、闷着烧。 */
        W fired(W ware, double temperatureK, boolean smothered);

        int soakSeconds(W ware);

        /** 烧到头了，可以取走。 */
        boolean finished(W ware, boolean smothered);

        boolean same(W a, W b);

        /** 炉子比这还热的时候取出来会裂；不怕急冷的是无穷大。 */
        default double shockK(W ware) {
            return Double.POSITIVE_INFINITY;
        }
    }

    /** 一秒的保温：够热的那几格各记一秒，记满就变。空格给 null，或者 fired 不认的东西。 */
    public static <W> void soak(List<W> load, int[] soaked, UnaryOperator<W> fired, ToIntFunction<W> seconds, BiConsumer<W, W> changed) {
        for (int slot = 0; slot < load.size(); slot++) {
            W ware = load.get(slot);
            W result = ware == null ? null : fired.apply(ware);
            if (result == null) {
                soaked[slot] = 0;
            } else if (++soaked[slot] >= seconds.applyAsInt(ware)) {
                changed.accept(ware, result);
                load.set(slot, result);
                soaked[slot] = 0;
            }
        }
    }

    /** 同上，在这样一座炉子里：闷着烧的只有点着的时候才算。 */
    public static <W> void soak(List<W> load, int[] soaked, double temperatureK, boolean smothered, Wares<W> wares, BiConsumer<W, W> changed) {
        soak(load, soaked, ware -> wares.fired(ware, temperatureK, smothered), wares::soakSeconds, changed);
    }

    /** 一格里添了几件冷的：保温的进度按件数摊薄，返回摊薄以后的秒数。 */
    public static int diluted(int soaked, int present, int added) {
        return soaked * present / (present + added);
    }

    /**
     * 一格东西要的火候。
     *
     * @param needK   最低烧到多热才到得了头，取整到 1 K
     * @param airless 这一步要空气，而风门关死的炉子里没有
     * @param endless 没有"烧成"，一直热着就一直变
     */
    public record Goal(double needK, boolean airless, boolean endless) {}

    private final Wares<W> rules;
    private final List<Known> known = new ArrayList<>();
    private final Map<W, Known> byIdentity = new IdentityHashMap<>();

    public WareFiring(Wares<W> rules) {
        this.rules = rules;
    }

    /** 一炉东西，从此刻接着烧。wares 里空格是 null；soaked 是每格已经保温的秒数；params 说这样烧闷不闷。 */
    public Load load(List<W> wares, int[] soaked, FurnaceParams params) {
        if (known.size() > 256) {
            known.clear();
            byIdentity.clear();
        }
        List<Known> start = new ArrayList<>(); // one object for each kind, so that the same thing is looked up once
        List<Goal> goals = new ArrayList<>();
        for (W ware : wares) {
            start.add(ware == null ? null : known(ware));
            goals.add(ware == null ? null : goal(ware, params.smothered()));
        }
        return new Load(start, goals, params.smothered(), new ArrayList<>(start), soaked.clone());
    }

    /** 装着的一炉，给 {@link FurnaceTrial} 推算用。 */
    public final class Load implements FurnaceTrial.Charge {
        private final List<Known> start, now;
        private final List<Goal> goals;
        private final boolean smothered;
        private final int[] soaked;

        private Load(List<Known> start, List<Goal> goals, boolean smothered, List<Known> now, int[] soaked) {
            this.start = start;
            this.goals = goals;
            this.smothered = smothered;
            this.now = now;
            this.soaked = soaked;
        }

        /** 和装料一格一格对着，没有要烧的是 null。 */
        public List<Goal> goals() {
            return goals;
        }

        public boolean endless() {
            return goals.stream().anyMatch(goal -> goal != null && goal.endless);
        }

        @Override
        public Load copy() {
            return new Load(start, goals, smothered, new ArrayList<>(now), soaked.clone());
        }

        @Override
        public void second(FurnaceModel furnace, FurnaceParams params) {
            boolean shut = furnace.isLit() && params.smothered();
            soak(now, soaked, ware -> ware.fired(furnace.temperature(), shut), ware -> rules.soakSeconds(ware.ware), (before, after) -> {});
        }

        @Override
        public boolean done(FurnaceModel furnace) {
            for (int slot = 0; slot < now.size(); slot++) {
                Goal goal = goals.get(slot);
                if (goal == null) continue;
                Known ware = now.get(slot);
                if (goal.endless ? ware == start.get(slot) : !ware.finished(smothered && !goal.airless)) return false;
            }
            return true;
        }

        /** 烧好了又过了头的，已经不是守在它要的火候上会得到的那样东西。 */
        @Override
        public boolean keeps(FurnaceModel furnace) {
            for (int slot = 0; slot < now.size(); slot++) {
                Goal goal = goals.get(slot);
                if (goal != null && !goal.endless && now.get(slot) != start.get(slot).held(goal.needK, smothered && !goal.airless)) return false;
            }
            return true;
        }

        @Override
        public double[] needsK() {
            return FurnaceTrial.sorted(goals.stream().filter(goal -> goal != null).mapToDouble(Goal::needK).toArray());
        }

        @Override
        public boolean starved(FurnaceParams params) {
            return goals.stream().anyMatch(goal -> goal != null && goal.airless);
        }

        @Override
        public double safeK() {
            return now.stream().filter(ware -> ware != null).mapToDouble(ware -> rules.shockK(ware.ware)).min().orElse(Double.POSITIVE_INFINITY);
        }

        @Override
        public String toString() {
            return Arrays.toString(now.stream().map(ware -> ware == null ? null : ware.ware).toArray()) + " " + goals;
        }
    }

    // ---- 一件东西多热才烧得到头

    /** 这一件要的火候；已经到头的、怎么烧都不变的返回 null。 */
    public Goal goal(W ware, boolean smothered) {
        Known it = known(ware);
        if (it.finished(smothered)) return null;
        boolean airless = false;
        double need = lowest(kelvin -> it.settles(kelvin, smothered));
        if (Double.isNaN(need) && smothered) {
            need = lowest(kelvin -> it.settles(kelvin, false));
            airless = true;
        }
        return Double.isNaN(need) ? null : new Goal(need, airless, it.held(need, smothered && !airless) == null);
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

    /** 一件东西在各个温度下变成什么。两个温度答案相同，中间的就不再问。同一样东西只有一个，可以直接比。 */
    private final class Known {
        final W ware;
        private final TreeMap<Double, Known> open = new TreeMap<>(), shut = new TreeMap<>();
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

        /** 一直守在这个温度，最后是什么；一直变下去的返回 null。 */
        Known held(double kelvin, boolean smothered) {
            Known now = this;
            for (int round = 0; round < ROUNDS; round++) {
                Known next = now.fired(kelvin, smothered);
                if (next == null) return now;
                now = next;
            }
            return null;
        }

        /** 守在这个温度，烧得到头，或者一直变下去。 */
        boolean settles(double kelvin, boolean smothered) {
            Known last = held(kelvin, smothered);
            return last == null || last != this && last.finished(smothered);
        }
    }
}
