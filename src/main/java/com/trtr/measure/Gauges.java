package com.trtr.measure;

import java.util.List;

/** 现成的几种仪器。手上拿的各有一种量程；装在设备上的表每种量有几档，量程越小分得越细，超了就顶到头。 */
public final class Gauges {
    /**
     * 水银温度计。汞在 234 K 凝固、630 K 沸腾，所以只在中间有读数；分度 1 K，抄一次差半度上下。
     * 毛细管粗细不匀、零点没定准，整支差上一两度是常事。
     */
    public static final Gauge THERMOMETER = new Gauge(240, 630, 1, 0.4, 1.5);
    /** 热电偶高温计：毫伏表的指针细分到 5 K；冷端不在冰点上，零点就差出来几度到十几度。 */
    public static final Gauge PYROMETER = new Gauge(250, 2000, 5, 3, 8);
    /** 比重计：浮在液面上读颈上的刻度，弯月面看高看低差半格。 */
    public static final Gauge HYDROMETER = new Gauge(0.6, 2, 0.01, 0.003, 0.006);
    /**
     * 测功仪（莫兰，1830 年代）：夹在轴上，弹簧被轴上的劲拧开多少，笔就画多高，蜗轮同时数着转了几圈。转速、扭矩各有一把尺，
     * 两样相乘就是功率。
     */
    public static final Gauge REVOLUTIONS = new Gauge(0, 2000, 1, 0.3, 0);
    public static final Gauge TORSION = new Gauge(0, 20_000, 1, 0.5, 0);
    /**
     * 千分尺，读微米：Palmer 1848 年的做法，一根半毫米螺距的细丝杠转一圈分五十格，分度 0.01 mm；拧得松紧不匀差几微米，
     * 合拢时零线对不齐也差几微米，拿量规（标准尺寸）对一次就准了。
     */
    public static final Gauge MICROMETER = new Gauge(0, 25_000, 10, 3, 6);
    /** 夹在线上、并在线间的手携电表：2.5 级，零点靠表盖上的调零螺丝。 */
    public static final Gauge AMMETER = new Gauge(0, 3000, 0.1, 0.05, 0);
    public static final Gauge VOLTMETER = new Gauge(0, 15_000, 1, 0.3, 0);

    /** 各种量在表盘上的几档量程，从小到大。第一档是放上去时默认的那一档。 */
    public static List<Gauge> dials(Quantity quantity) {
        return switch (quantity) {
            // 热电偶（镍铬、铂铑），电阻温度计（铂丝，冷库里用），光学高温计（钨丝隐灭式，电弧炉里用）。
            case TEMPERATURE -> List.of(dial(273, 1873), dial(173, 473), dial(1000, 3800));
            // 最后一档是微压表：一米深的水只有十千帕。
            case PRESSURE -> dials(200, 1000, 4000, 25_000, 20);
            case LEVEL, HUMIDITY -> dials(100);
            // 管子里一秒几十毫升，河里、坝后一秒几吨。
            case FLOW -> dials(0.1, 1, 10, 100, 1000, 10_000);
            case SPEED -> dials(100, 400, 1500, 6000);
            case TORQUE -> dials(100, 1000, 10_000, 100_000);
            // 动圈拾振器（1930 年代）：线圈挂在弹簧上，壳子跟着轴承座抖，感出来的电压正比于速度。
            case VIBRATION -> dials(5, 20, 100);
            case POWER -> dials(1000, 10_000, 100_000, 1_000_000);
            case ENERGY -> dials(1e5, 1e6, 1e7, 1e8);
            case VOLTAGE -> dials(150, 600, 3000, 15_000);
            case CURRENT -> dials(15, 100, 600, 3000);
            case FREQUENCY -> List.of(dial(45, 55), dial(0, 75));
            case LEAKAGE -> dials(100, 1000, 10_000);
            case MASS -> dials(100, 1000, 10_000, 100_000);
            case DENSITY -> List.of(dial(1, 2), dial(0.6, 1.1));
            case ACIDITY -> dials(14);
            case TURBIDITY -> dials(100, 1000, 10_000);
            case RADIATION -> dials(10, 1000, 100_000);
            // 土样浸提后比色、滴定：重复化验差百分之二三，少的时候差一个最小分度。
            case NITROGEN -> List.of(new Gauge(0, 20, 0.05, 0.05, 0));
            case PHOSPHORUS -> List.of(new Gauge(0, 5, 0.005, 0.004, 0));
            case POTASSIUM -> List.of(new Gauge(0, 20, 0.02, 0.03, 0));
            case SALINITY -> List.of(new Gauge(0, 200, 0.1, 0.05, 0));
        };
    }

    private static List<Gauge> dials(double... tops) {
        return java.util.Arrays.stream(tops).mapToObj(top -> dial(0, top)).toList();
    }

    /** 表盘一类的仪表大约是 0.5 级：满量程的二百五十分之一看得出来，再细就是指针的粗细了。 */
    private static Gauge dial(double low, double high) {
        return new Gauge(low, high, nice((high - low) / 400), (high - low) / 2000, 0);
    }

    /** 取成 1、2、5 乘十的几次方。 */
    public static double nice(double value) {
        double power = Math.pow(10, Math.floor(Math.log10(value)));
        double head = value / power;
        return power * (head < 1.5 ? 1 : head < 3.5 ? 2 : head < 7.5 ? 5 : 10);
    }

    /** 拨一下设定旋钮走多少：满量程的百来分之一。 */
    public static double knob(Gauge dial) {
        return nice(dial.span() / 130);
    }

    /**
     * 测量元件慢多少秒。热电偶套在保护管里，管子自己要先热起来，所以表上的数总比炉子里的晚几秒；
     * 浮子和压力表短一些。调节器要和这个滞后打交道：没有滞后的环路怎么调都稳，有了它才要讲究。
     */
    public static int lagSeconds(Quantity quantity) {
        return switch (quantity) {
            case TEMPERATURE -> 4;
            case LEVEL, PRESSURE, FLOW, MASS, DENSITY, ACIDITY, TURBIDITY, HUMIDITY -> 2;
            case SPEED, TORQUE, VIBRATION, POWER, ENERGY, VOLTAGE, CURRENT, FREQUENCY, RADIATION, LEAKAGE -> 1;
            case NITROGEN, PHOSPHORUS, POTASSIUM, SALINITY -> 0; // read in the laboratory, not by a probe
        };
    }

    private Gauges() {}
}
