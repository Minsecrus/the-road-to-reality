package com.trtr.network;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Predicate;

import com.trtr.process.Shafting;

/**
 * 机械网络的每秒结算（docs/018 机械动力）。
 *
 * <pre>
 * 咬死在一起的部件是一根轴，只有一份转速；齿轮箱两面、皮带两头按齿数和轮径差着倍数。
 *
 *   惯量 × 转速的变化 = Σ 动力源的扭矩 − Σ 机器的阻力矩 ÷ 齿轮效率 − Σ 轴承摩擦 ± 皮带的拉力
 *
 * 力都按这一秒末的转速取。停着的轴先要顶过起步的阻力，顶不过就不动；顶得过的，越转越快，直到两边相等。
 * 皮带拉力有上限，过了就打滑：后面的机器拖慢、停住，前面的照转。
 * </pre>
 *
 * 每秒的账：动力源做的功 = 机器吃的功 + 变成热的（摩擦、齿轮、皮带、起步时的碰撞）+ 轴上动能的增减。
 */
public final class PowerSettlement {
    /**
     * 轴慢到这个转速以下就算停住了，rad/s（对轴上最快的那段算）：半分钟转不到一圈，滑动轴承里的油膜早已断了。
     */
    public static final double STANDSTILL = 0.05;
    /** 皮带刚起步时允许的丢速，m/s；转起来以后是带速的 {@link Shafting#CREEP}。 */
    private static final double LEAST_CREEP = 0.005;

    /** node 朝 other 的那一面，比 node 自己的轴转得快几倍。 */
    @FunctionalInterface
    public interface Faces<K, N> {
        double ratio(K key, N node, K other);
    }

    /**
     * 一根轴这一秒的账。扭矩按基准转速算，用 {@link Result} 折到各自的轴上。
     *
     * @param sourceWatts  动力源做的功
     * @param potentialWatts 动力源此刻最多给得出的，连皮带那头还余的；带着的机器再要，就从这里来
     * @param loadWatts    机器吃的功
     * @param lossWatts    变成热的
     * @param beltWatts    皮带送进来的（负的是送出去的）
     * @param storedJoules 秒末轴上存着的动能
     * @param inertia      转动惯量，折到基准转速
     * @param push         停着时顶得出的扭矩，连皮带能给的
     * @param hold         停着时要多大扭矩才动得起来
     * @param parts        这根轴上有几个部件
     * @param jammed       齿轮别死了：一圈轴两条路算出来的转速对不上
     */
    public record Line(double sourceWatts, double potentialWatts, double loadWatts, double lossWatts, double beltWatts, double storedJoules,
            double inertia, double push, double hold, int parts, boolean jammed) {
        public static final Line REST = new Line(0, 0, 0, 0, 0, 0, 0, 0, 0, 1, false);

        /** 经过这根轴的功率，W：自己的动力源做的，加上皮带送进来的。 */
        public double throughWatts() {
            return sourceWatts + Math.max(0, beltWatts);
        }
    }

    /**
     * 一个节点这一秒的结果。
     *
     * @param line   它在的那根轴
     * @param gear   它的转速是这根轴基准转速的几倍
     * @param speed  它自己的转速，rad/s
     * @param ratio  转速比额定转速
     * @param torque 它给出或吃掉的扭矩，N·m；停着时是它正在顶的、或要顶过它的那么大。只传动的和没活干的为 0，
     *               关了油汽、反过来拖着轴的动力源为负
     * @param twist  拧着它的扭矩，N·m：它和两边的部件之间传得最大的那一处。停着时是动力源顶出来的那一份
     */
    public record Result(Line line, double gear, double speed, double ratio, double torque, double twist) {
        public static final Result IDLE = new Result(Line.REST, 1, 0, 0, 0, 0);

        /** 不经网络，直接让一台机器按 ratio 倍的额定转速转一秒（测试用）。 */
        public static Result turning(double ratio) {
            return turning(ratio, 0);
        }

        /** 同上，轴上还给它（或它给轴上）watts 瓦，要多少有多少。 */
        public static Result turning(double ratio, double watts) {
            return turning(ratio, watts, Double.POSITIVE_INFINITY);
        }

