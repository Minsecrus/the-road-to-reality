package com.trtr.process;

/**
 * 仪器（docs/022 三）中会改变"玩家能看到什么"的那些。id 与物品 id 相同。
 * unlocks 是这件仪器对成分描述解锁的层次；只管读数的仪器（火色卡、温度计……）为 null。
 */
public enum Instrument {
    SAMPLE_BARS(InfoLevel.COMPARISON),
    TOUCHSTONE(InfoLevel.COMPARISON),
    BLOWPIPE_KIT(InfoLevel.COMPARISON),
    FLAME_TEST_WIRE(null),
    FIRE_COLOUR_CARD(null),
    BALANCE(InfoLevel.MEASUREMENT),
    HYDROMETER(null),
    LITMUS_PAPER(null),
    MERCURY_THERMOMETER(null),
    PYROMETER(null),
    /** 滴定管：溶液浓度读到两位小数；分光镜、显微镜：读数见 knowledge.LabReadings。 */
    BURETTE(null),
    SPECTROSCOPE(null),
    MICROSCOPE(null),
    /** 带在身上的电流表、电压表：夹在线上、并在线间就有读数。 */
    AMMETER(null),
    VOLTMETER(null),
    /** 测功仪：夹在轴上，读转速和扭矩。 */
    DYNAMOMETER(null),
    /** 千分尺：零件的直径、不圆，轴瓦的间隙，读到百分之一毫米。极限量规：不读数，只说过不过。 */
    MICROMETER(null),
    LIMIT_GAUGE(null),
    /** 点着的安全灯、笼中鸟：4 格内有它们，井下的坏空气才会报到动作栏（docs/022 六·警告）。 */
    SAFETY_LAMP(null),
    CAGED_BIRD(null);

    private final InfoLevel unlocks;

    Instrument(InfoLevel unlocks) {
        this.unlocks = unlocks;
    }

    public InfoLevel unlocks() {
        return unlocks;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
