package com.trtr.furnacegear;

import net.minecraft.network.chat.Component;

/**
 * 听一声命令就干一轮活的重机器：泥炮、堵渣机、上料机。命令来自空手右键、照配料单来点的居民，或者贴着它的
 * 电磁开关（{@link SolenoidBlockEntity}）。机器自己不认红石：红石是信号，要有电磁铁去拨它的操纵杆。
 */
public interface Commanded {
    /** 命令它干一轮。开始了返回 null，否则返回为什么不动。 */
    Component command();
}
