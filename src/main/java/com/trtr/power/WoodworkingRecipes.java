package com.trtr.power;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.ItemLike;

/**
 * 木工台的配方（docs/013 木工与机械件）：齿轮、轴、轮辐、桶板、桶，以及用它们装配的机械。
 * 配方是"若干种材料各若干件 → 一叠成品"，材料从玩家背包里扣。
 * <p>
 * 配方是数据：{@code data/<命名空间>/trtr/woodworking/*.json}，由 {@link WoodworkingLoader} 在数据包加载时读入
 * （{@code {"output": "trtr:wooden_gear", "count": 1, "order": 10, "inputs": [{"tag": "minecraft:planks", "count": 4},
 * {"item": "minecraft:stick", "count": 1}], "tools": ["saw", "plane", "chisel"]}}）。数据包可以增删改。
 * 下面 {@link #seed} 里的那一份只是没有收到数据时的后备（连到别人服务器上的客户端，配方查看器用它）。
 * 扩展点：{@link #register} 追加配方（排在数据之后）。
 * <p>
 * 工具（docs/013：铁锯、刨、凿出现后才有木工台）：每条配方列出要用的工具种类，标签 {@code trtr:woodworking_tools/<种类>}；
 * 工具挂在台子上或带在身上，每做一件各磨损一点。
 */
public final class WoodworkingRecipes {
    public record Input(Ingredient ingredient, int count) {}

    /** 三种工具，都要。 */
    public static final List<String> ALL_TOOLS = List.of("saw", "plane", "chisel");

