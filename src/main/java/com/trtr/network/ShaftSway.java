package com.trtr.network;

import java.util.Arrays;
import java.util.List;

import com.trtr.process.Shafting;
import com.trtr.process.Torsion;

/**
 * 一个机械网络扭来扭去的那一面（docs/018 轴系共振）：匀速转着的那一面由 {@link PowerSettlement} 结算，这里只管在匀速之上来回的。
 * 有活塞一下一下推着的时候才算；轴没变、转速和劲也没怎么变的，用上一秒的。皮带也是一段弹簧，只是软得多。
 */
final class ShaftSway {
    /** 转速、扭矩变了不到这么多，就不重算。 */
    private static final double SAME = 0.003;
    /** 小到这样就当停了，rad/s。 */
    private static final double STILL = 1e-4;

    private final Torsion line;
    /** 树里第几个是布局里的第几个节点；它转得是树的基准的几倍。 */
    private final int[] node;
    private final double[] turns;
    private final int[] parent;
    /** 此刻真的扭得多厉害：一秒一秒地涨上去、落下来。 */
    private final double[] rate, torque;
    private double[] settledRate, settledTorque, seenSpeed, seenTorque;
    private double growth;
    private boolean swaying;
    /** 这串东西刚接成这样，还没告诉过部件：拆散以前抖的，这一秒起不算了。 */
    private boolean told;

    <K, N extends PowerNode> ShaftSway(ShaftLayout<K, N> layout) {
        int count = layout.nodes.size();
        node = new int[count];
        turns = new double[count];
        parent = new int[count];
        rate = new double[count];
        torque = new double[count];
        double[] inertia = new double[count], stiffness = new double[count], loss = new double[count];
        int[] place = new int[count];
        Arrays.fill(place, -1);
        // Each shaft is walked already; the belts hang one whole shaft on another. A belt that closes a ring adds nothing to the tree.
        int[] first = new int[layout.shafts];
        Arrays.fill(first, -1);
        List<List<Integer>> joined = new java.util.ArrayList<>();
        for (int i = 0; i < count; i++) joined.add(new java.util.ArrayList<>());
        for (int at : layout.order) {
            if (first[layout.shaft[at]] < 0) first[layout.shaft[at]] = at;
            if (layout.parent[at] < 0) continue;
            joined.get(at).add(layout.parent[at]);
            joined.get(layout.parent[at]).add(at);
        }
        int walked = 0;
        java.util.ArrayDeque<int[]> hung = new java.util.ArrayDeque<>(); // the shaft, its end of the belt, the far end
        boolean[] taken = new boolean[layout.shafts];
        for (int seed = 0; seed < layout.shafts; seed++) {
            if (taken[seed]) continue;
            taken[seed] = true;
            hung.add(new int[] {seed, first[seed], -1});
            while (!hung.isEmpty()) {
                int[] next = hung.poll();
                int root = next[1], far = next[2];
                double scale = 1 / layout.gear[root];
                if (far >= 0) scale *= turns[place[far]] * layout.nodes.get(far).beltRadius() / layout.nodes.get(root).beltRadius();
                // Re-walk this shaft from the pulley the belt hangs on, along the same joints.
                List<Integer> queue = new java.util.ArrayList<>(List.of(root));
                int start = walked;
                place[root] = walked;
                node[walked] = root;
                parent[walked++] = far < 0 ? -1 : place[far];
                for (int head = 0; head < queue.size(); head++) {
                    int at = queue.get(head);
                    for (int other : joined.get(at)) {
                        if (place[other] >= 0) continue;
                        place[other] = walked;
                        node[walked] = other;
                        parent[walked++] = place[at];
                        queue.add(other);
                    }
                }
                for (int i = start; i < walked; i++) turns[i] = layout.gear[node[i]] * scale;
                for (ShaftLayout.Belt belt : layout.belts) {
                    for (int side = 0; side < 2; side++) {
                        int here = side == 0 ? belt.from() : belt.to(), there = side == 0 ? belt.to() : belt.from();
                        if (layout.shaft[here] != next[0] || taken[layout.shaft[there]]) continue;
                        taken[layout.shaft[there]] = true;
                        hung.add(new int[] {layout.shaft[there], there, here});
                    }
                }
            }
        }
        for (int i = 0; i < count; i++) {
            N part = layout.nodes.get(node[i]);
            inertia[i] = part.inertia() * turns[i] * turns[i];
            if (parent[i] < 0) {
                stiffness[i] = 1;
                continue;
            }
            N before = layout.nodes.get(node[parent[i]]);
            boolean belt = layout.shaft[node[i]] != layout.shaft[node[parent[i]]];
            // Half of this piece and half of the one before lie between the two middles.
            double soft = 0.5 / (part.stiffness() * turns[i] * turns[i]), softBefore = 0.5 / (before.stiffness() * turns[parent[i]] * turns[parent[i]]);
            double strap = belt ? 1 / (Shafting.beltStiffness(part.beltSpan(), part.beltRadius()) * turns[i] * turns[i]) : 0;
            stiffness[i] = 1 / (soft + softBefore + strap);
            loss[i] = (soft * part.twistLoss() + softBefore * before.twistLoss() + strap * Shafting.BELT_LOSS) * stiffness[i];
        }
        line = new Torsion(parent, inertia, stiffness, loss);
    }

