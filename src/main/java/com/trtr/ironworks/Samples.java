package com.trtr.ironworks;

import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.measure.Stamps;
import com.trtr.process.CastIron;
import com.trtr.process.Steelmaking;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 取样勺：从熔池里舀一小勺，倒在铁板上凝成一块试样，打着时间和地点。炉前工看它的断口和火花估含碳，
 * 送化验台燃烧定碳、放到显微镜下才有准数。看过的试样是块好料，扔回炉里就是。
 */
final class Samples {
    /** 一块试样的铁，mol：不到三百克。 */
    private static final double FE_MOL = 5;

    /** 舀一勺给玩家，返回剩下的熔池。molten 为假时舀不动，熔池原样还回来。 */
    static Mixture scoop(Player player, BlockEntity furnace, Mixture bath, boolean molten) {
        return scoop(player, furnace, bath, bath, molten);
    }

    /** 同上；grade 是此刻这一池金属的成分（搅炼炉的碳按搅的进度算，不直接写在熔池里）。 */
    static Mixture scoop(Player player, BlockEntity furnace, Mixture bath, Mixture grade, boolean molten) {
        if (!molten || Steelmaking.ironMol(bath) < 2 * FE_MOL) {
            player.displayClientMessage(Component.translatable("message.trtr.sample.nothing"), true);
            return bath;
        }
        Mixture metal = CastIron.portion(IronProperties.metalPart(grade), FE_MOL).atTemperature(com.trtr.chem.Heat.AMBIENT_K);
        ItemStack sample = new ItemStack(ForgeModule.IRON_SCRAP.get());
        Workpieces.setComposition(sample, metal);
        sample.set(KnowledgeModule.SAMPLED.get(), Stamps.at(furnace.getLevel(), furnace.getBlockPos()));
        sample.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.metal_sample"));
        KnappingMenu.give(player, sample);
        Mixture left = bath;
        Mixture taken = CastIron.portion(IronProperties.metalPart(bath), FE_MOL);
        for (Map.Entry<Substance, Double> part : taken.asMap().entrySet()) left = left.plus(part.getKey(), -part.getValue());
        return left;
    }

    private Samples() {}
}
