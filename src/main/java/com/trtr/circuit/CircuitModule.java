package com.trtr.circuit;

import com.trtr.module.Module;
import net.neoforged.bus.api.IEventBus;

/** 电路：元件、电路板、电工台，和装板子的机器。元件的约定见 {@link Part}。 */
@Module
public final class CircuitModule {
    public static void init(IEventBus modBus) {
        Part.PART.getId(); // registers the component
    }

    private CircuitModule() {}
}
