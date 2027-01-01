package com.trtr.compat.sereneseasons;

import com.trtr.compat.api.Climate;
import com.trtr.process.ClimateRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import sereneseasons.api.season.ISeasonState;
import sereneseasons.api.season.Season;
import sereneseasons.api.season.SeasonHelper;

/**
 * Serene Seasons 接入：气候接缝改为看季节。只用它公开的 sereneseasons.api.season 包。
 * 有四季的地方 = 主世界类维度里、不在它的黑名单标签里、不是热带群系；其余地方保持只看群系的旧行为。
 * 只有在装了 sereneseasons 时才会加载本类。
 */
public final class SereneSeasonsCompat implements Climate.Service {
    public static final String NAME = "serene_seasons";
    /** Serene Seasons 自己的"无季节效果"群系标签。 */
    private static final TagKey<Biome> BLACKLISTED = TagKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath("sereneseasons", "blacklisted_biomes"));

    public static void install() {
        Climate.set(new SereneSeasonsCompat());
    }

    /** 该处是否有四季。 */
    public static boolean seasonal(Level level, BlockPos pos) {
        if (!level.dimensionType().natural()) return false;
        Holder<Biome> biome = level.getBiome(pos);
        return !biome.is(BLACKLISTED) && !SeasonHelper.usesTropicalSeasons(biome);
    }

    /** 当前季节；季节数据还没准备好时返回 null（按没有季节处理）。 */
    public static ClimateRules.Season season(Level level) {
        ISeasonState state = SeasonHelper.getSeasonState(level);
        Season season = state == null ? null : state.getSeason();
        if (season == null) return null;
        return switch (season) {
            case SPRING -> ClimateRules.Season.SPRING;
            case SUMMER -> ClimateRules.Season.SUMMER;
            case AUTUMN -> ClimateRules.Season.AUTUMN;
            case WINTER -> ClimateRules.Season.WINTER;
        };
    }

    /** 链泵用：有四季的地方冬季、且进水口上方露天时，水面封冻。井下的水不冻。 */
    public static boolean surfaceWaterFrozen(Level level, BlockPos water) {
        return seasonal(level, water) && season(level) == ClimateRules.Season.WINTER && level.canSeeSky(water.above());
    }

    @Override
    public boolean isFreezing(Level level, BlockPos pos) {
        boolean seasonal = seasonal(level, pos);
        return ClimateRules.freezing(Climate.coldBiome(level, pos), seasonal, seasonal ? season(level) : null);
    }

    @Override
    public boolean isWinter(Level level, BlockPos pos) {
        boolean seasonal = seasonal(level, pos);
        return ClimateRules.winter(Climate.coldBiome(level, pos), seasonal, seasonal ? season(level) : null);
    }

    @Override
    public double windFactor(Level level, BlockPos pos) {
        boolean seasonal = seasonal(level, pos);
        return ClimateRules.windFactor(seasonal, seasonal ? season(level) : null);
    }

    @Override
    public double seasonK(Level level, BlockPos pos) {
        boolean seasonal = seasonal(level, pos);
        return ClimateRules.seasonK(seasonal, seasonal ? season(level) : null);
    }

    @Override
    public String name() {
        return NAME;
    }

    private SereneSeasonsCompat() {}
}
