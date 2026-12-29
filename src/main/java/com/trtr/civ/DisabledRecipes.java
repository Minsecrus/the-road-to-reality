package com.trtr.civ;

import java.io.Reader;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

/**
 * 数据驱动的配方禁用清单（ADR-008；docs/023 六）。读取所有数据包里的
 * {@code data/<命名空间>/trtr/disabled_recipes/*.json}，格式与标签相同：
 *
 * <pre>{ "replace": false, "values": ["minecraft:iron_pickaxe", ...] }</pre>
 *
 * 同名文件按数据包顺序合并，{@code replace: true} 丢弃更低优先级数据包里的同名文件；不同文件取并集。
 * 在原版配方加载之后、{@code RecipeTakeover} 之后运行，只做删除。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class DisabledRecipes {
    public static final String DIRECTORY = "trtr/disabled_recipes";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static volatile Set<ResourceLocation> current = Set.of();

    /** 最近一次重载读到的清单。 */
    public static Set<ResourceLocation> current() {
        return current;
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void addReloadListener(AddReloadListenerEvent event) {
        RecipeManager manager = event.getServerResources().getRecipeManager();
        event.addListener(new SimplePreparableReloadListener<Set<ResourceLocation>>() {
            @Override
            protected Set<ResourceLocation> prepare(ResourceManager resources, ProfilerFiller profiler) {
                return read(resources);
            }

            @Override
            protected void apply(Set<ResourceLocation> disabled, ResourceManager resources, ProfilerFiller profiler) {
                current = Set.copyOf(disabled);
                LOGGER.info("TRTR: removed {} recipes named by {} disabled-recipe entries", strip(manager, disabled),
                        disabled.size());
            }
        });
    }

    public static Set<ResourceLocation> read(ResourceManager resources) {
        Set<ResourceLocation> disabled = new HashSet<>();
        Map<ResourceLocation, List<Resource>> files = resources.listResourceStacks(DIRECTORY,
                path -> path.getPath().endsWith(".json"));
        files.forEach((file, stack) -> {
            Set<ResourceLocation> merged = new HashSet<>();
            for (Resource resource : stack) {
                try (Reader reader = resource.openAsReader()) {
                    JsonObject json = GsonHelper.parse(reader);
                    if (GsonHelper.getAsBoolean(json, "replace", false)) {
                        merged.clear();
                    }
                    for (JsonElement value : GsonHelper.getAsJsonArray(json, "values")) {
                        merged.add(ResourceLocation.parse(GsonHelper.convertToString(value, "value")));
                    }
                } catch (Exception error) {
                    LOGGER.error("TRTR: bad disabled-recipe list {} in pack {}", file, resource.sourcePackId(), error);
                }
            }
            disabled.addAll(merged);
        });
        ADJUSTERS.forEach(adjuster -> adjuster.accept(disabled));
        return disabled;
    }

    public static int strip(RecipeManager manager, Set<ResourceLocation> disabled) {
        var kept = manager.getOrderedRecipes().stream().filter(recipe -> !disabled.contains(recipe.id())).toList();
        int removed = manager.getRecipes().size() - kept.size();
        if (removed > 0) {
            manager.replaceRecipes(kept);
        }
        return removed;
    }

    private DisabledRecipes() {}

    private static final List<java.util.function.Consumer<Set<ResourceLocation>>> ADJUSTERS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：读完数据包里的清单后再增删配方 id（脚本接入用）。每次重载都会调用，可能不在主线程。 */
    public static void registerAdjuster(java.util.function.Consumer<Set<ResourceLocation>> adjuster) {
        ADJUSTERS.add(adjuster);
    }
}
