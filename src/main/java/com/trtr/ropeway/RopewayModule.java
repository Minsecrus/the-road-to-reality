package com.trtr.ropeway;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 索道（docs/018 固体物流）：两座塔架之间架一根钢丝绳，吊斗自动往返。数值在 process.Ropeway。 */
@Module
public final class RopewayModule {
    public static final DeferredBlock<MachineBlock> TOWER = TRTRBlocks.BLOCKS.register("cableway_tower",
            () -> new MachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F)
                    .sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion(),
                    Shapes.or(Block.box(0, 0, 0, 16, 2, 16), Block.box(1, 2, 2, 15, 16, 14)), RopewayTowerBlockEntity::new));
    public static final DeferredItem<BlockItem> TOWER_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TOWER);
    public static final DeferredItem<Item> WIRE_ROPE = TRTRItems.ITEMS.registerItem("wire_rope", Item::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RopewayTowerBlockEntity>> TOWER_ENTITY =
            TRTRBlockEntities.TYPES.register("cableway_tower", () -> BlockEntityType.Builder
                    .of(RopewayTowerBlockEntity::new, TOWER.get()).build(null));

    /** 正在放的钢丝绳系在哪座塔架上。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockPos>> ROPE_END =
            TRTRComponents.COMPONENTS.registerComponentType("rope_end",
                    builder -> builder.persistent(BlockPos.CODEC).networkSynchronized(BlockPos.STREAM_CODEC));

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterCapabilitiesEvent.class, event ->
                event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, TOWER_ENTITY.get(), (entity, side) -> entity.port()));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            if (event.getItemStack().is(TOWER_ITEM.get()) || event.getItemStack().is(WIRE_ROPE.get())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + event.getItemStack().getItemHolder().getKey()
                        .location().getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private RopewayModule() {}
}
