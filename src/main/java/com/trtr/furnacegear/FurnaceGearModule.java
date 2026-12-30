package com.trtr.furnacegear;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.fluid.ItemPort;
import com.trtr.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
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

/** 炉窑附件（docs/018 高炉附件）：风门、泥炮。 */
@Module
public final class FurnaceGearModule {
    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    public static final DeferredBlock<DamperBlock> DAMPER = block("furnace_damper", () -> new DamperBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.0F, 6.0F).sound(SoundType.STONE).noOcclusion()));

    public static final DeferredBlock<ClayGunBlock> CLAY_GUN = block("clay_gun", () -> new ClayGunBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL).noOcclusion().forceSolidOn()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ClayGunBlockEntity>> CLAY_GUN_ENTITY =
            TRTRBlockEntities.TYPES.register("clay_gun", () -> BlockEntityType.Builder.of(ClayGunBlockEntity::new, CLAY_GUN.get()).build(null));

    private static final Set<String> HINTS = Set.of("furnace_damper", "clay_gun");

    public static void init(IEventBus modBus) {
        // 黏土可以用漏斗续；录一张"到第几秒点一下"的配料单，冶工就按时来开口。
        modBus.addListener((RegisterCapabilitiesEvent event) -> event.registerBlockEntity(Capabilities.ItemHandler.BLOCK,
                CLAY_GUN_ENTITY.get(), (gun, side) -> new ItemPort(gun)));
        com.trtr.settler.ChargeSheets.registerDevice(entity -> entity instanceof ClayGunBlockEntity);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            var id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private FurnaceGearModule() {}
}
