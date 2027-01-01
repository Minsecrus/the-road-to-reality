package com.trtr.water;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.process.AirTemperature;
import com.trtr.process.Drainage;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/**
 * 勘察水系时看到的地：直接问群系的生成规则，不加载区块，任何线程都能问。
 * 一格只看中心一点（一问要七八微秒）：原版的河平均二三十米宽，一格十六米，漏不掉几处，漏掉的断口由水系自己接上。
 */
final class BiomeTerrain implements Drainage.Terrain {
    private final BiomeSource source;
    private final Climate.Sampler sampler;
    private final int quartY;
    private final boolean waters;
    private final Map<Holder<Biome>, Drainage.Spot> spots = new ConcurrentHashMap<>();

    BiomeTerrain(BiomeSource source, Climate.Sampler sampler, int seaLevel) {
        this.source = source;
        this.sampler = sampler;
        this.quartY = QuartPos.fromBlock(seaLevel);
        this.waters = source.possibleBiomes().stream().anyMatch(biome -> biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_OCEAN));
    }

    private Holder<Biome> biome(int x, int z) {
        return source.getNoiseBiome(QuartPos.fromBlock(x), quartY, QuartPos.fromBlock(z), sampler);
    }

    @Override
    public Drainage.Spot at(int x, int z) {
        return spots.computeIfAbsent(biome((x << 4) + 8, (z << 4) + 8), biome -> {
            Biome.ClimateSettings climate = biome.value().getModifiedClimateSettings();
            return new Drainage.Spot(biome.is(BiomeTags.IS_RIVER) ? Drainage.Ground.RIVER
                    : biome.is(BiomeTags.IS_OCEAN) ? Drainage.Ground.SEA : Drainage.Ground.LAND,
                    Drainage.runoffMm(AirTemperature.meanK(climate.temperature()), climate.downfall()));
        });
    }

    @Override
    public boolean hasWaters() {
        return waters;
    }
}
