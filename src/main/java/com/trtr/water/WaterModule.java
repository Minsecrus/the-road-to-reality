package com.trtr.water;

import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.module.Module;
import com.trtr.process.WaterScale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** 水的账。没有自己的物品和方块，只登记一条游戏规则和水体的测点；设备都走 {@link Waters}。 */
@Module
public final class WaterModule {
    private static GameRules.Key<GameRules.BooleanValue> finiteWater;

    /** trtrFiniteWater（默认开）：死水不会自己生出新的水源。 */
    public static boolean finite(Level level) {
        return finiteWater == null || level.getGameRules().getBoolean(finiteWater);
    }

    public static void init(IEventBus modBus) {
        // In common setup, so that it is asked before the plain "water is water" of the knowledge module.
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            finiteWater = GameRules.register("trtrFiniteWater", GameRules.Category.UPDATES, GameRules.BooleanValue.create(true));
            Measures.register(WaterModule::measure);
        }));
    }

    /** 水体的真值，给 {@link Measures}：流量（泉和河）、还剩几成满、水温、比重、浑浊度。酸碱由环境模块报。 */
    private static double measure(Level level, BlockPos pos, Quantity quantity) {
        if (!(level instanceof ServerLevel server) || !level.getFluidState(pos).is(FluidTags.WATER)) return Double.NaN;
        return switch (quantity) {
            case FLOW -> Waters.flow(server, pos) <= 0 ? Double.NaN : WaterScale.cubicMetresPerSecond(Waters.flow(server, pos)) * 1000;
            case LEVEL -> Waters.fullness(server, pos);
            case TEMPERATURE -> Waters.temperatureK(server, pos);
            case DENSITY -> Waters.sample(server, pos).density();
            case TURBIDITY -> 1000 * Waters.sample(server, pos).suspended().totalMass();
            default -> Double.NaN;
        };
    }

    private WaterModule() {}
}
