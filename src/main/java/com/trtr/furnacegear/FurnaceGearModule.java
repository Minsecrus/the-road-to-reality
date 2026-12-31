package com.trtr.furnacegear;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.fluid.ItemPort;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 炉窑附件（docs/018 高炉附件）：风门，高炉的上料机、泥炮、堵渣机、铸铁机，和拨动它们的电磁开关。 */
@Module
public final class FurnaceGearModule {
    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    public static final DeferredBlock<DamperBlock> DAMPER = block("furnace_damper", () -> new DamperBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.0F, 6.0F).sound(SoundType.STONE).noOcclusion()));

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).noOcclusion().forceSolidOn();
    }

    private static <T extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<T>> entity(DeferredBlock<?> block,
            BlockEntityType.BlockEntitySupplier<T> factory) {
        return TRTRBlockEntities.TYPES.register(block.getId().getPath(), () -> BlockEntityType.Builder.of(factory, block.get()).build(null));
    }

    public static final DeferredBlock<FurnaceMachineBlock> CLAY_GUN = block("clay_gun", () -> new FurnaceMachineBlock(iron(),
            Block.box(1, 0, 0, 15, 14, 16), ClayGunBlockEntity::new, entity -> entity instanceof ClayGunBlockEntity gun ? gun.ironLevel() : 0));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ClayGunBlockEntity>> CLAY_GUN_ENTITY = entity(CLAY_GUN, ClayGunBlockEntity::new);

    public static final DeferredBlock<FurnaceMachineBlock> SLAG_STOPPER = block("slag_stopper", () -> new FurnaceMachineBlock(iron(),
            Block.box(2, 0, 0, 14, 13, 16), SlagStopperBlockEntity::new, entity -> entity instanceof SlagStopperBlockEntity stopper ? stopper.slagLevel() : 0));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SlagStopperBlockEntity>> SLAG_STOPPER_ENTITY = entity(SLAG_STOPPER, SlagStopperBlockEntity::new);

    public static final DeferredBlock<FurnaceMachineBlock> SKIP_HOIST = block("skip_hoist", () -> new FurnaceMachineBlock(iron(),
            Block.box(0, 0, 0, 16, 16, 16), SkipHoistBlockEntity::new, entity -> entity instanceof SkipHoistBlockEntity hoist ? hoist.stockLine() : 0));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SkipHoistBlockEntity>> SKIP_HOIST_ENTITY = entity(SKIP_HOIST, SkipHoistBlockEntity::new);
    public static final DeferredBlock<SkipTrackBlock> SKIP_TRACK = block("skip_track", () -> new SkipTrackBlock(iron()));

    public static final DeferredBlock<MachineBlock> PIG_CASTER = block("pig_caster", () -> new MachineBlock(iron(),
            Block.box(0, 0, 0, 16, 12, 16), PigCasterBlockEntity::new));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PigCasterBlockEntity>> PIG_CASTER_ENTITY = entity(PIG_CASTER, PigCasterBlockEntity::new);

    public static final DeferredBlock<SolenoidBlock> SOLENOID = block("solenoid", () -> new SolenoidBlock(iron()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolenoidBlockEntity>> SOLENOID_ENTITY = entity(SOLENOID, SolenoidBlockEntity::new);

    private static final Set<String> HINTS = Set.of("furnace_damper", "clay_gun", "slag_stopper", "skip_hoist", "skip_track", "pig_caster", "solenoid");

    public static void init(IEventBus modBus) {
        // 黏土可以用漏斗续；录一张"到第几秒点一下"的配料单，冶工就按时来开口。
        modBus.addListener((RegisterCapabilitiesEvent event) -> {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CLAY_GUN_ENTITY.get(), (gun, side) -> new ItemPort(gun));
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SKIP_HOIST_ENTITY.get(), (hoist, side) -> new ItemPort(hoist));
        });
        com.trtr.settler.ChargeSheets.registerDevice(entity -> entity instanceof Commanded);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            var id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private FurnaceGearModule() {}
}
