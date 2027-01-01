package com.trtr.scene;

import com.trtr.module.Module;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 机器界面的共用底子（docs/022 什么时候用文字、docs/056）。 */
@Module
public final class SceneModule {
    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterPayloadHandlersEvent.class, ScenePayloads::register);
    }

    private SceneModule() {}
}
