package com.trtr.water;

import com.trtr.module.Module;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** 水的账。没有自己的物品和方块，只登记一条游戏规则；设备都走 {@link Waters}。 */
@Module
public final class WaterModule {
    private static GameRules.Key<GameRules.BooleanValue> finiteWater;

    /** trtrFiniteWater（默认开）：死水不会自己生出新的水源。 */
    public static boolean finite(Level level) {
        return finiteWater == null || level.getGameRules().getBoolean(finiteWater);
    }

    public static void init(IEventBus modBus) {
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() ->
                finiteWater = GameRules.register("trtrFiniteWater", GameRules.Category.UPDATES, GameRules.BooleanValue.create(true))));
    }

    private WaterModule() {}
}
