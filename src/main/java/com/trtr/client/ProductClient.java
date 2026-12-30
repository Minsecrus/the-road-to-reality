package com.trtr.client;

import java.util.function.ToIntFunction;

import com.trtr.TRTR;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.process.ProductForm;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * 客户端：只靠成分区分的产物按 {@link ProductForm} 选形态（模型属性 trtr:form，模型在 item/form/ 下）、按主要物质染色。
 * 第 0 层是灰度的物体，染色；第 1 层是描边、玻璃、渣，不染。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ProductClient {
    private static final ResourceLocation FORM = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "form");

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ElectricModule.METAL_BUTTON.get(), FORM,
                    (stack, level, entity, seed) -> ProductForm.ofMetal(Compositions.of(stack)).index());
            ItemProperties.register(FluidModule.CRYSTALS.get(), FORM,
                    (stack, level, entity, seed) -> ProductForm.ofLoose(Compositions.of(stack)).index());
            ItemProperties.register(com.trtr.settler.SettlerModule.COIN.get(), ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "coin_metal"),
                    (stack, level, entity, seed) -> com.trtr.settler.CoinItem.metal(stack) / 10F);
        });
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(tinted(ProductForm::tintOfMetal), ElectricModule.METAL_BUTTON.get(), SynthesisModule.THERMITE_REGULUS.get());
        event.register(tinted(ProductForm::tintOfLoose), FluidModule.CRYSTALS.get());
        event.register(tinted(ProductForm::tintOfSteel), SynthesisModule.ALLOY_STEEL_INGOT.get());
        event.register(tinted(ProductClient::conductor), ElectricModule.OVERHEAD_WIRE.get(), ElectricModule.BUSBAR.get());
        // 原来各只有一张固定图的通用物品（docs/033）：碎矿、精矿、炉渣、粗铜……按成分或活性染第 0 层。
        com.trtr.integration.ProductTints.all().forEach((item, tint) ->
                event.register((stack, layer) -> layer == 0 ? 0xFF000000 | tint.applyAsInt(stack) : -1, item.get()));
    }

    /** 导线和母线是拿什么金属拉的就是什么颜色。 */
    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, layer) -> {
            if (layer != 0) return -1;
            Mixture metal = level != null && pos != null && level.getBlockEntity(pos) instanceof ConductorBlockEntity wire
                    ? wire.metal() : Mixture.empty(0);
            return 0xFF000000 | conductor(metal);
        }, ElectricModule.OVERHEAD_WIRE.get(), ElectricModule.BUSBAR.get());
    }

    private static ItemColor tinted(ToIntFunction<Mixture> tint) {
        return (stack, layer) -> layer == 0 ? 0xFF000000 | tint.applyAsInt(Compositions.of(stack)) : -1;
    }

    private static int conductor(Mixture metal) {
        return metal.isEmpty() ? TRTRSubstances.COPPER.colorTint() : ProductForm.tintOfMetal(metal);
    }

    private ProductClient() {}
}
