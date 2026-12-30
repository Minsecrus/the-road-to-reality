package com.trtr.lime;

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

/** 本模块替换掉的原版配方：望远镜要两片透镜（docs/013 玻璃制品），不再用紫水晶。做法与 life.LifeRecipes 相同。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LimeRecipes {
    public static final Set<ResourceLocation> REPLACED = Set.of("spyglass")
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
                manager.replaceRecipes(manager.getOrderedRecipes().stream().filter(recipe -> !REPLACED.contains(recipe.id())).toList());
            }
        });
    }

    private LimeRecipes() {}
}
