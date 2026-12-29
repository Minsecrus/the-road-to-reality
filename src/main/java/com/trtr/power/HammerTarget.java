package com.trtr.power;

/** 能被水力锻锤锤击的方块实体（砧、锻件台）。放在锻锤正下方。 */
public interface HammerTarget {
    /** 上面有没有要锤的工件；没有时锻锤空转，不占功率。 */
    boolean wantsBlows();

    /**
     * 挨一锤。满速每秒一次。
     *
     * @param force 相对手锤的力度；水力锻锤为 2（docs/013：渣一次挤出 45%）
     */
    void strike(double force);
}
