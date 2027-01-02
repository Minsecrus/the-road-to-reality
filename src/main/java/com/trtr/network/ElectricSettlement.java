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
 * P供 − 线损 ≥ P需：正常；富余的给蓄电池充电（效率 75%），再富余就没人要，电源少出力
 * 否则：全部用电器按同一比例 r 降电流，r 满足 r·P需 + r²·线损 = P供
 * </pre>
 *
 * 每个电源只报它给得出多少；真正送出去的恰好等于用掉的、线上发热的和存进电池的，由各电源按给得出的多少分摊。
 *
 * 电不够时谁也不停：电灯变暗，电流按同一比例减小。
 *
 * <p>绝缘不好的设备往地里漏电。电路要有个回头的地方：网上打了接地极，漏的电流 = 电压 ÷（绝缘电阻 + 接地电阻），沿着线从电源流过来，
 * 和负载的电流走一样的路；没有接地极，它回不去，电流是零，那台设备的外壳就一直带着电。
 */
public final class ElectricSettlement {
    public static final double BUS_VOLTS = 110;
    /** 没说自己是什么机器的节点按这个算；真的电机看绕组、铁芯和容量（{@link com.trtr.process.MachineLosses}）。 */
    public static final double GENERATOR_EFFICIENCY = 0.85;
    public static final double MOTOR_EFFICIENCY = 0.85;
    /** 蓄电池充放效率：存进去的只有 75%。 */
    public static final double BATTERY_EFFICIENCY = 0.75;
    /** 母线（铜排、铝排）的电阻是同材料导线的 1/20。 */
    public static final double BUSBAR_FACTOR = 1.0 / 20;

