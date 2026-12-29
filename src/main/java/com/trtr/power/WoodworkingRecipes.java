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
 * 扩展点：{@link #register} 追加配方。
 */
public final class WoodworkingRecipes {
    public record Input(Ingredient ingredient, int count) {}

    public record Recipe(String id, Supplier<ItemStack> output, List<Input> inputs) {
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

    public static synchronized void register(Recipe recipe) {
        RECIPES.add(recipe);
    }

    /** 开始写一条配方：{@code recipe("wooden_gear", GEAR, 1).needs(4, ItemTags.PLANKS).register()}。 */
    public static Builder recipe(String id, ItemLike output, int count) {
        return new Builder(id, () -> new ItemStack(output, count));
    }

    public static synchronized List<Recipe> all() {
        if (!seeded) {
            seeded = true;
            List<Recipe> extra = new ArrayList<>(RECIPES);
            RECIPES.clear();
            seed();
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
    }

    private WoodworkingRecipes() {}
}
