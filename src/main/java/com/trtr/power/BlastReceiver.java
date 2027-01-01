package com.trtr.power;

/**
 * 活塞鼓风机能吹的、不是通用炉窑模型的设备（风口、煤气发生炉）。风箱不看这个接口，只认 {@link com.trtr.forge.BlastTarget}。
 */
public interface BlastReceiver {
    /** 一次冲程，等于手拉风箱压一次：约 5 秒的风量。 */
    void pump();
}