    /**
     * @param generation 各电源真正送上线的功率，W
     * @param demand     额定需求，W
     * @param lineLoss   本秒实际线损，W
     * @param battery    蓄电池本秒放出（正）或吸收（负）的功率，W（母线侧）
     * @param ratio      可用比例 0～1
     * @param supply     线上是什么电
     * @param sources    网上报了电源的节点数（没在出力的也算）
     * @param reactive   用电器和电容器抵消以后剩下的无功功率，var
     * @param fault      两种合不来的电碰到了一起：直流碰交流、电压差太多，这一秒谁也送不出电
     * @param available  电源和电池这一秒最多给得出多少，W
     */
    public record Result(double generation, double demand, double lineLoss, double battery, double ratio, ElectricSupply supply,
            int sources, double reactive, boolean fault, double available) {
        public Result(double generation, double demand, double lineLoss, double battery, double ratio) {
            this(generation, demand, lineLoss, battery, ratio, ElectricSupply.DC, 1, 0, false, generation + Math.max(0, battery));
        }

        /** 线上有没有电压。没人用电时也可以有；交流的电源只在转着时才报，报了就是有。 */
        public boolean live() {
            return !fault && (available > 0 || supply.alternating() && sources > 0);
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

    /** 这种电它用得了，它自己也是好的。 */
    private static boolean takes(ElectricNode node, ElectricSupply supply) {
        return node.working() && node.accepts(supply);
    }

    /** 网上各只接地极并起来的接地电阻，欧姆；一只也没有是无穷大。 */
    public static <K, N extends ElectricNode, E> double earthOhms(NetworkGraph<K, N, E> graph, Iterable<K> keys) {
        double siemens = 0;
        for (K key : keys) siemens += 1 / graph.node(key).earthOhms();
        return siemens <= 0 ? Double.POSITIVE_INFINITY : 1 / siemens;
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
        // What each source could give this second; what it does give is settled at the end.
        Map<K, Double> offers = new HashMap<>();
        double free = 0;
        List<EnergyBuffer> batteries = new ArrayList<>();
        for (K key : keys) {
            N node = graph.node(key);
            double generates = node.generationWatts();
            if (generates > 0) {
                generation += generates;
                if (node.unregulated()) free += generates;
                offers.put(key, generates);
                sources.add(key);
            }
            double wants = takes(node, supply) ? node.demandWatts() : 0;
            if (wants > 0) {
                demand += wants;
                active.put(key, wants);
            }
            double lagging = supply.alternating() && takes(node, supply) ? node.reactiveVars() : 0;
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
        double earth = earthOhms(graph, keys);
        Map<K, Double> leaks = new HashMap<>();
        if (earth < Double.POSITIVE_INFINITY && !fault[0]) {
            for (K key : keys) {
                double ohms = graph.node(key).leakOhms();
                if (ohms == Double.POSITIVE_INFINITY) continue;
                double amperes = supply.volts() / (ohms + earth);
                leaks.put(key, amperes);
                demand += amperes * supply.volts();
                active.merge(key, amperes * supply.volts(), Double::sum);
            }
        }
        if (fault[0]) {
            generation = 0;
            free = 0;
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
                    Double leak = leaks.get(key);
                    if (leak != null) leaks.merge(parent, leak, Double::sum);
                }
            }
        }
        double stored = 0;
        double room = 0;
        for (EnergyBuffer battery : batteries) {
            stored += dischargeRoom(battery);
            room += chargeRoom(battery);
        }
        double needed = demand + lossAtFull;
        double fromBattery = 0;
        if (generation >= needed) {
            // Surplus charges the batteries; a quarter of it is lost on the way in.
            fromBattery = -Math.min(generation - needed, room);
        } else {
            fromBattery = Math.min(stored, needed - generation);
        }
        double ratio = sources.isEmpty() ? 0 : ratio(generation + Math.max(0, fromBattery), demand, lossAtFull);
        if (fromBattery > 0) {
            for (EnergyBuffer battery : batteries) {
                battery.setStoredJoules(battery.storedJoules() - fromBattery * dischargeRoom(battery) / stored);
            }
        } else if (fromBattery < 0) {
            double perWatt = -fromBattery * BATTERY_EFFICIENCY / room;
            for (EnergyBuffer battery : batteries) battery.setStoredJoules(battery.storedJoules() + perWatt * chargeRoom(battery));
        }
        // Exactly what was used, lost in the wires and stored: the rest was never made. Whatever cannot be throttled goes first.
        double loss = lossAtFull * ratio * ratio;
        double made = Math.min(generation, Math.max(0, demand * ratio + loss - fromBattery));
        double fromFree = Math.min(free, made);
        double regulated = generation - free;
        for (Map.Entry<K, Double> offer : offers.entrySet()) {
            N node = graph.node(offer.getKey());
            double share = node.unregulated() ? free <= 0 ? 0 : fromFree / free : regulated <= 0 ? 0 : (made - fromFree) / regulated;
            node.supplied(offer.getValue() * share);
        }
        Result result = new Result(made, demand, loss, fromBattery, ratio,
                supply, declared[0], vars, fault[0], generation + stored);
        lines.forEach((line, amperes) -> line.carried(amperes * ratio));
        for (K key : keys) {
            N node = graph.node(key);
            if (node == null) continue;
            node.leaking(leaks.getOrDefault(key, 0.0) * ratio, earth);
            node.settled(result, takes(node, supply) ? ratio : 0, current.getOrDefault(key, 0.0) * ratio);
        }
        return result;
    }

    /** 这一块电池这一秒最多送得出多少，W：存着的，和内阻让它送得出的。 */
    public static double dischargeRoom(EnergyBuffer battery) {
        return Math.min(battery.storedJoules(), battery.dischargeWatts());
    }

    /** 这一块电池这一秒最多从线上吃多少，W：充电器的上限，和装得下的（路上丢掉四分之一）。 */
    public static double chargeRoom(EnergyBuffer battery) {
        return Math.min(battery.chargeWatts(), Math.max(0, battery.capacityJoules() - battery.storedJoules()) / BATTERY_EFFICIENCY);
    }

    private ElectricSettlement() {}
}