    public static net.minecraft.tags.TagKey<net.minecraft.world.item.Item> toolTag(String kind) {
        return net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "woodworking_tools/" + kind));
    }

    /** 这件东西是哪一种木工工具；不是返回 null。 */
    public static String toolKind(ItemStack stack) {
        for (String kind : ALL_TOOLS) {
            if (stack.is(toolTag(kind))) return kind;
        }
        return null;
    }

    public record Recipe(String id, Supplier<ItemStack> output, List<Input> inputs, List<String> tools) {
        public Recipe(String id, Supplier<ItemStack> output, List<Input> inputs) {
            this(id, output, inputs, ALL_TOOLS);
        }

        public boolean canCraft(Inventory inventory) {
            for (Input input : inputs) {
                int found = 0;
                for (int slot = 0; slot < inventory.getContainerSize() && found < input.count(); slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    if (input.ingredient().test(stack)) found += stack.getCount();
                }
                if (found < input.count()) return false;
            }
            return true;
        }

        /** 扣料并返回成品；材料不够返回空，背包不动。 */
        public ItemStack craft(Inventory inventory) {
            if (!canCraft(inventory)) return ItemStack.EMPTY;
            for (Input input : inputs) {
                int left = input.count();
                for (int slot = 0; slot < inventory.getContainerSize() && left > 0; slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    if (input.ingredient().test(stack)) {
                        int taken = Math.min(left, stack.getCount());
                        stack.shrink(taken);
                        left -= taken;
                    }
                }
            }
            return output.get();
        }
    }

    public static final class Builder {
        private final String id;
        private final Supplier<ItemStack> output;
        private final List<Input> inputs = new ArrayList<>();

        private Builder(String id, Supplier<ItemStack> output) {
            this.id = id;
            this.output = output;
        }

        public Builder needs(int count, ItemLike... items) {
            inputs.add(new Input(Ingredient.of(items), count));
            return this;
        }

        public Builder needs(int count, net.minecraft.tags.TagKey<net.minecraft.world.item.Item> tag) {
            inputs.add(new Input(Ingredient.of(tag), count));
            return this;
        }

        public void register() {
            WoodworkingRecipes.register(new Recipe(id, output, List.copyOf(inputs)));
        }
    }

    private static final List<Recipe> RECIPES = new ArrayList<>();
    private static boolean seeded;

    private static final List<Recipe> EXTRA = new ArrayList<>();

    public static synchronized void register(Recipe recipe) {
        if (seeding) RECIPES.add(recipe);
        else {
            EXTRA.add(recipe);
            RECIPES.add(recipe);
        }
    }

    private static boolean seeding;

    /** 开始写一条配方：{@code recipe("wooden_gear", GEAR, 1).needs(4, ItemTags.PLANKS).register()}。 */
    public static Builder recipe(String id, ItemLike output, int count) {
        return new Builder(id, () -> new ItemStack(output, count));
    }

    private static volatile List<Recipe> loaded;

    /** 数据包里读到的配方（{@link WoodworkingLoader}）；null 表示还没有读到，用后备的那一份。 */
    static void setLoaded(List<Recipe> recipes) {
        loaded = recipes == null || recipes.isEmpty() ? null : List.copyOf(recipes);
    }

    /** 现在用的是不是数据包里的配方。 */
    public static boolean dataDriven() {
        return loaded != null;
    }

    public static synchronized List<Recipe> all() {
        List<Recipe> data = loaded;
        if (data != null) {
            if (EXTRA.isEmpty()) return data;
            List<Recipe> both = new ArrayList<>(data);
            both.addAll(EXTRA);
            return List.copyOf(both);
        }
        if (!seeded) {
            seeded = true;
            List<Recipe> extra = new ArrayList<>(RECIPES);
            RECIPES.clear();
            seeding = true;
            try {
                seed();
            } finally {
                seeding = false;
            }
            RECIPES.addAll(extra);
        }
        return List.copyOf(RECIPES);
    }

    public static Recipe byId(String id) {
        for (Recipe recipe : all()) {
            if (recipe.id().equals(id)) return recipe;
        }
        return null;
    }

    private static void seed() {
        // parts
        recipe("wooden_gear", PowerModule.WOODEN_GEAR, 1).needs(4, ItemTags.PLANKS).needs(1, Items.STICK).register();
        recipe("wooden_shaft", PowerModule.WOODEN_SHAFT, 2).needs(1, ItemTags.LOGS).register();
        recipe("wheel_spoke", PowerModule.WHEEL_SPOKE, 2).needs(1, ItemTags.PLANKS).register();
        recipe("wheel_paddle", PowerModule.WHEEL_PADDLE, 2).needs(1, ItemTags.PLANKS).register();
        recipe("barrel_stave", PowerModule.BARREL_STAVE, 2).needs(1, ItemTags.PLANKS).register();
        recipe("barrel", PowerModule.BARREL, 1).needs(8, PowerModule.BARREL_STAVE).needs(2, PowerModule.BARREL_HOOP).register();
        // transmission
        recipe("gearbox", PowerModule.GEARBOX, 1).needs(4, PowerModule.WOODEN_GEAR).needs(4, ItemTags.PLANKS).register();
        recipe("camshaft", PowerModule.CAMSHAFT, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(2, ItemTags.PLANKS).register();
        recipe("pulley", PowerModule.PULLEY, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(2, PowerModule.WHEEL_SPOKE).register();
        recipe("clutch", PowerModule.CLUTCH, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(2, PowerModule.WOODEN_GEAR)
                .needs(1, Items.REDSTONE).register();
        recipe("flywheel", PowerModule.FLYWHEEL, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(4, PowerModule.WHEEL_SPOKE)
                .needs(2, Items.IRON_INGOT).register();
        // sources
        recipe("hand_crank", PowerModule.HAND_CRANK, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(2, Items.STICK).register();
        recipe("animal_whim", PowerModule.ANIMAL_WHIM, 1).needs(1, PowerModule.WOODEN_GEAR).needs(2, ItemTags.LOGS)
                .needs(2, TRTRItems.ROPE).register();
        recipe("undershot_wheel", PowerModule.UNDERSHOT_WHEEL, 1).needs(1, PowerModule.WOODEN_SHAFT)
                .needs(8, PowerModule.WHEEL_SPOKE).needs(8, PowerModule.WHEEL_PADDLE).register();
        recipe("overshot_wheel", PowerModule.OVERSHOT_WHEEL, 1).needs(1, PowerModule.WOODEN_SHAFT)
                .needs(8, PowerModule.WHEEL_SPOKE).needs(8, PowerModule.WHEEL_PADDLE).needs(4, ItemTags.PLANKS).register();
        recipe("windmill", PowerModule.WINDMILL, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(4, PowerModule.WHEEL_SPOKE)
                .needs(4, ItemTags.WOOL).register();
        // loads
        recipe("powered_bellows", PowerModule.POWERED_BELLOWS, 1).needs(1, TRTRBlocks.BELLOWS).needs(2, ItemTags.PLANKS)
                .needs(1, Items.STICK).register();
        recipe("trip_hammer", PowerModule.TRIP_HAMMER, 1).needs(2, ItemTags.LOGS).needs(2, Items.IRON_INGOT)
                .needs(1, PowerModule.WOODEN_SHAFT).register();
        recipe("stamp_mill", PowerModule.STAMP_MILL, 1).needs(3, ItemTags.LOGS).needs(3, Items.IRON_INGOT)
                .needs(4, ItemTags.PLANKS).register();
        recipe("millstone", PowerModule.MILLSTONE, 1).needs(2, com.trtr.rockbreak.RockBreakModule.MILLSTONE.get()).needs(1, PowerModule.WOODEN_GEAR).register();
        recipe("saw", PowerModule.SAW, 1).needs(2, Items.IRON_INGOT).needs(4, ItemTags.PLANKS)
                .needs(1, PowerModule.WOODEN_GEAR).register();
        recipe("chain_pump", PowerModule.CHAIN_PUMP, 1).needs(3, Items.CHAIN).needs(4, ItemTags.PLANKS)
                .needs(1, PowerModule.WOODEN_GEAR).register();
        recipe("winch", PowerModule.WINCH, 1).needs(1, PowerModule.WOODEN_SHAFT).needs(4, ItemTags.PLANKS)
                .needs(2, TRTRItems.ROPE).register();
        recipe("bellows_beam", PowerModule.BELLOWS_BEAM, 1).needs(2, ItemTags.PLANKS).needs(1, Items.STICK).register();
    }

    private WoodworkingRecipes() {}
}
