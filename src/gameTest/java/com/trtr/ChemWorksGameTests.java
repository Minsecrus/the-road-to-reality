package com.trtr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chemworks.CastConcreteBlock;
import com.trtr.chemworks.CementKilnBlockEntity;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.chemworks.FreshConcreteBlock;
import com.trtr.chemworks.FreshConcreteBlockEntity;
import com.trtr.component.Compositions;
import com.trtr.lime.LimeModule;
import com.trtr.life.LifeModule;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.PowerRecipes;
import com.trtr.power.ShaftBlock;
import com.trtr.power.SourceBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.CementRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** chemworks 模块的接线测试：水泥与混凝土（docs/014 M4b）。数值规则由 CementRulesTest 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ChemWorksGameTests {
    private static final BlockPos WHEEL = new BlockPos(1, 1, 1);
    private static final BlockPos KILN = new BlockPos(1, 1, 3);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "chemworks-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 5, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static ItemStack use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos absolute = helper.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        BlockState state = helper.getBlockState(pos);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
        return player.getMainHandItem();
    }

    /** Place a block item against the top of the block below pos, the way a player does. */
    private static ItemStack pour(GameTestHelper helper, FakePlayer player, ItemStack stack, BlockPos pos) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos below = helper.absolutePos(pos.below());
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), Direction.UP, below, false);
        stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        return stack;
    }

    private static int count(FakePlayer player, Item item) {
        return player.getInventory().items.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static ItemStack craft(GameTestHelper helper, int size, Item... items) {
        List<ItemStack> slots = new ArrayList<>(Collections.nCopies(size * size, ItemStack.EMPTY));
        for (int i = 0; i < items.length; i++) slots.set(i, items[i] == null ? ItemStack.EMPTY : new ItemStack(items[i]));
        CraftingInput input = CraftingInput.of(size, size, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got "
                + matches.stream().map(recipe -> recipe.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static CementKilnBlockEntity drivenKiln(GameTestHelper helper, int sources) {
        for (int i = 0; i < 2; i++) {
            helper.setBlock(WHEEL.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState()
                    .setValue(WheelBlock.AXIS, Direction.Axis.Z));
        }
        for (int i = 0; i < sources; i++) helper.setBlock(WHEEL.above(2).east(i), Blocks.WATER);
        helper.setBlock(new BlockPos(1, 1, 2), PowerModule.WOODEN_SHAFT.get().defaultBlockState()
                .setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        helper.setBlock(KILN, ChemWorksModule.CEMENT_KILN.get());
        for (BlockPos pos : List.of(WHEEL, WHEEL.above(), new BlockPos(1, 1, 2), KILN)) {
            helper.assertTrue(((com.trtr.power.MechanicalBlockEntity) helper.getBlockEntity(pos)).ensureJoined(), "joins " + pos);
        }
        for (int i = 0; i < 2; i++) ((SourceBlockEntity) helper.getBlockEntity(WHEEL.above(i))).recheckWater();
        return helper.getBlockEntity(KILN);
    }

    private static void drain(GameTestHelper helper) {
        for (int i = 0; i < 8; i++) helper.setBlock(WHEEL.above(2).east(i), Blocks.AIR);
    }

    private static void settle(GameTestHelper helper, int seconds) {
        for (int i = 0; i < seconds; i++) MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(KILN));
    }

    @GameTest(template = "empty")
    public static void waterDrivenKilnBurnsRawMealToClinkerAndCement(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack mix = craft(helper, 2, LimeModule.LIMESTONE_ITEM.get(), LimeModule.LIMESTONE_ITEM.get(), Items.CLAY_BALL, Items.SAND);
        helper.assertTrue(mix.is(ChemWorksModule.CEMENT_RAW_MIX.get()) && mix.getCount() == 4, "Two limestone, clay and sand make four raw mix");
        ItemStack meal = PowerRecipes.mill(mix);
        helper.assertTrue(meal.is(ChemWorksModule.CEMENT_RAW_MEAL.get()), "The millstone grinds the mix to meal");

        CementKilnBlockEntity kiln = drivenKiln(helper, 8);
        ItemStack rest = use(helper, player, mix.copy(), KILN);
        helper.assertTrue(rest.getCount() == 4, "Unground mix is not taken by the kiln");
        rest = use(helper, player, meal.copyWithCount(4), KILN);
        helper.assertTrue(rest.isEmpty() && kiln.getStackInSlot(CementKilnBlockEntity.MEAL).getCount() == 4, "The kiln takes the meal");
        helper.assertTrue(!kiln.ignite(), "No fuel, no fire");
        use(helper, player, new ItemStack(Items.CHARCOAL, 4), KILN);
        use(helper, player, new ItemStack(Items.TORCH), KILN);
        helper.assertTrue(kiln.isLit() && kiln.demandWatts() == CementRules.KILN_WATTS, "A lit kiln has to be turned");

        settle(helper, 30);
        helper.assertTrue(kiln.temperature() < 1700 && kiln.getStackInSlot(CementKilnBlockEntity.OUTPUT).isEmpty(),
                "Nothing comes out before the kiln is hot enough, " + kiln.temperature() + " K");
        settle(helper, 80);
        helper.assertTrue(kiln.ratio() == 1.0 && kiln.temperature() > 1700, "Charcoal and a full-speed drum pass 1700 K, got " + kiln.temperature());
        ItemStack clinker = kiln.getStackInSlot(CementKilnBlockEntity.OUTPUT).copy();
        helper.assertTrue(clinker.getCount() == 4 && kiln.getStackInSlot(CementKilnBlockEntity.MEAL).isEmpty(),
                "Four meal make four clinker, got " + clinker);
        double alite = Compositions.of(clinker).amountOf(CementRules.ALITE);
        helper.assertTrue(Math.abs(alite - 3) < 1e-3, "Each clinker holds 3 mol of alite, got " + alite);
        use(helper, player, ItemStack.EMPTY, KILN);
        helper.assertTrue(count(player, ChemWorksModule.CEMENT_CLINKER.get()) == 4
                && kiln.getStackInSlot(CementKilnBlockEntity.OUTPUT).isEmpty(), "An empty hand takes the clinker out, once");

        ItemStack ground = PowerRecipes.mill(clinker);
        helper.assertTrue(ground.is(ChemWorksModule.GROUND_CLINKER.get()), "Clinker is ground");
        Item rock = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "gypsum_rock"));
        ItemStack gypsum = PowerRecipes.mill(new ItemStack(rock));
        helper.assertTrue(gypsum.is(LifeModule.GYPSUM_POWDER.get()) && gypsum.getCount() == 10, "Gypsum rock grinds to powder");
        Item g = ChemWorksModule.GROUND_CLINKER.get();
        ItemStack cement = craft(helper, 3, g, g, g, g, g, g, g, g, LifeModule.GYPSUM_POWDER.get());
        helper.assertTrue(cement.is(ChemWorksModule.CEMENT.get()) && cement.getCount() == 8, "Eight clinker and a pinch of gypsum make eight cement");
        drain(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firewoodOrASlowDrumNeverReachesClinkerHeat(GameTestHelper helper) {
        FakePlayer player = player(helper);
        CementKilnBlockEntity kiln = drivenKiln(helper, 5); // 500 W for a 600 W drum
        use(helper, player, new ItemStack(ChemWorksModule.CEMENT_RAW_MEAL.get(), 2), KILN);
        use(helper, player, new ItemStack(Items.CHARCOAL, 8), KILN);
        kiln.ignite();
        settle(helper, 150);
        helper.assertTrue(kiln.ratio() > 0.8 && kiln.ratio() < 0.85, "Five sources give five sixths of the power, got " + kiln.ratio());
        helper.assertTrue(kiln.temperature() < 1700 && kiln.getStackInSlot(CementKilnBlockEntity.OUTPUT).isEmpty()
                && kiln.getStackInSlot(CementKilnBlockEntity.MEAL).getCount() == 2, "A slow drum stays too cool, " + kiln.temperature() + " K");
        helper.setBlock(KILN, Blocks.AIR);
        int meal = helper.findEntities(EntityType.ITEM, KILN.getX(), KILN.getY(), KILN.getZ(), 3).stream()
                .map(entity -> entity.getItem()).filter(stack -> stack.is(ChemWorksModule.CEMENT_RAW_MEAL.get()))
                .mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(meal == 2, "Breaking the kiln gives the meal back, got " + meal);
        drain(helper);

        kiln = drivenKiln(helper, 8);
        use(helper, player, new ItemStack(ChemWorksModule.CEMENT_RAW_MEAL.get()), KILN);
        use(helper, player, new ItemStack(TRTRItems.FIREWOOD.get(), 8), KILN);
        kiln.ignite();
        settle(helper, 150);
        helper.assertTrue(kiln.temperature() < 1401 && kiln.getStackInSlot(CementKilnBlockEntity.OUTPUT).isEmpty(),
                "Firewood tops out at 1400 K, got " + kiln.temperature());
        drain(helper);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void concreteNeedsFormworkAndTenMinutes(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos a = new BlockPos(3, 2, 3);
        BlockPos b = a.east();
        helper.setBlock(a.below(), Blocks.STONE);
        helper.setBlock(b.below(), Blocks.STONE);
        ItemStack concrete = craft(helper, 3, ChemWorksModule.CEMENT.get(), Items.SAND, Items.SAND, Items.GRAVEL, Items.GRAVEL,
                Items.GRAVEL, Items.GRAVEL, Items.WATER_BUCKET);
        helper.assertTrue(concrete.is(ChemWorksModule.FRESH_CONCRETE.get().asItem()) && concrete.getCount() == 4, "One batch fills four blocks");
        pour(helper, player, concrete, a);
        helper.assertTrue(concrete.getCount() == 4 && helper.getBlockState(a).isAir(), "Without formwork it cannot be poured");

        BlockPos[] ring = {a.west(), a.north(), a.south(), b.east(), b.north(), b.south()};
        for (BlockPos form : ring) helper.setBlock(form, ChemWorksModule.FORMWORK.get());
        pour(helper, player, concrete, a);
        pour(helper, player, concrete, b);
        FreshConcreteBlock fresh = ChemWorksModule.FRESH_CONCRETE.get();
        helper.assertTrue(concrete.getCount() == 2 && helper.getBlockState(a).is(fresh) && helper.getBlockState(b).is(fresh),
                "A two-block form takes two blocks of concrete");

        BlockPos pos = helper.absolutePos(a);
        FreshConcreteBlockEntity entity = helper.getBlockEntity(a);
        entity.advance(CementRules.HARDEN_TICKS - 100);
        helper.assertTrue(fresh.settle(level, pos) > 0 && helper.getBlockState(a).is(fresh), "Just short of ten minutes it is still soft");
        entity.advance(100);
        helper.assertTrue(fresh.settle(level, pos) == 0 && helper.getBlockState(a).is(ChemWorksModule.CAST_CONCRETE.get()), "After ten minutes it is hard");

        // the other half is still wet: stripping its side lets it run out
        helper.setBlock(b.east(), Blocks.AIR);
        helper.assertTrue(helper.getBlockState(b).isAir(), "Stripped too early it slumps");
        var drops = helper.findEntities(EntityType.ITEM, b.getX(), b.getY(), b.getZ(), 3);
        helper.assertTrue(drops.stream().anyMatch(drop -> drop.getItem().is(Items.GRAVEL))
                && drops.stream().noneMatch(drop -> drop.getItem().is(concrete.getItem())), "and only gravel is left");
        for (BlockPos form : ring) helper.setBlock(form, Blocks.AIR);
        helper.assertTrue(helper.getBlockState(a).is(ChemWorksModule.CAST_CONCRETE.get()), "Set concrete stands without its formwork");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void reinforcedBeamSpansWherePlainConcreteBreaks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        CastConcreteBlock plain = ChemWorksModule.CAST_CONCRETE.get();
        CastConcreteBlock reinforced = ChemWorksModule.REINFORCED_CONCRETE.get();
        for (int x : new int[] {1, 7}) {
            helper.setBlock(new BlockPos(x, 2, 2), Blocks.STONE);
            helper.setBlock(new BlockPos(x, 2, 5), Blocks.STONE);
        }
        for (int x = 1; x <= 7; x++) {
            helper.setBlock(new BlockPos(x, 3, 2), reinforced);
            helper.setBlock(new BlockPos(x, 3, 5), plain);
        }
        BlockPos middle = new BlockPos(4, 3, 2);
        helper.assertTrue(reinforced.supported(level, helper.absolutePos(middle)), "Reinforced concrete spans five blocks");
        helper.assertTrue(!plain.supported(level, helper.absolutePos(new BlockPos(4, 3, 5))), "Plain concrete does not");
        helper.assertTrue(plain.supported(level, helper.absolutePos(new BlockPos(1, 3, 5))), "Plain concrete stands on its pier");

        helper.startSequence()
                .thenExecuteAfter(5, () -> {
                    for (int x = 2; x <= 6; x++) helper.assertBlockNotPresent(plain, new BlockPos(x, 3, 5));
                    helper.assertBlockPresent(plain, new BlockPos(1, 3, 5));
                    helper.assertBlockPresent(plain, new BlockPos(7, 3, 5));
                    for (int x = 1; x <= 7; x++) helper.assertBlockPresent(reinforced, new BlockPos(x, 3, 2));
                    helper.setBlock(new BlockPos(7, 2, 2), Blocks.AIR); // knock out one pier
                })
                .thenExecuteAfter(10, () -> {
                    for (int x = 1; x <= 4; x++) helper.assertBlockPresent(reinforced, new BlockPos(x, 3, 2));
                    for (int x = 5; x <= 7; x++) helper.assertBlockNotPresent(reinforced, new BlockPos(x, 3, 2));
                })
                .thenSucceed();
    }

    @GameTest(template = "empty")
    public static void chemWorksRecipesAreUnique(GameTestHelper helper) {
        Item plank = Items.OAK_PLANKS;
        Item stick = Items.STICK;
        Item iron = Items.IRON_INGOT;
        Item brick = LimeModule.REFRACTORY_BRICKS_ITEM.get();
        Item fresh = ChemWorksModule.FRESH_CONCRETE.get().asItem();
        helper.assertTrue(craft(helper, 3, plank, stick, plank, stick, null, stick, plank, stick, plank)
                .is(ChemWorksModule.FORMWORK.get().asItem()), "formwork");
        helper.assertTrue(craft(helper, 3, iron, null, null, iron, null, null, iron).is(ChemWorksModule.REINFORCING_BAR.get()), "bars");
        helper.assertTrue(craft(helper, 3, fresh, fresh, fresh, fresh, ChemWorksModule.REINFORCING_BAR.get())
                .is(ChemWorksModule.FRESH_REINFORCED_CONCRETE.get().asItem()), "reinforced concrete");
        helper.assertTrue(craft(helper, 3, brick, iron, brick, iron, PowerModule.GEARBOX.get().asItem(), iron, brick, iron, brick)
                .is(ChemWorksModule.CEMENT_KILN.get().asItem()), "kiln");
        helper.succeed();
    }
}
