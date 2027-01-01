package com.trtr.fluid;

import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.compat.api.Climate;
import com.trtr.process.AirTemperature;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 一处自然的空气，几度、多潮：从世界里取群系、高度、遮蔽、时刻和天气，交给 {@link AirTemperature} 算。
 *
 * <p>和外面通不通气看天光：露天 15 级，屋里离门窗越远越暗，封死的房间和深处的矿道是 0。
 *
 * <p>设备每秒都问，所以群系、天光和头顶有没有遮挡十秒才看一次，按格子记着；时刻和雨势每次现取。
 * 客户端的世界不记，直接看。
 */
final class NaturalAir {
    private static final int SURVEY_TICKS = 200;
    /** 埋在地下这么多格、见不到光的地方算矿道、地窖，四壁返潮。 */
    private static final int DEEP = 4;
    private static final Map<ServerLevel, Sites> SITES = new WeakHashMap<>();

    /**
     * @param chillK 下雨下雪时直接淋着要低多少；有遮挡或者这里不下雨是 0
     * @param vapourPa 平常空气里的水汽；一天里差不多不变，相对湿度跟着气温走
     */
    private record Site(double meanK, double swingK, double openness, double chillK, double vapourPa, long surveyed) {
        double at(Level level) {
            double rain = chillK == 0 && openness == 0 ? 0 : level.getRainLevel(1);
            return AirTemperature.airK(meanK, swingK, openness, level.getDayTime(), rain) - chillK * rain;
        }
    }

    /** 这一处空气里的水汽，Pa。airK 是要在几度的地方问：露天、屋里、冷库里是同一股空气。 */
    static double humidity(Level level, BlockPos pos, double airK) {
        Site site = site(level, pos);
        double rain = site.chillK == 0 ? 0 : level.getRainLevel(1) * site.openness;
        double dry = AirTemperature.humidity(site.vapourPa, airK);
        return Math.max(dry, dry + (AirTemperature.NEARLY_SATURATED - dry) * rain);
    }

    /** 不下雨时，同一股空气在 airK 度下的相对湿度。 */
    static double meanHumidity(Level level, BlockPos pos, double airK) {
        return AirTemperature.humidity(site(level, pos).vapourPa, airK);
    }

    private static final class Sites {
        final Long2ObjectOpenHashMap<Site> byPos = new Long2ObjectOpenHashMap<>();
        long swept;
    }

    static double at(Level level, BlockPos pos) {
        return site(level, pos).at(level);
    }

    /** 昼夜平均：地面水体和深处的岩石就是这个温度。 */
    static double mean(Level level, BlockPos pos) {
        return site(level, pos).meanK;
    }

    private static Site site(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return survey(level, pos);
        }
        long now = level.getGameTime();
        Sites sites = SITES.computeIfAbsent(server, key -> new Sites());
        Site known = sites.byPos.get(pos.asLong());
        if (known != null && now < known.surveyed + SURVEY_TICKS) {
            return known;
        }
        if (now >= sites.swept + SURVEY_TICKS) {
            // Whoever still asks has been surveyed again within the interval: the rest are gone.
            sites.byPos.values().removeIf(site -> now >= site.surveyed + 2 * SURVEY_TICKS);
            sites.swept = now;
        }
        Site fresh = survey(level, pos);
        sites.byPos.put(pos.asLong(), fresh);
        return fresh;
    }

    private static Site survey(Level level, BlockPos pos) {
        Biome biome = level.getBiome(pos).value();
        Biome.ClimateSettings climate = biome.getModifiedClimateSettings();
        // The modifier only tells open water from ice in the frozen oceans; it does not look at the height.
        float temperature = climate.temperatureModifier().modifyTemperature(pos, climate.temperature());
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        int light = level.getBrightness(LightLayer.SKY, pos); // a machine is dark inside: the brightest side counts
        for (Direction side : Direction.values()) {
            light = Math.max(light, level.getBrightness(LightLayer.SKY, pos.relative(side)));
        }
        double chill = 0;
        if (light == 15 && surface <= pos.getY() + 1) {
            chill = switch (biome.getPrecipitationAt(pos)) {
                case RAIN -> AirTemperature.RAIN_CHILL_K;
                case SNOW -> AirTemperature.SNOW_CHILL_K;
                case NONE -> 0;
            };
        }
        double season = Climate.seasonK(level, pos) * (light > 0 ? 1 : AirTemperature.seasonReaching(surface - pos.getY()));
        double meanK = AirTemperature.meanK(temperature, pos.getY()) + season;
        boolean deep = light == 0 && surface - pos.getY() > DEEP;
        double vapour = (deep ? AirTemperature.NEARLY_SATURATED : AirTemperature.meanHumidity(climate.downfall())) * AirTemperature.saturationPa(meanK);
        return new Site(meanK, AirTemperature.swingK(climate.downfall()), light / 15.0, chill, vapour, level.getGameTime());
    }

    private NaturalAir() {}
}