    /** 每秒推过几弧度以内，这串东西有哪几种自己的快慢；折到 of 那个节点的转速上，每一种对应它转多快、推几下由问的人去除。 */
    List<Double> natural(double top) {
        return line.natural(top);
    }

    /**
     * 过一秒，再告诉每个部件它扭得多厉害。
     *
     * @param speed   每个节点自己的转速
     * @param pull    每个节点给出或吃掉的扭矩
     * @param viscous 每个节点转快一点就多吃多少劲
     */
    <N extends PowerNode> void second(ShaftLayout<?, N> layout, double[] speed, double[] pull, double[] viscous) {
        boolean pushed = false;
        for (int i = 0; i < speed.length && !pushed; i++) pushed = pushes(layout.nodes.get(i), speed[i], pull[i]);
        if (!pushed && !swaying && told) return;
        told = true;
        if (!pushed) {
            settledRate = new double[node.length];
            settledTorque = new double[node.length];
            seenSpeed = null;
        } else if (!same(speed, seenSpeed) || !same(pull, seenTorque)) {
            settle(layout, speed, pull, viscous);
        }
        double share = 1 - Math.exp(-Math.max(growth, 0.05));
        swaying = false;
        double[] before = new double[node.length], after = new double[node.length];
        for (int i = 0; i < node.length; i++) {
            rate[i] += (settledRate[i] - rate[i]) * share;
            torque[i] += (settledTorque[i] - torque[i]) * share;
            swaying |= rate[i] > STILL;
            before[i] = torque[i];
            if (parent[i] >= 0) after[parent[i]] = Math.max(after[parent[i]], torque[i]);
        }
        for (int i = 0; i < node.length; i++) {
            layout.nodes.get(node[i]).swayed(swaying ? rate[i] * turns[i] : 0, swaying ? Math.max(before[i], after[i]) / turns[i] : 0);
        }
    }

    private static boolean pushes(PowerNode part, double speed, double pull) {
        return speed > 0 && Math.abs(pull) > 0 && part.pulses().length > 0;
    }

    private static boolean same(double[] now, double[] seen) {
        if (seen == null) return false;
        for (int i = 0; i < now.length; i++) if (Math.abs(now[i] - seen[i]) > SAME * Math.max(Math.abs(now[i]), Math.abs(seen[i]))) return false;
        return true;
    }

    /** 每台机器推的每一档各算一遍。谁先谁后没有准，按平方和加起来。 */
    private void settle(ShaftLayout<?, ? extends PowerNode> layout, double[] speed, double[] pull, double[] viscous) {
        double[] rates = new double[node.length], torques = new double[node.length], damping = new double[node.length];
        for (int i = 0; i < node.length; i++) damping[i] = viscous[node[i]] * turns[i] * turns[i];
        double weight = 0, grown = 0;
        for (int i = 0; i < node.length; i++) {
            PowerNode part = layout.nodes.get(node[i]);
            if (!pushes(part, speed[node[i]], pull[node[i]])) continue;
            for (double order : part.pulses()) {
                // Seen from the frame of the tree the push is as often a second, and turns[i] times as strong.
                Torsion.Sway sway = line.sway(order * speed[node[i]], i, Math.abs(pull[node[i]]) * Torsion.unevenness(order) * turns[i], damping);
                double most = 0;
                for (int j = 0; j < node.length; j++) {
                    rates[j] += sway.rate()[j] * sway.rate()[j];
                    torques[j] += sway.torque()[j] * sway.torque()[j];
                    most = Math.max(most, sway.rate()[j]);
                }
                weight += most * most;
                grown += most * most * sway.growth();
            }
        }
        for (int j = 0; j < node.length; j++) {
            rates[j] = Math.sqrt(rates[j]);
            torques[j] = Math.sqrt(torques[j]);
        }
        settledRate = rates;
        settledTorque = torques;
        growth = weight > 0 ? grown / weight : 0;
        seenSpeed = speed.clone();
        seenTorque = pull.clone();
    }
}
