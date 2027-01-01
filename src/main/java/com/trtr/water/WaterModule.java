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

/** 水的账：一条游戏规则、水体的测点，和河上的堰口；设备都走 {@link Waters}。 */
@Module
public final class WaterModule {
    private static GameRules.Key<GameRules.BooleanValue> finiteWater;
    public static final net.neoforged.neoforge.registries.DeferredBlock<WeirBlock> WEIR = com.trtr.TRTRBlocks.BLOCKS.register("weir",
            () -> new WeirBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2.0F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> WEIR_ITEM = com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(WEIR);
    public static final net.neoforged.neoforge.registries.DeferredBlock<LockGateBlock> LOCK_GATE = com.trtr.TRTRBlocks.BLOCKS.register("lock_gate",
            () -> new LockGateBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2.0F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> LOCK_GATE_ITEM = com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(LOCK_GATE);
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<LockGateBlockEntity>> LOCK_GATE_ENTITY = com.trtr.TRTRBlockEntities.TYPES.register("lock_gate",
                    () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(LockGateBlockEntity::new, LOCK_GATE.get()).build(null));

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
        if (!(level instanceof ServerLevel server)) return Double.NaN;
        if (level.getBlockState(pos).getBlock() instanceof WeirBlock) {
            Dams.Dam dam = WaterData.get(server).dams.of(pos);
            if (dam == null || dam.room == null) return Double.NaN;
            return switch (quantity) {
                case FLOW -> WaterScale.litresPerSecond(dam.spilling);
                case LEVEL -> dam.capacity() <= 0 ? 0 : 100 * dam.volume / dam.capacity();
                default -> Double.NaN;
            };
        }
        if (!level.getFluidState(pos).is(FluidTags.WATER)) return Double.NaN;
        return switch (quantity) {
            case FLOW -> Waters.flow(server, pos) <= 0 ? Double.NaN : WaterScale.litresPerSecond(Waters.flow(server, pos));
            case LEVEL -> Waters.fullness(server, pos);
            case TEMPERATURE -> Waters.temperatureK(server, pos);
            case DENSITY -> Waters.sample(server, pos).density();
            case TURBIDITY -> 1000 * Waters.sample(server, pos).suspended().totalMass();
            default -> Double.NaN;
        };
    }

    private WaterModule() {}
}
