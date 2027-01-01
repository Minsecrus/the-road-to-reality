package com.trtr.component;

import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidModule;
import com.trtr.interaction.SurvivalInteractions;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.ItemLike;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 没有成分的东西有多重：登记给 {@link Weights}。一件东西的分量跟着模组里已有的量走，锭是 10 mol 金属，砂是一份二氧化硅，
 * 木柴是 2 mol 纤维素单元，所以原木、食物、石头也按同一把尺子，都在一公斤上下。
 *
 * <ol>
 * <li>常用的原料写在下面的表里。</li>
 * <li>吃的按热量：一点饱食五百千卡（五点是一个人一天的两千五百千卡），干粮每克两千五百卡，合每点 0.2 kg。</li>
 * <li>做出来的东西按做它的料算：配方里各样原料的重量加起来，分到每件成品上。木头削掉多少、铁打掉多少不细算。</li>
 * <li>装着东西的（背篓、独轮车、捆包、一罐水），里面的也算上。</li>
 * </ol>
 */
public final class ItemWeights {
    /** 2 mol 纤维素单元 C₆H₁₀O₅（162 g/mol），和炉子里烧的那一份是同一份（process.FurnaceFuel）。 */
    public static final double FIREWOOD_KG = 2 * 0.1621;
    public static final double LOG_KG = SurvivalInteractions.FIREWOOD_PER_LOG * FIREWOOD_KG;
    /** 一件岩石：和石灰岩（10 mol 碳酸钙，1 kg）一个量级，花岗岩、玄武岩密一些。 */
    private static final double ROCK_KG = 1.2;
    private static final double KG_PER_NUTRITION = 0.2;

    private static final Map<Item, Double> RAW = new HashMap<>();
    private static final Map<String, Double> NAMED = new HashMap<>();
    private static final Map<TagKey<Item>, Double> TAGGED = new HashMap<>();

    /** 算过的：物品 → 空身多重（算不出是 NaN）。配方换了就重算。 */
    private static final Map<Item, Double> BODIES = new HashMap<>();
    private static final Map<Item, List<Recipe<?>>> RECIPES = new HashMap<>();
    private static final Set<Item> WORKING = new HashSet<>();
    private static boolean looped;
    private static Object recipesFor;

    public static void register() {
        raw(ROCK_KG, Items.STONE, Items.COBBLESTONE, Items.DEEPSLATE, Items.COBBLED_DEEPSLATE, Items.ANDESITE, Items.DIORITE, Items.GRANITE,
                Items.TUFF, Items.BASALT, Items.BLACKSTONE, Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.END_STONE);
        raw(1.0, Items.CALCITE, Items.DRIPSTONE_BLOCK, Items.SANDSTONE, Items.RED_SANDSTONE, Items.TERRACOTTA, Items.NETHERRACK, Items.CLAY, Items.BRICKS);
        raw(0.8, Items.GRAVEL, Items.DIRT, Items.COARSE_DIRT, Items.ROOTED_DIRT, Items.GRASS_BLOCK, Items.PODZOL, Items.MYCELIUM, Items.MUD,
                Items.SOUL_SAND, Items.SOUL_SOIL, Items.ICE, Items.PACKED_ICE, Items.BLUE_ICE, Items.CACTUS, Items.PUMPKIN, Items.CARVED_PUMPKIN);
        raw(0.3, Items.WHEAT, Items.LEATHER, Items.BONE, Items.SUGAR_CANE, Items.SPONGE, Items.PRISMARINE_SHARD, Items.AMETHYST_SHARD);
        raw(0.25, Items.CLAY_BALL, Items.BRICK, Items.BAMBOO, Items.KELP, Items.MOSS_BLOCK);
        raw(0.1, Items.FLINT, Items.SNOWBALL, Items.SLIME_BALL, Items.RABBIT_HIDE, Items.GLOWSTONE_DUST, Items.REDSTONE, Items.LAPIS_LAZULI,
                Items.GUNPOWDER, Items.BLAZE_ROD, Items.HONEYCOMB, Items.PRISMARINE_CRYSTALS, Items.NETHER_WART, Items.COCOA_BEANS);
        raw(0.05, Items.STRING, Items.VINE, Items.LILY_PAD, Items.SHORT_GRASS, Items.FERN, Items.SEAGRASS, Items.EGG, Items.DEAD_BUSH, Items.INK_SAC,
                Items.GLOW_INK_SAC, Items.ENDER_PEARL, Items.EMERALD);
        raw(0.01, Items.FEATHER, Items.PAPER, Items.WHEAT_SEEDS, Items.BEETROOT_SEEDS, Items.MELON_SEEDS, Items.PUMPKIN_SEEDS, Items.TORCHFLOWER_SEEDS);
        // 一颗钻石照大颗工业钻算：十克拉上下。
        raw(0.002, Items.DIAMOND);
        raw(4, Items.SADDLE);
        raw(TRTRItems.FIREWOOD.get(), FIREWOOD_KG);
        raw(TRTRItems.PLANT_FIBER.get(), 0.05);
        // 四块碎石顶一块岩石。
        raw(TRTRItems.LOOSE_STONE.get(), ROCK_KG / 4);
        raw(TRTRItems.HIDE.get(), 0.6); // 生皮带着水，鞣干晒透剩一半

        TAGGED.put(ItemTags.LOGS, LOG_KG);
        TAGGED.put(ItemTags.PLANKS, LOG_KG / 4);
        TAGGED.put(ItemTags.LEAVES, 0.05);
        TAGGED.put(ItemTags.SAPLINGS, 0.05);
        TAGGED.put(ItemTags.FLOWERS, 0.01);
        TAGGED.put(ItemTags.WOOL, 0.2); // 四股线
        TAGGED.put(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", "seeds")), 0.01);
        Weights.register(ItemWeights::kgEach);
    }

    private static void raw(double kg, ItemLike... items) {
        for (ItemLike item : items) raw(item, kg);
    }

    /** 扩展点：别的模块给自己没有成分、也没有合成配方的东西报一个重量。 */
    public static void raw(ItemLike item, double kg) {
        RAW.put(item.asItem(), kg);
    }

    /** 同上，用物品 id。 */
    public static void raw(String id, double kg) {
        NAMED.put(id, kg);
    }

    private static Double kgEach(ItemStack stack) {
        double inside = inside(stack);
        boolean known = !Compositions.of(stack).isEmpty();
        if (known && inside == 0) return null; // Weights goes by what it is made of
        double body = known ? Compositions.of(stack).totalMass() / 1000 : body(stack.getItem());
        return (Double.isNaN(body) ? Weights.UNKNOWN_KG : body) + inside;
    }

    /** 装在里面的，千克。 */
    private static double inside(ItemStack stack) {
        double kg = 0;
        ItemContainerContents held = stack.get(DataComponents.CONTAINER);
        if (held != null) for (ItemStack each : held.nonEmptyItems()) kg += Weights.kg(each);
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) for (ItemStack each : bundle.items()) kg += Weights.kg(each);
        FluidContent liquid = stack.get(FluidModule.FLUID.get());
        if (liquid != null) kg += liquid.toSolution().massG() / 1000;
        return kg + stack.getOrDefault(BronzeModule.JAR_WATER.get(), 0) / 1000.0;
    }

