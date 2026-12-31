package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.List;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.chem.Element;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.Cementation;
import com.trtr.process.LeadSmelting;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 本模块物品的提示：一句用法，加上粗铅的含银、焊料的熔点、黄铜的含锌、渗锌坩埚里封着什么。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LeadSilverTooltips {
    private static final Set<String> HINTED = Set.of("litharge", "amalgam", "brass_fitting", "lead_ingot", "crude_lead", "lead_sheet", "solder", "liquation_cake",
            "silver_button", "silver_ingot", "zinc_ingot", "brass_ingot", "bone_ash", "cupel", "spent_cupel",
            "mercury_flask", "sulfur", "green_vitriol", "cementation_crucible", "lead_pan", "cupellation_hearth",
            "zinc_retort", "weathering_bed");

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(TRTR.MODID) || !HINTED.contains(id.getPath())) {
            return;
        }
        List<Component> lines = event.getToolTip();
        int at = Math.min(1, lines.size());
        lines.add(at++, Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        Mixture mixture = Compositions.of(stack);
        if (stack.is(LeadSilverModule.CRUDE_LEAD.get()) || stack.is(LeadSilverModule.LIQUATION_CAKE.get())) {
            lines.add(at, Component.translatable("tooltip.trtr.silver_content",
                    number(LeadSmelting.silverPerHundredLead(mixture), 2)).withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(LeadSilverModule.SOLDER.get())) {
            lines.add(at, Component.translatable("tooltip.trtr.solder_liquidus",
                    number(MaterialProperties.weightPercent(mixture, Element.SN), 0), number(LeadAlloys.liquidus(mixture), 0))
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(LeadSilverModule.BRASS_INGOT.get())) {
            lines.add(at, Component.translatable("tooltip.trtr.brass_zinc", number(Cementation.zincPercent(mixture), 0))
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(LeadSilverModule.SILVER_BUTTON.get())) {
            lines.add(at, Component.translatable("tooltip.trtr.silver_button_amount", number(mixture.amountOf(SILVER), 3))
                    .withStyle(ChatFormatting.YELLOW));
        } else if (stack.is(LeadSilverModule.CEMENTATION_CRUCIBLE.get()) && stack.has(TRTRComponents.COMPOSITION.get())) {
            lines.add(at, Component.translatable(mixture.contains(BETA_BRASS) ? "tooltip.trtr.cementation_crucible.fired"
                    : "tooltip.trtr.cementation_crucible.packed").withStyle(ChatFormatting.YELLOW));
        }
    }

    private static String number(double value, int digits) {
        return String.format(java.util.Locale.ROOT, "%." + digits + "f", value);
    }

    private LeadSilverTooltips() {}
}
