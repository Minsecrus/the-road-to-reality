package com.trtr.network;

/**
 * 线上是什么电：电压和频率，频率 0 就是直流。
 *
 * <p>交流取代直流只有一个理由：变压器能把它升上去再送。功率一定，电压升十倍，电流就是十分之一，线损是百分之一。
 */
public record ElectricSupply(double volts, double hertz) {
    /** 用电器的电压。早期的直流电网和电灯就是 110 V。 */
    public static final double LOW_VOLTS = 110;
    public static final ElectricSupply DC = new ElectricSupply(LOW_VOLTS, 0);
    /** 电压差这么多以内算同一种电。 */
    private static final double TOLERANCE = 0.2;

    public boolean alternating() {
        return hertz > 0;
    }

    public boolean near(double volts) {
        return Math.abs(this.volts - volts) <= TOLERANCE * volts;
    }

    /** 能不能并在一张网上：都是直流或都是交流，电压相近。频率和相位由并网那一步管（electric.Synchronism）。 */
    public boolean matches(ElectricSupply other) {
        return alternating() == other.alternating() && near(other.volts);
    }
}
