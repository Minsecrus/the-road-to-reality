package com.trtr.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 电网的每秒结算（docs/018 电）。一张网一个电压，直流或者交流由网上的电源定（{@link ElectricSupply}）；变压器连着两张网。
 *
 * <pre>
 * 每个用电器的电流 = √(需求² + 无功²) ÷ 线电压，沿电阻最小的路径从最近的发电机取电；有功无功各加各的
 * 线损 = Σ（每段电流² × 该段电阻），共用的线段电流相加
 * P供 − 线损 ≥ P需：正常；富余的给蓄电池充电（效率 75%）
 * 否则：全部用电器按同一比例 r 降电流，r 满足 r·P需 + r²·线损 = P供
 * </pre>
 *
 * 电网没有"低于 30% 停转"一说：电灯只是变暗。
 */
public final class ElectricSettlement {
    public static final double BUS_VOLTS = 110;
    public static final double GENERATOR_EFFICIENCY = 0.85;
    public static final double MOTOR_EFFICIENCY = 0.85;
    /** 蓄电池充放效率：存进去的只有 75%。 */
    public static final double BATTERY_EFFICIENCY = 0.75;
    /** 母线（铜排、铝排）的电阻是同材料导线的 1/20。 */
    public static final double BUSBAR_FACTOR = 1.0 / 20;

    /**
     * @param generation 发电功率，W
     * @param demand     额定需求，W
     * @param lineLoss   本秒实际线损，W
     * @param battery    蓄电池本秒放出（正）或吸收（负）的功率，W（母线侧）
     * @param ratio      可用比例 0～1
     * @param supply     线上是什么电
     * @param sources    网上报了电源的节点数（没在出力的也算）
     * @param reactive   用电器和电容器抵消以后剩下的无功功率，var
     * @param fault      两种合不来的电碰到了一起：直流碰交流、电压差太多，这一秒谁也送不出电
     */
    public record Result(double generation, double demand, double lineLoss, double battery, double ratio, ElectricSupply supply,
            int sources, double reactive, boolean fault) {
        public Result(double generation, double demand, double lineLoss, double battery, double ratio) {
            this(generation, demand, lineLoss, battery, ratio, ElectricSupply.DC, 1, 0, false);
        }

        /** 功率因数：做功的占电流里的几成。 */
        public double powerFactor() {
            double apparent = Math.hypot(demand, reactive);
            return apparent <= 0 ? 1 : demand / apparent;
        }

        public double delivered() {
            return demand * ratio;
        }

        public boolean overloaded() {
            return ratio < 1 && demand > 0;
        }
    }

    /** 一段导体的电阻 = 长度 × 材料相对电阻（docs/017）× 截面系数。 */
    public static double segmentResistance(double length, double relativeResistance, double sectionFactor) {
        return length * relativeResistance * sectionFactor;
    }

    public static double amperes(double watts) {
        return watts / BUS_VOLTS;
    }

    /** 线上的电流：有功和无功相差四分之一拍，按直角三角形合起来。 */
    public static double amperes(double watts, double vars, double volts) {
        return Math.hypot(watts, vars) / volts;
    }

    /** 网上是什么电：第一个报出来的电源说了算；没有电源按直流低压。 */
    private static <K, N extends ElectricNode, E> ElectricSupply supplyOf(NetworkGraph<K, N, E> graph, List<K> keys, int[] count, boolean[] fault) {
        ElectricSupply found = null;
        for (K key : keys) {
            ElectricSupply supply = graph.node(key).supply();
            if (supply == null) continue;
            count[0]++;
            if (found == null) found = supply;
            else if (!found.matches(supply)) fault[0] = true;
        }
        return found == null ? ElectricSupply.DC : found;
    }

    /** I²R。 */
    public static double lineLoss(double amperes, double ohm) {
        return amperes * amperes * ohm;
    }

    /**
     * 可用比例。电流按 r 缩小，线损按 r² 缩小，解 r·demand + r²·lossAtFull = supply。
     *
     * @param lossAtFull 全部用电器满电流时的线损
     */
    public static double ratio(double supply, double demand, double lossAtFull) {
        if (supply <= 0) return 0;
        if (demand <= 0 || supply - lossAtFull >= demand) return 1;
        if (lossAtFull <= 0) return supply / demand;
        return (-demand + Math.sqrt(demand * demand + 4 * lossAtFull * supply)) / (2 * lossAtFull);
    }

    /** 结算一个电网并把结果写回它的每个节点。 */
    public static <K, N extends ElectricNode, E> Result settle(NetworkGraph<K, N, E> graph,
            NetworkGraph.Component<K> component) {
        return settle(graph, component, new ArrayList<>(component.nodes()));
    }

