package com.trtr.heat;

import java.util.Set;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 热（docs/057）自己的东西：刚劈开的湿木柴和晾着的湿柴垛，换热器。 */
@Module
public final class HeatModule {
    /** 刚劈开的木柴，断面颜色深，掂着沉。烧得着，可是先要把里头的水烧成汽。 */
    public static final DeferredItem<Item> GREEN_FIREWOOD = TRTRItems.ITEMS.registerSimpleItem("green_firewood");

    public static final DeferredBlock<GreenStackBlock> GREEN_STACK = TRTRBlocks.BLOCKS.register("green_firewood_stack", () -> new GreenStackBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GreenStackBlockEntity>> GREEN_STACK_ENTITY = TRTRBlockEntities.TYPES.register(
            "green_firewood_stack", () -> BlockEntityType.Builder.of(GreenStackBlockEntity::new, GREEN_STACK.get()).build(null));

    /** 换热器：烟从陶管里过，进炉的风从管子外面过，烟带走的热还回炉里一半。压在炉顶、窑口上，它自己也是一节烟囱。 */
    public static final DeferredBlock<Block> RECUPERATOR = TRTRBlocks.BLOCKS.register("recuperator", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    /** 烟气比外面热的那一截，陶管换热器还得回来几成：十九世纪的陶管换热器四到六成。 */
    public static final double RECUPERATED = 0.5;

    static {
        TRTRItems.ITEMS.registerSimpleBlockItem(GREEN_STACK);
        TRTRItems.ITEMS.registerSimpleBlockItem(RECUPERATOR);
    }

    private static final Set<String> HINTS = Set.of("green_firewood", "green_firewood_stack", "recuperator");

    public static void init(IEventBus modBus) {
        FurnaceBlockEntity.registerFuel(FurnaceFuel.GREEN_FIREWOOD, GREEN_FIREWOOD);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            var id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private HeatModule() {}
}
