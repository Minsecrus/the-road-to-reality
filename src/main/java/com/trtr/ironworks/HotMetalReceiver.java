package com.trtr.ironworks;

import com.trtr.chem.Mixture;

/** 砂沟尽头接铁水的设备：转炉、铸铁机。 */
public interface HotMetalReceiver {
    /** 接铁水，返回接走的铁量，mol。 */
    double accept(Mixture hotMetal);
}