    /** @param keys 能干活的节点；其余的只导电，不供电、不用电，也不知道结果 */
    public static <K, N extends ElectricNode, E> Result settle(NetworkGraph<K, N, E> graph,
            NetworkGraph.Component<K> component, List<K> keys) {
        double generation = 0;
        double demand = 0;
        int[] declared = new int[1];
        boolean[] fault = new boolean[1];
        ElectricSupply supply = supplyOf(graph, keys, declared, fault);
        Set<K> sources = new HashSet<>();
        Map<K, Double> active = new HashMap<>();
        Map<K, Double> reactive = new HashMap<>();
        Map<K, Double> current = new HashMap<>();
        double vars = 0;
        List<EnergyBuffer> batteries = new ArrayList<>();
        for (K key : keys) {
            N node = graph.node(key);
            double generates = node.generationWatts();
            if (generates > 0) {
                generation += generates;
                sources.add(key);
            }
            double wants = node.accepts(supply) ? node.demandWatts() : 0;
            if (wants > 0) {
                demand += wants;
                active.put(key, wants);
            }
            double lagging = supply.alternating() && node.accepts(supply) ? node.reactiveVars() : 0;
            if (lagging != 0) {
                vars += lagging;
                reactive.put(key, lagging);
            }
            EnergyBuffer battery = node.battery();
            if (battery != null) {
                batteries.add(battery);
                if (battery.storedJoules() > 0) sources.add(key);
            }
        }
        if (fault[0]) {
            generation = 0;
            batteries.clear();
            sources.clear();
        }
        // Currents add up towards the sources along the least-resistance tree, watts and vars each on their own.
        double lossAtFull = 0;
        Map<LineLink, Double> lines = new HashMap<>();
        NetworkPaths<K> paths = null;
        if (!sources.isEmpty() && (demand > 0 || vars != 0)) {
            paths = component.cached(sources, () -> NetworkPaths.from(graph, sources, ElectricNode::resistanceOhm, link -> link instanceof LineLink line ? line.resistanceOhm() : 0));
            List<K> order = paths.order();
            for (int i = order.size() - 1; i >= 0; i--) {
                K key = order.get(i);
                double watts = active.getOrDefault(key, 0.0);
                double lagging = reactive.getOrDefault(key, 0.0);
                if (watts == 0 && lagging == 0) continue;
                double amperes = amperes(watts, lagging, supply.volts());
                current.put(key, amperes);
                lossAtFull += lineLoss(amperes, graph.node(key).resistanceOhm());
                K parent = paths.parent(key);
                if (parent != null) {
                    if (graph.links(key).get(parent) instanceof LineLink line) {
                        lossAtFull += lineLoss(amperes, line.resistanceOhm());
                        lines.put(line, amperes);
                    }
                    active.merge(parent, watts, Double::sum);
                    reactive.merge(parent, lagging, Double::sum);
                }
            }
        }
        double stored = 0;
        double room = 0;
        for (EnergyBuffer battery : batteries) {
            stored += battery.storedJoules();
            room += battery.capacityJoules() - battery.storedJoules();
        }
        double needed = demand + lossAtFull;
        double fromBattery = 0;
        if (generation >= needed) {
            // Surplus charges the batteries; a quarter of it is lost on the way in.
            fromBattery = -Math.min(generation - needed, room / BATTERY_EFFICIENCY);
        } else {
            fromBattery = Math.min(stored, needed - generation);
        }
        double ratio = sources.isEmpty() ? 0 : ratio(generation + Math.max(0, fromBattery), demand, lossAtFull);
        if (fromBattery > 0) {
            for (EnergyBuffer battery : batteries) {
                battery.setStoredJoules(battery.storedJoules() - fromBattery * battery.storedJoules() / stored);
            }
        } else if (fromBattery < 0) {
            for (EnergyBuffer battery : batteries) {
                double share = (battery.capacityJoules() - battery.storedJoules()) / room;
                battery.setStoredJoules(battery.storedJoules() - fromBattery * BATTERY_EFFICIENCY * share);
            }
        }
        Result result = new Result(generation, demand, lossAtFull * ratio * ratio, fromBattery, ratio,
                supply, declared[0], vars, fault[0]);
        lines.forEach((line, amperes) -> line.carried(amperes * ratio));
        for (K key : keys) {
            N node = graph.node(key);
            if (node != null) node.settled(result, node.accepts(supply) ? ratio : 0, current.getOrDefault(key, 0.0) * ratio);
        }
        return result;
    }

    private ElectricSettlement() {}
}
