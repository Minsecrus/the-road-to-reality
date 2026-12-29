package com.trtr.life;

import java.util.Set;
import java.util.stream.Collectors;

import com.trtr.TRTR;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * 本模块替换掉的原版配方（docs/020）：弓改为木 + 筋腱，箭要燧石箭镞，面包只能从砖烤炉出。
 * 新配方在 data/trtr/recipe；这里在每次重载后把原版的三条拿掉，做法与 crafting.RecipeTakeover 相同。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LifeRecipes {
    public static final Set<ResourceLocation> REPLACED = Set.of("bow", "arrow", "bread")
            .stream().map(ResourceLocation::withDefaultNamespace).collect(Collectors.toUnmodifiableSet());

    @SubscribeEvent
    public static void addReloadListener(AddReloadListenerEvent event) {
        RecipeManager manager = event.getServerResources().getRecipeManager();
        event.addListener(new SimplePreparableReloadListener<Boolean>() {
            @Override
            protected Boolean prepare(ResourceManager resources, ProfilerFiller profiler) {
                return Boolean.TRUE;
            }

            @Override
            protected void apply(Boolean prepared, ResourceManager resources, ProfilerFiller profiler) {
                strip(manager);
            }
        });
    }

    public static void strip(RecipeManager manager) {
        manager.replaceRecipes(manager.getOrderedRecipes().stream().filter(recipe -> !REPLACED.contains(recipe.id())).toList());
    }

    private LifeRecipes() {}
}
