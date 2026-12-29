package com.trtr.forge;

import net.minecraft.network.chat.Component;

/**
 * 能接受鼓风的设备。皮风箱（BellowsBlock）只认这个接口：出风口前的方块实体实现它，就能被鼓风。
 * 坩埚炉、锻炉、风口、通用炉窑模型的炉子（FurnaceBlockEntity）、水煤气发生炉都实现它。
 */
public interface BlastTarget {
    /** 风箱压一次。设备此刻不接受鼓风（比如块炼炉的出渣口）返回 false，风箱白压，不费力气。 */
    boolean blast();

    /** 火是否点着（只影响风箱喷出的粒子）。 */
    boolean isLit();

    /** 压完后显示给玩家的炉况。 */
    Component status();
}
