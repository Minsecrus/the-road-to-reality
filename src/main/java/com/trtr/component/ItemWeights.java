package com.trtr.component;

import com.trtr.life.LifeModule;
import com.trtr.process.PlantMatter;
import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidModule;
import com.trtr.interaction.SurvivalInteractions;
import com.trtr.process.Economy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Holder;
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
 * <li>庄稼、秸秆、种子和粪问 {@link PlantMatter}，别的常用原料写在下面的表里。</li>
 * <li>吃的按热量：一点饱食五百千卡（五点是一个人一天的两千五百千卡），干粮每克两千五百卡，合每点 0.2 kg。</li>
 * <li>做出来的东西按做它的料算：合成配方和价值表的工艺路线里，各样原料的重量加起来，分到每件成品上。木头削掉多少、铁打掉多少不细算。</li>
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

    /** 每样东西空身多重；配方换了就重算。 */
    private static Map<Item, Double> bodies = Map.of();
    private static Object bodiesFor;

    public static void register() {
        raw(ROCK_KG, Items.STONE, Items.COBBLESTONE, Items.DEEPSLATE, Items.COBBLED_DEEPSLATE, Items.ANDESITE, Items.DIORITE, Items.GRANITE,
                Items.TUFF, Items.BASALT, Items.BLACKSTONE, Items.OBSIDIAN, Items.CRYING_OBSIDIAN, Items.END_STONE);
        raw(1.0, Items.CALCITE, Items.DRIPSTONE_BLOCK, Items.SANDSTONE, Items.RED_SANDSTONE, Items.TERRACOTTA, Items.NETHERRACK, Items.CLAY, Items.BRICKS);
        raw(2.5, Items.CARVED_PUMPKIN); // 掏掉了瓤
        raw(0.8, Items.GRAVEL, Items.DIRT, Items.COARSE_DIRT, Items.ROOTED_DIRT, Items.GRASS_BLOCK, Items.PODZOL, Items.MYCELIUM, Items.MUD,
                Items.SOUL_SAND, Items.SOUL_SOIL, Items.ICE, Items.PACKED_ICE, Items.BLUE_ICE, Items.CACTUS);
        raw(0.3, Items.LEATHER, Items.BONE, Items.SPONGE, Items.PRISMARINE_SHARD, Items.AMETHYST_SHARD);
        raw(0.25, Items.CLAY_BALL, Items.BRICK, Items.BAMBOO, Items.KELP, Items.MOSS_BLOCK);
        raw(0.1, Items.FLINT, Items.SNOWBALL, Items.SLIME_BALL, Items.RABBIT_HIDE, Items.GLOWSTONE_DUST, Items.REDSTONE, Items.LAPIS_LAZULI,
                Items.GUNPOWDER, Items.BLAZE_ROD, Items.HONEYCOMB, Items.PRISMARINE_CRYSTALS, Items.NETHER_WART, Items.COCOA_BEANS);
        raw(0.05, Items.STRING, Items.VINE, Items.LILY_PAD, Items.SHORT_GRASS, Items.FERN, Items.SEAGRASS, Items.EGG, Items.DEAD_BUSH, Items.INK_SAC,
                Items.GLOW_INK_SAC, Items.ENDER_PEARL, Items.EMERALD);
        raw(0.01, Items.FEATHER, Items.PAPER, Items.TORCHFLOWER_SEEDS);
        // 一颗钻石照大颗工业钻算：十克拉上下。
        raw(0.002, Items.DIAMOND);
        raw(4, Items.SADDLE);
        raw(TRTRItems.FIREWOOD.get(), FIREWOOD_KG);
        // 四块碎石顶一块岩石。
        raw(TRTRItems.LOOSE_STONE.get(), ROCK_KG / 4);
        raw(TRTRItems.HIDE.get(), 0.6); // 生皮带着水，鞣好晒干剩一半

        raw(Items.ANVIL, 17); // 三块铁三十一锭，一锭 10 mol
        raw(Items.BUCKET, 1.7);
        raw(2.7, Items.WATER_BUCKET, Items.MILK_BUCKET); // 一桶一千毫升
        raw(0.5, Items.BOW, Items.CROSSBOW, Items.WRITTEN_BOOK, Items.ENCHANTED_BOOK, Items.POTION, Items.EXPERIENCE_BOTTLE);
        raw(0.03, Items.ARROW, Items.BROWN_MUSHROOM, Items.RED_MUSHROOM, Items.COBWEB, Items.TALL_GRASS, Items.LARGE_FERN);

        named(ROCK_KG, "shale", "conglomerate", "gabbro", "slate", "schist", "soft_rock", "squared_stone", "stone_blank", "ashlar");
        named(0.6, "cut_stone_slab", "scraped_hide", "limed_hide", "delimed_hide", "cement", "cement_clinker", "ground_clinker", "lime_putty", "lime_mortar",
                "hydraulic_mortar", "hydraulic_lime", "peat");
        named(0.3, "refractory_brick", "silica_brick", "dolomite_brick",
                "magnesia_brick", "fireclay_ball", "chamotte", "tanned_leather", "tawed_leather", "canvas", "asbestos_cloth", "alum");
        named(0.2, "cloth", "raw_fat", "tallow", "plant_oil", "horn", "bark", "resin", "pitch_glue", "wood_tar", "leather_apron", "leather_gloves", "stone_bead");
        named(0.05, "pliant_twig", "flint_shard", "flint_blade", "spear_point", "arrowhead", "asbestos_fibre", "thread", "withe", "sinew",
                "charcoal_powder", "ochre", "bone_needle", "bone_awl", "glass_tube", "glass_lens", "paraffin_wax");
        // 陶器：几团黏土的份量，小罐半公斤，水缸两公斤。
        named(0.5, "clay_pot", "ingot_mold", "pickaxe_mold", "axe_mold", "shovel_mold", "hoe_mold", "knife_mold", "sword_mold", "plate_mold", "coin_mold", "ceramic_pipe",
                "glass_flask", "glass_retort");
        named(1, "jar", "glazed_jar", "crucible", "porcelain_insulator");
        named(2, "crock", "stoneware_vat", "bell_mold");
        // 轧出来、车出来的钢件：一锭 0.56 kg。
        named(1.1, "angle_iron", "cut_gear", "bearing");
        named(2.8, "steel_rail", "i_beam", "steel_shaft", "bored_cylinder");
        // 木工台上下的料：一块木板 0.32 kg。
        named(0.3, "wheel_spoke", "wheel_paddle", "barrel_stave", "wooden_milk_bucket");
        named(1, "wooden_gear", "wooden_shaft", "bellows_beam", "gypsum_powder", "superphosphate", "thomas_phosphate");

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

    private static void named(double kg, String... names) {
        for (String name : names) raw("trtr:" + name, kg);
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
        double body = known ? Compositions.of(stack).totalMass() / 1000 : bodies().getOrDefault(stack.getItem(), Weights.UNKNOWN_KG);
        return body + inside;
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

    private static double raw(Item item) {
        String id = BuiltInRegistries.ITEM.getKey(item).toString();
        // Crops, straw and dung have their weight from the same table as their nitrogen: two books would not balance.
        PlantMatter.Matter grown = PlantMatter.of(id);
        if (grown != null) return grown.kg();
        if (item == LifeModule.MANURE.get()) return PlantMatter.DUNG_KG;
        Double listed = RAW.containsKey(item) ? RAW.get(item) : NAMED.get(id);
        if (listed != null) return listed;
        ItemStack sample = new ItemStack(item);
        for (var entry : TAGGED.entrySet()) if (sample.is(entry.getKey())) return entry.getValue();
        FoodProperties food = sample.get(DataComponents.FOOD);
        return food != null && food.nutrition() > 0 ? food.nutrition() * KG_PER_NUTRITION : Double.NaN;
    }

    /** 这一格的料进了成品；留在格子里的凿子、锯子不算。 */
    private static boolean used(Ingredient ingredient) {
        return !ingredient.isEmpty() && !Arrays.stream(ingredient.getItems()).allMatch(stack -> stack.isDamageableItem() || stack.hasCraftingRemainingItem());
    }

    /** 一样料：有哪些选择，用几件。 */
    private record Input(List<Item> options, double count) {}

    /** 一种做法：做出几件，用哪些料。 */
    private record Making(Item output, double count, List<Input> inputs) {}

    /** 不在合成格里做的（木工台、窑、机床）：价值表里的工艺路线也写着用什么料。 */
    private static void addRoutes(List<Making> into, Map<Item, Double> known) {
        for (Economy.Route route : Economy.global().routes()) {
            Item output = BuiltInRegistries.ITEM.get(ResourceLocation.parse(route.output().startsWith("#") || route.output().startsWith("~") ? "air" : route.output()));
            if (output == Items.AIR || known.containsKey(output) || route.inputs().isEmpty() || route.id().startsWith("recipe:")) continue;
            List<Input> inputs = new ArrayList<>();
            route.inputs().forEach((key, count) -> inputs.add(new Input(options(key), count)));
            into.add(new Making(output, route.outputCount(), inputs));
        }
    }

    private static List<Item> options(String key) {
        if (key.startsWith("~") || key.startsWith("entity:")) return List.of();
        if (!key.startsWith("#")) return List.of(BuiltInRegistries.ITEM.get(ResourceLocation.parse(key)));
        return BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, ResourceLocation.parse(key.substring(1))))
                .map(tag -> tag.stream().map(Holder::value).toList()).orElse(List.of());
    }

    /**
     * 先有原料的重量，再一轮一轮往下推：一条配方的料都知道了，成品就知道了。同一轮里有几条配方做得出，取最轻的一条，
     * 捡便宜料的那条才是常做的。已经知道的不再改，所以“压成块又拆回来”的一圈不会越算越轻。
     */
    private static synchronized Map<Item, Double> bodies() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return bodies;
        var all = server.getRecipeManager().getRecipes();
        Object token = List.of(server.getRecipeManager(), all.size(), Economy.global().routes().stream().filter(route -> !route.id().startsWith("recipe:")).count());
        if (token.equals(bodiesFor)) return bodies;
        Map<Item, Double> known = new HashMap<>();
        for (Item item : BuiltInRegistries.ITEM) {
            var made = Compositions.of(new ItemStack(item));
            double kg = made.isEmpty() ? raw(item) : made.totalMass() / 1000;
            if (!Double.isNaN(kg)) known.put(item, kg);
        }
        List<Making> recipes = new ArrayList<>();
        for (RecipeHolder<?> holder : all) {
            Recipe<?> recipe = holder.value();
            if (!(recipe instanceof CraftingRecipe) && !(recipe instanceof AbstractCookingRecipe) || recipe.getIngredients().isEmpty()) continue;
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (result.isEmpty() || known.containsKey(result.getItem())) continue;
            recipes.add(new Making(result.getItem(), result.getCount(), recipe.getIngredients().stream().filter(ItemWeights::used)
                    .map(ingredient -> new Input(Arrays.stream(ingredient.getItems()).map(ItemStack::getItem).distinct().toList(), 1)).toList()));
        }
        addRoutes(recipes, known);
        for (Map<Item, Double> found = new HashMap<>();; found.clear()) {
            for (Making recipe : recipes) {
                if (known.containsKey(recipe.output())) continue;
                double kg = 0;
                for (Input input : recipe.inputs()) {
                    kg += input.count() * input.options().stream().filter(known::containsKey).mapToDouble(known::get).min().orElse(Double.NaN);
                }
                if (kg > 0) found.merge(recipe.output(), kg / recipe.count(), Math::min);
            }
            if (found.isEmpty()) break;
            known.putAll(found);
        }
        bodiesFor = token;
        return bodies = Map.copyOf(known);
    }

    private ItemWeights() {}
}
