package com.trtr.scene;

import com.trtr.TRTRMenus;
import com.trtr.module.Module;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 竖炉的界面：块炼炉、高炉，还有锅炉。 */
@Module
public final class ShaftModule {
    public static final DeferredHolder<MenuType<?>, MenuType<BloomeryMenu>> BLOOMERY =
            TRTRMenus.MENUS.register("bloomery", () -> new MenuType<>(BloomeryMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static void init(IEventBus modBus) {}

    private ShaftModule() {}
}
