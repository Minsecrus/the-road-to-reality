package com.trtr.yard;

import java.util.List;

import net.minecraft.network.chat.Component;

/** 牌面上写着字的牌子（货场牌、检修牌）：几行字，头一行用什么颜色。画法在 client.NoticeRenderer。 */
public interface Notice {
    List<Component> lines();

    int colour();
}
