package com.trtr.scene;

import com.trtr.TRTRMenus;
import com.trtr.module.Module;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 炉子的界面：块炼炉、高炉、石灰竖窑、炼钢的四种炉子，还有锅炉和电解槽。 */
@Module
public final class ShaftModule {
    public static final DeferredHolder<MenuType<?>, MenuType<BloomeryMenu>> BLOOMERY =
            TRTRMenus.MENUS.register("bloomery", () -> new MenuType<>(BloomeryMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final DeferredHolder<MenuType<?>, MenuType<BlastMenu>> BLAST_FURNACE =
            TRTRMenus.MENUS.register("blast_furnace", () -> new MenuType<>(BlastMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<LimeMenu>> LIME_KILN =
            TRTRMenus.MENUS.register("lime_kiln", () -> new MenuType<>(LimeMenu::new, FeatureFlags.DEFAULT_FLAGS));
    /** 搅炼炉、转炉、平炉、电弧炉共用的一个。 */
    public static final DeferredHolder<MenuType<?>, MenuType<BathMenu>> STEEL_BATH =
            TRTRMenus.MENUS.register("steel_bath", () -> new MenuType<>(BathMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<CellMenu>> CELL =
            TRTRMenus.MENUS.register("electrolytic_cell", () -> new MenuType<>(CellMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<PileMenu>> PILE =
            TRTRMenus.MENUS.register("pile_console", () -> new MenuType<>(PileMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<MenuType<?>, MenuType<RectifyMenu>> RECTIFYING_COLUMN =
            TRTRMenus.MENUS.register("rectifying_column", () -> new MenuType<>(RectifyMenu::new, FeatureFlags.DEFAULT_FLAGS));
    /** 锅炉界面：打开时带上锅炉的位置。 */
    public static final DeferredHolder<MenuType<?>, MenuType<BoilerMenu>> BOILER =
            TRTRMenus.MENUS.register("boiler", () -> net.neoforged.neoforge.common.extensions.IMenuTypeExtension.create(BoilerMenu::new));

    public static void init(IEventBus modBus) {}

    private ShaftModule() {}
}
