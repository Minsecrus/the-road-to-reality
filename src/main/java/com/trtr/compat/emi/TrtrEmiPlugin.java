package com.trtr.compat.emi;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.ProcessCatalog;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Stacks;
import com.trtr.haulage.client.PackPanel;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EMI 插件（可选依赖）。只由 EMI 通过 {@link EmiEntrypoint} 注解发现并加载；模组自己的代码不引用本类。
 * EMI 每次重载都会重新调用 register，所以"反应"类别在重载（进世界、F3+T）时按玩家当时的知识筛选。
 */
@EmiEntrypoint
public class TrtrEmiPlugin implements EmiPlugin {
    private static final Logger LOGGER = LoggerFactory.getLogger("trtr/compat");

    private static final java.util.Map<ProcessCategory, EmiRecipeCategory> CATEGORIES = new java.util.concurrent.ConcurrentHashMap<>();

    /** 打开一个工序类别的页面（隐藏客户端检查用，按类名反射调用）。EMI 还没载入完返回 false。 */
    public static boolean open(String category) {
        EmiRecipeCategory known = CATEGORIES.get(ProcessCategory.valueOf(category));
        if (known == null || dev.emi.emi.api.EmiApi.getRecipeManager().getRecipes(known).isEmpty()) return false;
        dev.emi.emi.api.EmiApi.displayRecipeCategory(known);
        return true;
    }

    @Override
    public void register(EmiRegistry registry) {
        // 容器界面右边的背包格子，别盖住
        registry.addGenericExclusionArea((screen, areas) -> {
            Rect2i area = PackPanel.area(screen);
            if (area != null) areas.accept(new Bounds(area.getX(), area.getY(), area.getWidth(), area.getHeight()));
        });
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        List<ProcessEntry> entries = ProcessCatalog.visible(
                ProcessCatalog.build(registry.getRecipeManager(), minecraft.level.registryAccess()), minecraft.player);
        var grouped = ProcessCatalog.byCategory(entries);
        for (ProcessCategory category : ProcessCategory.values()) {
            EmiRecipeCategory emiCategory = new EmiRecipeCategory(
                    ResourceLocation.fromNamespaceAndPath(TRTR.MODID, category.key()), EmiStack.of(Stacks.icon(category))) {
                @Override
                public Component getName() {
                    return EntryText.title(category);
                }
            };
            CATEGORIES.put(category, emiCategory);
            registry.addCategory(emiCategory);
            for (ItemStack station : Stacks.workstations(category)) {
                registry.addWorkstation(emiCategory, EmiStack.of(station));
            }
            for (ProcessEntry entry : grouped.get(category)) {
                registry.addRecipe(new ProcessEmiRecipe(emiCategory, entry));
            }
        }
        LOGGER.info("EMI: {} process entries registered in {} categories", entries.size(), ProcessCategory.values().length);
    }
}
