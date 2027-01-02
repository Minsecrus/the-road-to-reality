package com.trtr.process;

/**
 * 饱和蒸汽的性质，和它在管网里怎么走（docs/059）。纯数值，不依赖 Minecraft。
 *
 * <p>汽的多少按潜热记，J，和锅炉、蒸锅同一本账（{@link Solutions#VAPORISATION_J_PER_MB}）：一毫桶水变成的汽不论几个大气压都是这么多，
 * 凝下来的水是一百度。压力只决定它有多烫、还做得出多少功、挤在多细的管子里走得动。压力一律是绝对压力，atm；表压 = 它减一。
 */
public final class Steam {
    /** 压力为 atm 的饱和蒸汽有多烫，K（Antoine 公式，99～374 °C 那一段的系数）。 */
    public static double saturationK(double atm) {
        return 273.15 + 1810.94 / (8.14019 - Math.log10(760 * Math.max(1e-3, atm))) - 244.485;
    }

    /** 反过来：kelvin 度的水顶着多大的汽压，atm。 */
    public static double saturationAtm(double kelvin) {
        return Math.pow(10, 8.14019 - 1810.94 / (kelvin - 273.15 + 244.485)) / 760;
    }

    /**
     * 一千克饱和蒸汽从 hotK 膨胀到 coldK，最多做多少功，kJ。温熵图上的那块面积：一个矩形（潜热那一段是卡诺循环），
     * 加上边上水受热的那个三角。十六个大气压到真空冷凝器约七百，到 1.5 个大气压的乏汽管约四百：这差的一截就是拿去供热的代价。
     */
    public static double work(double hotK, double coldK) {
        if (hotK <= coldK) return 0;
        double latent = 2257 * Math.pow((647 - hotK) / (647 - 373), 0.38); // Watson
        double drop = hotK - coldK;
        return latent * drop / hotK + 4.3 * (drop - coldK * Math.log(hotK / coldK));
    }

    // ---- 管子

    /** 汽的密度约同压力成正比：一个大气压 0.59 kg/m³。 */
    private static final double DENSITY_PER_PA = 0.59 / 101_325;
    private static final double POWER = 1.852;
    /** 这么多瓦的汽，当作水走管子时每秒多少毫桶：把千克当作立方米，折进 {@link PipeFlow} 的单位。 */
    private static final double FLOW_PER_WATT = WaterScale.mbPerSecond(1) / (1e6 * Solutions.VAPORISATION_J_PER_MB / 1000);

    /**
     * 汽压折成的“水头”。摩擦损失的水头跟体积流量的 1.852 次方走，汽越往前压力越低、胀得越大、走得越快；
     * 把这件事沿着管子积起来，两头压力的 1.852 次方之差就同质量流量的 1.852 次方成正比，于是 {@link PipeFlow.Net} 原样可用。
     */
    static double head(double atm) {
        return Math.pow(atm * 101_325, POWER) / (POWER * 9.81) * Math.pow(DENSITY_PER_PA, POWER - 1);
    }

    static double atm(double head) {
        return head <= 0 ? 0 : Math.pow(head * POWER * 9.81 / Math.pow(DENSITY_PER_PA, POWER - 1), 1 / POWER) / 101_325;
    }

    /** 供汽的一头：压力 atm，这一秒至多 watts。 */
    public record Feed(int node, double atm, double watts) {}

    /**
     * 用汽的一头：压力到 atm 以上才进得去，至多要 watts。wattsPerK 大于零的是冷的面（暖气片、盘管、光着的管壁）：
     * 汽在上面凝，凝多快看汽比 coldK 热多少，压力高一点就多凝一点。
     */
    public record Load(int node, double atm, double watts, double wattsPerK, double coldK) {
        double wanted(double here) {
            if (here <= atm) return 0;
            return wattsPerK <= 0 ? watts : Math.min(watts, wattsPerK * Math.max(0, saturationK(here) - coldK));
        }
    }

    /** 两个节点之间的一段管，阻力用 {@link PipeFlow.Bore#resistance}；堵死的是无穷大。 */
    public record Pipe(int from, int to, double resistance) {}

    /** 各节点的压力，各个供汽、用汽的实际走了多少瓦。 */
    public record Flow(double[] atm, double[] fed, double[] taken) {}

    private static final int ROUNDS = 40;

