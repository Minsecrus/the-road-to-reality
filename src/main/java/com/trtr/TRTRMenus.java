package com.trtr;

import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TRTRMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, TRTR.MODID);
    public static final DeferredHolder<MenuType<?>, MenuType<KnappingMenu>> KNAPPING =
            MENUS.register("knapping", () -> new MenuType<>(KnappingMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<com.trtr.scene.KilnMenu>> KILN =
            MENUS.register("kiln", () -> new MenuType<>(com.trtr.scene.KilnMenu::new, FeatureFlags.DEFAULT_FLAGS));
    /** 坩埚炉界面：打开时带上炉子的位置。 */
    public static final DeferredHolder<MenuType<?>, MenuType<com.trtr.scene.CrucibleMenu>> CRUCIBLE = MENUS.register("crucible_furnace",
            () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(com.trtr.scene.CrucibleMenu::new));
    private TRTRMenus() {}
}
