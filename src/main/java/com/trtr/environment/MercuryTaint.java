package com.trtr.environment;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.TRTRRecipes;
import com.trtr.leadsilver.Toxicity;
import com.trtr.life.Perishables;
import com.trtr.process.ChronicLoad;
import com.trtr.process.PollutionRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CampfireCookingRecipe;
import net.minecraft.world.item.crafting.CookingBookCategory;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.crafting.SimpleCookingSerializer;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.item.crafting.SmokingRecipe;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 水里的汞跟着鱼和水进嘴（docs/018 污染）：从含汞的水里捞的鱼、灌的水带着 1～3 档汞，吃喝下去累积汞负荷
 * （{@link Toxicity}，受 trtrChronicPoison 管）。烤、煮、加明矾和漂白粉都去不掉：那几条配方把这个组件传给成品。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class MercuryTaint {
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MERCURY =
            TRTRComponents.COMPONENTS.registerComponentType("mercury_taint",
                    builder -> builder.persistent(Codec.intRange(1, 3)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 三种烹饪都继承原料里的汞和新鲜度，保留原版各自的配方类型。 */
    public static final class Cooking extends CampfireCookingRecipe {
        public Cooking(String group, CookingBookCategory category, Ingredient ingredient, ItemStack result, float experience, int time) {
            super(group, category, ingredient, result, experience, time);
        }

        @Override
        public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
            return cooked(super.assemble(input, registries), List.of(input.item()));
        }

        @Override
        public boolean matches(SingleRecipeInput input, Level level) {
            return super.matches(input, level) && !Perishables.ruins(result, List.of(input.item()), level);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return COOKING.get();
        }
    }

    public static final class Smelting extends SmeltingRecipe {
        public Smelting(String group, CookingBookCategory category, Ingredient ingredient, ItemStack result, float experience, int time) {
            super(group, category, ingredient, result, experience, time);
        }

        @Override
        public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
            return cooked(super.assemble(input, registries), List.of(input.item()));
        }

        @Override
        public boolean matches(SingleRecipeInput input, Level level) {
            return super.matches(input, level) && !Perishables.ruins(result, List.of(input.item()), level);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return SMELTING.get();
        }
    }

    public static final class Smoking extends SmokingRecipe {
        public Smoking(String group, CookingBookCategory category, Ingredient ingredient, ItemStack result, float experience, int time) {
            super(group, category, ingredient, result, experience, time);
        }

        @Override
        public ItemStack assemble(SingleRecipeInput input, HolderLookup.Provider registries) {
            return cooked(super.assemble(input, registries), List.of(input.item()));
        }

        @Override
        public boolean matches(SingleRecipeInput input, Level level) {
            return super.matches(input, level) && !Perishables.ruins(result, List.of(input.item()), level);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return SMOKING.get();
        }
    }

    /** 无序合成，原料里的汞和新鲜度还在成品里。 */
    public static final class Mixing extends ShapelessRecipe {
        private final ItemStack made;

        public Mixing(String group, CraftingBookCategory category, ItemStack result, NonNullList<Ingredient> ingredients) {
            super(group, category, result, ingredients);
            made = result;
        }

        private static Mixing of(ShapelessRecipe recipe) {
            return new Mixing(recipe.getGroup(), recipe.category(), recipe.getResultItem(null), recipe.getIngredients());
        }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            return cooked(made.copy(), input.items());
        }

        @Override
        public boolean matches(CraftingInput input, Level level) {
            return super.matches(input, level) && !Perishables.ruins(made, input.items(), level);
        }

        @Override
        public RecipeSerializer<?> getSerializer() {
            return MIXING.get();
        }
    }

    private static final class MixingSerializer implements RecipeSerializer<Mixing> {
        private static final MapCodec<Mixing> CODEC = RecipeSerializer.SHAPELESS_RECIPE.codec().xmap(Mixing::of, recipe -> recipe);
        private static final StreamCodec<RegistryFriendlyByteBuf, Mixing> STREAM = RecipeSerializer.SHAPELESS_RECIPE.streamCodec().map(Mixing::of, recipe -> recipe);

        @Override
        public MapCodec<Mixing> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, Mixing> streamCodec() {
            return STREAM;
        }
    }

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Cooking>> COOKING =
            TRTRRecipes.SERIALIZERS.register("tainted_cooking", () -> new SimpleCookingSerializer<>(Cooking::new, 100));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Smelting>> SMELTING =
            TRTRRecipes.SERIALIZERS.register("tainted_smelting", () -> new SimpleCookingSerializer<>(Smelting::new, 200));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Smoking>> SMOKING =
            TRTRRecipes.SERIALIZERS.register("tainted_smoking", () -> new SimpleCookingSerializer<>(Smoking::new, 100));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Mixing>> MIXING =
            TRTRRecipes.SERIALIZERS.register("tainted_mixing", MixingSerializer::new);

    /** 锅里有什么，出锅还有什么：料里的汞、料坏没坏都带给成品。 */
    private static ItemStack cooked(ItemStack made, List<ItemStack> from) {
        int level = 0;
        for (ItemStack stack : from) level = Math.max(level, stack.getOrDefault(MERCURY.get(), 0));
        return taint(Perishables.made(made, from), level);
    }

    /** 记上 level 档汞；0 档原样返回。 */
    public static ItemStack taint(ItemStack stack, int level) {
        if (level > 0) stack.set(MERCURY.get(), Math.min(3, level));
        return stack;
    }

    /** 从 pos 处的水里来的东西记上那里的汞。 */
    public static ItemStack fromWater(ItemStack stack, Level level, BlockPos pos) {
        return taint(stack, PollutionRules.mercuryLevel(Pollution.at(level, pos)));
    }

    /** 钩子钓上来的：直接改掉落表里的那些物品。 */
    @SubscribeEvent
    public static void onFished(ItemFishedEvent event) {
        for (ItemStack stack : event.getDrops()) {
            if (stack.is(net.minecraft.tags.ItemTags.FISHES)) fromWater(stack, event.getHookEntity().level(), event.getHookEntity().blockPosition());
        }
    }

    @SubscribeEvent
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof AbstractFish fish)) return;
        for (var drop : event.getDrops()) {
            if (drop.getItem().is(net.minecraft.tags.ItemTags.FISHES)) fromWater(drop.getItem(), fish.level(), fish.blockPosition());
        }
    }

    @SubscribeEvent
    public static void onConsumed(LivingEntityUseItemEvent.Finish event) {
        int taint = event.getItem().getOrDefault(MERCURY.get(), 0);
        if (taint > 0 && event.getEntity() instanceof Player player && !player.level().isClientSide()) {
            Toxicity.add(player, ChronicLoad.Kind.MERCURY, taint * ChronicLoad.MERCURY_PER_TAINT);
            player.displayClientMessage(Component.translatable("message.trtr.ate_mercury"), true);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onTooltip(ItemTooltipEvent event) {
        int taint = event.getItemStack().getOrDefault(MERCURY.get(), 0);
        if (taint > 0) event.getToolTip().add(Component.translatable("tooltip.trtr.mercury_taint." + taint).withStyle(ChatFormatting.RED));
    }

    static void init() {}

    private MercuryTaint() {}
}
