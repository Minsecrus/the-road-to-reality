package com.trtr.scene;

import com.trtr.TRTRComponents;
import com.trtr.TRTRMenus;
import com.trtr.module.Module;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 刻范（docs/056 第一只范从哪里来）：湿范坯上的刮痕和刻范的界面。 */
@Module
public final class MoldModule {
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CarvedClay>> CARVED_CLAY =
            TRTRComponents.COMPONENTS.registerComponentType("carved_clay",
                    builder -> builder.persistent(CarvedClay.CODEC).networkSynchronized(CarvedClay.STREAM_CODEC));
    public static final DeferredHolder<MenuType<?>, MenuType<MoldMenu>> MENU =
            TRTRMenus.MENUS.register("mold_carving", () -> new MenuType<>(MoldMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static void init(IEventBus modBus) {}

    private MoldModule() {}
}
