package com.trtr.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.BiConsumer;
import java.util.function.DoublePredicate;
import java.util.function.IntUnaryOperator;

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

        /** before 这一整叠变成 after 要吸多少热，J：石灰岩分解、坯脱水吸热，硫化矿焙烧放热（负的）。 */
        default double heat(W before, W after) {
            return 0;
        }

        /** 这一整叠要吃多少热，当一份料记；不归窑管冷热的是 null。东西烧变了样，窑里的份量也跟着变，试算才和真烧的一样。 */
        default com.trtr.chem.Mixture load(W ware) {
            return null;
        }

        /** 烧到头了，可以取走。 */
        boolean finished(W ware, boolean smothered);

        boolean same(W a, W b);

        /** 炉子比这还热的时候取出来会裂；不怕急冷的是无穷大。 */
        default double shockK(W ware) {
            return Double.POSITIVE_INFINITY;
        }
    }

    /** 实烧和试算各有一份答法：这一件在这么热的时候变成什么，要吸多少热，要多少秒。 */
    private interface Answers<W> {
        W fired(W ware, double kelvin);

        double heat(W before, W after);

        int seconds(W ware);
    }

    /**
     * 一秒的保温：够热的那几格各记一秒，记满就变。空格给 null，或者 fired 不认的东西。
     *
     * <p>变的时候要吸热的，这一秒该吸的那一份从它那一层窑膛里取；窑给不出那么多，进度就走得慢，窑温停在它刚够变的那一点上。
     * 放热的把热还给窑。半路凉下去，进度留着：分解掉的石头不会自己长回来。
     */
    private static <W> void soak(List<W> load, double[] soaked, FurnaceModel furnace, IntUnaryOperator tiers, Answers<W> answers, BiConsumer<W, W> changed) {
        for (int slot = 0; slot < load.size(); slot++) {
            W ware = load.get(slot);
            if (ware == null) {
                soaked[slot] = 0;
                continue;
            }
            int tier = tiers.applyAsInt(slot);
            W result = answers.fired(ware, furnace.temperature(tier));
            if (result == null) continue;
            int seconds = answers.seconds(ware);
            double wanted = answers.heat(ware, result) / seconds, share = 1;
            if (wanted > 0) {
                share = spared(ware, result, furnace, tier, wanted, answers);
                furnace.draw(tier, wanted * share, 0);
            } else if (wanted < 0) {
                furnace.give(tier, -wanted);
            }
            soaked[slot] += share;
            if (soaked[slot] >= seconds - 1e-9) {
                changed.accept(ware, result);
                load.set(slot, result);
                soaked[slot] = 0;
            }
        }
    }

    /** 这一秒要的热里，窑拿得出几成而不至于凉到这东西变不动。 */
    private static <W> double spared(W ware, W result, FurnaceModel furnace, int tier, double wanted, Answers<W> answers) {
        if (answers.fired(ware, furnace.kelvinAfter(tier, wanted)) != null) return 1;
        double enough = 0, tooMuch = 1;
        for (int i = 0; i < 8; i++) {
            double middle = (enough + tooMuch) / 2;
            if (answers.fired(ware, furnace.kelvinAfter(tier, wanted * middle)) != null) enough = middle; else tooMuch = middle;
        }
        return enough;
    }

    /** 实烧的一秒：第 slot 格在窑膛的 tiers(slot) 层。 */
    public static <W> void soak(List<W> load, double[] soaked, FurnaceModel furnace, IntUnaryOperator tiers, boolean smothered, Wares<W> wares, BiConsumer<W, W> changed) {
        soak(load, soaked, furnace, tiers, new Answers<W>() {
            @Override
            public W fired(W ware, double kelvin) {
                return wares.fired(ware, kelvin, smothered);
            }

            @Override
            public double heat(W before, W after) {
                return wares.heat(before, after);
            }

            @Override
            public int seconds(W ware) {
                return wares.soakSeconds(ware);
            }
        }, changed);
    }

    /** 存盘的写法：毫秒。 */
    public static int[] milliseconds(double[] soaked) {
        return Arrays.stream(soaked).mapToInt(seconds -> (int) Math.round(seconds * 1000)).toArray();
    }

    /** 读回来；seconds 是以前按整秒存的那一份。 */
    public static void recall(double[] soaked, int[] milliseconds, int[] seconds) {
        for (int slot = 0; slot < soaked.length; slot++) {
            soaked[slot] = slot < milliseconds.length ? milliseconds[slot] / 1000.0 : slot < seconds.length ? seconds[slot] : 0;
        }
    }

    /** 一格里添了几件冷的：保温的进度按件数摊薄，返回摊薄以后的秒数。 */
    public static double diluted(double soaked, int present, int added) {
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
    public Load load(List<W> wares, double[] soaked, FurnaceParams params) {
        return load(wares, soaked, slot -> 0, params);
    }

    /** 同上，第 slot 格在窑膛的 tiers(slot) 层。 */
    public Load load(List<W> wares, double[] soaked, IntUnaryOperator tiers, FurnaceParams params) {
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
        return new Load(start, goals, params.smothered(), new ArrayList<>(start), soaked.clone(), tiers);
    }

    /** 装着的一炉，给 {@link FurnaceTrial} 推算用。 */
    public final class Load implements FurnaceTrial.Charge {
        private final List<Known> start, now;
        private final List<Goal> goals;
        private final boolean smothered;
        private final double[] soaked;
        private final IntUnaryOperator tiers;
        private boolean overshot, changed;

        private Load(List<Known> start, List<Goal> goals, boolean smothered, List<Known> now, double[] soaked, IntUnaryOperator tiers) {
            this.tiers = tiers;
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
            return new Load(start, goals, smothered, new ArrayList<>(now), soaked.clone(), tiers);
        }

        @Override
        public void second(FurnaceModel furnace, FurnaceParams params) {
            boolean shut = furnace.isLit() && params.smothered();
            soak(now, soaked, furnace, tiers, new Answers<Known>() {
                @Override
                public Known fired(Known ware, double kelvin) {
                    return ware.fired(kelvin, shut);
                }

                @Override
                public double heat(Known before, Known after) {
                    return before.heatTo(after);
                }

                @Override
                public int seconds(Known ware) {
                    return rules.soakSeconds(ware.ware);
                }
            }, (before, after) -> changed = true);
            if (changed) weigh(furnace);
            for (int slot = 0; slot < now.size() && !overshot; slot++) {
                Goal goal = goals.get(slot);
                double kelvin = furnace.temperature(tiers.applyAsInt(slot));
                overshot = goal != null && kelvin > goal.needK + 1 && !now.get(slot).finished(smothered && !goal.airless) && now.get(slot).fired(kelvin, shut) == null;
            }
        }

        private void weigh(FurnaceModel furnace) {
            changed = false;
            for (int tier = 0; tier < furnace.tiers(); tier++) {
                com.trtr.chem.Mixture all = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
                for (int slot = 0; slot < now.size(); slot++) {
                    if (now.get(slot) == null || tiers.applyAsInt(slot) != tier) continue;
                    com.trtr.chem.Mixture each = now.get(slot).load();
                    if (each == null) return;
                    all = all.plusAll(each);
                }
                furnace.recallWare(tier, all, furnace.temperature(tier));
            }
        }

        @Override
        public boolean overshot() {
            return overshot;
        }

        @Override
        public boolean outOfReach(java.util.function.IntToDoubleFunction steadyK) {
            for (int slot = 0; slot < goals.size(); slot++) {
                Goal goal = goals.get(slot);
                if (goal != null && steadyK.applyAsDouble(tiers.applyAsInt(slot)) < goal.needK) return true;
            }
            return false;
        }

        @Override
        public boolean hot(FurnaceModel furnace) {
            for (int slot = 0; slot < now.size(); slot++) {
                if (now.get(slot) != null && furnace.temperature(tiers.applyAsInt(slot)) > rules.shockK(now.get(slot).ware)) return true;
            }
            return false;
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

    /** 同样的东西只留一个，再问它就快。 */
    public W one(W ware) {
        return known(ware).ware;
    }

    /** 同一份规则，问过的都记着。给出来的东西是共用的，别改它。 */
    public Wares<W> remembering() {
        return new Wares<>() {
            @Override
            public W fired(W ware, double temperatureK, boolean smothered) {
                Known result = known(ware).fired(temperatureK, smothered);
                return result == null ? null : result.ware;
            }

            @Override
            public int soakSeconds(W ware) {
                return rules.soakSeconds(ware);
            }

            @Override
            public double heat(W before, W after) {
                return known(before).heatTo(known(after));
            }

            @Override
            public com.trtr.chem.Mixture load(W ware) {
                return known(ware).load();
            }

            @Override
            public boolean finished(W ware, boolean smothered) {
                return known(ware).finished(smothered);
            }

            @Override
            public boolean same(W a, W b) {
                return rules.same(a, b);
            }

            @Override
            public double shockK(W ware) {
                return rules.shockK(ware);
            }
        };
    }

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
        private final Map<Known, Double> heats = new IdentityHashMap<>();

        Known(W ware) {
            this.ware = ware;
        }

        private com.trtr.chem.Mixture load;

        com.trtr.chem.Mixture load() {
            return load == null ? load = rules.load(ware) : load;
        }

        double heatTo(Known after) {
            return heats.computeIfAbsent(after, other -> rules.heat(ware, other.ware));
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
