package com.trtr.fluid;

import com.trtr.chem.Mixture;

/**
 * 能从气路收气的方块实体（docs/027「气体」）。{@link Atmosphere#release} 沿气管走到它旁边时把气体交给它，
 * 和储气柜一样：收多少算多少，返回装不下的部分，剩下的继续沿气路走。
 */
public interface GasReceiver {
    /** 收下一批气体，返回没收下的部分（全收下返回空混合物，不收原样返回）。 */
    Mixture receiveGas(Mixture gas);
}
