package com.trtr.compat.kubejs;

import dev.latvian.mods.kubejs.event.EventGroup;
import dev.latvian.mods.kubejs.event.EventGroupRegistry;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.plugin.KubeJSPlugin;
import dev.latvian.mods.kubejs.script.BindingRegistry;
import dev.latvian.mods.kubejs.script.ScriptManager;
import dev.latvian.mods.kubejs.script.ScriptType;

/**
 * KubeJS 插件（src/main/resources/kubejs.plugins.txt 里登记）。只有 KubeJS 会加载这个类。
 * 脚本侧：全局对象 {@code TRTR}（启动脚本和服务端脚本都有），以及启动事件 {@code TRTREvents.register}。
 */
public final class TrtrKubeJSPlugin implements KubeJSPlugin {
    public static final EventGroup GROUP = EventGroup.of("TRTREvents");
    public static final EventHandler REGISTER = GROUP.startup("register", () -> TrtrKubeEvent.class);

    @Override
    public void registerEvents(EventGroupRegistry registry) {
        registry.register(GROUP);
    }

    @Override
    public void registerBindings(BindingRegistry bindings) {
        if (bindings.type() != ScriptType.CLIENT) {
            bindings.add("TRTR", ScriptApi.INSTANCE);
        }
    }

    @Override
    public void beforeScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType == ScriptType.SERVER) {
            ScriptApi.beginServerScripts();
        }
    }

    @Override
    public void afterScriptsLoaded(ScriptManager manager) {
        if (manager.scriptType == ScriptType.SERVER) {
            ScriptApi.endServerScripts();
        } else if (manager.scriptType == ScriptType.STARTUP) {
            REGISTER.post(ScriptType.STARTUP, new TrtrKubeEvent());
        }
    }
}
