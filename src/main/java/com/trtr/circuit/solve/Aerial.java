package com.trtr.circuit.solve;

/**
 * 一副天线，一头接在机器上，另一头悬空。height 是等效高度，m：顶上横着拉一段（顶负载），电流一路都大，等效高度就接近真高；
 * 光竖着一根只有一半。length 是导线总长。比波长短得多，所以用集中的电容、电感和电阻来代替。
 */
public record Aerial(double height, double length) {
    /** 细导线离地十来米：每米对地 6 pF，自感 1.9 μH（2πε0 / ln(2h/a)，a = 1.5 mm）。 */
    private static final double FARADS_PER_METRE = 6e-12, HENRIES_PER_METRE = 1.9e-6;
    /** 地线和土壤的电阻，Ω。当年陆上小台埋一块铜板，多在 10～50 之间。 */
    public static final double EARTH_OHMS = 20;
    private static final double LIGHT = 299792458.0;

    public static final Aerial NONE = new Aerial(0, 0);

    public boolean exists() {
        return length > 0;
    }

    public double farads() {
        return FARADS_PER_METRE * Math.max(length, 0.5);
    }

    /** 末端悬空，电流往梢上减到零，自感只算得到三分之一。 */
    public double henries() {
        return HENRIES_PER_METRE * Math.max(length, 0.5) / 3;
    }

    /** 不加线圈时自己在哪个频率上谐振，Hz。 */
    public double naturalHertz() {
        return 1 / (2 * Math.PI * Math.sqrt(farads() * henries()));
    }

    /** 辐射电阻，Ω：160 π² (h/λ)²；到四分之一波长的 37 Ω 为止。 */
    public double radiationOhms(double hertz) {
        double waves = height * hertz / LIGHT;
        return Math.min(37, 160 * Math.PI * Math.PI * waves * waves);
    }

    public double ohms(double hertz) {
        return EARTH_OHMS + radiationOhms(hertz);
    }

    /** source：接收时来波在里面感应的电动势；coil：天线电流。 */
    public record Port(int source, int coil) {}

    /** 接到电路的一个节点上。 */
    public Port attach(Network net, int node) {
        int low = net.node(), high = net.node();
        int source = net.source(low, Network.GROUND, 0, ohms(1e6));
        int coil = net.coil(low, high, henries(), 0.01);
        net.capacitor(high, node, farads());
        return new Port(source, coil);
    }
}
