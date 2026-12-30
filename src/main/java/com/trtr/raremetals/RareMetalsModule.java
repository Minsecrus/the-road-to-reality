package com.trtr.raremetals;

import java.util.Set;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.Solubility;
import com.trtr.chem.SynthesisReactions;
import com.trtr.component.Compositions;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.module.Module;
import com.trtr.process.SodaRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/** 稀有金属（docs/014 合金钢）：黑钨矿湿法、钼。规则都在 {@link RareMetals}，这里接到容器和窑上。 */
@Module
public final class RareMetalsModule {
    /** 验磷的试剂：钼酸铵。化验台上另一只手拿着它，只报含磷多少。 */
    public static final DeferredItem<Item> AMMONIUM_MOLYBDATE = TRTRItems.ITEMS.registerItem("ammonium_molybdate", Item::new);
    /** 一份试剂的钼酸铵，mol。 */
    public static final double REAGENT_MOL = 0.25;

    private static final Set<String> HINTS = Set.of("ammonium_molybdate");

    public static void init(IEventBus modBus) {
        Solubility.register(RareMetals.SODIUM_TUNGSTATE, 73, 97);
        FluidReactions.append(RareMetals.WOLFRAMITE_DIGESTION);
        FluidReactions.append(RareMetals.TUNGSTIC_PRECIPITATION);
        SodaRules.kilnRegistry().register(RareMetals.TUNGSTIC_CALCINATION);

        Solubility.register(RareMetals.AMMONIUM_MOLYBDATE, 43, 90);
        FluidReactions.append(RareMetals.MOLYBDATE_FORMATION);
        SynthesisReactions.HYDROGEN_REDUCTION.register(RareMetals.MOLYBDENUM_REDUCTION);
        VesselBlockEntity.registerSolidForm(RareMetals.AMMONIUM_MOLYBDATE, AMMONIUM_MOLYBDATE, REAGENT_MOL);
        Compositions.registerDefault(stack -> stack.is(AMMONIUM_MOLYBDATE.get())
                ? Mixture.of(Heat.AMBIENT_K, RareMetals.AMMONIUM_MOLYBDATE, REAGENT_MOL) : null);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, RareMetalsModule::tooltip);
    }

    private static void tooltip(ItemTooltipEvent event) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
    }

    private RareMetalsModule() {}
}
