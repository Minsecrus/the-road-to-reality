package com.trtr.forge;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.Forging;
import net.minecraft.world.item.ItemStack;

/**
 * 铁坯：块炼炉的产物、锻打的起点（docs/013）。成分是金属铁、渣（铁橄榄石等含氧相）和少量碳。
 * 块炼炉模块从这里取物品；之后的密实化、成形、渗碳、热处理都在本模块。
 */
public final class Blooms {
    /** 冷的铁坯。成分里的气体会被丢掉；金属量、含渣量、含碳量都按给定成分算。 */
    public static ItemStack create(Mixture mixture) {
        ItemStack bloom = new ItemStack(ForgeModule.IRON_BLOOM.get());
        Workpieces.setComposition(bloom, mixture);
        Workpieces.setSlag(bloom, IronProperties.slagPercent(mixture.withoutGases()));
        return bloom;
    }

    /** 刚出炉的热铁坯：温度按惰性求值从 gameTime 起在 ambientK 的空气里冷却。 */
    public static ItemStack createHot(Mixture mixture, double temperatureK, long gameTime, double ambientK) {
        ItemStack bloom = create(mixture);
        Workpieces.setTemperature(bloom, temperatureK, gameTime, ambientK);
        return bloom;
    }

    /** 标准铁坯的成分（docs/013）：含渣 25%（质量）、含碳 0.05% 的熟铁坯。 */
    public static Mixture typical(double ironMol) {
        return typical(ironMol, Forging.BLOOM_SLAG_PERCENT, Workpieces.WROUGHT_CARBON_PERCENT);
    }

    /** 金属铁 ironMol，渣占总质量 slagPercent，碳占铁碳总量 carbonPercent（质量）。 */
    public static Mixture typical(double ironMol, double slagPercent, double carbonPercent) {
        Mixture metal = IronProperties.withCarbonPercent(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, ironMol), carbonPercent);
        return IronProperties.withSlagPercent(metal.plus(ForgeSubstances.FAYALITE, 1), slagPercent);
    }

    private Blooms() {}
}
