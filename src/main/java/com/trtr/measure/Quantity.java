package com.trtr.measure;

/**
 * 量得出来的量和它的单位（docs/057）。手持仪器、表头、红石传感器、调节器和记录纸读的都是这一份，
 * 差别只在仪器自己的量程、精度、快慢和误差。
 */
public enum Quantity {
    TEMPERATURE("K"),
    /** 高出大气压的表压。 */
    PRESSURE("kPa"),
    /** 占容量的百分数。 */
    LEVEL("%"),
    FLOW("L/s"),
    /** 轴速。 */
    SPEED("r/min"),
    TORQUE("N·m"),
    POWER("W"),
    /** 累计的功、电和热。 */
    ENERGY("J"),
    VOLTAGE("V"),
    CURRENT("A"),
    FREQUENCY("Hz"),
    MASS("kg"),
    DENSITY("g/cm³"),
    ACIDITY("pH"),
    /** 浑浊度，按悬浮物算。 */
    TURBIDITY("mg/L"),
    HUMIDITY("%"),
    RADIATION("µSv/h");

    /** 一个大气压，kPa（国际计量大会 1954 年定的 101325 Pa）。 */
    public static final double ATM_KPA = 101.325;

    public final String unit;

    Quantity(String unit) {
        this.unit = unit;
    }
}
