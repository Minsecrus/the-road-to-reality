package com.trtr.client;

import java.util.function.ToIntFunction;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.forge.ForgeModule;
import com.trtr.geology.GeologyModule;
import com.trtr.integration.ItemLooks;
import com.trtr.process.ProductForm;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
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
            for (Item ore : new Item[] {TRTRItems.MALACHITE_CHUNK.get(), TRTRItems.CRUSHED_ORE.get(), TRTRItems.ORE_CONCENTRATE.get(), GeologyModule.ORE_CHUNK.get()}) {
                ItemProperties.register(ore, id("grade"), (stack, level, entity, seed) -> ItemLooks.grade(stack));
            }
            ItemProperties.register(TRTRItems.SLAG.get(), id("slag"), (stack, level, entity, seed) -> ItemLooks.slag(stack));
            ItemProperties.register(ForgeModule.CARBURISING_BOX.get(), id("leaked"), (stack, level, entity, seed) -> ItemLooks.leaked(stack));
            // 磨损给所有物品登记：用不用由模型说了算，没写这一项的物品不会来问。
            ItemProperties.registerGeneric(id("wear"), (stack, level, entity, seed) -> ItemLooks.wear(stack));
        });
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register(hot(tinted(ProductForm::tintOfMetal)), ElectricModule.METAL_BUTTON.get(), SynthesisModule.THERMITE_REGULUS.get());
        event.register(tinted(ProductForm::tintOfLoose), FluidModule.CRYSTALS.get());
        event.register(hot(tinted(ProductForm::tintOfSteel)), SynthesisModule.ALLOY_STEEL_INGOT.get());
        event.register(tinted(ProductClient::conductor), ElectricModule.OVERHEAD_WIRE.get(), ElectricModule.BUSBAR.get());
        // 原来各只有一张固定图的通用物品：粗铜、生铁、玻璃料……按成分或活性染第 0 层。
        com.trtr.integration.ProductTints.all().forEach((item, tint) ->
                event.register(hot((stack, layer) -> layer == 0 ? 0xFF000000 | tint.applyAsInt(stack) : -1), item.get()));
        // 碎矿、精矿、炉渣不止一种东西混在一起，每层各有颜色；后登记的盖过上面整件一个颜色的那条。
        ItemLooks.layers().forEach((item, tint) -> event.register(hot((stack, layer) -> 0xFF000000 | tint.of(stack, layer)), item.get()));
        // 铸件没有别的颜色要染，只管烧红。
        event.register(hot((stack, layer) -> -1), com.trtr.integration.HotCastings.items());
    }

    /** 刚出炉的铸件、渣、生铁按火色染，和锻件同一支温度计、同一张火色表；凉下来褪回本来的颜色。 */
    private static ItemColor hot(ItemColor cold) {
        return (stack, layer) -> {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null || !stack.has(com.trtr.forge.ForgeComponents.TEMPERATURE.get())
                    || com.trtr.forge.ForgeLooks.glow(stack, level.getGameTime()) <= 0) return cold.getColor(stack, layer);
            return com.trtr.forge.ForgeLooks.tint(stack, level.getGameTime());
        };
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

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private ProductClient() {}
}
