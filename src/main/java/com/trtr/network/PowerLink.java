package com.trtr.network;

/** 机械网络的连接。直接相接没有损耗，皮带每条 5%。 */
public interface PowerLink {
    double loss();
}