        /** 同上，轴上最多给得出 potential 瓦。 */
        public static Result turning(double ratio, double watts, double potential) {
            double speed = ratio * Shafting.LINE;
            return new Result(new Line(watts, potential, watts, 0, 0, 0, 0, 1, 0, 2, false), 1, speed, ratio, watts / speed, watts / speed);
        }

        /** 它给出或吃掉的功率，W。 */
        public double watts() {
            return torque * speed;
        }

        /** 停着时顶得出的扭矩，折到这根轴上。 */
        public double push() {
            return line.push / gear;
        }

        /** 停着时要多大扭矩才动得起来，折到这根轴上。 */
        public double hold() {
            return line.hold / gear;
        }

        /** 整根轴的转动惯量，折到这个节点的转速上。 */
        public double inertia() {
            return line.inertia / (gear * gear);
        }

        /** 这一秒别人拖着这根轴的扭矩（机器、摩擦、带走的皮带），折到这个节点上；停着时是起步要顶过的。 */
        public double against() {
            return speed > 0 ? (line.loadWatts + line.lossWatts + Math.max(0, -line.beltWatts)) / speed : hold();
        }

        /** 有力在顶，就是转不动。 */
        public boolean stalled() {
            return speed <= 0 && line.push > 0;
        }
    }

    /** 结算一个网络并把结果写回它的每个节点。 */
    public static <K, N extends PowerNode, E extends PowerLink> void settle(NetworkGraph<K, N, E> graph,
            NetworkGraph.Component<K> component, Faces<K, N> faces) {
        settle(graph, component, faces, key -> true);
    }

