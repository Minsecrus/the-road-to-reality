package com.trtr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chemworks.CastConcreteBlock;
import com.trtr.chemworks.CementKilnBlockEntity;
import com.trtr.chemworks.ChemWorksModule;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

/** chemworks 模块的接线测试：水泥与混凝土、硝石、吕布兰碱、钒触媒（docs/014 M4b）。数值规则由 CementRulesTest 覆盖。 */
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
        if (sources > 0) com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(WHEEL.above(2)), 400_000);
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
                    // Plain concrete may corbel one diagonal step off each pier; the flat middle falls.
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
    public static void leblancBlackAshLeachesToSodaAndStinkingWaste(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack charge = craft(helper, 2, ChemWorksModule.SALT_CAKE.get(), com.trtr.lime.LimeModule.LIMESTONE_ITEM.get(),
                Items.CHARCOAL);
        helper.assertTrue(charge.is(ChemWorksModule.BLACK_ASH_CHARGE.get()), "Salt cake, limestone and coal make the charge");

        BlockPos kilnPos = new BlockPos(2, 2, 2);
        helper.setBlock(kilnPos, com.trtr.TRTRBlocks.KILN.get());
        com.trtr.block.entity.KilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        kiln.insert(charge);
        for (int i = 0; i < 3; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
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

    /** 从磁铁矿到钒触媒：高炉、转炉按规则跑，窑、浸出槽、合成格用真的方块。 */
    @GameTest(template = "empty")
    public static void vanadiumGoesFromMagnetiteToTheCatalyst(GameTestHelper helper) {
        FakePlayer player = player(helper);
        com.trtr.chem.Mixture ore = com.trtr.process.geo.OreType.MAGNETITE.composition(com.trtr.process.Ores.Grade.MEDIUM);
        var burden = com.trtr.process.BlastFurnaceRules.burden(ore, com.trtr.process.Coking.coke(), 1.2, 900, 1.15);
        com.trtr.chem.Mixture metal = com.trtr.process.BlastFurnaceRules.solve(burden, 900, 7, 1).hotMetal();
        com.trtr.chem.Mixture bath = metal.scaled(1000 / metal.amountOf(com.trtr.chem.TRTRSubstances.IRON));
        for (int i = 0; i < 90; i++) {
            bath = com.trtr.process.Steelmaking.blowSecond(bath, com.trtr.multiblock.Cell.Lining.ACIDIC,
                    com.trtr.process.Steelmaking.blowOxygen(bath, 1));
        }
        com.trtr.chem.Mixture slag = com.trtr.process.Steelmaking.slag(bath);
        helper.assertTrue(com.trtr.process.Steelmaking.isVanadiumSlag(slag), "A heat of magnetite pig leaves vanadium slag, got " + slag.asMap());
        double spinel = slag.amountOf(com.trtr.chem.IronworksChemistry.COULSONITE);
        ItemStack ground = PowerRecipes.mill(Compositions.with(ChemWorksModule.VANADIUM_SLAG.get(), slag.scaled(1 / spinel)));
        ItemStack charge = craftStacks(helper, 2, ground, new ItemStack(ChemWorksModule.SODA_ASH.get()), new ItemStack(ChemWorksModule.SODA_ASH.get()));

        BlockPos kilnPos = new BlockPos(2, 2, 2);
        helper.setBlock(kilnPos, com.trtr.TRTRBlocks.KILN.get());
        com.trtr.block.entity.KilnBlockEntity kiln = helper.getBlockEntity(kilnPos);
        kiln.insert(charge);
        for (int i = 0; i < 3; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.ignite();
        run(kiln, 150);
        ItemStack roasted = kiln.takeOut();
        helper.assertTrue(roasted.is(ChemWorksModule.ROASTED_VANADIUM_SLAG.get()), "The kiln roasts the charge, got " + roasted);

        BlockPos tankPos = new BlockPos(4, 2, 2);
        com.trtr.fluid.VesselBlockEntity tank = vessel(helper, tankPos, com.trtr.fluid.VesselKind.LEACHING_TANK);
        use(helper, player, new ItemStack(Items.WATER_BUCKET), tankPos);
        use(helper, player, roasted, tankPos);
        run(tank, 5);
        BlockPos vatPos = new BlockPos(6, 2, 2);
        com.trtr.fluid.VesselBlockEntity vat = vessel(helper, vatPos, com.trtr.fluid.VesselKind.STONEWARE_VAT);
        vat.fill(tank.drain(1e9));
        ItemStack ammonium = new ItemStack(com.trtr.life.LifeModule.AMMONIUM_SULFATE.get(), 2);
        for (int i = 0; i < 2; i++) ammonium = use(helper, player, ammonium, vatPos);
        run(vat, 5);
        com.trtr.fluid.VesselBlockEntity settler = vessel(helper, new BlockPos(6, 2, 4), com.trtr.fluid.VesselKind.SETTLING_TANK);
        settler.fill(vat.drain(1e9));
        run(settler, 90);
        ItemStack precipitate = settler.scrape();
        helper.assertTrue(Compositions.of(precipitate).amountOf(com.trtr.chem.ChemWorksSubstances.AMMONIUM_METAVANADATE) > 1.5,
                "Ammonium salt drops the vanadium, got " + Compositions.of(precipitate).asMap() + " from " + vat.solution().solutes().asMap()
                        + ", clinker " + Compositions.of(roasted).asMap());

        helper.setBlock(kilnPos, Blocks.AIR);
        helper.setBlock(kilnPos, com.trtr.TRTRBlocks.KILN.get());
        kiln = helper.getBlockEntity(kilnPos);
        kiln.insert(precipitate);
        for (int i = 0; i < 2; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.ignite();
        run(kiln, 150);
        ItemStack catalyst = craftStacks(helper, 2, kiln.takeOut(), new ItemStack(com.trtr.lime.LimeModule.POTASH.get()),
                new ItemStack(com.trtr.geology.GeologyModule.DIATOMITE.get()));
        helper.assertTrue(catalyst.is(ChemWorksModule.VANADIUM_CATALYST.get()) && catalyst.getCount() >= 1, "and makes catalyst, got " + catalyst);
        helper.succeed();
    }
}
