package com.trtr.integration;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

import com.trtr.TRTRItems;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.lime.LimeModule;
import com.trtr.process.AcidRules;
import com.trtr.process.ProductForm;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 接到“成分 → 染色”机制上的通用物品：这些物品原来各只有一张固定的图，不管里面是什么矿、什么金属。
 * 物品模型的第 0 层是灰度的物体（textures/item/tint/），按这里给出的颜色染；第 1 层是描边，不染。
 * 颜色规则都在 {@link ProductForm}：散料按 mol 取主要物质，金属按质量，触媒按剩余活性从铂白变到中毒的灰褐。
 * 这张表不依赖客户端类：客户端按它登记物品着色器，堆场按它给料堆染色。
 * 碎矿、精矿、炉渣的物品图另按 {@link ItemLooks} 分层染，这里的是它们堆成一堆时的颜色。
 */
public final class ProductTints {
    private static final Map<Supplier<? extends Item>, ToIntFunction<ItemStack>> TINTS = new LinkedHashMap<>();

    static {
        loose(TRTRItems.CRUSHED_ORE, 0x8a7f72);
        loose(TRTRItems.ORE_CONCENTRATE, 0x6f6a62);
        loose(TRTRItems.SLAG, 0x4e4c52);
        loose(BloomeryModule.ROASTED_IRON_ORE, 0x8a4a3a);
        loose(LimeModule.GLASS_BATCH, 0xd8d2b8);
        loose(ElectricModule.ANODE_SLIME, 0x4a4640);
        loose(ChemWorksModule.CEMENT_CLINKER, 0x6e6e68);
        metal(TRTRItems.CRUDE_COPPER, 0xc87d4a);
        metal(BloomeryModule.PIG_IRON, 0x6e7078);
        metal(LeadSilverModule.LIQUATION_CAKE, 0x8a7a70);
        TINTS.put(SynthesisModule.PLATINUM_GAUZE, stack -> ProductForm.tintOfCatalyst(SynthesisModule.activity(stack)));
        TINTS.put(ChemWorksModule.PLATINUM_NET, stack -> ProductForm.tintOfCatalyst(
                SynthesisModule.activity(stack) * AcidRules.platinumActivity(Compositions.of(stack).amountOf(BronzeSubstances.ARSENIC_TRIOXIDE))));
    }

    /** usual：一堆没有成分可查的（别的模组给的、旧存档里的）仍然是这件东西平常的颜色，而不是一团白。 */
    private static void loose(Supplier<? extends Item> item, int usual) {
        TINTS.put(item, stack -> {
            Mixture made = Compositions.of(stack);
            return made.isEmpty() ? usual : ProductForm.tintOfLoose(made);
        });
    }

    private static void metal(Supplier<? extends Item> item, int usual) {
        TINTS.put(item, stack -> {
            Mixture made = Compositions.of(stack);
            return made.isEmpty() ? usual : ProductForm.tintOfMetal(made);
        });
    }

    /** 物品 → 第 0 层的颜色 0xRRGGBB。 */
    public static Map<Supplier<? extends Item>, ToIntFunction<ItemStack>> all() {
        return TINTS;
    }

    private ProductTints() {}
}