    /** @param awake 这个节点能不能干活；不能的只当一段轴跟着转，不出力、不吃功，也不知道结果 */
    public static <K, N extends PowerNode, E extends PowerLink> void settle(NetworkGraph<K, N, E> graph,
            NetworkGraph.Component<K> component, Faces<K, N> faces, Predicate<K> awake) {
        ShaftLayout<K, N> layout = component.cached("trtr:shafts", () -> new ShaftLayout<>(graph, component, faces));
        int count = layout.nodes.size();
        boolean[] works = new boolean[count];
        boolean any = false;
        for (int i = 0; i < count; i++) any |= works[i] = awake.test(layout.keys.get(i));
        if (!any) return;

        // What every part does this second. Asking a part may look at the world, so each is asked once.
        TorqueCurve[] drives = new TorqueCurve[count];
        TorqueCurve[] loads = new TorqueCurve[count];
        Set<K> sources = new HashSet<>();
        int shafts = layout.shafts;
        double[] inertia = new double[shafts], momentum = new double[shafts], drag = new double[shafts], parts = new double[shafts];
        double[] rubs = new double[count];
        for (int i = 0; i < count; i++) {
            N node = layout.nodes.get(i);
            int shaft = layout.shaft[i];
            double gear = layout.gear[i];
            inertia[shaft] += node.inertia() * gear * gear;
            momentum[shaft] += node.inertia() * gear * node.speed();
            rubs[i] = node.drag() * gear;
            drag[shaft] += rubs[i];
            parts[shaft]++;
            if (!works[i]) continue;
            drives[i] = node.drive();
            loads[i] = node.resistance();
            if (drives[i] != null) sources.add(layout.keys.get(i));
        }
        double[] efficiency = layout.efficiency(graph, sources);

        // Parts that were turning apart and now mesh share their momentum, as in any collision; the rest is heat.
        double[] start = new double[shafts], firm = new double[shafts];
        double[] push = new double[shafts], hold = new double[shafts], before = new double[shafts];
        for (int shaft = 0; shaft < shafts; shaft++) {
            start[shaft] = layout.jammed[shaft] ? 0 : momentum[shaft] / inertia[shaft];
            firm[shaft] = STANDSTILL / layout.fastest[shaft];
            hold[shaft] = drag[shaft];
        }
        List<List<Integer>> members = new ArrayList<>();
        for (int shaft = 0; shaft < shafts; shaft++) members.add(new ArrayList<>());
        for (int i = 0; i < count; i++) {
            N node = layout.nodes.get(i);
            before[layout.shaft[i]] += 0.5 * node.inertia() * node.speed() * node.speed();
            if (drives[i] == null && loads[i] == null) continue;
            members.get(layout.shaft[i]).add(i);
            if (drives[i] != null) push[layout.shaft[i]] += drives[i].at(0) * layout.gear[i];
            if (loads[i] != null) hold[layout.shaft[i]] += loads[i].at(0) * layout.gear[i] * node.breakaway() / efficiency[i];
        }

        DoubleUnaryOperator[] resist = new DoubleUnaryOperator[shafts];
        for (int shaft = 0; shaft < shafts; shaft++) {
            if (layout.jammed[shaft]) {
                inertia[shaft] = 1e12; // nothing moves it: whatever belt is on it slips
                resist[shaft] = speed -> 0;
                continue;
            }
            int[] busy = members.get(shaft).stream().mapToInt(Integer::intValue).toArray();
            double rubbing = drag[shaft], still = firm[shaft];
            boolean resting = start[shaft] < still;
            resist[shaft] = tried -> {
                // Friction holds a resting shaft with whatever it takes, up to its limit: a steep ramp up to `still` stands for that.
                double firmness = Math.max(-1, Math.min(1, tried / still)), speed = Math.max(0, tried);
                double sum = rubbing * firmness;
                for (int i : busy) {
                    double gear = layout.gear[i];
                    if (drives[i] != null) sum -= drives[i].at(gear * speed) * gear;
                    if (loads[i] != null) {
                        sum += loads[i].at(gear * speed) * gear / efficiency[i] * firmness * (resting ? layout.nodes.get(i).breakaway() : 1);
                    }
                }
                return sum;
            };
        }
        List<ShaftSolver.Belt> belts = new ArrayList<>();
        for (ShaftLayout.Belt belt : layout.belts) belts.add(hang(layout, belt, start, efficiency));
        double[] speed = ShaftSolver.solve(inertia, start, resist, belts);
        boolean[] holds = new boolean[belts.size()];
        for (int i = 0; i < holds.length; i++) holds[i] = Math.abs(belts.get(i).slip(speed)) <= belts.get(i).creep();
        for (int shaft = 0; shaft < shafts; shaft++) {
            if (layout.jammed[shaft] || speed[shaft] < firm[shaft]) speed[shaft] = 0;
        }
        // A belt that holds stops both its ends.
        for (boolean more = true; more; ) {
            more = false;
            for (int i = 0; i < holds.length; i++) {
                int a = belts.get(i).a(), b = belts.get(i).b();
                if (holds[i] && speed[a] * speed[b] == 0 && speed[a] + speed[b] > 0) {
                    speed[a] = speed[b] = 0;
                    more = true;
                }
            }
        }

        // The books of each shaft, and of each belt.
        double[] given = new double[shafts], taken = new double[shafts], heat = new double[shafts], carried = new double[shafts];
        double[] after = new double[shafts], most = new double[shafts];
        double[] torque = new double[count];
        double[] net = new double[count]; // what each part puts into the shaft beside it, at the shaft's own speed
        double[] leaning = new double[shafts]; // the part of the resting shaft's hold its sources really press against
        for (int shaft = 0; shaft < shafts; shaft++) {
            heat[shaft] = drag[shaft] * speed[shaft];
            leaning[shaft] = layout.jammed[shaft] ? 0 : Math.min(1, push[shaft] / Math.max(1e-9, hold[shaft]));
        }
        for (int i = 0; i < count; i++) {
            int shaft = layout.shaft[i];
            N node = layout.nodes.get(i);
            double own = speed[shaft] * layout.gear[i];
            after[shaft] += 0.5 * node.inertia() * own * own;
            net[i] = speed[shaft] > 0 ? -rubs[i] - node.inertia() * layout.gear[i] * layout.gear[i] * (speed[shaft] - start[shaft]) : -rubs[i] * leaning[shaft];
            if (drives[i] != null) {
                torque[i] = drives[i].at(own);
                net[i] += layout.gear[i] * torque[i];
                most[shaft] += peak(drives[i], node.ratedSpeed());
                if (torque[i] >= 0) given[shaft] += torque[i] * own;
                else heat[shaft] -= torque[i] * own; // an engine with its throttle shut drags on the shaft
            }
            if (loads[i] != null) {
                double pull = loads[i].at(own) * (start[shaft] < firm[shaft] ? node.breakaway() : 1);
                double useful = speed[shaft] > 0 ? pull * own : 0;
                if (drives[i] == null) torque[i] = pull;
                net[i] -= layout.gear[i] * pull / efficiency[i] * (speed[shaft] > 0 ? 1 : leaning[shaft] * (start[shaft] < firm[shaft] ? 1 : node.breakaway()));
                taken[shaft] += useful;
                heat[shaft] += useful * (1 / efficiency[i] - 1);
            }
        }
        double[] slip = new double[belts.size()], rubbed = new double[belts.size()];
        for (int i = 0; i < belts.size(); i++) {
            ShaftSolver.Belt belt = belts.get(i);
            slip[i] = belt.slip(speed);
            double force = belt.force(slip[i]);
            double from = force * belt.radiusA() * speed[belt.a()], to = force * belt.radiusB() * speed[belt.b()];
            rubbed[i] = from - to;
            net[layout.belts.get(i).from()] -= force * belt.radiusA() * (force > 0 ? belt.leavingA() : 1);
            net[layout.belts.get(i).to()] += force * belt.radiusB() * (force < 0 ? belt.leavingB() : 1);
            carried[belt.a()] -= from;
            carried[belt.b()] += to;
            if (force > 0) heat[belt.a()] += from * (belt.leavingA() - 1);
            else heat[belt.b()] -= to * (belt.leavingB() - 1);
            push[belt.b()] += speed[belt.a()] > 0 ? belt.pull() * belt.radiusB() : 0;
            push[belt.a()] += speed[belt.b()] > 0 ? belt.pull() * belt.radiusA() : 0;
        }
        double[] through = new double[shafts];
        for (int i = 0; i < belts.size(); i++) {
            // Over a belt comes what it brings now, and as much more as its far end has to spare and its grip allows.
            ShaftSolver.Belt belt = belts.get(i);
            double brings = belt.force(slip[i]) * belt.radiusB() * speed[belt.b()];
            int from = brings >= 0 ? belt.a() : belt.b(), to = brings >= 0 ? belt.b() : belt.a();
            double grip = belt.pull() * Math.min(belt.radiusA() * speed[belt.a()], belt.radiusB() * speed[belt.b()]);
            through[to] += Math.abs(brings) + Math.min(Math.max(0, most[from] - given[from]), Math.max(0, grip - Math.abs(brings)));
        }
        double[] twist = twisting(layout, net);
        Line[] lines = new Line[shafts];
        for (int shaft = 0; shaft < shafts; shaft++) {
            // What meshing and stopping took out of the turning masses is heat too.
            heat[shaft] += Math.max(0, given[shaft] + carried[shaft] - taken[shaft] - heat[shaft] - (after[shaft] - before[shaft]));
            lines[shaft] = new Line(given[shaft], most[shaft] + through[shaft], taken[shaft], heat[shaft], carried[shaft], after[shaft],
                    layout.jammed[shaft] ? 0 : inertia[shaft], push[shaft], hold[shaft],
                    (int) parts[shaft], layout.jammed[shaft]);
        }

        // All speeds first: an endpoint may change the world, and so the graph, while it works.
        double[] angle = new double[shafts];
        for (int i = count - 1; i >= 0; i--) angle[layout.shaft[i]] = layout.nodes.get(i).angle() / layout.gear[i] + speed[layout.shaft[i]];
        for (int i = 0; i < count; i++) {
            layout.nodes.get(i).spin(speed[layout.shaft[i]] * layout.gear[i], angle[layout.shaft[i]] * layout.gear[i]);
        }
        for (int i = 0; i < belts.size(); i++) {
            ShaftLayout.Belt ends = layout.belts.get(i);
            boolean slipping = Math.abs(slip[i]) > belts.get(i).creep();
            if (works[ends.from()]) layout.nodes.get(ends.from()).beltRan(slip[i], rubbed[i], slipping);
            if (works[ends.to()]) layout.nodes.get(ends.to()).beltRan(-slip[i], rubbed[i], slipping);
        }
        // How it twists to and fro on top of that: every part hears of it before it does its second's work.
        double[] own = new double[count], viscous = new double[count];
        for (int i = 0; i < count; i++) {
            own[i] = speed[layout.shaft[i]] * layout.gear[i];
            // An oil film drags in proportion to speed; so, near enough, does a dynamo or a fan. An engine's governor is too slow to answer.
            if (own[i] > 0) viscous[i] = (rubs[i] / layout.gear[i] + (loads[i] != null && drives[i] == null ? Math.abs(torque[i]) : 0)) / own[i];
        }
        boolean jammed = false;
        for (boolean each : layout.jammed) jammed |= each;
        if (!jammed) component.cached("trtr:sway", () -> new ShaftSway(layout)).second(layout, own, torque, viscous);
        for (int i = 0; i < count; i++) {
            N node = layout.nodes.get(i);
            if (!works[i] || graph.node(layout.keys.get(i)) != node) continue;
            node.settled(new Result(lines[layout.shaft[i]], layout.gear[i], own[i], own[i] / node.ratedSpeed(), torque[i],
                    layout.jammed[layout.shaft[i]] ? 0 : twist[i] / layout.gear[i]));
        }
    }

