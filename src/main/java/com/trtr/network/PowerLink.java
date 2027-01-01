package com.trtr.network;

/** 机械网络的连接。咬死的（轴对轴、齿轮对齿轮）两头转速按齿比锁定；皮带会丢速、会打滑，两头各转各的。 */
public interface PowerLink {
    /** 是不是皮带。拉力和轮径由两头的节点给（{@link PowerNode#beltRadius}、{@link PowerNode#beltPull}）。 */
    default boolean belt() {
        return false;
    }
}
