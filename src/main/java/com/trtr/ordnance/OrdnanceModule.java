package com.trtr.ordnance;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.component.Compositions;
import com.trtr.module.Module;
import com.trtr.process.Gunnery;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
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
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 铸铁炮、轨枕座和焊接长轨（docs/014 铸铁、铝热法）。炮管毛坯、铁弹、轨枕座是铸床上浇的铸件（ironworks），
 * 毛坯上镗床镗过成炮管，架到炮架上才能装药开火；长轨由铝热罐焊成（synthesis）。
 */
@Module
public final class OrdnanceModule {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TRTR.MODID);

    public static final DeferredItem<Item> CANNON_CASTING = TRTRItems.ITEMS.registerItem("cannon_casting", Item::new, new Item.Properties().stacksTo(1));
    /** 镗好的炮管，带着铸它的铁的成分。 */
    public static final DeferredItem<Item> CANNON_BARREL = TRTRItems.ITEMS.registerItem("cannon_barrel", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> CANNON_BALL = TRTRItems.ITEMS.registerItem("cannon_ball", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> RAIL_CHAIR = TRTRItems.ITEMS.registerItem("rail_chair", Item::new);

    public static final DeferredBlock<GunCarriageBlock> GUN_CARRIAGE = TRTRBlocks.BLOCKS.register("gun_carriage",
            () -> new GunCarriageBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion()));
    /** 铝热焊起来的长轨：没有接缝，车跑得快一倍。撬下来只是一根根普通铁轨，所以没有物品。 */
    public static final DeferredBlock<WeldedRailBlock> WELDED_RAIL = TRTRBlocks.BLOCKS.register("welded_rail",
            () -> new WeldedRailBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.RAIL)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GunCarriageBlockEntity>> GUN_ENTITY =
            TRTRBlockEntities.TYPES.register("gun_carriage", () -> BlockEntityType.Builder.of(GunCarriageBlockEntity::new, GUN_CARRIAGE.get()).build(null));
    public static final DeferredHolder<EntityType<?>, EntityType<CannonBall>> BALL_ENTITY =
            ENTITIES.register("cannon_ball", () -> EntityType.Builder.<CannonBall>of(CannonBall::new, MobCategory.MISC)
                    .sized(0.3F, 0.3F).clientTrackingRange(10).updateInterval(2).build("cannon_ball"));

    static {
        TRTRItems.ITEMS.registerSimpleBlockItem(GUN_CARRIAGE);
    }

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, OrdnanceModule::tooltip);
    }

    private static void tooltip(ItemTooltipEvent event) {
        var stack = event.getItemStack();
        for (DeferredItem<Item> item : java.util.List.of(CANNON_CASTING, CANNON_BARREL, CANNON_BALL, RAIL_CHAIR)) {
            if (stack.is(item.get())) event.getToolTip().add(Component.translatable("tooltip.trtr." + item.getId().getPath()).withStyle(ChatFormatting.GRAY));
        }
        if (stack.is(GUN_CARRIAGE.asItem())) event.getToolTip().add(Component.translatable("tooltip.trtr.gun_carriage").withStyle(ChatFormatting.GRAY));
        if (stack.is(CANNON_BARREL.get()) && stack.has(TRTRComponents.COMPOSITION.get())) {
            boolean sound = Gunnery.burstChance(Gunnery.FULL_CHARGE, Gunnery.weakness(Compositions.of(stack))) <= 0;
            event.getToolTip().add(Component.translatable(sound ? "tooltip.trtr.cannon_barrel.sound" : "tooltip.trtr.cannon_barrel.mottled")
                    .withStyle(sound ? ChatFormatting.DARK_AQUA : ChatFormatting.RED));
        }
    }

    private OrdnanceModule() {}
}
