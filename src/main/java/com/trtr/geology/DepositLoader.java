package com.trtr.geology;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.RockType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import org.slf4j.Logger;

/**
 * 矿床类型的数据加载（docs/023 数据驱动）：data/&lt;命名空间&gt;/trtr/deposit/*.json。
 * 数据包可以增删改矿床；重载后各世界的矿床分布缓存作废，已生成的区块不变。
 */
public final class DepositLoader extends SimpleJsonResourceReloadListener {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile List<DepositType> types = List.of();

    public DepositLoader() {
        super(new Gson(), "trtr/deposit");
    }

    public static List<DepositType> types() {
        return types;
    }

    public static DepositType type(String id) {
        for (DepositType type : types) {
            if (type.id().equals(id)) return type;
        }
        return null;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<DepositType> loaded = new ArrayList<>();
        files.forEach((id, json) -> {
            try {
                loaded.add(parse(id.toString(), GsonHelper.convertToJsonObject(json, "deposit")));
            } catch (RuntimeException error) {
                LOGGER.error("TRTR geology: cannot read deposit {}: {}", id, error.getMessage());
            }
        });
        loaded.sort(Comparator.comparing(DepositType::id)); // 顺序进入种子，必须确定
        types = List.copyOf(loaded);
        GeologyWorld.reset();
        LOGGER.info("TRTR geology: loaded {} deposit types", loaded.size());
    }

    public static DepositType parse(String id, JsonObject json) {
        JsonObject shape = GsonHelper.getAsJsonObject(json, "shape");
        DepositType.Kind kind = DepositType.Kind.valueOf(GsonHelper.getAsString(shape, "type").toUpperCase(java.util.Locale.ROOT));
        DepositType.Builder builder = DepositType.builder(id, kind)
                .frequency(GsonHelper.getAsDouble(json, "frequency", 0))
                .hosts(rocks(json, "host"))
                .followSurface(GsonHelper.getAsBoolean(shape, "follow_surface", false))
                .zonesFromSurface(GsonHelper.getAsString(json, "zones_from", "top").equals("surface"))
                .fill(GsonHelper.getAsDouble(json, "fill", 1))
                .gradeBias(GsonHelper.getAsDouble(json, "grade_bias", 0))
                .richerBelow(GsonHelper.getAsDouble(json, "richer_below", 0));
        double[] range;
        if ((range = range(shape, "length")) != null) builder.length(range[0], range[1]);
        if ((range = range(shape, "thickness")) != null) builder.thickness(range[0], range[1]);
        if ((range = range(shape, "depth")) != null) builder.depth(range[0], range[1]);
        if ((range = range(shape, "dip")) != null) builder.dip(range[0], range[1]);
        if ((range = range(shape, "radius")) != null) builder.radius(range[0], range[1]);
        if ((range = range(json, "top")) != null) builder.top(range[0], range[1]);
        if (json.has("near")) {
            JsonObject near = GsonHelper.getAsJsonObject(json, "near");
            builder.near(rocks(near, "rocks"), GsonHelper.getAsInt(near, "radius"));
        }
        if (json.has("biomes")) {
            JsonElement biomes = json.get("biomes");
            List<String> selectors = new ArrayList<>();
            if (biomes.isJsonArray()) biomes.getAsJsonArray().forEach(element -> selectors.add(element.getAsString()));
            else selectors.add(biomes.getAsString());
            builder.biomes(String.join(",", selectors));
        }
        if (json.has("bodies")) {
            JsonObject bodies = GsonHelper.getAsJsonObject(json, "bodies");
            double[] count = range(bodies, "count");
            builder.bodies(count == null ? 1 : count[0], count == null ? 1 : count[1], GsonHelper.getAsDouble(bodies, "spread", 0));
        }
        if (json.has("deep")) {
            if (kind != DepositType.Kind.LENS) throw new IllegalArgumentException("only a lens has deep bodies");
            JsonObject deep = GsonHelper.getAsJsonObject(json, "deep");
            double[] top = range(deep, "top"), count = range(deep, "count");
            builder.deep(new DepositType.Deep(new DepositType.Range(top[0], top[1]), new DepositType.Range(count[0], count[1]),
                    GsonHelper.getAsDouble(deep, "scale", 1)));
        }
        if (json.has("replace")) {
            Set<String> replace = new HashSet<>();
            GsonHelper.getAsJsonArray(json, "replace").forEach(element -> replace.add(element.getAsString()));
            builder.extraReplace(replace);
        }
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "zones")) {
            JsonObject zone = element.getAsJsonObject();
            List<DepositType.OreEntry> ores = new ArrayList<>();
            for (JsonElement oreElement : GsonHelper.getAsJsonArray(zone, "ores")) {
                JsonObject ore = oreElement.getAsJsonObject();
                ores.add(new DepositType.OreEntry(GsonHelper.getAsString(ore, "block"),
                        GsonHelper.getAsDouble(ore, "weight", 1), GsonHelper.getAsDouble(ore, "grade_bias", 0)));
            }
            builder.zone(new DepositType.Zone(GsonHelper.getAsString(zone, "name", ""), GsonHelper.getAsDouble(zone, "from", 0),
                    zone.has("to") ? GsonHelper.getAsDouble(zone, "to") : Double.POSITIVE_INFINITY, List.copyOf(ores),
                    GsonHelper.getAsDouble(zone, "patch", DepositType.Zone.DEFAULT_PATCH)));
        }
        if (json.has("accessories")) {
            for (JsonElement element : GsonHelper.getAsJsonArray(json, "accessories")) {
                JsonObject accessory = element.getAsJsonObject();
                builder.accessory(GsonHelper.getAsString(accessory, "block"), GsonHelper.getAsString(accessory, "side").equals("below"),
                        GsonHelper.getAsInt(accessory, "thickness", 1), GsonHelper.getAsDouble(accessory, "chance", 1));
            }
        }
        if (json.has("indicators")) {
            JsonObject indicators = GsonHelper.getAsJsonObject(json, "indicators");
            if (indicators.has("float")) {
                JsonObject stones = indicators.getAsJsonObject("float");
                builder.floatStones(GsonHelper.getAsString(stones, "block"), GsonHelper.getAsInt(stones, "radius"), GsonHelper.getAsDouble(stones, "density"));
            }
            if (indicators.has("plant")) {
                JsonObject plant = indicators.getAsJsonObject("plant");
                builder.plant(GsonHelper.getAsString(plant, "block"), GsonHelper.getAsInt(plant, "radius"), GsonHelper.getAsDouble(plant, "density"));
            }
        }
        if (json.has("placer")) {
            JsonObject placer = GsonHelper.getAsJsonObject(json, "placer");
            builder.placer(GsonHelper.getAsString(placer, "mineral"), GsonHelper.getAsInt(placer, "range"));
        }
        return builder.build();
    }

    private static List<RockType> rocks(JsonObject json, String key) {
        List<RockType> rocks = new ArrayList<>();
        if (json.has(key)) {
            for (JsonElement element : GsonHelper.getAsJsonArray(json, key)) {
                RockType rock = RockType.byKey(element.getAsString());
                if (rock == null) throw new IllegalArgumentException("unknown rock " + element.getAsString());
                rocks.add(rock);
            }
        }
        return rocks;
    }

    /** 数值或 [最小, 最大]。 */
    private static double[] range(JsonObject json, String key) {
        if (!json.has(key)) return null;
        JsonElement element = json.get(key);
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            return new double[] {array.get(0).getAsDouble(), array.get(1).getAsDouble()};
        }
        return new double[] {element.getAsDouble(), element.getAsDouble()};
    }
}