    /**
     * 解一张汽网。供汽的像一只有限度的锅炉：要得少，压力就顶得住；要得多过它给得出的，压力往下掉，掉到用得起的那么多为止。
     * 用汽的像一只自动阀：只放进自己要的。两头都当作一段粗细会变的管，来回修几遍。
     */
    public static Flow solve(int nodes, java.util.List<Pipe> pipes, java.util.List<Feed> feeds, java.util.List<Load> loads) {
        double top = feeds.stream().mapToDouble(Feed::atm).max().orElse(0);
        double[] atm = new double[nodes], fed = new double[feeds.size()], taken = new double[loads.size()];
        if (top <= 0) return new Flow(atm, fed, taken);
        boolean[] reached = new boolean[nodes]; // a part cut off by a shut valve has no pressure of its own
        for (Feed feed : feeds) reached[feed.node] |= feed.watts > 0;
        for (boolean more = true; more;) {
            more = false;
            for (Pipe pipe : pipes) {
                if (Double.isInfinite(pipe.resistance) || reached[pipe.from] == reached[pipe.to]) continue;
                reached[pipe.from] = reached[pipe.to] = more = true;
            }
        }
        java.util.Arrays.fill(atm, top);
        double[] through = new double[feeds.size()], into = new double[loads.size()];
        // A feed starts out as an orifice that costs it a fiftieth of its pressure at full flow: near enough to find the rest from.
        for (int i = 0; i < through.length; i++) through[i] = feeds.get(i).watts <= 0 ? LOOSE : resist(0.02 * head(feeds.get(i).atm), feeds.get(i).watts);
        for (int i = 0; i < into.length; i++) {
            Load load = loads.get(i);
            into[i] = reached[load.node] ? resist(head(top) - head(load.atm), load.wanted(top)) : Double.POSITIVE_INFINITY;
        }
        for (int round = 0; round < ROUNDS; round++) {
            PipeFlow.Net net = new PipeFlow.Net();
            for (int i = 0; i < nodes; i++) if (reached[i]) net.joint(); else net.fixed(0);
            for (Pipe pipe : pipes) if (!Double.isInfinite(pipe.resistance)) net.pipe(pipe.from, pipe.to, pipe.resistance, 0, false);
            int[] in = new int[through.length], out = new int[into.length];
            for (int i = 0; i < in.length; i++) in[i] = feeds.get(i).watts <= 0 ? -1 : net.pipe(net.fixed(head(feeds.get(i).atm)), feeds.get(i).node, through[i], 0, true);
            for (int i = 0; i < out.length; i++) out[i] = Double.isInfinite(into[i]) ? -1 : net.pipe(loads.get(i).node, net.fixed(head(loads.get(i).atm)), into[i], 0, true);
            net.solve();
            double moved = 0;
            for (int i = 0; i < nodes; i++) {
                double now = Math.min(top, atm(net.head(i)));
                moved = Math.max(moved, Math.abs(now - atm[i]));
                atm[i] = now;
            }
            for (int i = 0; i < in.length; i++) {
                Feed feed = feeds.get(i);
                fed[i] = in[i] < 0 ? 0 : Math.max(0, net.flow(in[i])) / FLOW_PER_WATT;
                if (in[i] < 0) continue;
                double next = resist(Math.max(1e-4 * head(feed.atm), head(feed.atm) - net.head(feed.node)), feed.watts);
                moved = Math.max(moved, fed[i] > feed.watts * 1.001 ? 1 : 0);
                through[i] = Math.pow(through[i], 0.2) * Math.pow(next, 0.8);
            }
            for (int i = 0; i < out.length; i++) {
                Load load = loads.get(i);
                taken[i] = out[i] < 0 ? 0 : Math.max(0, net.flow(out[i])) / FLOW_PER_WATT;
                if (reached[load.node]) into[i] = resist(head(atm[load.node]) - head(load.atm), load.wanted(atm[load.node]));
            }
            for (int i = 0; i < nodes; i++) if (!reached[i]) atm[i] = 0;
            if (round > 2 && moved < 1e-4) break;
        }
        // What the rounds left over: nobody gives more than he has, and no more is taken than was given.
        double given = 0, allowed = 0;
        for (int i = 0; i < fed.length; i++) {
            given += fed[i];
            fed[i] = Math.min(fed[i], feeds.get(i).watts);
            allowed += fed[i];
        }
        if (given > 0) for (int i = 0; i < taken.length; i++) taken[i] *= allowed / given;
        return new Flow(atm, fed, taken);
    }

    private static final double LOOSE = 1e-9;

    private static double resist(double drop, double watts) {
        return watts <= 1e-3 ? Double.POSITIVE_INFINITY : Math.max(LOOSE, drop / Math.pow(watts * FLOW_PER_WATT, POWER));
    }

    private Steam() {}
}
