package com.trtr.forge;

import net.minecraft.network.chat.Component;

/**
 * 能接受鼓风的设备。风箱出风口前的方块实体实现它，就能被鼓风。
 * 坩埚炉的 pump() 是同一个意思；BellowsBlock 日后应改为只认这个接口。
 */
public interface BlastTarget {
    /** 风箱压一次。 */
    void pump();

    /** 火是否点着（只影响风箱喷出的粒子）。 */
    boolean isLit();

    /** 压完后显示给玩家的炉况。 */
    Component status();
}
