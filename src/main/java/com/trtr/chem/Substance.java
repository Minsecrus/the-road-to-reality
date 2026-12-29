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
