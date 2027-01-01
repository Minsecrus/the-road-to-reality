package com.trtr.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * 能接受鼓风的设备。风箱（block.Bellows）不管是手压、脚踏还是轴带，都只认这个接口：风嘴前的方块实体实现它，就能被鼓风。
 * 风口、通用炉窑模型的炉子（FurnaceBlockEntity，含坩埚炉、锻炉）、水煤气发生炉都实现它。
 */
public interface BlastTarget {
    /** 风箱压一次。风此刻送不进去（炉子没砌好）返回 false，风箱白压，不费力气。 */
    boolean blast();

    /** 有没有地方接风箱的风嘴。陶窑靠烟囱抽风，没有：风箱对着它等于没有炉子。 */
    default boolean takesBlast() {
        return true;
    }

    /** 风最后吹进的那台设备在哪里：风口转给它背后的炉子，别的就是自己。at 是这个方块的位置。 */
    default BlockPos blownInto(BlockPos at) {
        return at;
    }

    /** 火是否点着：点着了炉焰随风窜起，没点着提醒压风箱的人。 */
    boolean isLit();

    /** 炉况。{@link #blast()} 返回 false 时说给压风箱的人听：哪里没砌好。 */
    Component status();
}
