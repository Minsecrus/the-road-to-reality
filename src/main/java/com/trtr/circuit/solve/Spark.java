package com.trtr.circuit.solve;

/**
 * 火花发射机。感应圈把电容充到打火，间隙一通，电荷就在线圈和天线里来回荡，几下就停：一声“嗒”铺在很宽的一片频率上。
 * 荡的次数越多越窄。把间隙合上等于往静止的电路里加一个阶跃电压，所以每声辐射多少、铺多宽，扫一遍频率就算得出（Parseval）。
 */
public final class Spark {
    /** 打着以后间隙的电阻，Ω。 */
    static final double ARC_OHMS = 2;
    /** 间隙打火的电压：球头之间三四毫米。 */
    public static final double GAP_VOLTS = 1e4;
    /** 锤式断续器每秒断这么多次；再慢就听不成音了。 */
    public static final double MOST_SPARKS = 100, LEAST_SPARKS = 10;
    /** 感应圈的效率。 */
    private static final double COIL_EFFICIENCY = 0.5;
    private static final double LOWEST = 3e4, HIGHEST = 3e7;

    /**
     * hertz：能量最集中的频率。halfWidth：左右各多宽收住一半的能量。sparks：每秒几个火花。
     * volts：打火时的电压，电容太大时充不到 {@link #GAP_VOLTS}。
     */
    public record Report(double hertz, double halfWidth, double radiatedWatts, double sparks, double volts) {
        public static final Report NONE = new Report(0, 0, 0, 0, 0);
    }

    /** gap 是接在间隙两端的电阻（断开着），charger 是接在同样两端、内阻很大的一伏电源。coilWatts：感应圈吃多少功率。 */
    public static Report analyse(Network net, Aerial aerial, Aerial.Port port, int gap, int charger, double coilWatts) {
        Solver still = new Solver(net);
        net.setVolts(charger, 1);
        // A coil straight across the gap keeps it from charging at all.
        if (!still.operate() || still.sourceCurrent(charger) > 0.1 * net.sources.get(charger).siemens) return Report.NONE;
        // The energy stored at one volt across the gap.
        double stored = 0;
        for (Network.Capacitor it : net.capacitors) {
            double volts = still.volts(it.p()) - still.volts(it.n());
            stored += 0.5 * it.farads() * volts * volts;
        }
        if (stored <= 0) return Report.NONE;
        // The same source now drives the closed gap: one volt behind the arc.
        net.setVolts(charger, 0);
        net.setSignal(charger, 1);
        net.setSourceOhms(charger, ARC_OHMS);
        net.setResistance(gap, Network.OPEN);
        int points = 1200;
        double ratio = Math.pow(HIGHEST / LOWEST, 1.0 / points), total = 0, best = 0, peak = 0;
        double[] energy = new double[points];
        double f = LOWEST;
        for (int k = 0; k < points; k++, f *= ratio) {
            double omega = 2 * Math.PI * f;
            net.setSourceOhms(port.source(), aerial.ohms(f));
            double current = still.coilAmplitude(still.respond(omega), port.coil());
            double density = current * current * aerial.radiationOhms(f) / (omega * omega);
            energy[k] = density * omega * Math.log(ratio) / Math.PI;
            total += energy[k];
            if (density > best) {
                best = density;
                peak = f;
            }
        }
        if (total <= 0) return Report.NONE;
        int middle = (int) Math.round(Math.log(peak / LOWEST) / Math.log(ratio)), reach = 0;
        double inside = energy[middle];
        while (inside < total / 2 && reach < points) {
            reach++;
            if (middle - reach >= 0) inside += energy[middle - reach];
            if (middle + reach < points) inside += energy[middle + reach];
        }
        double sparks = Math.min(MOST_SPARKS, coilWatts * COIL_EFFICIENCY / (stored * GAP_VOLTS * GAP_VOLTS)), volts = GAP_VOLTS;
        if (sparks < LEAST_SPARKS) {
            sparks = LEAST_SPARKS;
            volts = Math.sqrt(coilWatts * COIL_EFFICIENCY / (stored * LEAST_SPARKS));
        }
        return new Report(peak, Math.max(peak * (Math.pow(ratio, Math.max(1, reach)) - 1), 0.002 * peak),
                sparks * total * volts * volts, sparks, volts);
    }

    private Spark() {}
}
