package com.trtr.compat.emi;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.ProcessCatalog;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Stacks;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.client.Minecraft;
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

    @Override
    public void register(EmiRegistry registry) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        List<ProcessEntry> entries = ProcessCatalog.visible(
                ProcessCatalog.build(registry.getRecipeManager(), minecraft.level.registryAccess()), minecraft.player);
        var grouped = ProcessCatalog.byCategory(entries);
        boolean selfTest = System.getenv("TRTR_COMPAT_SELFTEST") != null;
        int widgets = 0;
        for (ProcessCategory category : ProcessCategory.values()) {
            EmiRecipeCategory emiCategory = new EmiRecipeCategory(
                    ResourceLocation.fromNamespaceAndPath(TRTR.MODID, category.key()), EmiStack.of(Stacks.icon(category))) {
                @Override
                public Component getName() {
                    return EntryText.title(category);
                }
            };
            registry.addCategory(emiCategory);
            for (ItemStack station : Stacks.workstations(category)) {
                registry.addWorkstation(emiCategory, EmiStack.of(station));
            }
            for (ProcessEntry entry : grouped.get(category)) {
                ProcessEmiRecipe recipe = new ProcessEmiRecipe(emiCategory, entry);
                registry.addRecipe(recipe);
                if (selfTest) {
                    widgets += selfTest(recipe);
                }
            }
        }
        LOGGER.info("EMI: {} process entries registered in {} categories", entries.size(), ProcessCategory.values().length);
        if (selfTest) {
            LOGGER.info("EMI self-test: {} widgets built for {} entries", widgets, entries.size());
        }
    }

    /** 开发用自检（环境变量 TRTR_COMPAT_SELFTEST）：让每条配方把自己的控件摆一遍，返回控件数。 */
    private static int selfTest(ProcessEmiRecipe recipe) {
        int[] count = {0};
        int width = recipe.getDisplayWidth();
        int height = recipe.getDisplayHeight();
        recipe.addWidgets(new WidgetHolder() {
            @Override
            public int getWidth() {
                return width;
            }

            @Override
            public int getHeight() {
                return height;
            }

            @Override
            public <T extends Widget> T add(T widget) {
                count[0]++;
                return widget;
            }
        });
        return count[0];
    }
}
