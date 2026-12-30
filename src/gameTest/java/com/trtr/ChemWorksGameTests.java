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
import com.trtr.chem.TRTRSubstances;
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
                    // Plain concrete may corbel one diagonal step off each pier (docs/034 arches); the flat middle falls.
                    for (int x = 3; x <= 5; x++) helper.assertBlockNotPresent(plain, new BlockPos(x, 3, 5));
                    helper.assertBlockPresent(plain, new BlockPos(1, 3, 5));
                    helper.assertBlockPresent(plain, new BlockPos(2, 3, 5));
                    helper.assertBlockPresent(plain, new BlockPos(6, 3, 5));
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

    // ================================================================
    // M4b 酸与碱
    // ================================================================

    private static ItemStack found(FakePlayer player, Item item) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) {
                ItemStack copy = stack.copy();
                stack.setCount(0);
                return copy;
            }
        }
        return ItemStack.EMPTY;
    }

    private static com.trtr.fluid.VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, com.trtr.fluid.VesselKind kind) {
        helper.setBlock(pos, com.trtr.fluid.FluidModule.block(kind));
        return helper.getBlockEntity(pos);
    }

    private static void run(net.minecraft.world.level.block.entity.BlockEntity entity, int seconds) {
        for (int i = 0; i < seconds; i++) {
            if (entity instanceof com.trtr.fluid.VesselBlockEntity vessel) vessel.stepSecond();
            else if (entity instanceof com.trtr.multiblock.FurnaceBlockEntity furnace) furnace.stepSecond();
            else if (entity instanceof com.trtr.block.entity.ThermalBlockEntity thermal) thermal.stepSecond();
            else if (entity instanceof com.trtr.chemworks.DeviceBlock.Steppable device) device.stepSecond();
        }
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    /** craft() 的变体：槽里放的是带组件的具体物品。 */
    private static ItemStack craftStacks(GameTestHelper helper, int size, ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>(Collections.nCopies(size * size, ItemStack.EMPTY));
        for (int i = 0; i < stacks.length; i++) slots.set(i, stacks[i] == null ? ItemStack.EMPTY : stacks[i]);
        CraftingInput input = CraftingInput.of(size, size, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got "
                + matches.stream().map(recipe -> recipe.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    @GameTest(template = "empty")
    public static void nitreBedLeachesToSaltpeterAndBlackPowder(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos bedPos = new BlockPos(2, 2, 2);
        helper.setBlock(bedPos, ChemWorksModule.NITRE_BED.get());
        com.trtr.chemworks.NitreBedBlockEntity bed = helper.getBlockEntity(bedPos);
        ItemStack manure = new ItemStack(com.trtr.life.LifeModule.MANURE.get(), 2);
        manure = use(helper, player, manure, bedPos);
        manure = use(helper, player, manure, bedPos);
        helper.assertTrue(manure.isEmpty(), "The bed takes two manure");
        use(helper, player, new ItemStack(com.trtr.lime.LimeModule.SLAKED_LIME.get()), bedPos);
        use(helper, player, new ItemStack(com.trtr.lime.LimeModule.WOOD_ASH.get()), bedPos);
        use(helper, player, ItemStack.EMPTY, bedPos);
        helper.assertTrue(count(player, ChemWorksModule.NITRE_DIRT.get()) == 0, "An unripe bed gives nothing");
        bed.advance(com.trtr.process.NitreRules.RIPEN_TICKS);
        use(helper, player, ItemStack.EMPTY, bedPos);
        helper.assertTrue(count(player, ChemWorksModule.NITRE_DIRT.get()) == com.trtr.process.NitreRules.DIRT_PER_BED,
                "Three game days make four lumps of nitre dirt");

        // 热水淋洗，草木灰液复分解，蒸干成硝石
        BlockPos vatPos = new BlockPos(4, 2, 2);
        helper.setBlock(vatPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity vat = vessel(helper, vatPos, com.trtr.fluid.VesselKind.STONEWARE_VAT);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), vatPos);
        ItemStack dirt = new ItemStack(ChemWorksModule.NITRE_DIRT.get(), 4);
        for (int i = 0; i < 4; i++) dirt = use(helper, player, dirt, vatPos);
        run(vat, 20);
        near(helper, 2, vat.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.CALCIUM_NITRATE), 1e-6,
                "Four lumps leach two moles of calcium nitrate");
        use(helper, player, com.trtr.fluid.FluidItems.crystals(
                com.trtr.chem.Mixture.of(293, com.trtr.chem.FluidSubstances.POTASSIUM_CARBONATE, 2)), vatPos);
        run(vat, 2);
        near(helper, 4, vat.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.POTASSIUM_NITRATE), 1e-6,
                "Potash lye converts it to saltpetre");
        helper.assertTrue(vat.solution().suspended().amountOf(TRTRSubstances.CALCIUM_CARBONATE) > 1.9, "The chalk drops out");

        BlockPos panPos = new BlockPos(6, 2, 2);
        helper.setBlock(panPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity pan = vessel(helper, panPos, com.trtr.fluid.VesselKind.EVAPORATING_PAN);
        ItemStack bucket = use(helper, player, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.WOODEN_BUCKET)), vatPos);
        use(helper, player, bucket, panPos);
        run(pan, 120);
        use(helper, player, ItemStack.EMPTY, panPos);
        ItemStack crystals = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        helper.assertTrue(Compositions.of(crystals).purityOf(com.trtr.chem.FluidSubstances.POTASSIUM_NITRATE) > 0.95,
                "Boiled-down saltpetre is clean, got " + Compositions.of(crystals).asMap());
        ItemStack saltpeter = craftStacks(helper, 1, crystals);
        helper.assertTrue(saltpeter.is(ChemWorksModule.SALTPETER.get()) && saltpeter.getCount() >= 3,
                "The crystals press into saltpetre items, got " + saltpeter);

        // 黑火药、引线、肥料
        Item nitre = ChemWorksModule.SALTPETER.get();
        ItemStack powder = craft(helper, 3, nitre, nitre, nitre, nitre, nitre, nitre,
                com.trtr.leadsilver.LeadSilverModule.SULFUR.get(), com.trtr.life.LifeModule.CHARCOAL_POWDER.get());
        helper.assertTrue(powder.is(com.trtr.rockbreak.RockBreakModule.BLACK_POWDER.get()) && powder.getCount() == 8,
                "Six nitre, sulfur and charcoal make eight black powder");
        ItemStack fuse = craft(helper, 2, Items.STRING, com.trtr.rockbreak.RockBreakModule.BLACK_POWDER.get());
        helper.assertTrue(fuse.is(com.trtr.rockbreak.RockBreakModule.FUSE.get()) && fuse.getCount() == 2, "String and powder make fuses");
        helper.assertTrue(craft(helper, 1, nitre).is(com.trtr.life.LifeModule.NITRE_FERTILIZER.get()), "nitre fertiliser");
        helper.assertTrue(craft(helper, 1, com.trtr.lime.LimeModule.POTASH.get()).is(com.trtr.life.LifeModule.POTASH_FERTILIZER.get()),
                "potash fertiliser");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bellJarBrewsALittleDiluteAcidOverAWaterSeal(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos vatPos = new BlockPos(3, 2, 3);
        com.trtr.fluid.VesselBlockEntity vat = vessel(helper, vatPos, com.trtr.fluid.VesselKind.STONEWARE_VAT);
        BlockPos bellPos = vatPos.above();
        helper.setBlock(bellPos, ChemWorksModule.BELL_JAR.get());
        com.trtr.chemworks.BellJarBlockEntity bell = helper.getBlockEntity(bellPos);
        use(helper, player, new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get()), bellPos);
        use(helper, player, new ItemStack(ChemWorksModule.SALTPETER.get()), bellPos);
        ItemStack torch = use(helper, player, new ItemStack(Items.TORCH), bellPos);
        helper.assertTrue(bell.sulfurMol() == 5, "The jar holds its charge until lit");
        run(bell, com.trtr.process.AcidRules.BELL_SECONDS);
        helper.assertTrue(bell.sulfurMol() == 5, "Without a water seal below it does not light");

        use(helper, player, new ItemStack(Items.WATER_BUCKET), vatPos);
        use(helper, player, torch, bellPos);
        run(bell, com.trtr.process.AcidRules.BELL_SECONDS);
        near(helper, com.trtr.process.AcidRules.BELL_ACID_MOL,
                vat.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID), 1e-6,
                "The seal catches two moles of acid");
        helper.assertTrue(vat.solution().massFraction(com.trtr.chem.FluidSubstances.SULFURIC_ACID) < 0.5,
                "Bell jar acid is dilute, experiment scale");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void leadChamberEatsTenTimesTheNitreWithoutItsTowers(GameTestHelper helper) {
        var level = helper.getLevel();
        int civBefore = com.trtr.civ.Civilization.level(level);
        FakePlayer player = player(helper);
        BlockPos burnerPos = new BlockPos(2, 2, 2);
        BlockPos pipePos = new BlockPos(3, 2, 2);
        BlockPos chamberPos = new BlockPos(4, 2, 2);
        helper.setBlock(burnerPos, ChemWorksModule.SULFUR_BURNER.get());
        helper.setBlock(pipePos, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        helper.setBlock(chamberPos, ChemWorksModule.LEAD_CHAMBER.get());
        com.trtr.chemworks.SulfurBurnerBlockEntity burner = helper.getBlockEntity(burnerPos);
        com.trtr.chemworks.LeadChamberBlockEntity chamber = helper.getBlockEntity(chamberPos);

        use(helper, player, new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get(), 2), burnerPos);
        use(helper, player, new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get()), burnerPos);
        use(helper, player, new ItemStack(Items.CHARCOAL, 2), burnerPos);
        use(helper, player, new ItemStack(Items.TORCH), burnerPos);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), chamberPos);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), chamberPos);
        use(helper, player, new ItemStack(ChemWorksModule.SALTPETER.get()), chamberPos);
        helper.assertTrue(burner.isLit() && chamber.nitre() == 1, "The plant is charged and lit");
        helper.assertTrue(!chamber.hasGlover() && !chamber.hasGayLussac(), "No towers yet");

        for (int i = 0; i < 30; i++) {
            run(burner, 1);
            run(chamber, 1);
        }
        double made = chamber.acid().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID);
        helper.assertTrue(made > 4, "The chamber made acid, got " + made);
        near(helper, 1 - made * com.trtr.process.AcidRules.NITRE_PER_ACID, chamber.nitre(), 1e-6,
                "Without towers each mole of acid eats 0.1 of nitre");
        helper.assertTrue(com.trtr.fluid.Atmosphere.concentration(level, helper.absolutePos(pipePos.above()),
                com.trtr.chem.ChemWorksSubstances.NITROGEN_DIOXIDE) > 0, "Brown smoke blows off");
        helper.assertTrue(com.trtr.civ.Civilization.level(level) >= com.trtr.civ.Milestone.SULFURIC_ACID.level(),
                "The first chamber acid is the milestone");
        com.trtr.civ.Civilization.set(level.getServer(), com.trtr.process.CivLedger.SERVER, civBefore);

        // 两座回收塔贴着铅室：同样的产量只耗十分之一的硝
        helper.setBlock(chamberPos.north(), ChemWorksModule.GLOVER_TOWER.get());
        helper.setBlock(chamberPos.south(), ChemWorksModule.GAY_LUSSAC_TOWER.get());
        helper.assertTrue(chamber.hasGlover() && chamber.hasGayLussac(), "Both towers stand");
        use(helper, player, new ItemStack(ChemWorksModule.SALTPETER.get()), chamberPos);
        double nitreBefore = chamber.nitre();
        double acidBefore = chamber.acid().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID);
        use(helper, player, new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get()), burnerPos);
        for (int i = 0; i < 20; i++) {
            run(burner, 1);
            run(chamber, 1);
        }
        double more = chamber.acid().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID) - acidBefore;
        helper.assertTrue(more > 2, "The towers do not slow the chamber, got " + more);
        near(helper, more * com.trtr.process.AcidRules.NITRE_PER_ACID_RECOVERED, nitreBefore - chamber.nitre(), 1e-6,
                "With both towers the nitre bill drops tenfold");
        helper.assertTrue(chamber.acid().massFraction(com.trtr.chem.FluidSubstances.SULFURIC_ACID)
                <= com.trtr.process.AcidRules.CHAMBER_ACID_FRACTION + 1e-9, "Chamber acid never passes 65%");
        com.trtr.civ.Civilization.set(level.getServer(), com.trtr.process.CivLedger.SERVER, civBefore);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void leadPanConcentratesTo78ThenTheAcidEatsIt(GameTestHelper helper) {
        BlockPos panPos = new BlockPos(3, 2, 3);
        helper.setBlock(panPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity pan = vessel(helper, panPos, com.trtr.fluid.VesselKind.LEAD_EVAPORATING_PAN);
        pan.fill(com.trtr.process.AcidRules.acidOfFraction(5, 0.65));
        var acid = com.trtr.chem.FluidSubstances.SULFURIC_ACID;
        int guard = 0;
        while (pan.solution().massFraction(acid) < 0.75 && guard++ < 60) pan.stepSecond();
        pan.corrodeMinute();
        helper.assertTrue(pan.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY,
                "Up to 78% the lead pan is safe, at " + pan.solution().massFraction(acid));
        while (pan.solution().massFraction(acid) < 0.80 && guard++ < 60) pan.stepSecond();
        pan.corrodeMinute();
        helper.assertTrue(pan.integrity() < com.trtr.process.Corrosion.FULL_INTEGRITY,
                "Boiled past 78% the acid eats the lead");
        helper.assertTrue(pan.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.LEAD_SULFATE) > 0
                || pan.solution().suspended().amountOf(com.trtr.chem.FluidSubstances.LEAD_SULFATE) > 0,
                "and the wall goes into the acid as lead sulfate");

        // 换玻璃甑（釉陶）蒸到 96%
        BlockPos retortPos = new BlockPos(5, 2, 3);
        helper.setBlock(retortPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity still = vessel(helper, retortPos, com.trtr.fluid.VesselKind.RETORT);
        still.fill(com.trtr.process.AcidRules.acidOfFraction(5, 0.78));
        guard = 0;
        while (still.solution().massFraction(acid) < 0.95 && guard++ < 200) still.stepSecond();
        helper.assertTrue(still.solution().massFraction(acid) >= 0.95, "The glazed still takes it to 96%");
        helper.assertTrue(still.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY, "Glazed ware stands the acid");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void contactConverterWantsItsWindowAndArsenicKillsPlatinum(GameTestHelper helper) {
        var level = helper.getLevel();
        int civBefore = com.trtr.civ.Civilization.level(level);
        FakePlayer player = player(helper);
        BlockPos burnerPos = new BlockPos(2, 2, 2);
        BlockPos inletPos = new BlockPos(3, 2, 2);
        BlockPos converterPos = new BlockPos(4, 2, 2);
        BlockPos outletPos = new BlockPos(5, 2, 2);
        BlockPos towerPos = new BlockPos(5, 2, 3);
        helper.setBlock(burnerPos, ChemWorksModule.SULFUR_BURNER.get());
        helper.setBlock(inletPos, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        helper.setBlock(converterPos, ChemWorksModule.CONTACT_CONVERTER.get());
        helper.setBlock(outletPos, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        com.trtr.fluid.VesselBlockEntity tower = vessel(helper, towerPos, com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        vessel(helper, towerPos.above(), com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        vessel(helper, towerPos.above(2), com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        tower.fill(com.trtr.chem.Solution.water(800));
        com.trtr.chemworks.SulfurBurnerBlockEntity burner = helper.getBlockEntity(burnerPos);
        com.trtr.chemworks.ContactConverterBlockEntity converter = helper.getBlockEntity(converterPos);

        use(helper, player, new ItemStack(ChemWorksModule.PLATINUM_NET.get()), converterPos);
        use(helper, player, new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get()), burnerPos);
        use(helper, player, new ItemStack(Items.CHARCOAL, 2), burnerPos);
        use(helper, player, new ItemStack(Items.TORCH), burnerPos);
        for (int i = 0; i < 10; i++) { run(burner, 1); run(converter, 1); run(tower, 1); }
        helper.assertTrue(converter.so2() > 2, "A cold converter only stores the gas, has " + converter.so2());
        helper.assertTrue(tower.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID) == 0,
                "and no acid is made below 700 K");

        helper.setBlock(converterPos.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 60; i++) { run(burner, 1); run(converter, 1); run(tower, 1); }
        helper.assertTrue(com.trtr.process.AcidRules.inWindow(converter.temperature()),
                "A campfire holds the window, at " + converter.temperature() + " K");
        double made = tower.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID);
        // The tower is sprayed with water here: about half of the trioxide goes through as acid mist (LateHazards.mistFraction).
        helper.assertTrue(made > 2, "In the window the tower collects vitriol, got " + made);
        com.trtr.civ.Civilization.set(level.getServer(), com.trtr.process.CivLedger.SERVER, civBefore);

        // 太热：平衡掉头
        helper.setBlock(converterPos.below(), Blocks.FURNACE.defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true));
        for (int i = 0; i < 80; i++) run(converter, 1);
        helper.assertTrue(converter.temperature() > 900, "A furnace overshoots the window");
        use(helper, player, new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get()), burnerPos);
        for (int i = 0; i < 10; i++) { run(burner, 1); run(converter, 1); run(tower, 1); }
        near(helper, made, tower.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID), 1e-6,
                "Too hot, nothing converts");
        helper.assertTrue(converter.so2() > 2, "the gas only piles up");

        // 黄铁矿的炉气带砷：铂网不可逆地失活，取下再装回也救不了；钒触媒不在乎
        helper.setBlock(converterPos.below(), Blocks.CAMPFIRE);
        use(helper, player, Compositions.with(com.trtr.fluid.FluidModule.CRYSTALS.get(),
                com.trtr.chem.Mixture.of(293, com.trtr.chem.LeadSilverSubstances.PYRITE, 10)), burnerPos);
        for (int i = 0; i < 30; i++) { run(burner, 1); run(converter, 1); }
        double poisoned = converter.activity();
        helper.assertTrue(poisoned < 1.0 && poisoned > 0, "Arsenic cost the gauze part of its activity, at " + poisoned);
        use(helper, player, ItemStack.EMPTY, converterPos);
        ItemStack net = found(player, ChemWorksModule.PLATINUM_NET.get());
        helper.assertTrue(Compositions.of(net).amountOf(com.trtr.chem.BronzeSubstances.ARSENIC_TRIOXIDE) > 0,
                "The gauze carries its poisoning history");
        use(helper, player, net, converterPos);
        near(helper, poisoned, converter.activity(), 1e-9, "Putting it back does not heal it");
        use(helper, player, ItemStack.EMPTY, converterPos);
        use(helper, player, new ItemStack(ChemWorksModule.VANADIUM_CATALYST.get()), converterPos);
        near(helper, com.trtr.process.AcidRules.VANADIUM_ACTIVITY, converter.activity(), 1e-9,
                "Vanadium shrugs off the arsenic at 70%");
        com.trtr.civ.Civilization.set(level.getServer(), com.trtr.process.CivLedger.SERVER, civBefore);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void saltCakeRetortSendsItsAcidGasToTheTower(GameTestHelper helper) {
        var level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos retortPos = new BlockPos(2, 2, 2);
        BlockPos pipePos = new BlockPos(3, 2, 2);
        BlockPos towerPos = new BlockPos(3, 2, 3);
        helper.setBlock(retortPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity retort = vessel(helper, retortPos, com.trtr.fluid.VesselKind.RETORT);
        helper.setBlock(pipePos, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        com.trtr.fluid.VesselBlockEntity tower = vessel(helper, towerPos, com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        vessel(helper, towerPos.above(), com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        vessel(helper, towerPos.above(2), com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        tower.fill(com.trtr.chem.Solution.water(800));

        retort.fill(com.trtr.chem.Solution.water(200));
        retort.addSolids(com.trtr.chem.Mixture.of(293, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 4));
        retort.fill(com.trtr.chem.Solution.of(0, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 2));
        for (int i = 0; i < 60; i++) { run(retort, 1); run(tower, 1); }

        double caught = tower.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID);
        helper.assertTrue(caught > 1.2, "Once the pot runs dry the first stage sends its gas up the tower, got " + caught);
        helper.assertTrue(tower.solution().pH() < 1.5, "The spray is spirit of salt now");
        use(helper, player, ItemStack.EMPTY, retortPos);
        ItemStack firstStage = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        near(helper, 2, Compositions.of(firstStage).amountOf(com.trtr.chem.ChemWorksSubstances.SODIUM_BISULFATE), 1e-6,
                "The pot is left holding bisulfate and the rest of the salt");

        // 第二段 ≥800 K：反射炉（以陶窑代）烧蒸干的盐饼料，HCl 同样沿气路走
        BlockPos kilnPos = new BlockPos(6, 2, 4);
        helper.setBlock(kilnPos.east(), com.trtr.fluid.FluidModule.GAS_PIPE.get());
        BlockPos kilnTower = new BlockPos(7, 2, 5);
        com.trtr.fluid.VesselBlockEntity second = vessel(helper, kilnTower, com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        vessel(helper, kilnTower.above(), com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        second.fill(com.trtr.chem.Solution.water(500));
        helper.setBlock(kilnPos, com.trtr.TRTRBlocks.KILN.get());
        com.trtr.block.entity.KilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        kiln.insert(firstStage);
        for (int i = 0; i < 2; i++) kiln.addFuel(com.trtr.chem.Heat.Fuel.CHARCOAL);
        kiln.ignite();
        for (int i = 0; i < 120; i++) { run(kiln, 1); run(second, 1); }
        ItemStack fired = kiln.takeOut();
        near(helper, 2, Compositions.of(fired).amountOf(com.trtr.chem.FluidSubstances.SODIUM_SULFATE), 1e-6,
                "Past 800 K the bisulfate and salt finish to salt cake");
        helper.assertTrue(second.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID) > 1,
                "and the second gust of acid gas is caught too");
        ItemStack cake = craftStacks(helper, 1, fired);
        helper.assertTrue(cake.is(ChemWorksModule.SALT_CAKE.get()) && cake.getCount() == 1, "which presses into one item");

        // 不接吸收塔：刺鼻的气直接排空
        helper.setBlock(towerPos, Blocks.AIR);
        helper.setBlock(towerPos.above(), Blocks.AIR);
        helper.setBlock(towerPos.above(2), Blocks.AIR);
        retort.drain(1e9);
        retort.takeSediment();
        retort.addSolids(com.trtr.chem.Mixture.of(293, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 2));
        retort.fill(com.trtr.chem.Solution.of(0, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 1));
        run(retort, 60);
        helper.assertTrue(com.trtr.fluid.Atmosphere.concentration(level, helper.absolutePos(pipePos.above()),
                com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID) > 0, "Without the tower the gas blows off");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void leblancBlackAshLeachesToSodaAndStinkingWaste(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack charge = craft(helper, 2, ChemWorksModule.SALT_CAKE.get(), com.trtr.lime.LimeModule.LIMESTONE_ITEM.get(),
                Items.CHARCOAL);
        helper.assertTrue(charge.is(ChemWorksModule.BLACK_ASH_CHARGE.get()), "Salt cake, limestone and coal make the charge");

        BlockPos kilnPos = new BlockPos(2, 2, 2);
        helper.setBlock(kilnPos, com.trtr.TRTRBlocks.KILN.get());
        com.trtr.block.entity.KilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        kiln.insert(charge);
        for (int i = 0; i < 3; i++) kiln.addFuel(com.trtr.chem.Heat.Fuel.CHARCOAL);
        kiln.ignite();
        run(kiln, 150);
        ItemStack ash = kiln.takeOut();
        helper.assertTrue(ash.is(ChemWorksModule.BLACK_ASH.get()), "Past 1150 K the charge fuses to black ash, got " + ash);

        BlockPos tankPos = new BlockPos(4, 2, 2);
        com.trtr.fluid.VesselBlockEntity tank = vessel(helper, tankPos, com.trtr.fluid.VesselKind.LEACHING_TANK);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), tankPos);
        use(helper, player, ash, tankPos);
        run(tank, 5);
        near(helper, 2, tank.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SODIUM_CARBONATE), 0.1,
                "The soda goes into the liquor");
        use(helper, player, ItemStack.EMPTY, tankPos);
        ItemStack residue = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        near(helper, 2, Compositions.of(residue).amountOf(com.trtr.chem.ChemWorksSubstances.CALCIUM_SULFIDE), 1e-6,
                "The stinking waste stays on the bottom");
        ItemStack waste = craftStacks(helper, 1, residue);
        helper.assertTrue(waste.is(com.trtr.environment.EnvironmentModule.SULFIDE_WASTE.get().asItem()),
                "and heaps up as the environment module's sulfide waste block");

        BlockPos panPos = new BlockPos(6, 2, 2);
        helper.setBlock(panPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity pan = vessel(helper, panPos, com.trtr.fluid.VesselKind.EVAPORATING_PAN);
        ItemStack bucket = use(helper, player, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.WOODEN_BUCKET)), tankPos);
        use(helper, player, bucket, panPos);
        run(pan, 120);
        use(helper, player, ItemStack.EMPTY, panPos);
        ItemStack crystals = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        ItemStack soda = craftStacks(helper, 1, crystals);
        helper.assertTrue(soda.is(ChemWorksModule.SODA_ASH.get()) && soda.getCount() >= 1,
                "The boiled-down liquor presses into soda ash, got " + soda);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void solvayTowerWantsColdLiquorAndTheStillBringsTheAmmoniaBack(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // 氨盐水：盐和粗氨水在缸里配
        BlockPos vatPos = new BlockPos(2, 2, 6);
        com.trtr.fluid.VesselBlockEntity vat = vessel(helper, vatPos, com.trtr.fluid.VesselKind.STONEWARE_VAT);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), vatPos);
        ItemStack salt = new ItemStack(com.trtr.life.LifeModule.SALT.get(), 6);
        for (int i = 0; i < 6; i++) salt = use(helper, player, salt, vatPos);
        ItemStack liquorItems = new ItemStack(ChemWorksModule.CRUDE_AMMONIA_LIQUOR.get(), 3);
        for (int i = 0; i < 3; i++) liquorItems = use(helper, player, liquorItems, vatPos);
        run(vat, 3);
        helper.assertTrue(vat.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.AMMONIA) > 5.9,
                "The stand-in coke liquor dissolves as ammonia");

        // 石灰石在陶窑里烧：CO2 沿气管进碳化塔
        BlockPos kilnPos = new BlockPos(2, 2, 2);
        BlockPos pipePos = new BlockPos(3, 2, 2);
        BlockPos towerPos = new BlockPos(4, 2, 2);
        helper.setBlock(kilnPos, com.trtr.TRTRBlocks.KILN.get());
        helper.setBlock(pipePos, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        helper.setBlock(towerPos, ChemWorksModule.CARBONATING_TOWER.get());
        com.trtr.block.entity.KilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        com.trtr.chemworks.CarbonatingTowerBlockEntity tower = helper.getBlockEntity(towerPos);
        ItemStack brine = use(helper, player, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.WOODEN_BUCKET)), vatPos);
        use(helper, player, brine, towerPos);
        helper.assertTrue(tower.liquor().volumeMb() > 900, "The brine goes up the tower");

        kiln.insert(new ItemStack(com.trtr.lime.LimeModule.LIMESTONE_ITEM.get()));
        for (int i = 0; i < 2; i++) kiln.addFuel(com.trtr.chem.Heat.Fuel.CHARCOAL);
        kiln.ignite();
        run(kiln, 150);
        helper.assertTrue(kiln.takeOut().is(com.trtr.lime.LimeModule.QUICKLIME.get()), "The kiln burns the limestone");
        helper.assertTrue(tower.co2() > 5, "and its CO2 comes down the pipe, got " + tower.co2());

        run(tower, 30);
        double bicarbonate = tower.sediment().amountOf(com.trtr.chem.FluidSubstances.SODIUM_BICARBONATE);
        helper.assertTrue(bicarbonate > 2, "Cold liquor drops bicarbonate, got " + bicarbonate);
        helper.assertTrue(tower.liquor().solutes().amountOf(com.trtr.chem.FluidSubstances.AMMONIA) < 1,
                "Nearly all the ammonia is bound as sal ammoniac now");

        // 太热不析出
        BlockPos warmPos = new BlockPos(6, 2, 2);
        helper.setBlock(warmPos, ChemWorksModule.CARBONATING_TOWER.get());
        com.trtr.chemworks.CarbonatingTowerBlockEntity hot = helper.getBlockEntity(warmPos);
        hot.setLiquor(com.trtr.chem.Solution.of(500, com.trtr.chem.Mixture.of(330, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 3)
                .plus(com.trtr.chem.FluidSubstances.AMMONIA, 3), 330));
        hot.receiveGas(com.trtr.chem.Mixture.of(330, TRTRSubstances.CARBON_DIOXIDE, 5));
        run(hot, 3);
        helper.assertTrue(hot.sediment().isEmpty(), "Above 310 K nothing settles out");

        // 煅烧小苏打：纯碱 + CO2 回储气柜
        use(helper, player, ItemStack.EMPTY, towerPos);
        ItemStack bicarb = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        helper.setBlock(pipePos.above(), com.trtr.fluid.FluidModule.GAS_HOLDER.get());
        com.trtr.fluid.GasHolderBlockEntity holder = helper.getBlockEntity(pipePos.above());
        kiln.insert(bicarb);
        kiln.addFuel(com.trtr.chem.Heat.Fuel.FIREWOOD);
        kiln.ignite();
        run(kiln, 80);
        ItemStack calcined = kiln.takeOut();
        helper.assertTrue(Compositions.of(calcined).contains(com.trtr.chem.FluidSubstances.SODIUM_CARBONATE),
                "Baking soda calcines to soda, got " + Compositions.of(calcined).asMap());
        helper.assertTrue(holder.gas().amountOf(TRTRSubstances.CARBON_DIOXIDE) > 0, "The calciner CO2 is caught for the next round");
        ItemStack soda = craftStacks(helper, 1, calcined);
        helper.assertTrue(soda.is(ChemWorksModule.SODA_ASH.get()), "and presses into soda ash");

        // 蒸氨：母液 + 石灰在甑里蒸，氨进吸收塔回到新盐水
        BlockPos stillPos = new BlockPos(2, 2, 4);
        BlockPos stillPipe = new BlockPos(3, 2, 4);
        BlockPos absorberPos = new BlockPos(4, 2, 4);
        helper.setBlock(stillPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity still = vessel(helper, stillPos, com.trtr.fluid.VesselKind.RETORT);
        helper.setBlock(stillPipe, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        com.trtr.fluid.VesselBlockEntity absorber = vessel(helper, absorberPos, com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        for (int i = 1; i < 5; i++) vessel(helper, absorberPos.above(i), com.trtr.fluid.VesselKind.ABSORPTION_TOWER);
        absorber.fill(com.trtr.chem.Solution.water(800));
        ItemStack mother = use(helper, player, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.WOODEN_BUCKET)), towerPos);
        double charged = com.trtr.fluid.FluidItems.content(mother).solutes()
                .amountOf(com.trtr.chem.ChemWorksSubstances.AMMONIUM_CHLORIDE);
        helper.assertTrue(charged > 2, "The mother liquor carries the sal ammoniac, got " + charged);
        use(helper, player, mother, stillPos);
        still.addSolids(com.trtr.chem.Mixture.of(293, TRTRSubstances.CALCIUM_HYDROXIDE, charged));
        for (int i = 0; i < 90; i++) { run(still, 1); run(absorber, 1); }
        double recovered = absorber.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.AMMONIA);
        helper.assertTrue(recovered > charged * 0.8,
                "A five-segment absorber brings most of the ammonia back: " + recovered + " of " + charged);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void causticSodaAndWeldonBleach(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // 苛化
        BlockPos vatPos = new BlockPos(2, 3, 2);
        BlockPos rackPos = new BlockPos(3, 2, 2);
        com.trtr.fluid.VesselBlockEntity vat = vessel(helper, vatPos, com.trtr.fluid.VesselKind.STONEWARE_VAT);
        com.trtr.fluid.VesselBlockEntity rack = vessel(helper, rackPos, com.trtr.fluid.VesselKind.FILTER_RACK);
        BlockPos panPos = new BlockPos(5, 2, 2);
        helper.setBlock(panPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity pan = vessel(helper, panPos, com.trtr.fluid.VesselKind.EVAPORATING_PAN);
        com.trtr.fluid.VesselBlockEntity receiver = vessel(helper, rackPos.below(), com.trtr.fluid.VesselKind.STONEWARE_VAT);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), vatPos);
        ItemStack sodaItems = new ItemStack(ChemWorksModule.SODA_ASH.get(), 2);
        sodaItems = use(helper, player, sodaItems, vatPos);
        sodaItems = use(helper, player, sodaItems, vatPos);
        use(helper, player, new ItemStack(com.trtr.lime.LimeModule.SLAKED_LIME.get()), vatPos);
        run(vat, 3);
        helper.assertTrue(vat.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE) > 3.9,
                "Soda and slaked lime causticise to lye");
        use(helper, player, new ItemStack(com.trtr.fluid.FluidModule.FILTER_CLOTH.get()), rackPos);
        helper.setBlock(new BlockPos(3, 3, 2), com.trtr.fluid.FluidModule.CERAMIC_PIPE.get());
        run(vat, 12);
        run(rack, 25);
        helper.assertTrue(receiver.solution().suspended().isEmpty(), "The chalk mud stays on the cloth");
        ItemStack lye = use(helper, player, new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.WOODEN_BUCKET)),
                rackPos.below());
        use(helper, player, lye, panPos);
        run(pan, 150);
        use(helper, player, ItemStack.EMPTY, panPos);
        ItemStack crystals = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        ItemStack caustic = craftStacks(helper, 1, crystals);
        helper.assertTrue(caustic.is(ChemWorksModule.CAUSTIC_SODA.get()), "Boiled dry it presses into caustic soda");

        // 韦尔登氯 + 漂白粉室
        BlockPos weldonPos = new BlockPos(2, 2, 5);
        BlockPos gasPos = new BlockPos(3, 2, 5);
        BlockPos chamberPos = new BlockPos(4, 2, 5);
        helper.setBlock(weldonPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity weldon = vessel(helper, weldonPos, com.trtr.fluid.VesselKind.STONEWARE_VAT);
        helper.setBlock(gasPos, com.trtr.fluid.FluidModule.GAS_PIPE.get());
        helper.setBlock(chamberPos, ChemWorksModule.BLEACH_CHAMBER.get());
        com.trtr.chemworks.BleachChamberBlockEntity chamber = helper.getBlockEntity(chamberPos);
        use(helper, player, new ItemStack(com.trtr.lime.LimeModule.SLAKED_LIME.get()), chamberPos);
        weldon.fill(com.trtr.chem.Solution.of(800, com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, 10));
        weldon.addSolids(com.trtr.chem.Mixture.of(293, com.trtr.chem.ChemWorksSubstances.PYROLUSITE, 3));
        for (int i = 0; i < 40; i++) { run(weldon, 1); run(chamber, 1); }
        helper.assertTrue(chamber.powder() > 0.5, "Manganese mud and acid make chlorine, the lime drinks it: " + chamber.powder());
        use(helper, player, ItemStack.EMPTY, chamberPos);
        helper.assertTrue(count(player, ChemWorksModule.BLEACHING_POWDER.get()) >= 1, "Bleaching powder comes out by hand");

        // 加热的漂白粉室收不住氯
        helper.setBlock(chamberPos.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 60; i++) run(chamber, 1);
        helper.assertTrue(chamber.temperature() > com.trtr.process.SodaRules.BLEACH_MAX_K, "The chamber has warmed past 320 K");
        double powderBefore = chamber.powder();
        chamber.receiveGas(com.trtr.chem.Mixture.of(293, com.trtr.chem.FluidSubstances.CHLORINE, 4));
        for (int i = 0; i < 8; i++) run(chamber, 1);
        near(helper, powderBefore, chamber.powder(), 1e-9, "Hot lime takes no chlorine");
        helper.assertTrue(com.trtr.fluid.Atmosphere.concentration(helper.getLevel(),
                helper.absolutePos(chamberPos.above()), com.trtr.chem.FluidSubstances.CHLORINE) > 0,
                "and the gas leaks out instead");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fertilisersComeOutOfTheAcidWorks(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // 过磷酸钙：骨灰 + 稀硫酸，沉降后刮出
        BlockPos tankPos = new BlockPos(2, 2, 2);
        com.trtr.fluid.VesselBlockEntity tank = vessel(helper, tankPos, com.trtr.fluid.VesselKind.SETTLING_TANK);
        tank.fill(com.trtr.process.AcidRules.diluteAcid(1000, 4.6));
        tank.addSolids(com.trtr.leadsilver.LeadSilverModule.boneAsh(2));
        run(tank, 60);
        use(helper, player, ItemStack.EMPTY, tankPos);
        ItemStack crystals = found(player, com.trtr.fluid.FluidModule.CRYSTALS.get());
        helper.assertTrue(Compositions.of(crystals).amountOf(com.trtr.chem.ChemWorksSubstances.MONOCALCIUM_PHOSPHATE) > 1.8,
                "Bone ash and vitriol make superphosphate, got " + Compositions.of(crystals).asMap());
        ItemStack fertiliser = craftStacks(helper, 1, crystals);
        helper.assertTrue(fertiliser.is(com.trtr.life.LifeModule.SUPERPHOSPHATE.get()), "and it presses into the life module's item");

        // 硫酸铵：粗氨水 + 硫酸，蒸干
        BlockPos vatPos = new BlockPos(4, 2, 2);
        helper.setBlock(vatPos.below(), Blocks.CAMPFIRE);
        com.trtr.fluid.VesselBlockEntity vat = vessel(helper, vatPos, com.trtr.fluid.VesselKind.EVAPORATING_PAN);
        vat.fill(com.trtr.chem.Solution.water(400));
        vat.addSolids(com.trtr.chem.Mixture.of(293, com.trtr.chem.FluidSubstances.AMMONIA, 2));
        vat.fill(com.trtr.chem.Solution.of(0, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 1));
        run(vat, 60);
        use(helper, player, ItemStack.EMPTY, vatPos);
        ItemStack sulfate = craftStacks(helper, 1, found(player, com.trtr.fluid.FluidModule.CRYSTALS.get()));
        helper.assertTrue(sulfate.is(com.trtr.life.LifeModule.AMMONIUM_SULFATE.get()) && sulfate.getCount() == 1,
                "Ammonia liquor and vitriol boil down to a bag of sulfate of ammonia");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void assayReagentIsMixedFromNitricAcid(GameTestHelper helper) {
        ItemStack jar = new ItemStack(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR));
        com.trtr.fluid.FluidItems.setContent(jar, com.trtr.chem.Solution.of(100, com.trtr.chem.FluidSubstances.NITRIC_ACID, 2));
        ItemStack reagent = craftStacks(helper, 2, jar, new ItemStack(com.trtr.lime.LimeModule.GLASS_FLASK.get()));
        helper.assertTrue(reagent.is(com.trtr.knowledge.KnowledgeModule.ASSAY_REAGENT.get())
                && reagent.getCount() == com.trtr.chemworks.AssayReagentRecipe.REAGENTS,
                "A flask and a jar of aqua fortis mix four reagents");
        helper.succeed();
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

        // M4b 设备
        Item sheet = com.trtr.leadsilver.LeadSilverModule.LEAD_SHEET.get();
        Item refractory = com.trtr.lime.LimeModule.REFRACTORY_BRICK.get();
        Item vanillaBrick = Items.BRICK;
        helper.assertTrue(craft(helper, 3, plank, null, plank, plank, Items.DIRT.asItem(), plank, plank, plank, plank)
                .is(ChemWorksModule.NITRE_BED.get().asItem()), "nitre bed");
        helper.assertTrue(craft(helper, 2, com.trtr.lime.LimeModule.GLASS_CYLINDER.get(), com.trtr.lime.LimeModule.GLASS_FLASK.get())
                .is(ChemWorksModule.BELL_JAR.get().asItem()), "bell jar");
        helper.assertTrue(craft(helper, 3, refractory, null, refractory, refractory, null, refractory,
                refractory, refractory, refractory).is(ChemWorksModule.SULFUR_BURNER.get().asItem()), "sulfur burner");
        helper.assertTrue(craft(helper, 3, sheet, sheet, sheet, sheet, null, sheet, sheet, sheet, sheet)
                .is(ChemWorksModule.LEAD_CHAMBER.get().asItem()), "lead chamber");
        helper.assertTrue(craft(helper, 3, sheet, vanillaBrick, sheet, sheet, null, sheet, sheet, vanillaBrick, sheet)
                .is(ChemWorksModule.GLOVER_TOWER.get().asItem()), "glover tower");
        helper.assertTrue(craft(helper, 3, sheet, com.trtr.lime.LimeModule.GLASS_TUBE.get(), sheet, sheet, null, sheet,
                sheet, com.trtr.lime.LimeModule.GLASS_TUBE.get(), sheet).is(ChemWorksModule.GAY_LUSSAC_TOWER.get().asItem()),
                "gay-lussac tower");
        Item gasPipe = com.trtr.fluid.FluidModule.GAS_PIPE.get().asItem();
        helper.assertTrue(craft(helper, 3, iron, refractory, iron, refractory, gasPipe, refractory, iron, refractory, iron)
                .is(ChemWorksModule.CONTACT_CONVERTER.get().asItem()), "contact converter");
        Item ceramicPipe = com.trtr.fluid.FluidModule.CERAMIC_PIPE.get().asItem();
        helper.assertTrue(craft(helper, 3, vanillaBrick, ceramicPipe, vanillaBrick, vanillaBrick, null, vanillaBrick,
                vanillaBrick, ceramicPipe, vanillaBrick).is(ChemWorksModule.CARBONATING_TOWER.get().asItem()), "carbonating tower");
        helper.assertTrue(craft(helper, 3, sheet, sheet, sheet, sheet, null, sheet, plank, plank, plank)
                .is(ChemWorksModule.BLEACH_CHAMBER.get().asItem()), "bleach chamber");
        helper.assertTrue(craft(helper, 3, sheet, null, sheet, sheet, sheet, sheet)
                .is(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.LEAD_EVAPORATING_PAN)), "lead pan");
        helper.succeed();
    }

    // ---- 外形与朝向

    private static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING =
            net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

    private static List<net.minecraft.world.level.block.Block> facingDevices() {
        return List.of(ChemWorksModule.CEMENT_KILN.get(), ChemWorksModule.SULFUR_BURNER.get(), ChemWorksModule.LEAD_CHAMBER.get(),
                ChemWorksModule.GLOVER_TOWER.get(), ChemWorksModule.GAY_LUSSAC_TOWER.get(), ChemWorksModule.CONTACT_CONVERTER.get(),
                ChemWorksModule.CARBONATING_TOWER.get(), ChemWorksModule.BLEACH_CHAMBER.get());
    }

    /** 手里拿着方块、面朝四个方向放下去：正面都朝着放它的人。 */
    @GameTest(template = "empty")
    public static void devicesShowTheirFrontToThePlayerWhoPlacesThem(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pos = new BlockPos(2, 2, 2);
        helper.setBlock(pos.below(), Blocks.STONE);
        for (var device : facingDevices()) {
            for (Direction looking : Direction.Plane.HORIZONTAL) {
                helper.setBlock(pos, Blocks.AIR);
                player.setYRot(looking.toYRot());
                player.setYHeadRot(looking.toYRot());
                ItemStack left = pour(helper, player, new ItemStack(device), pos);
                BlockState state = helper.getBlockState(pos);
                helper.assertTrue(left.isEmpty() && state.is(device), "Places " + device);
                helper.assertTrue(state.getValue(FACING) == looking.getOpposite(),
                        device + " placed looking " + looking + " faces " + state.getValue(FACING));
            }
        }
        helper.setBlock(pos, Blocks.AIR);
        helper.succeed();
    }

    /** 加 facing 之前存下的方块没有这个属性：照样读得出来，朝北。 */
    @GameTest(template = "empty")
    public static void devicesSavedBeforeTheyHadAFrontStillLoad(GameTestHelper helper) {
        for (var device : facingDevices()) {
            net.minecraft.nbt.CompoundTag saved = new net.minecraft.nbt.CompoundTag();
            saved.putString("Name", BuiltInRegistries.BLOCK.getKey(device).toString());
            BlockState state = net.minecraft.nbt.NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), saved);
            helper.assertTrue(state == device.defaultBlockState() && state.getValue(FACING) == Direction.NORTH,
                    "An old " + device + " loads facing north, got " + state);
        }
        helper.succeed();
    }

    private static net.minecraft.world.phys.shapes.VoxelShape shape(GameTestHelper helper, BlockState state) {
        return state.getShape(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 2)));
    }

    private static boolean solidAt(net.minecraft.world.phys.shapes.VoxelShape shape, double x, double y, double z) {
        return shape.toAabbs().stream().anyMatch(box -> box.contains(x / 16, y / 16, z / 16));
    }

    /** 碰撞外形的外廓与模型的盒子一致；伸进下面容器里的部分（钟罩的罩裙）不算。 */
    @GameTest(template = "empty")
    public static void deviceShapesFollowTheirModels(GameTestHelper helper) {
        List<net.minecraft.world.level.block.Block> devices = new ArrayList<>(facingDevices());
        devices.add(ChemWorksModule.NITRE_BED.get());
        devices.add(ChemWorksModule.BELL_JAR.get());
        for (var device : devices) {
            String path = "/assets/trtr/models/block/" + BuiltInRegistries.BLOCK.getKey(device).getPath() + ".json";
            double[] low = {16, 16, 16};
            double[] high = {0, 0, 0};
            try (var stream = ChemWorksModule.class.getResourceAsStream(path)) {
                var model = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(stream,
                        java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (var element : model.getAsJsonArray("elements")) {
                    for (int axis = 0; axis < 3; axis++) {
                        low[axis] = Math.min(low[axis], Math.max(0, element.getAsJsonObject().getAsJsonArray("from").get(axis).getAsDouble()));
                        high[axis] = Math.max(high[axis], element.getAsJsonObject().getAsJsonArray("to").get(axis).getAsDouble());
                    }
                }
            } catch (java.io.IOException e) {
                throw new IllegalStateException(path, e);
            }
            BlockState state = device.defaultBlockState();
            var bounds = shape(helper, state).bounds();
            helper.assertTrue(!state.canOcclude(), device + " must not hide the faces of its neighbours");
            near(helper, low[0], bounds.minX * 16, 1e-6, device + " west edge");
            near(helper, low[1], bounds.minY * 16, 1e-6, device + " bottom");
            near(helper, low[2], bounds.minZ * 16, 1e-6, device + " front");
            near(helper, high[0], bounds.maxX * 16, 1e-6, device + " east edge");
            near(helper, high[1], bounds.maxY * 16, 1e-6, device + " top");
            near(helper, high[2], bounds.maxZ * 16, 1e-6, device + " back");
        }
        // 外形跟着朝向转：炉口开在正面
        BlockState burner = ChemWorksModule.SULFUR_BURNER.get().defaultBlockState();
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            var turned = shape(helper, burner.setValue(FACING, facing));
            helper.assertTrue(!solidAt(turned, 8 + 5 * facing.getStepX(), 7, 8 + 5 * facing.getStepZ()),
                    "The mouth is open towards " + facing);
            helper.assertTrue(solidAt(turned, 8 - 5 * facing.getStepX(), 7, 8 - 5 * facing.getStepZ()),
                    "The wall is closed behind " + facing);
        }
        helper.succeed();
    }
}
