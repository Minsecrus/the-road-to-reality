package com.trtr.chem;

/**
 * 物质：由数据定义（ADR-003）。等价性按 id 判定。
 *
 * @param id          注册 id，如 "calcium_carbonate"
 * @param formula     化学式
 * @param meltK       熔点 K（未知为 Double.NaN）
 * @param boilK       沸点 K（未知为 Double.NaN）
 * @param colorTint   染色（通用物品/流体贴图用），0xRRGGBB
 * @param density     密度 g/cm³（气体或未知为 Double.NaN），重力选矿用
 */
public record Substance(String id, Formula formula, double meltK, double boilK, int colorTint, double density) {

    public Substance(String id, Formula formula, double meltK, double boilK, int colorTint) {
        this(id, formula, meltK, boilK, colorTint, Double.NaN);
    }

    public double molarMass() {
        return formula.molarMass();
    }

    public enum Phase { SOLID, LIQUID, GAS }

    public Phase phaseAt(double temperatureK) {
        if (!Double.isNaN(boilK) && temperatureK >= boilK) {
            return Phase.GAS;
        }
        if (!Double.isNaN(meltK) && temperatureK >= meltK) {
            return Phase.LIQUID;
        }
        return Phase.SOLID;
    }

    /**
     * 摩尔定压热容，J/(mol·K)。固体和熔体用柯普规则：各原子的热容相加（Perry 化工手册的原子值）；
     * 碳酸钙算得 83.4，实测约 83.5，铜 25.9 对 24.5。气体按分子大小取常温附近的值。水的三态差得多，单列实测值。
     * 不含熔化热和汽化热：那是相变时另付的。
     */
    public double heatCapacity(double temperatureK) {
        Phase phase = phaseAt(temperatureK);
        if (id.equals("water")) return phase == Phase.SOLID ? 37.7 : phase == Phase.LIQUID ? 75.3 : 33.6;
        int count = 0;
        double sum = 0;
        for (var atom : formula.atoms().entrySet()) {
            count += atom.getValue();
            sum += atom.getValue() * switch (atom.getKey()) {
                case C -> 7.5;
                case H -> 9.6;
                case B -> 11.3;
                case SI -> 15.9;
                case O -> 16.7;
                case F -> 20.9;
                case P, S -> 22.6;
                default -> 25.9;
            };
        }
        return phase != Phase.GAS ? sum : count == 1 ? 20.8 : count == 2 ? 29.1 : 37.4;
    }

    /**
     * 熔化热，J/mol。水、硅石、铜、铁列实测值，其余按经验律：无机物每个原子的熔化熵约 9.5 J/(mol·K)（理查兹律，
     * 铝算得 8.9 kJ，实测 10.7；食盐 20 对 28），有机物一个分子约 56.5（瓦尔登律）。没有熔点的返回 0。
     */
    public double fusionJoules() {
        if (Double.isNaN(meltK)) return 0;
        return switch (id) {
            case "water" -> 6_010;
            case "silica" -> 9_600;
            case "copper" -> 13_260;
            case "iron" -> 13_810;
            default -> {
                var atoms = formula.atoms();
                boolean organic = atoms.containsKey(Element.C) && atoms.containsKey(Element.H);
                yield meltK * (organic ? 56.5 : 9.5 * atoms.values().stream().mapToInt(Integer::intValue).sum());
            }
        };
    }

    /** 沸点上的汽化热，J/mol。水 40.7 kJ（实测），其余按特鲁顿律，汽化熵 88 J/(mol·K)。没有沸点的返回 0。 */
    public double vaporisationJoules() {
        return id.equals("water") ? 40_660 : Double.isNaN(boilK) ? 0 : 88 * boilK;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Substance substance && substance.id.equals(id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id;
    }
}
