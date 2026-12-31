package com.trtr.grid;

/** 架线的三种支架：木杆横担、铁塔横担、装在墙上或地上的瓷套管（线从这里进出房子）。 */
public enum SupportKind {
    /** 单相或直流两根线，针式瓷瓶立在横担上。木杆架线的档距一般不过五十米。 */
    POLE(2, 2, 3, 50, 4),
    /** 三相三根线，瓷瓶串挂在横担下。 */
    TOWER(3, 3, 8, 160, 4),
    BUSHING(3, 1, 8, 40, 2);

    /** 架几根线；加一层瓷瓶要几只；最多几层；一档最长多少米；最多接几档。 */
    public final int wires, perLayer, maxLayers, maxSpan, maxSpans;

    SupportKind(int wires, int perLayer, int maxLayers, int maxSpan, int maxSpans) {
        this.wires = wires;
        this.perLayer = perLayer;
        this.maxLayers = maxLayers;
        this.maxSpan = maxSpan;
        this.maxSpans = maxSpans;
    }

    /** 立得高、会招雷，也架得了避雷线。 */
    public boolean tall() {
        return this != BUSHING;
    }
}
