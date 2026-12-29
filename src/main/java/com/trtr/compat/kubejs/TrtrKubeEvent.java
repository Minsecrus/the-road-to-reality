package com.trtr.compat.kubejs;

import dev.latvian.mods.kubejs.event.KubeEvent;

/**
 * {@code TRTREvents.register(event => ...)} 收到的事件：启动脚本全部载入后触发一次。
 * {@code event.trtr} 与全局绑定 {@code TRTR} 是同一个对象。
 */
public final class TrtrKubeEvent implements KubeEvent {
    public final ScriptApi trtr = ScriptApi.INSTANCE;

    public ScriptApi getApi() {
        return trtr;
    }
}
