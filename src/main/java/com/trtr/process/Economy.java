package com.trtr.process;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 价值（docs/021 四）。不设价格表：原料有一个随文明等级变化的"种子价值"（数据驱动），
 * 其余物品的基准价值沿最便宜的已知工艺路线递归算出：
 *
 * <pre>基准价值 = Σ 原料基准价值 + 工时 × 工价 + 燃料价值
 * 本地价格 = 基准价值 × 稀缺系数（0.5～3）</pre>
 *
 * 物品用字符串 id（如 {@code minecraft:charcoal}；{@code #minecraft:logs} 表示一个标签里的任意一件）。
 * 价值单位：1 = 一个人·日的口粮。别的模块用 {@link #registerRoute} 加自己的工艺路线。
 */
public final class Economy {
    /** 工价：每工时。一个工作日 8 工时，值 2 份口粮。 */
    public static final double WAGE_PER_HOUR = 0.25;
    public static final double MIN_SCARCITY = 0.5;
    public static final double MAX_SCARCITY = 3.0;
    /** 库存够用这么多天时稀缺系数为 1。 */
    public static final double TARGET_STOCK_DAYS = 5;
    /** 表格里的"口粮"：一个人·日的食物，恒为 1。 */
    public static final String RATION = "trtr:ration";

    /**
     * 一条工艺路线：做出 outputCount 件 output 需要的原料、工时、燃料，以及从哪个文明等级起可用。
     * 原料和燃料分开只是为了说明成本构成，计算时都按基准价值相加。
     */
    public record Route(String id, String output, double outputCount, Map<String, Double> inputs, double labourHours,
            Map<String, Double> fuel, int minLevel) {
        public Route {
            if (outputCount <= 0 || labourHours < 0) {
                throw new IllegalArgumentException("Bad route " + id);
            }
            inputs = Map.copyOf(inputs);
            fuel = Map.copyOf(fuel);
        }

        public static Route of(String id, String output, double outputCount, Map<String, Double> inputs, double labourHours,
                Map<String, Double> fuel, int minLevel) {
            return new Route(id, output, outputCount, inputs, labourHours, fuel, minLevel);
        }
    }

    private static final Economy GLOBAL = new Economy();

    /** 游戏里用的那一份。 */
    public static Economy global() {
        return GLOBAL;
    }

    /** 扩展点：登记一条工艺路线。同一个 id 再登记会替换旧的。 */
    public static void registerRoute(Route route) {
        GLOBAL.addRoute(route);
    }

    private final Map<String, Route> routes = new ConcurrentHashMap<>();
    private final Map<String, NavigableMap<Integer, Double>> seeds = new ConcurrentHashMap<>();
    private final Map<Integer, Map<String, Double>> solved = new ConcurrentHashMap<>();

    public void addRoute(Route route) {
        routes.put(route.id(), route);
        solved.clear();
    }

    /** 原料的种子价值：从 fromLevel 级起是 value，直到更高等级的另一条覆盖它。 */
    public void setSeed(String item, int fromLevel, double value) {
        if (value < 0) {
            throw new IllegalArgumentException("Negative value for " + item);
        }
        seeds.computeIfAbsent(item, key -> new TreeMap<>()).put(fromLevel, value);
        solved.clear();
    }

    /** 清掉全部种子（数据包重载时）。路线保留。 */
    public void clearSeeds() {
        seeds.clear();
        solved.clear();
    }

    public List<Route> routes() {
        return List.copyOf(routes.values());
    }

    public boolean hasSeed(String item) {
        return seeds.containsKey(item);
    }

    /** 种子里出现过的标签 id（以 # 开头）。 */
    public List<String> tagIds() {
        List<String> tags = new ArrayList<>();
        for (String id : seeds.keySet()) {
            if (id.startsWith("#")) tags.add(id);
        }
        for (Route route : routes.values()) {
            if (route.output().startsWith("#")) tags.add(route.output());
        }
        return tags;
    }

    /** 某个文明等级下的基准价值；没有种子也没有可用路线的物品返回 NaN。 */
    public double baseValue(String item, int civLevel) {
        return solve(civLevel).getOrDefault(item, Double.NaN);
    }

    public boolean known(String item, int civLevel) {
        return solve(civLevel).containsKey(item);
    }

    /** 这个等级下产出 item 最便宜的路线；靠种子定价或未知时返回 null。 */
    public Route cheapestRoute(String item, int civLevel) {
        Map<String, Double> values = solve(civLevel);
        Route best = null;
        double bestCost = Double.POSITIVE_INFINITY;
        for (Route route : routes.values()) {
            if (!route.output().equals(item) || route.minLevel() > civLevel) continue;
            double cost = cost(route, values);
            if (cost < bestCost) {
                bestCost = cost;
                best = route;
            }
        }
        Double seed = seedAt(item, civLevel);
        return seed != null && seed <= bestCost ? null : best;
    }

    private Double seedAt(String item, int civLevel) {
        NavigableMap<Integer, Double> levels = seeds.get(item);
        if (levels == null) return null;
        Map.Entry<Integer, Double> entry = levels.floorEntry(civLevel);
        return entry == null ? null : entry.getValue();
    }

    /** 从种子出发反复松弛，直到没有路线能再压低任何物品的价值。成本恒正，所以回炉之类的环路不会无限下降。 */
    private Map<String, Double> solve(int civLevel) {
        return solved.computeIfAbsent(civLevel, level -> {
            Map<String, Double> values = new HashMap<>();
            for (String item : seeds.keySet()) {
                Double seed = seedAt(item, level);
                if (seed != null) values.put(item, seed);
            }
            List<Route> usable = routes.values().stream().filter(route -> route.minLevel() <= level).toList();
            boolean changed = true;
            for (int pass = 0; changed && pass <= usable.size() + 1; pass++) {
                changed = false;
                for (Route route : usable) {
                    double cost = cost(route, values);
                    if (Double.isFinite(cost) && cost < values.getOrDefault(route.output(), Double.POSITIVE_INFINITY) - 1e-12) {
                        values.put(route.output(), cost);
                        changed = true;
                    }
                }
            }
            return Map.copyOf(values);
        });
    }

    /** 元素的种子价值的键：{@code ~~<元素符号小写>}，每 mol 游离态（金属、单质）。 */
    public static String elementKey(String symbol) {
        return "~~" + symbol.toLowerCase(java.util.Locale.ROOT);
    }

    /** 物质的种子价值的键：{@code ~<物质 id>}，每 mol。 */
    public static String substanceKey(String substanceId) {
        return "~" + substanceId;
    }

    /** 化合态的元素只值游离态的这么多：矿里的铜还得炼出来。 */
    public static final double COMBINED_FACTOR = 0.6;
    /** 什么值钱的元素都不含的物质（石英、水、渣）每 mol 也值这么一点：搬运它的工。 */
    public static final double MIN_SUBSTANCE_VALUE = 0.002;

    /**
     * 一种物质每 mol 的价值。有自己的种子（{@code ~id}）就用它；否则按化学式从元素的种子算：
     * 单质按游离态的价，化合物里的元素打 {@link #COMBINED_FACTOR} 折，没定价的元素（氧、氢……）不计，
     * 再低也不低于 {@link #MIN_SUBSTANCE_VALUE}。于是任何写得出化学式的东西都有价，矿石的价跟着品位走。
     *
     * @param atoms 化学式：元素符号 → 原子数
     */
    public double substanceValue(String substanceId, Map<String, Integer> atoms, int civLevel) {
        double own = baseValue(substanceKey(substanceId), civLevel);
        if (Double.isFinite(own)) return own;
        double total = 0;
        for (Map.Entry<String, Integer> atom : atoms.entrySet()) {
            double each = baseValue(elementKey(atom.getKey()), civLevel);
            if (Double.isFinite(each)) total += each * atom.getValue();
        }
        if (atoms.size() > 1) total *= COMBINED_FACTOR;
        return Math.max(MIN_SUBSTANCE_VALUE, total);
    }

    /** 这条路线每件产品的成本；有原料还没定价时为正无穷。 */
    private static double cost(Route route, Map<String, Double> values) {
        double total = route.labourHours() * WAGE_PER_HOUR;
        for (Map<String, Double> part : List.of(route.inputs(), route.fuel())) {
            for (Map.Entry<String, Double> entry : part.entrySet()) {
                Double value = values.get(entry.getKey());
                if (value == null) return Double.POSITIVE_INFINITY;
                total += value * entry.getValue();
            }
        }
        return total / route.outputCount();
    }

    /**
     * 稀缺系数：库存够 {@link #TARGET_STOCK_DAYS} 天的消耗时为 1，越少越贵，夹在 0.5～3。
     * 近期没有消耗就没有依据，取 1。
     */
    public static double scarcity(double stock, double dailyConsumption) {
        if (dailyConsumption <= 1e-9) {
            return 1.0;
        }
        if (stock <= 1e-9) {
            return MAX_SCARCITY;
        }
        double days = stock / dailyConsumption;
        return Math.max(MIN_SCARCITY, Math.min(MAX_SCARCITY, TARGET_STOCK_DAYS / days));
    }

    public static double localPrice(double baseValue, double stock, double dailyConsumption) {
        return baseValue * scarcity(stock, dailyConsumption);
    }
}
