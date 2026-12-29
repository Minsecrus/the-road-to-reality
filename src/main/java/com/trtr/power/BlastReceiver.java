package com.trtr.power;

/**
 * 能被风箱鼓风的炉子。水力风箱对着的方块实体实现它即可接风；
 * 坩埚炉（M2）没有实现这个接口，水力风箱直接调用它的 pump()。
 */
public interface BlastReceiver {
    /** 一次冲程，等于手拉风箱压一次：约 5 秒的风量。水力风箱满速时每 5 秒调用一次，即连续鼓风。 */
    void pump();
}
