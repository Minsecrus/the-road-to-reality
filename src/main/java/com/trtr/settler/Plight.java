package com.trtr.settler;

import net.minecraft.network.chat.Component;

/** 一个居民眼下最要紧的难处，重的在前。远远地看得出来：渴了提着空桶守在井边，饿了捧着空碗，冷得发抖，病了躺着。 */
public enum Plight {
    SICK, THIRSTY, HUNGRY, COLD, DARK, NONE;

    public Component text() {
        return Component.translatable("plight.trtr." + name().toLowerCase(java.util.Locale.ROOT));
    }
}
