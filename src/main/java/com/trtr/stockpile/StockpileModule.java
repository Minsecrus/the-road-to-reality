package com.trtr.stockpile;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.bronze.JarItem;
import com.trtr.module.Module;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 堆场模块（docs/018「堆场」）：散料堆在地上，不用箱子。哪些物品算散料由标签 trtr:bulk 定。 */
@Module
public final class StockpileModule {
    /** 能堆成堆的物品。 */
    public static final TagKey<Item> BULK = tag("bulk");
    /** 贴图用碎粒、粉末的；不在这两个标签里的是大块。 */
    public static final TagKey<Item> GRAINS = tag("bulk/grains");
    public static final TagKey<Item> POWDER = tag("bulk/powder");
    /** 淋雨慢慢流失的。 */
    public static final TagKey<Item> WASHES_AWAY = tag("bulk/washes_away");
    /** 堆厚了自己发热、着了火会烧掉的煤。黄铁矿看成分，不用列。 */
    public static final TagKey<Item> SELF_HEATING = tag("bulk/self_heating");

    public static final DeferredBlock<PileBlock> BULK_PILE = TRTRBlocks.BLOCKS.register("bulk_pile",
            () -> new PileBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.8F).sound(SoundType.GRAVEL)
                    .forceSolidOn().noLootTable().lightLevel(state -> state.getValue(PileBlock.LIT) ? 10 : 0)
                    .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PileBlockEntity>> PILE_ENTITY =
            TRTRBlockEntities.TYPES.register("bulk_pile", () -> BlockEntityType.Builder.of(PileBlockEntity::new, BULK_PILE.get()).build(null));

    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterCapabilitiesEvent.class, event ->
                event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, PILE_ENTITY.get(), (pile, side) -> pile));
        JarItem.registerPourListener((level, pos, milliBuckets) -> PileBlock.douse(level, pos));
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    private StockpileModule() {}
}