    /** 空身多重；不知道返回 NaN。 */
    private static synchronized double body(Item item) {
        refresh();
        Double done = BODIES.get(item);
        if (done != null) return done;
        double kg = raw(item);
        if (!Double.isNaN(kg)) {
            BODIES.put(item, kg);
            return kg;
        }
        if (!WORKING.add(item)) { // made of something that is made of it
            looped = true;
            return Double.NaN;
        }
        try {
            kg = made(item);
        } finally {
            WORKING.remove(item);
        }
        if (WORKING.isEmpty()) looped = false;
        if (!looped) BODIES.put(item, kg); // inside a loop a recipe may have been passed over: ask again another time
        return kg;
    }

    private static double raw(Item item) {
        Double listed = RAW.containsKey(item) ? RAW.get(item) : NAMED.get(BuiltInRegistries.ITEM.getKey(item).toString());
        if (listed != null) return listed;
        ItemStack sample = new ItemStack(item);
        for (var entry : TAGGED.entrySet()) if (sample.is(entry.getKey())) return entry.getValue();
        FoodProperties food = sample.get(DataComponents.FOOD);
        return food != null && food.nutrition() > 0 ? food.nutrition() * KG_PER_NUTRITION : Double.NaN;
    }

    /** 按做它的料算，几条配方取最轻的一条：捡便宜料的那条才是常做的。 */
    private static double made(Item item) {
        double best = Double.NaN;
        for (Recipe<?> recipe : RECIPES.getOrDefault(item, List.of())) {
            double kg = 0;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                ItemStack[] options = ingredient.getItems();
                double lightest = Double.NaN;
                for (ItemStack option : options) {
                    double each = Compositions.of(option).isEmpty() ? body(option.getItem()) : Compositions.of(option).totalMass() / 1000;
                    if (Double.isNaN(lightest) || each < lightest) lightest = each;
                }
                kg += lightest; // an ingredient of unknown weight leaves the whole unknown
            }
            kg /= Math.max(1, recipe.getResultItem(ServerLifecycleHooks.getCurrentServer().registryAccess()).getCount());
            if (kg > 0 && (Double.isNaN(best) || kg < best)) best = kg;
        }
        return best;
    }

    private static void refresh() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        var all = server.getRecipeManager().getRecipes();
        Object token = List.of(server.getRecipeManager(), all.size());
        if (token.equals(recipesFor)) return;
        recipesFor = token;
        BODIES.clear();
        RECIPES.clear();
        for (RecipeHolder<?> holder : all) {
            Recipe<?> recipe = holder.value();
            if (!(recipe instanceof CraftingRecipe) && !(recipe instanceof AbstractCookingRecipe) || recipe.getIngredients().isEmpty()) continue;
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (!result.isEmpty()) RECIPES.computeIfAbsent(result.getItem(), key -> new ArrayList<>()).add(recipe);
        }
    }

    private ItemWeights() {}
}
