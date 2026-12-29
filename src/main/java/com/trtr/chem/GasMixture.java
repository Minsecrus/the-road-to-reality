package com.trtr.chem;

/**
 * 一个容积里的气体（docs/014 计量、018「气体」）：各组分 mol、容积（格 = m³）、温度。不可变。
 * 压力按理想气体：293 K、1 atm 下每格 40 mol。
 */
public record GasMixture(Mixture gases, double volumeBlocks, double temperatureK) {
    public static final double MOL_PER_BLOCK = 40;

    public static GasMixture empty(double volumeBlocks) {
        return new GasMixture(Mixture.empty(Heat.AMBIENT_K), volumeBlocks, Heat.AMBIENT_K);
    }

    public double moles() {
        return gases.totalMoles();
    }

    /** 压力 atm。 */
    public double pressureAtm() {
        return volumeBlocks <= 0 ? 0 : moles() / (MOL_PER_BLOCK * volumeBlocks) * temperatureK / Heat.AMBIENT_K;
    }

    /** 某组分的浓度 mol/格。 */
    public double concentration(Substance gas) {
        return volumeBlocks <= 0 ? 0 : gases.amountOf(gas) / volumeBlocks;
    }

    /** 在压力上限 atm 之内还能装多少 mol。 */
    public double room(double maxPressureAtm) {
        double capacity = MOL_PER_BLOCK * volumeBlocks * maxPressureAtm * Heat.AMBIENT_K / temperatureK;
        return Math.max(0, capacity - moles());
    }

    public GasMixture plus(Mixture added) {
        return new GasMixture(gases.plusAll(added), volumeBlocks, temperatureK);
    }

    public GasMixture plus(Substance gas, double moles) {
        return new GasMixture(gases.plus(gas, moles), volumeBlocks, temperatureK);
    }

    /** 按比例取出 mol；返回取出的那部分。剩下的用 {@link #minus}。 */
    public Mixture take(double moles) {
        double total = moles();
        return total <= 0 ? Mixture.empty(temperatureK) : gases.scaled(Math.min(1, Math.max(0, moles) / total));
    }

    public GasMixture minus(Mixture taken) {
        Mixture rest = gases;
        for (var entry : taken.asMap().entrySet()) {
            rest = rest.plus(entry.getKey(), -entry.getValue());
        }
        return new GasMixture(rest, volumeBlocks, temperatureK);
    }
}
