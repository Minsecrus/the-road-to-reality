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
    /** 轴承座振动的速度，有效值。 */
    VIBRATION("mm/s"),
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
    RADIATION("µSv/h"),
    /** 一格地（1 m²，耕层）里庄稼用得上的氮、磷、钾。插一支表量不出来，要取土样化验。 */
    NITROGEN("mol/m²", true),
    PHOSPHORUS("mol/m²", true),
    POTASSIUM("mol/m²", true),
    /** 土壤浸出液的电导率：盐重不重，和酸碱是两回事。 */
    SALINITY("dS/m", true),
    /** 漏到地里去的电流。来去两根线差多少，要穿在漏电继电器的铁芯里才量得出。 */
    LEAKAGE("mA");

    /** 一个大气压，kPa（国际计量大会 1954 年定的 101325 Pa）。 */
    public static final double ATM_KPA = 101.325;

    public final String unit;
    /** 只有取样化验才知道；装在现场的表、传感器、调节器不提供这一项。 */
    public final boolean laboratory;

    Quantity(String unit) {
        this(unit, false);
    }

    Quantity(String unit, boolean laboratory) {
        this.unit = unit;
        this.laboratory = laboratory;
    }

    /** 现场的仪表量得了的全部。 */
    public static java.util.List<Quantity> onSite() {
        return java.util.Arrays.stream(values()).filter(quantity -> !quantity.laboratory).toList();
    }
}
