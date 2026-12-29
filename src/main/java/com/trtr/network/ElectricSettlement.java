package com.trtr.network;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 电网的每秒结算（docs/018 电）：直流、单一电压等级。
 *
 * <pre>
 * 每个用电器的电流 = 需求 ÷ 110 V，沿电阻最小的路径从最近的发电机取电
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
     */
    public record Result(double generation, double demand, double lineLoss, double battery, double ratio) {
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
        List<K> keys = new ArrayList<>(component.nodes());
        double generation = 0;
        double demand = 0;
        Set<K> sources = new HashSet<>();
        Map<K, Double> current = new HashMap<>();
        List<EnergyBuffer> batteries = new ArrayList<>();
        for (K key : keys) {
            N node = graph.node(key);
            double generates = node.generationWatts();
            if (generates > 0) {
                generation += generates;
                sources.add(key);
            }
            double wants = node.demandWatts();
            if (wants > 0) {
                demand += wants;
                current.put(key, amperes(wants));
            }
            EnergyBuffer battery = node.battery();
            if (battery != null) {
                batteries.add(battery);
                if (battery.storedJoules() > 0) sources.add(key);
            }
        }
        // Currents add up towards the sources along the least-resistance tree.
        double lossAtFull = 0;
        NetworkPaths<K> paths = null;
        if (!sources.isEmpty() && demand > 0) {
            paths = component.cached(sources, () -> NetworkPaths.from(graph, sources, ElectricNode::resistanceOhm, link -> 0));
            List<K> order = paths.order();
            for (int i = order.size() - 1; i >= 0; i--) {
                K key = order.get(i);
                double amperes = current.getOrDefault(key, 0.0);
                if (amperes == 0) continue;
                lossAtFull += lineLoss(amperes, graph.node(key).resistanceOhm());
                K parent = paths.parent(key);
                if (parent != null) current.merge(parent, amperes, Double::sum);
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
        Result result = new Result(generation, demand, lossAtFull * ratio * ratio, fromBattery, ratio);
        for (K key : keys) {
            N node = graph.node(key);
            if (node != null) node.settled(result, ratio, current.getOrDefault(key, 0.0) * ratio);
        }
        return result;
    }

    private ElectricSettlement() {}
}
