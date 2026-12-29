package com.trtr.compat.jei;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.compat.recipes.EntryLayout;
import com.trtr.compat.recipes.InfoGate;
import com.trtr.compat.recipes.ProcessCatalog;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Stacks;
import com.trtr.compat.recipes.client.EntryDraw;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * JEI 插件（可选依赖）。只由 JEI 通过 {@link JeiPlugin} 注解发现并加载；模组自己的代码不引用本类，
 * 所以没装 JEI、或在专用服务器上，这个包里的类不会被加载。
 */
@JeiPlugin
public class TrtrJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "processes");
    static final Map<ProcessCategory, RecipeType<ProcessEntry>> TYPES = new EnumMap<>(ProcessCategory.class);
    /** 条件文字最多留几行的高度；超出的行不画。 */
    private static final int MAX_LINES = 8;

    private static final Logger LOGGER = LoggerFactory.getLogger("trtr/compat");

    private static TrtrJeiPlugin active;

    static {
        for (ProcessCategory category : ProcessCategory.values()) {
            TYPES.put(category, RecipeType.create(TRTR.MODID, category.key(), ProcessEntry.class));
        }
        InfoGate.addListener(() -> {
            if (active != null) active.refresh();
        });
    }

    private List<ProcessEntry> entries = List.of();
    private final Set<String> shown = new HashSet<>();
    private IJeiRuntime runtime;

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    private static String key(ProcessEntry entry) {
        return entry.category().key() + "/" + entry.id();
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        Minecraft minecraft = Minecraft.getInstance();
        entries = minecraft.level == null ? List.of() : ProcessCatalog.build(minecraft.level);
        shown.clear();
        IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
        Map<ProcessCategory, List<ProcessEntry>> grouped = ProcessCatalog.byCategory(entries);
        for (ProcessCategory category : ProcessCategory.values()) {
            int rows = 0;
            int lines = 1;
            for (ProcessEntry entry : grouped.get(category)) {
                rows = Math.max(rows, EntryLayout.rows(entry));
                lines = Math.max(lines, EntryDraw.lineCount(entry));
            }
            registration.addRecipeCategories(new ProcessRecipeCategory(TYPES.get(category), category, gui, rows,
                    Math.min(MAX_LINES, lines)));
        }
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        Map<ProcessCategory, List<ProcessEntry>> grouped =
                ProcessCatalog.byCategory(ProcessCatalog.visible(entries, Minecraft.getInstance().player));
        grouped.forEach((category, list) -> {
            if (list.isEmpty()) return;
            registration.addRecipes(TYPES.get(category), list);
            list.forEach(entry -> shown.add(key(entry)));
        });
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        for (ProcessCategory category : ProcessCategory.values()) {
            for (ItemStack station : Stacks.workstations(category)) {
                registration.addRecipeCatalyst(station, TYPES.get(category));
            }
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        active = this;
        LOGGER.info("JEI: {} process entries registered in {} categories", shown.size(), TYPES.size());
        if (System.getenv("TRTR_COMPAT_SELFTEST") != null) {
            // JEI only finishes wiring its runtime after this callback returns; run on the next client tick.
            Minecraft.getInstance().tell(() -> selfTest(jeiRuntime));
        }
    }

    /**
     * 开发用自检（环境变量 TRTR_COMPAT_SELFTEST）：向 JEI 要回每个类别的条目，并让 JEI 为每条排一次版，
     * 这样不用手动翻页也能确认 setRecipe 对每条都走得通。结果写进日志。
     */
    private void selfTest(IJeiRuntime jeiRuntime) {
        var manager = jeiRuntime.getRecipeManager();
        var focuses = jeiRuntime.getJeiHelpers().getFocusFactory().getEmptyFocusGroup();
        int held = 0;
        int laidOut = 0;
        int drawn = 0;
        for (ProcessCategory category : ProcessCategory.values()) {
            RecipeType<ProcessEntry> type = TYPES.get(category);
            var jeiCategory = manager.getRecipeCategory(type);
            List<ProcessEntry> recipes = manager.createRecipeLookup(type).get().toList();
            long stations = manager.createRecipeCatalystLookup(type).get().count();
            held += recipes.size();
            for (ProcessEntry entry : recipes) {
                var layout = manager.createRecipeLayoutDrawable(jeiCategory, entry, focuses);
                if (layout.isEmpty()) continue;
                laidOut++;
                // Draw once into a throwaway GuiGraphics so the slot, arrow and text drawing code really runs.
                Minecraft minecraft = Minecraft.getInstance();
                GuiGraphics graphics = new GuiGraphics(minecraft, minecraft.renderBuffers().bufferSource());
                layout.get().drawRecipe(graphics, 0, 0);
                graphics.flush();
                drawn++;
            }
            LOGGER.info("JEI self-test: {} holds {} entries, {} workstations, {}x{}", category.key(), recipes.size(), stations,
                    jeiCategory.getWidth(), jeiCategory.getHeight());
        }
        LOGGER.info("JEI self-test: {} entries held by JEI, {} laid out, {} drawn, {} registered", held, laidOut, drawn, shown.size());
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        if (active == this) active = null;
    }

    /** 玩家新记下了反应：把刚变成可见的条目补进 JEI，不用重载资源。 */
    private void refresh() {
        if (runtime == null) return;
        Map<ProcessCategory, List<ProcessEntry>> added = new EnumMap<>(ProcessCategory.class);
        for (ProcessEntry entry : ProcessCatalog.visible(entries, Minecraft.getInstance().player)) {
            if (shown.add(key(entry))) {
                added.computeIfAbsent(entry.category(), category -> new ArrayList<>()).add(entry);
            }
        }
        added.forEach((category, list) -> runtime.getRecipeManager().addRecipes(TYPES.get(category), list));
    }
}
