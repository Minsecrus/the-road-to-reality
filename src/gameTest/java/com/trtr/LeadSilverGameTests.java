package com.trtr;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.JarItem;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.CivModule;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.ForgeModule;
import com.trtr.geology.GeoOres;
import com.trtr.geology.GeologyModule;
import com.trtr.leadsilver.CupellationHearthBlock;
import com.trtr.leadsilver.CupellationHearthBlockEntity;
import com.trtr.leadsilver.Fumes;
import com.trtr.leadsilver.LeadPanBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.leadsilver.RetortBlockEntity;
import com.trtr.leadsilver.Toxicity;
import com.trtr.leadsilver.WeatheringBedBlockEntity;
import com.trtr.process.Cementation;
import com.trtr.process.ChronicLoad;
import com.trtr.process.Cupellation;
import com.trtr.process.LeadSmelting;
import com.trtr.process.Ores;
import com.trtr.process.RetortRules;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M3d 铅银锌汞模块的接线测试（docs/013 M3d 与 M3 支线）。数值规则由 LeadSilverRulesTest 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LeadSilverGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);
    private static final double EPS = 1e-6;

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "leadsilver-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, 2)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** Use the main-hand item (or an empty hand) on the given face of the block at pos. */
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos pos, ItemStack held, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos absolute = helper.absolutePos(pos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), face, absolute, false);
        BlockState state = helper.getBlockState(pos);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, Direction face) {
        use(helper, player, POS, held, face);
    }

    private static ItemStack find(FakePlayer player, Item item) {
        return player.getInventory().items.stream().filter(stack -> stack.is(item)).findFirst().orElse(ItemStack.EMPTY);
    }

    private static ItemStack crafted(GameTestHelper helper, ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack stack : stacks) slots.add(stack == null ? ItemStack.EMPTY : stack);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    private static ItemStack chunk(OreType type) {
        return GeoOres.chunk(type, Ores.Grade.MEDIUM);
    }

    private static void campfire(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
    }

    /** A lit charcoal-fired pottery kiln at pos with the given stack in it. */
    private static KilnBlockEntity kiln(GameTestHelper helper, BlockPos pos, ItemStack stack) {
        helper.setBlock(pos, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(pos);
        for (int i = 0; i < 4; i++) kiln.addFuel(Heat.Fuel.CHARCOAL);
        helper.assertTrue(kiln.insert(stack) == 1, "The kiln takes " + stack);
        helper.assertTrue(kiln.ignite(), "The kiln lights");
        return kiln;
    }

    private static double sulfurDioxide(GameTestHelper helper, BlockPos pos) {
        return Atmosphere.concentration(helper.getLevel(), helper.absolutePos(pos), TRTRSubstances.SULFUR_DIOXIDE);
    }

    // ---- lead

    @GameTest(template = "empty")
    public static void galenaRoastsAndSmeltsToLeadInAPanOverACampfire(GameTestHelper helper) {
        FakePlayer player = player(helper);
        campfire(helper, POS);
        BlockPos panPos = POS.above();
        helper.setBlock(panPos, LeadSilverModule.LEAD_PAN.get());
        LeadPanBlockEntity pan = helper.getBlockEntity(panPos);

        use(helper, player, panPos, new ItemStack(Items.COPPER_INGOT), Direction.UP);
        helper.assertTrue(pan.contents().isEmpty() && player.getMainHandItem().getCount() == 1, "Copper has no business in a lead pan");
        ItemStack ore = chunk(OreType.GALENA);
        ore.setCount(2);
        use(helper, player, panPos, ore, Direction.UP);
        use(helper, player, panPos, ore, Direction.UP);
        helper.assertTrue(ore.isEmpty(), "Two chunks of galena go in, one per use");
        use(helper, player, panPos, new ItemStack(Items.CHARCOAL), Direction.UP);
        near(helper, 16, LeadSmelting.leadAtoms(pan.contents()), EPS, "Lead charged");

        for (int i = 0; i < 20; i++) pan.stepSecond();
        helper.assertTrue(pan.contents().amountOf(LEAD) < 16 - EPS, "Roasting takes air and time");
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        helper.assertTrue(player.getInventory().isEmpty(), "Nothing to ladle before there is an ingot's worth of metal");
        for (int i = 0; i < 120; i++) pan.stepSecond();
        near(helper, LeadPanBlockEntity.CAMPFIRE_K, pan.temperature(), 5, "A campfire keeps the pan dull red");
        near(helper, 16, pan.contents().amountOf(LEAD), EPS, "All the galena is roasted and reduced");
        near(helper, 0.04, pan.contents().amountOf(SILVER), EPS, "The silver went into the lead");
        helper.assertTrue(pan.molten(), "Lead is molten over a campfire");
        helper.assertTrue(sulfurDioxide(helper, panPos) > 0, "The sulfur went into the air as SO2");

        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        ItemStack crude = find(player, LeadSilverModule.CRUDE_LEAD.get());
        helper.assertTrue(crude.getCount() == 1, "One ingot ladled out, and silver-bearing lead is crude lead");
        near(helper, 10, Compositions.of(crude).totalMoles(), EPS, "An ingot is 10 mol");
        near(helper, 0.25, LeadSmelting.silverPerHundredLead(Compositions.of(crude)), 0.01, "0.25 mol of silver per 100 of lead");
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.CRUDE_LEAD.get()) == 1, "Six moles are not an ingot");

        // Scraping the pan returns everything else: no lead is made or lost.
        player.setShiftKeyDown(true);
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        player.setShiftKeyDown(false);
        double lead = 0;
        double silver = 0;
        for (ItemStack stack : player.getInventory().items) {
            lead += LeadSmelting.leadAtoms(Compositions.of(stack)) * stack.getCount();
            silver += Compositions.of(stack).amountOf(SILVER) * stack.getCount();
        }
        near(helper, 16, lead, EPS, "Lead is conserved");
        near(helper, 0.04, silver, EPS, "Silver is conserved");
        helper.assertTrue(pan.contents().isEmpty(), "The pan is clean");
        near(helper, 6, Compositions.of(find(player, TRTRItems.SLAG.get())).amountOf(SPHALERITE), EPS, "The blende stays in the dross");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void kilnCalcinesCalamineAndItsSmokeCarriesSulfurAndMercury(GameTestHelper helper) {
        KilnBlockEntity kiln = kiln(helper, POS, chunk(OreType.SMITHSONITE));
        for (int i = 0; i < 120; i++) kiln.stepSecond();
        Mixture calcined = Compositions.of(kiln.getItem(0));
        near(helper, 6, calcined.amountOf(ZINC_OXIDE), EPS, "Calamine calcines to zinc oxide");
        near(helper, 0, calcined.amountOf(SMITHSONITE), EPS, "No carbonate left");
        helper.assertTrue(KilnRecipes.finished(kiln.getItem(0)), "Calcined calamine is done");

        // Roasted galena in the kiln window; above it the ore sinters and nothing happens.
        ItemStack galena = chunk(OreType.GALENA);
        helper.assertTrue(KilnRecipes.accepts(galena), "Whole galena chunks go in the kiln");
        near(helper, 8, Compositions.of(KilnRecipes.result(galena, 1000)).amountOf(LITHARGE), EPS, "Galena roasts to litharge");
        helper.assertTrue(Compositions.of(KilnRecipes.result(galena, 1300)).amountOf(GALENA) > 8 - EPS, "Too hot for galena");
        BlockPos other = POS.offset(3, 0, 0);
        helper.assertTrue(sulfurDioxide(helper, other) == 0, "Clean air to begin with");
        KilnRecipes.notifyFired(helper.getLevel(), helper.absolutePos(other), galena, KilnRecipes.result(galena, 1000));
        helper.assertTrue(sulfurDioxide(helper, other) > 0, "Roasting galena puts SO2 in the air");

        // Cinnabar in an open kiln: the mercury is lost to the air and to whoever stands by.
        BlockPos second = POS.offset(0, 0, 3);
        KilnBlockEntity cinnabar = kiln(helper, second, chunk(OreType.CINNABAR));
        FakePlayer player = player(helper);
        boolean fumed = false;
        for (int i = 0; i < 120; i++) {
            cinnabar.stepSecond();
            fumed |= Fumes.kilnFume(cinnabar, ChronicLoad.Kind.MERCURY) > 0;
            Toxicity.second(player);
        }
        near(helper, 0, LeadSmelting.atoms(Compositions.of(cinnabar.getItem(0)), Element.HG), EPS, "No mercury stays in the kiln");
        helper.assertTrue(Atmosphere.concentration(helper.getLevel(), helper.absolutePos(second), MERCURY) > 0, "Mercury vapour in the air");
        helper.assertTrue(fumed && Toxicity.load(player, ChronicLoad.Kind.MERCURY) > 0, "An unvented kiln roasting cinnabar poisons");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void crucibleRunsTheRoastReactionAndCastsLeadAndBrass(GameTestHelper helper) {
        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(POS);
        // Half-roasted galena reduces itself: PbS + 2PbO -> 3Pb + SO2, no charcoal in the charge.
        ItemStack halfRoasted = Compositions.with(GeologyModule.ORE_CHUNK.get(),
                Mixture.of(Heat.AMBIENT_K, LITHARGE, 8).plus(GALENA, 4));
        helper.assertTrue(CrucibleFurnaceBlockEntity.chargeable(halfRoasted), "Roasted galena goes in the crucible");
        helper.assertTrue(!CrucibleFurnaceBlockEntity.chargeable(chunk(OreType.PYRITE)), "Other ore chunks still do not");
        helper.assertTrue(furnace.charge(halfRoasted), "Charged");
        for (int i = 0; i < 4; i++) furnace.addFuel(Heat.Fuel.CHARCOAL);
        furnace.ignite();
        for (int i = 0; i < 120; i++) furnace.stepSecond();
        near(helper, 12, furnace.crucible().metal().amountOf(LEAD), EPS, "Self-reduction gives all the lead");
        near(helper, LeadAlloys.LEAD_MELT_K, furnace.crucible().liquidus(), EPS, "The crucible uses the lead liquidus");
        helper.assertTrue(furnace.canCast(TRTRItems.CastShape.INGOT), "Lead pours");
        helper.assertTrue(furnace.cast(TRTRItems.CastShape.INGOT).is(LeadSilverModule.LEAD_INGOT.get()), "Silver-free lead casts as a lead ingot");
        furnace.crucible().dump();

        // Brass remelts and casts without the zinc boiling away; the bronze module's liquidus still applies.
        ItemStack brass = new ItemStack(LeadSilverModule.BRASS_INGOT.get());
        helper.assertTrue(furnace.charge(brass) && furnace.charge(brass), "Brass ingots charged");
        for (int i = 0; i < 60; i++) {
            if (i % 4 == 0) furnace.pump();
            furnace.stepSecond();
        }
        near(helper, 1358 - 4 * 28, furnace.crucible().liquidus(), 0.5, "Brass liquidus from the copper-alloy formula");
        helper.assertTrue(furnace.canCast(TRTRItems.CastShape.INGOT), "Brass pours");
        ItemStack cast = furnace.cast(TRTRItems.CastShape.INGOT);
        helper.assertTrue(cast.is(LeadSilverModule.BRASS_INGOT.get()), "Brass casts as brass, got " + cast);
        near(helper, 28, CopperAlloy.zinc(Compositions.of(cast)), 0.01, "The zinc stays in the melt");
        furnace.crucible().dump();

        // Silver buttons gather into an ingot.
        ItemStack button = Compositions.with(LeadSilverModule.SILVER_BUTTON.get(), Mixture.of(Heat.AMBIENT_K, SILVER, 5));
        helper.assertTrue(furnace.charge(button) && furnace.charge(button), "Silver buttons charged");
        for (int i = 0; i < 20; i++) {
            if (i % 4 == 0) furnace.pump();
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.canCast(TRTRItems.CastShape.INGOT)
                && furnace.cast(TRTRItems.CastShape.INGOT).is(LeadSilverModule.SILVER_INGOT.get()), "Silver casts as a silver ingot");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void panAlloysSolderAndSweatsSilverBearingLeadOutOfCopper(GameTestHelper helper) {
        FakePlayer player = player(helper);
        campfire(helper, POS);
        BlockPos panPos = POS.above();
        helper.setBlock(panPos, LeadSilverModule.LEAD_PAN.get());
        LeadPanBlockEntity pan = helper.getBlockEntity(panPos);

        use(helper, player, panPos, new ItemStack(LeadSilverModule.LEAD_INGOT.get()), Direction.UP);
        use(helper, player, panPos, new ItemStack(com.trtr.bronze.BronzeModule.TIN_INGOT.get()), Direction.UP);
        for (int i = 0; i < 60; i++) pan.stepSecond();
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        ItemStack solder = find(player, LeadSilverModule.SOLDER.get());
        helper.assertTrue(!solder.isEmpty(), "Lead and tin ladle out as solder");
        near(helper, LeadAlloys.solderLiquidus(50), LeadAlloys.liquidus(Compositions.of(solder)), 0.01, "Half-and-half melts at 484 K");
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.SOLDER.get()) == 2 && pan.contents().isEmpty(),
                "Twenty moles are two ingots");

        // Liquation: the cake goes in solid, the lead runs out with the silver, the copper stays.
        Mixture cakeMetal = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 10).plus(LEAD, 10).plus(SILVER, 0.1);
        helper.assertTrue(LeadAlloys.classify(cakeMetal) == LeadAlloys.Cast.LIQUATION_CAKE, "Copper melted with lead casts as a cake");
        ItemStack cake = Compositions.with(LeadSilverModule.LIQUATION_CAKE.get(), cakeMetal);
        use(helper, player, panPos, cake, Direction.UP);
        helper.assertTrue(cake.isEmpty() && pan.molten(), "The lead in the cake melts at once in the hot pan");
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        ItemStack crude = find(player, LeadSilverModule.CRUDE_LEAD.get());
        near(helper, 10, Compositions.of(crude).amountOf(LEAD), 0.2, "The lead sweats out");
        near(helper, 0.1, Compositions.of(crude).amountOf(SILVER), 0.002, "... and takes the silver with it");
        player.setShiftKeyDown(true);
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        player.setShiftKeyDown(false);
        ItemStack copper = find(player, TRTRItems.CRUDE_COPPER.get());
        near(helper, 10, Compositions.of(copper).amountOf(TRTRSubstances.COPPER), EPS, "The copper is left in the pan");
        near(helper, 0, Compositions.of(copper).amountOf(SILVER), EPS, "... without its silver");
        helper.succeed();
    }

    // ---- cupellation

    @GameTest(template = "empty")
    public static void cupellationLeavesASilverButtonAndTheCupelGivesTheLeadBack(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LeadSilverModule.CUPELLATION_HEARTH.get());
        CupellationHearthBlockEntity hearth = helper.getBlockEntity(POS);

        ItemStack bones = new ItemStack(Items.BONE, 4);
        helper.assertTrue(KilnRecipes.result(bones, 800) == null, "Bones need 900 K");
        ItemStack ash = KilnRecipes.result(bones, 950);
        helper.assertTrue(ash.is(LeadSilverModule.BONE_ASH.get()) && ash.getCount() == 4, "Bones burn to bone ash");
        ItemStack one = ash.copyWithCount(1);
        ItemStack cupel = crafted(helper, one, one.copy(), one.copy(), one.copy());
        helper.assertTrue(cupel.is(LeadSilverModule.CUPEL.get()), "Four bone ash press into a cupel");

        ItemStack lead = new ItemStack(LeadSilverModule.CRUDE_LEAD.get(), 2);
        use(helper, player, lead, Direction.UP);
        helper.assertTrue(lead.getCount() == 2, "No lead without a cupel");
        use(helper, player, cupel, Direction.UP);
        helper.assertTrue(hearth.hasCupel() && cupel.isEmpty(), "The cupel is set");
        use(helper, player, lead, Direction.UP);
        use(helper, player, lead, Direction.UP);
        near(helper, 20, hearth.metal().amountOf(LEAD), EPS, "Two ingots of crude lead on the cupel");
        for (int i = 0; i < 4; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.NORTH);
        use(helper, player, new ItemStack(Items.TORCH), Direction.NORTH);
        helper.assertTrue(hearth.isLit(), "Lit");

        for (int i = 0; i < 120; i++) hearth.stepSecond();
        helper.assertTrue(hearth.temperature() >= Cupellation.MIN_K, "Hot enough");
        near(helper, 20, hearth.metal().amountOf(LEAD), EPS, "Without a blast the lead only sits there molten");
        helper.assertTrue(!hearth.flashed(), "No flash yet");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        helper.assertTrue(player.getInventory().isEmpty(), "Molten lead cannot be picked off the cupel");

        int seconds = 0;
        while (!hearth.flashed() && seconds < 60) {
            if (seconds % 4 == 0) helper.assertTrue(hearth.pump(), "The hearth takes a blast");
            hearth.stepSecond();
            seconds++;
        }
        helper.assertTrue(hearth.flashed() && helper.getBlockState(POS).getValue(CupellationHearthBlock.FLASH),
                "The flash shows as a block state");
        near(helper, 18, hearth.absorbed(), EPS, "The cupel drank nine tenths of the litharge");
        helper.assertTrue(Atmosphere.concentration(helper.getLevel(), helper.absolutePos(POS), LITHARGE) > 0, "The rest went up as fume");

        use(helper, player, ItemStack.EMPTY, Direction.UP);
        ItemStack button = find(player, LeadSilverModule.SILVER_BUTTON.get());
        ItemStack spent = find(player, LeadSilverModule.SPENT_CUPEL.get());
        near(helper, 0.05, Compositions.of(button).amountOf(SILVER), EPS, "0.25 mol of silver per 100 mol of lead");
        near(helper, 0, Compositions.of(button).amountOf(LEAD), EPS, "The button is clean");
        near(helper, 18, Compositions.of(spent).amountOf(LITHARGE), EPS, "The litharge is in the cupel");
        helper.assertTrue(!hearth.flashed() && !hearth.hasCupel(), "The hearth is cleared");

        // Back to lead: the broken cupel with charcoal in a pan.
        campfire(helper, POS.east(2));
        BlockPos panPos = POS.east(2).above();
        helper.setBlock(panPos, LeadSilverModule.LEAD_PAN.get());
        LeadPanBlockEntity pan = helper.getBlockEntity(panPos);
        use(helper, player, panPos, spent, Direction.UP);
        use(helper, player, panPos, new ItemStack(Items.CHARCOAL), Direction.UP);
        for (int i = 0; i < 120; i++) pan.stepSecond();
        near(helper, 18, pan.contents().amountOf(LEAD), EPS, "The lead comes back out of the cupel");
        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.LEAD_INGOT.get()) == 1, "Desilvered lead ladles as a lead ingot");
        helper.succeed();
    }

    // ---- zinc and brass

    @GameTest(template = "empty")
    public static void cementationBrassTopsOutAt28PercentZinc(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack sealed = crafted(helper, new ItemStack(TRTRItems.CRUCIBLE.get()), new ItemStack(Items.COPPER_INGOT),
                chunk(OreType.SMITHSONITE), new ItemStack(Items.CHARCOAL));
        helper.assertTrue(sealed.is(LeadSilverModule.CEMENTATION_CRUCIBLE.get()), "Sealed crucible");
        near(helper, 10, Compositions.of(sealed).amountOf(TRTRSubstances.COPPER), EPS, "The copper is inside");
        near(helper, 6, Compositions.of(sealed).amountOf(SMITHSONITE), EPS, "The calamine is inside");

        KilnBlockEntity kiln = kiln(helper, POS, sealed);
        for (int i = 0; i < 200; i++) kiln.stepSecond();
        ItemStack fired = kiln.takeOut();
        helper.assertTrue(KilnRecipes.finished(fired), "One soak is enough");
        Mixture inside = Compositions.of(fired);
        near(helper, 28, Cementation.zincPercent(inside), 0.01, "Copper takes up 28% zinc and no more");
        near(helper, 10, LeadSmelting.atoms(inside.filter(Cementation::isMetal), Element.CU), EPS, "No copper made or lost");

        player.setItemInHand(InteractionHand.MAIN_HAND, fired);
        var result = fired.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
        ItemStack brass = find(player, LeadSilverModule.BRASS_INGOT.get());
        helper.assertTrue(brass.getCount() == 1, "One ingot of brass");
        near(helper, 28, CopperAlloy.zinc(Compositions.of(brass)), 0.01, "28% zinc by the bronze module's reckoning");
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CRUCIBLE.get()) == 1, "The crucible comes back");
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.CEMENTATION_CRUCIBLE.get()) == 0, "The sealed one is used up");
        near(helper, 4, Compositions.of(find(player, TRTRItems.SLAG.get())).amountOf(TRTRSubstances.CARBON), EPS,
                "Six of ten moles of charcoal were used");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void retortDistilsZincAtSixtyPercent(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LeadSilverModule.ZINC_RETORT.get());
        RetortBlockEntity retort = helper.getBlockEntity(POS);
        ItemStack calamine = chunk(OreType.SMITHSONITE);
        calamine.setCount(3);
        for (int i = 0; i < 3; i++) use(helper, player, calamine, Direction.UP);
        helper.assertTrue(calamine.isEmpty(), "Three chunks of calamine charged");
        ItemStack charcoal = new ItemStack(Items.CHARCOAL, 2);
        use(helper, player, charcoal, Direction.UP);
        use(helper, player, charcoal, Direction.UP);
        near(helper, 20, retort.charge().amountOf(TRTRSubstances.CARBON), EPS, "Charcoal through the top is charge");
        helper.assertTrue(retort.fuelCount() == 0, "... not fuel");

        // A wood fire calcines but cannot reduce.
        for (int i = 0; i < 2; i++) use(helper, player, new ItemStack(TRTRItems.FIREWOOD.get()), Direction.NORTH);
        use(helper, player, new ItemStack(Items.TORCH), Direction.NORTH);
        for (int i = 0; i < 80; i++) retort.stepSecond();
        near(helper, 18, retort.charge().amountOf(ZINC_OXIDE), EPS, "Calcined by a wood fire");
        near(helper, 0, retort.condensate().amountOf(ZINC), EPS, "No zinc from a wood fire");

        for (int i = 0; i < 4; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.NORTH);
        helper.assertTrue(retort.fuelCount() >= 4, "Charcoal through the side is fuel");
        use(helper, player, new ItemStack(Items.TORCH), Direction.NORTH);
        for (int i = 0; i < 200; i++) retort.stepSecond();
        near(helper, 18 * RetortRules.ZINC_RECOVERY, retort.condensate().amountOf(ZINC), EPS, "Sixty percent of the zinc condenses");
        near(helper, 0, retort.charge().amountOf(ZINC_OXIDE), EPS, "All of the oxide was reduced");
        helper.assertTrue(Atmosphere.concentration(helper.getLevel(), helper.absolutePos(POS), ZINC_OXIDE) > 0,
                "What leaks burns to zinc oxide fume");

        use(helper, player, ItemStack.EMPTY, Direction.NORTH);
        use(helper, player, ItemStack.EMPTY, Direction.NORTH);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.ZINC_INGOT.get()) == 1, "One ingot; 0.8 mol stays in the receiver");
        near(helper, 0.8, retort.condensate().amountOf(ZINC), EPS, "The odd bit waits for the next batch");
        player.setShiftKeyDown(true);
        use(helper, player, ItemStack.EMPTY, Direction.NORTH);
        player.setShiftKeyDown(false);
        near(helper, 2, Compositions.of(find(player, TRTRItems.SLAG.get())).amountOf(TRTRSubstances.CARBON), EPS, "Residue cleared out");
        helper.assertTrue(retort.charge().isEmpty(), "Empty retort");
        helper.succeed();
    }

    // ---- mercury

    @GameTest(template = "empty")
    public static void cinnabarDistilsIntoAFlaskOfMercuryAndTheLeakShakesTheHand(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LeadSilverModule.ZINC_RETORT.get());
        RetortBlockEntity retort = helper.getBlockEntity(POS);
        ItemStack cinnabar = chunk(OreType.CINNABAR);
        cinnabar.setCount(3);
        for (int i = 0; i < 3; i++) use(helper, player, cinnabar, Direction.UP);
        use(helper, player, new ItemStack(Items.GLASS_BOTTLE), Direction.NORTH);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.MERCURY_FLASK.get()) == 0, "Nothing to bottle yet");
        for (int i = 0; i < 2; i++) use(helper, player, new ItemStack(TRTRItems.FIREWOOD.get()), Direction.NORTH);
        use(helper, player, new ItemStack(Items.TORCH), Direction.NORTH);
        boolean shook = false;
        for (int i = 0; i < 80; i++) {
            retort.stepSecond();
            shook |= Toxicity.second(player).contains(ChronicLoad.Kind.MERCURY);
        }
        near(helper, 12 * RetortRules.MERCURY_RECOVERY, retort.condensate().amountOf(MERCURY), EPS, "Nine tenths of the mercury condenses");
        helper.assertTrue(shook, "The tenth that leaks from an unvented retort gives the tremor");

        use(helper, player, new ItemStack(Items.GLASS_BOTTLE), Direction.NORTH);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.MERCURY_FLASK.get()) == 1, "A flask of mercury");
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The bottle is used");
        near(helper, 0.8, retort.condensate().amountOf(MERCURY), EPS, "A flask is 10 mol");
        near(helper, 10, Compositions.of(find(player, LeadSilverModule.MERCURY_FLASK.get())).amountOf(MERCURY), EPS, "10 mol in the flask");

        // With a chimney on the retort the same charge harms nobody.
        FakePlayer careful = player(helper);
        helper.setBlock(POS.above(), Blocks.BRICKS);
        ItemStack more = chunk(OreType.CINNABAR);
        use(helper, careful, more, Direction.NORTH);
        for (int i = 0; i < 10; i++) {
            retort.stepSecond();
            Toxicity.second(careful);
        }
        near(helper, 0.8 + 4 * RetortRules.MERCURY_RECOVERY, retort.condensate().amountOf(MERCURY), EPS, "Still distilling");
        near(helper, 0, Toxicity.load(careful, ChronicLoad.Kind.MERCURY), EPS, "The chimney carries the vapour off");
        helper.succeed();
    }

    // ---- chronic load

    @GameTest(template = "empty")
    public static void leadFumesBuildUpWithoutAChimneyAndNotWithOne(GameTestHelper helper) {
        FakePlayer player = player(helper);
        campfire(helper, POS);
        BlockPos panPos = POS.above();
        helper.setBlock(panPos, LeadSilverModule.LEAD_PAN.get());
        LeadPanBlockEntity pan = helper.getBlockEntity(panPos);
        use(helper, player, panPos, new ItemStack(LeadSilverModule.LEAD_INGOT.get()), Direction.UP);
        for (int i = 0; i < 60; i++) pan.stepSecond();
        helper.assertTrue(pan.molten(), "Molten lead in the pan");
        helper.assertTrue(Fumes.exposure(helper.getLevel(), player.blockPosition(), ChronicLoad.Kind.LEAD) > 0, "Fumes within three blocks");
        helper.assertTrue(Fumes.exposure(helper.getLevel(), player.blockPosition().south(6), ChronicLoad.Kind.LEAD) == 0, "None further off");

        var rule = CivModule.chronicPoisonRule();
        helper.getLevel().getGameRules().getRule(rule).set(false, helper.getLevel().getServer());
        for (int i = 0; i < 10; i++) Toxicity.second(player);
        near(helper, 0, Toxicity.load(player, ChronicLoad.Kind.LEAD), EPS, "trtrChronicPoison off: no load");
        helper.getLevel().getGameRules().getRule(rule).set(true, helper.getLevel().getServer());

        int seconds = 0;
        while (!Toxicity.symptomatic(player, ChronicLoad.Kind.LEAD) && seconds < 200) {
            pan.stepSecond();
            Toxicity.second(player);
            seconds++;
        }
        helper.assertTrue(seconds > 30 && seconds < 200, "The load takes a while to reach the threshold, took " + seconds);
        helper.assertTrue(Toxicity.second(player).contains(ChronicLoad.Kind.LEAD), "Symptoms at the threshold");
        helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && player.hasEffect(MobEffects.DIG_SLOWDOWN),
                "Lead slows walking and digging");

        // A chimney over the pan: a second smelter standing in the same place stays clean.
        helper.setBlock(panPos.above(), Blocks.BRICKS);
        FakePlayer careful = player(helper);
        for (int i = 0; i < 100; i++) {
            pan.stepSecond();
            Toxicity.second(careful);
        }
        near(helper, 0, Toxicity.load(careful, ChronicLoad.Kind.LEAD), EPS, "No load with a chimney");

        // Away from the source the load fades, slowly.
        double before = Toxicity.load(player, ChronicLoad.Kind.LEAD);
        for (int i = 0; i < 100; i++) Toxicity.second(player);
        near(helper, before - 100 * ChronicLoad.Kind.LEAD.decayPerSecond(), Toxicity.load(player, ChronicLoad.Kind.LEAD), 1e-6, "Fades slowly");
        Toxicity.add(player, ChronicLoad.Kind.ARSENIC, 1000);
        near(helper, ChronicLoad.Kind.ARSENIC.max(), Toxicity.load(player, ChronicLoad.Kind.ARSENIC), EPS, "Other modules add through the same door");
        helper.succeed();
    }

    // ---- side lines

    @GameTest(template = "empty")
    public static void pyriteWeathersToVitriolWhichDistilsToAcidAndSublimesSulfur(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LeadSilverModule.WEATHERING_BED.get());
        WeatheringBedBlockEntity bed = helper.getBlockEntity(POS);
        use(helper, player, chunk(OreType.GALENA), Direction.UP);
        helper.assertTrue(bed.ore().isEmpty(), "Galena does not weather to vitriol");
        use(helper, player, chunk(OreType.PYRITE), Direction.UP);
        near(helper, 8, bed.ore().amountOf(PYRITE), EPS, "Pyrite piled");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        helper.assertTrue(player.getInventory().isEmpty(), "Nothing grown yet");

        BlockPos absolute = helper.absolutePos(POS);
        boolean sky = com.trtr.leadsilver.WeatheringBedBlock.exposed(helper.getLevel(), absolute);
        for (int i = 0; i < 400; i++) {
            helper.getBlockState(POS).randomTick(helper.getLevel(), absolute, helper.getLevel().getRandom());
            if (!sky) bed.weather(false);
        }
        near(helper, 8, bed.salts().amountOf(FERROUS_SULFATE), EPS, "Every mole of pyrite weathers to one of vitriol");
        if (sky) {
            // Under a roof nothing weathers.
            helper.setBlock(POS.above(2), Blocks.STONE);
            use(helper, player, chunk(OreType.PYRITE), Direction.UP);
            for (int i = 0; i < 20; i++) helper.getBlockState(POS).randomTick(helper.getLevel(), absolute, helper.getLevel().getRandom());
            near(helper, 8, bed.ore().amountOf(PYRITE), EPS, "No weathering under a roof");
            helper.setBlock(POS.above(2), Blocks.AIR);
        }
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        ItemStack vitriol = find(player, LeadSilverModule.GREEN_VITRIOL.get());
        helper.assertTrue(vitriol.getCount() == 4, "Four portions of green vitriol, got " + vitriol);
        near(helper, 0, bed.salts().amountOf(FERROUS_SULFATE), EPS, "All gathered");

        // Dry distillation: half the trioxide is caught, and a jar of water turns it to acid.
        BlockPos retortPos = POS.east(2);
        helper.setBlock(retortPos, LeadSilverModule.ZINC_RETORT.get());
        RetortBlockEntity retort = helper.getBlockEntity(retortPos);
        for (int i = 0; i < 4; i++) use(helper, player, retortPos, vitriol, Direction.UP);
        near(helper, 8, retort.charge().amountOf(FERROUS_SULFATE), EPS, "Vitriol charged");
        for (int i = 0; i < 2; i++) use(helper, player, retortPos, new ItemStack(TRTRItems.FIREWOOD.get()), Direction.NORTH);
        use(helper, player, retortPos, new ItemStack(Items.TORCH), Direction.NORTH);
        use(helper, player, retortPos, JarItem.filled(), Direction.NORTH);
        helper.assertTrue(JarItem.water(player.getMainHandItem()) == JarItem.CAPACITY_MB, "No acid to catch before the fire has done its work");
        for (int i = 0; i < 80; i++) retort.stepSecond();
        near(helper, 4 * RetortRules.TRIOXIDE_RECOVERY, retort.condensate().amountOf(SULFUR_TRIOXIDE), EPS, "Half the trioxide stays");
        near(helper, 4, retort.charge().amountOf(TRTRSubstances.HEMATITE), EPS, "Colcothar is left in the retort");
        helper.assertTrue(sulfurDioxide(helper, retortPos) > 0, "The SO2 goes to the air");
        use(helper, player, retortPos, JarItem.filled(), Direction.NORTH);
        ItemStack acidJar = player.getInventory().items.stream()
                .filter(stack -> FluidItems.content(stack).solutes().contains(SULFURIC_ACID)).findFirst().orElse(ItemStack.EMPTY);
        Solution acid = FluidItems.content(acidJar);
        near(helper, 2, acid.solutes().amountOf(SULFURIC_ACID), 0.002, "Two moles of sulfuric acid in the jar");
        helper.assertTrue(acid.pH() < 1.5, "And it is sour: pH " + acid.pH());
        near(helper, JarItem.CAPACITY_MB - 2 * Solution.WATER_MOLAR_MASS, acid.waterMb(), 0.02, "The trioxide took its water");
        near(helper, 0, retort.condensate().amountOf(SULFUR_TRIOXIDE), EPS, "The receiver is empty");

        // Sulfur: pyrite heated away from the air.
        player.setShiftKeyDown(true);
        use(helper, player, retortPos, ItemStack.EMPTY, Direction.NORTH);
        player.setShiftKeyDown(false);
        use(helper, player, retortPos, chunk(OreType.PYRITE), Direction.UP);
        for (int i = 0; i < 10; i++) retort.stepSecond();
        near(helper, 8 * RetortRules.SULFUR_RECOVERY, retort.condensate().amountOf(SULFUR), EPS, "Sulfur sublimes into the receiver");
        use(helper, player, retortPos, ItemStack.EMPTY, Direction.NORTH);
        helper.assertTrue(player.getInventory().countItem(LeadSilverModule.SULFUR.get()) == 1, "A piece of sulfur");
        near(helper, 8, retort.charge().amountOf(TRTRSubstances.TROILITE), EPS, "Iron sulfide is left");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void blueVitriolWaterGivesUpItsCopperToScrapIron(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LeadSilverModule.WEATHERING_BED.get());
        WeatheringBedBlockEntity bed = helper.getBlockEntity(POS);
        use(helper, player, chunk(OreType.CHALCOPYRITE), Direction.UP);
        for (int i = 0; i < 400; i++) bed.weather(true);
        near(helper, 6, bed.salts().amountOf(COPPER_SULFATE), EPS, "Chalcopyrite weathers to blue vitriol");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        ItemStack blue = find(player, FluidModule.CRYSTALS.get());
        near(helper, 6, Compositions.of(blue).amountOf(COPPER_SULFATE), EPS, "Gathered as crystals");

        BlockPos vatPos = POS.east(2);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        vat.fill(Solution.water(3500));
        vat.addSolids(Compositions.of(blue));
        for (int i = 0; i < 5; i++) vat.stepSecond();
        helper.assertTrue(vat.solution().concentration(COPPER_SULFATE) > 0.5, "Blue water");
        ItemStack scrap = new ItemStack(ForgeModule.IRON_SCRAP.get());
        Mixture iron = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 6);
        vat.addSolids(iron);
        for (int i = 0; i < 20; i++) vat.stepSecond();
        double copper = vat.solution().suspended().amountOf(TRTRSubstances.COPPER) + vat.sediment().amountOf(TRTRSubstances.COPPER);
        near(helper, 6, copper, 0.01, "Iron dissolves, copper comes out");
        near(helper, 0, vat.solution().solutes().amountOf(COPPER_SULFATE), 0.01, "The water is no longer blue");
        helper.assertTrue(!scrap.isEmpty(), "Scrap iron exists to be thrown in");
        helper.succeed();
    }

    // ---- recipes

    @GameTest(template = "empty")
    public static void recipesAreUnique(GameTestHelper helper) {
        ItemStack lead = new ItemStack(LeadSilverModule.LEAD_INGOT.get());
        helper.assertTrue(crafted(helper, lead, lead.copy(), null, null).is(LeadSilverModule.LEAD_SHEET.get()), "Lead sheet");
        ItemStack ash = new ItemStack(LeadSilverModule.BONE_ASH.get());
        helper.assertTrue(crafted(helper, ash, ash.copy(), ash.copy(), ash.copy()).is(LeadSilverModule.CUPEL.get()), "Cupel");
        ItemStack plate = new ItemStack(ForgeModule.IRON_PLATE.get());
        helper.assertTrue(crafted(helper, plate, null, plate.copy(), plate.copy()).is(LeadSilverModule.LEAD_PAN_ITEM.get()), "Lead pan");
        ItemStack brick = new ItemStack(Items.BRICK);
        helper.assertTrue(crafted(helper, brick, brick.copy(), brick.copy(), ash.copy())
                .is(LeadSilverModule.CUPELLATION_HEARTH_ITEM.get()), "Cupellation hearth");
        helper.assertTrue(crafted(helper, new ItemStack(com.trtr.bronze.BronzeModule.JAR.get()), brick.copy(), brick.copy(), brick.copy())
                .is(LeadSilverModule.ZINC_RETORT_ITEM.get()), "Retort");
        ItemStack stick = new ItemStack(Items.STICK);
        ItemStack plank = new ItemStack(Items.OAK_PLANKS);
        helper.assertTrue(crafted(helper, stick, stick.copy(), plank, plank.copy())
                .is(LeadSilverModule.WEATHERING_BED_ITEM.get()), "Weathering bed");
        helper.assertTrue(crafted(helper, new ItemStack(TRTRItems.CRUCIBLE.get()), new ItemStack(Items.COPPER_INGOT),
                chunk(OreType.SMITHSONITE), new ItemStack(Items.CHARCOAL)).is(LeadSilverModule.CEMENTATION_CRUCIBLE.get()), "Sealed crucible");
        helper.succeed();
    }
}
