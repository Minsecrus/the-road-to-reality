package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.process.Describing.Quality;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 仪器装配（docs/022 三：仪器自身的精度受制造质量影响——玻璃是否退火、砝码材料）。无序合成，每件仪器三样料；
 * 成品的质量看用的料：没退火的玻璃件做出来的是粗的；砝码、压载、刻度、热电偶用好料做出来的是精的。
 *
 * <pre>
 * 天平      黄铜锭（梁）+ 铁刀头（刀口）+ 砝码：铅锭 粗 / 黄铜锭 标准 / 银锭 精
 * 比重计    玻璃管 + 麻线 + 压载：铅皮 标准 / 汞 精
 * 水银温度计 玻璃管 + 汞 + 刻度：木棍 标准 / 黄铜锭 精
 * 高温计    电流表 + 铜环 + 热电偶的另一极：铁钉 标准 / 铂网 精
 * 千分尺    精密丝杠 + 铁锭（弓架）+ 套筒：青铜 标准 / 黄铜 精
 * 滴定管    玻璃管 + 玻璃瓶 + 纯碱（标准溶液）
 * 分光镜    望远镜 + 玻璃透镜（磨成棱镜）+ 黄铜锭
 * 显微镜    放大镜 + 玻璃透镜 + 黄铜锭
 * </pre>
 */
public class InstrumentRecipe extends CustomRecipe {
    /** 一样料：可以用的物品 id，和各自给成品的质量。 */
    record Part(List<String> items, List<Quality> grades) {
        static Part of(String item) {
            return new Part(List.of(item), List.of(Quality.STANDARD));
        }

        Quality grade(ItemStack stack) {
            String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
            int index = items.indexOf(id);
            return index < 0 ? null : grades.get(index);
        }
    }

    record Plan(Supplier<Item> result, List<Part> parts) {}

    private static Part graded(Object... pairs) {
        List<String> items = new ArrayList<>();
        List<Quality> grades = new ArrayList<>();
        for (int index = 0; index < pairs.length; index += 2) {
            items.add((String) pairs[index]);
            grades.add((Quality) pairs[index + 1]);
        }
        return new Part(items, grades);
    }

    static final List<Plan> PLANS = List.of(
            new Plan(KnowledgeModule.BALANCE, List.of(Part.of("trtr:brass_ingot"), Part.of("trtr:iron_knife_head"),
                    graded("trtr:lead_ingot", Quality.CRUDE, "trtr:brass_ingot", Quality.STANDARD, "trtr:silver_ingot", Quality.FINE))),
            new Plan(KnowledgeModule.HYDROMETER, List.of(Part.of("trtr:glass_tube"), Part.of("trtr:thread"),
                    graded("trtr:lead_sheet", Quality.STANDARD, "trtr:mercury_flask", Quality.FINE))),
            new Plan(KnowledgeModule.MERCURY_THERMOMETER, List.of(Part.of("trtr:glass_tube"), Part.of("trtr:mercury_flask"),
                    graded("minecraft:stick", Quality.STANDARD, "trtr:brass_ingot", Quality.FINE))),
            new Plan(KnowledgeModule.PYROMETER, List.of(Part.of("trtr:ammeter"), Part.of("trtr:copper_ring"),
                    graded("trtr:iron_nails", Quality.STANDARD, "trtr:platinum_net", Quality.FINE))),
            // a worm wheel to count the turns, a clock to time them, and a spring for the pull
            new Plan(KnowledgeModule.DYNAMOMETER, List.of(Part.of("trtr:wooden_gear"), Part.of("minecraft:clock"),
                    graded("minecraft:iron_ingot", Quality.STANDARD, "trtr:brass_ingot", Quality.FINE))),
            // a fine screw in a bow: the screw is the instrument
            new Plan(KnowledgeModule.MICROMETER, List.of(Part.of("trtr:precision_lead_screw"), Part.of("minecraft:iron_ingot"),
                    graded("trtr:bronze_ingot", Quality.STANDARD, "trtr:brass_ingot", Quality.FINE))),
            new Plan(KnowledgeModule.BURETTE, List.of(Part.of("trtr:glass_tube"), Part.of("trtr:glass_flask"), Part.of("trtr:soda_ash"))),
            new Plan(KnowledgeModule.SPECTROSCOPE, List.of(Part.of("minecraft:spyglass"), Part.of("trtr:glass_lens"), Part.of("trtr:brass_ingot"))),
            new Plan(KnowledgeModule.MICROSCOPE, List.of(Part.of("trtr:magnifier"), Part.of("trtr:glass_lens"), Part.of("trtr:brass_ingot"))));

    public InstrumentRecipe(CraftingBookCategory category) {
        super(category);
    }

    /** 这些料装得成哪件仪器、什么质量；装不成返回空物品。 */
    public static ItemStack assemble(List<ItemStack> inputs) {
        List<ItemStack> stacks = inputs.stream().filter(stack -> !stack.isEmpty()).toList();
        for (Plan plan : PLANS) {
            if (stacks.size() != plan.parts().size()) continue;
            boolean[] used = new boolean[plan.parts().size()];
            Quality quality = Quality.STANDARD;
            boolean fits = true;
            for (ItemStack stack : stacks) {
                Quality grade = null;
                for (int index = 0; index < used.length && grade == null; index++) {
                    if (used[index]) continue;
                    grade = plan.parts().get(index).grade(stack);
                    if (grade != null) used[index] = true;
                }
                if (grade == null) {
                    fits = false;
                    break;
                }
                if (grade != Quality.STANDARD) quality = grade;
                if (unannealed(stack)) quality = Quality.CRUDE;
            }
            if (!fits) continue;
            for (ItemStack stack : stacks) {
                if (unannealed(stack)) quality = Quality.CRUDE;
            }
            ItemStack result = new ItemStack(plan.result().get());
            if (quality != Quality.STANDARD) result.set(KnowledgeModule.INSTRUMENT_QUALITY.get(), quality.key());
            return result;
        }
        return ItemStack.EMPTY;
    }

    /** 没退火的玻璃件（石灰模块的组件 trtr:unannealed）。 */
    private static boolean unannealed(ItemStack stack) {
        var type = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "unannealed"));
        return type != null && Boolean.TRUE.equals(stack.get(type));
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !assemble(input.items()).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        return assemble(input.items());
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width * height >= 3;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return KnowledgeModule.INSTRUMENT_ASSEMBLY.get();
    }
}
