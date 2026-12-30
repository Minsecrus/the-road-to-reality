package com.trtr.barge;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 驳船（docs/018 固体物流）：载重最大的一种，只走水，靠人或牲口在岸上拖，或顺水漂。 */
@Module
public final class BargeModule {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TRTR.MODID);

    /** 宽不到两格：两格宽、一格深的水道就能走。 */
    public static final DeferredHolder<EntityType<?>, EntityType<BargeEntity>> BARGE = ENTITIES.register("barge",
            () -> EntityType.Builder.<BargeEntity>of(BargeEntity::new, MobCategory.MISC).sized(1.9F, 0.9F).eyeHeight(0.8F)
                    .clientTrackingRange(10).build("barge"));
    public static final DeferredItem<BargeItem> BARGE_ITEM = TRTRItems.ITEMS.registerItem("barge", BargeItem::new,
            new Item.Properties().stacksTo(1));

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerEntity(Capabilities.ItemHandler.ENTITY, BARGE.get(), (barge, context) -> new InvWrapper(barge.cargo()));
            event.registerEntity(Capabilities.ItemHandler.ENTITY_AUTOMATION, BARGE.get(), (barge, side) -> new InvWrapper(barge.cargo()));
        });
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            if (event.getItemStack().is(BARGE_ITEM.get())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr.barge").withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private BargeModule() {}
}
