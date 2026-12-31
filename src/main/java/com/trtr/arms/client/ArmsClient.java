package com.trtr.arms.client;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.arms.ArmsModule;
import com.trtr.arms.SteelCrossbowItem;
import com.trtr.arms.SuitItem;
import com.trtr.chem.CopperAlloy;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeLooks;
import com.trtr.forge.ToolKind;
import com.trtr.process.ArmsRules.Suit;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** 客户端：甲的模型，弩张弦、盾挡住时换的样子，钢的和铜的换贴图。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ArmsClient {
    private static ResourceLocation vanilla(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    private static void crossbow(SteelCrossbowItem item) {
        ItemProperties.register(item, vanilla("pull"), (stack, level, user, seed) -> user == null || CrossbowItem.isCharged(stack) ? 0
                : (float) (stack.getUseDuration(user) - user.getUseItemRemainingTicks()) / item.spanTicks(stack, user));
        ItemProperties.register(item, vanilla("pulling"), (stack, level, user, seed) ->
                user != null && user.isUsingItem() && user.getUseItem() == stack && !CrossbowItem.isCharged(stack) ? 1 : 0);
        ItemProperties.register(item, vanilla("charged"), (stack, level, user, seed) -> CrossbowItem.isCharged(stack) ? 1 : 0);
        ItemProperties.register(item, vanilla("firework"), (stack, level, user, seed) -> {
            var loaded = stack.get(DataComponents.CHARGED_PROJECTILES);
            return loaded != null && loaded.contains(Items.FIREWORK_ROCKET) ? 1 : 0;
        });
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            crossbow((SteelCrossbowItem) ToolKind.CROSSBOW.tool());
            crossbow(ArmsModule.COMPOUND_CROSSBOW.get());
            ItemProperties.register(ArmsModule.SHIELD.get(), vanilla("blocking"), (stack, level, user, seed) ->
                    user != null && user.isUsingItem() && user.getUseItem() == stack ? 1 : 0);
            for (var part : new Item[] {ArmsModule.HELMET_BOWL.get(), ArmsModule.BREASTPLATE.get(), ArmsModule.CUISSES.get(), ArmsModule.SABATONS.get(), ArmsModule.IRON_WIRE.get()}) {
                ItemProperties.register(part, ArmsModule.id("steel"), (stack, level, user, seed) -> ForgeLooks.steel(stack));
            }
            for (var piece : ArmsModule.BRONZE) {
                ItemProperties.register(piece.get(), ArmsModule.id("copper"), (stack, level, user, seed) ->
                        stack.has(TRTRComponents.COMPOSITION.get()) && !CopperAlloy.isBronze(Compositions.of(stack)) ? 1 : 0);
            }
        });
    }

    @SubscribeEvent
    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (Suit suit : SuitModels.SHAPED) event.registerLayerDefinition(SuitModels.location(suit), () -> SuitModels.layer(suit));
    }

    @SubscribeEvent
    public static void bakeLayers(EntityRenderersEvent.AddLayers event) {
        SuitModels.INSTANCE.bake(event.getEntityModels());
    }

    @SubscribeEvent
    public static void registerExtensions(RegisterClientExtensionsEvent event) {
        for (var suit : ArmsModule.SUITS) for (var piece : suit) {
            SuitItem item = piece.get();
            for (Suit shaped : SuitModels.SHAPED) if (item.suit() == shaped) event.registerItem(SuitModels.INSTANCE, item);
        }
    }

    private ArmsClient() {}
}