    /**
     * 这串东西自己扭起来每秒过几弧度，慢的在前，到 top 为止（{@link com.trtr.process.Torsion#natural}）。一转推 n 下的机器，
     * 转速到了它的 1/n 就合上拍。只看轴和轮子，停着也算得出，没装动力也算得出。
     */
    public static <K, N extends PowerNode, E extends PowerLink> List<Double> natural(NetworkGraph<K, N, E> graph, NetworkGraph.Component<K> component,
            Faces<K, N> faces, double top) {
        ShaftLayout<K, N> layout = component.cached("trtr:shafts", () -> new ShaftLayout<>(graph, component, faces));
        return component.cached("trtr:sway", () -> new ShaftSway(layout)).natural(top);
    }

    /**
     * 每个部件被拧着多大的劲，按基准转速算：从轴的末梢往回走，走到哪儿，那一处传着的就是它后面所有部件合起来差的那一份。
     * 一圈绕回来的两条路分不清各担多少，都算在走到它的那一条上。
     */
    private static double[] twisting(ShaftLayout<?, ?> layout, double[] net) {
        double[] carried = net.clone(), twist = new double[net.length];
        for (int step = net.length - 1; step >= 0; step--) {
            int at = layout.order[step], towards = layout.parent[at];
            if (towards < 0) continue;
            twist[at] = Math.max(twist[at], Math.abs(carried[at]));
            twist[towards] = Math.max(twist[towards], Math.abs(carried[at]));
            carried[towards] += carried[at];
        }
        return twist;
    }

    /** 这台动力源在它合用的转速上最多出多少功率：额定转速以下隔四分之一看一处，风小的风车合用的转速低。 */
    private static double peak(TorqueCurve drive, double rated) {
        double best = 0;
        for (int quarter = 1; quarter <= 4; quarter++) best = Math.max(best, drive.at(rated * quarter / 4) * rated * quarter / 4);
        return best;
    }

    private static <K, N extends PowerNode> ShaftSolver.Belt hang(ShaftLayout<K, N> layout, ShaftLayout.Belt belt, double[] start,
            double[] efficiency) {
        int a = belt.from(), b = belt.to();
        N from = layout.nodes.get(a), to = layout.nodes.get(b);
        double radiusA = from.beltRadius() * layout.gear[a], radiusB = to.beltRadius() * layout.gear[b];
        double running = Math.max(radiusA * start[layout.shaft[a]], radiusB * start[layout.shaft[b]]);
        return new ShaftSolver.Belt(layout.shaft[a], layout.shaft[b], radiusA, radiusB, Math.min(from.beltPull(), to.beltPull()),
                Math.max(LEAST_CREEP, Shafting.CREEP * running), 1 / efficiency[a], 1 / efficiency[b]);
    }

    private PowerSettlement() {}
}
