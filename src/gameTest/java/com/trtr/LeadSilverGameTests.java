package com.trtr;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.bronze.JarItem;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.CivModule;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.geology.GeoOres;
import com.trtr.leadsilver.CupellationHearthBlock;
import com.trtr.leadsilver.CupellationHearthBlockEntity;
import com.trtr.leadsilver.Fumes;
import com.trtr.leadsilver.LeadPanBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.leadsilver.RetortBlockEntity;
import com.trtr.leadsilver.Toxicity;
import com.trtr.leadsilver.WeatheringBedBlockEntity;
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
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;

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
        for (int i = 0; i < 300; i++) pan.stepSecond();
        near(helper, com.trtr.heat.Fires.CAMPFIRE_K, pan.temperature(), 60, "A campfire keeps the pan dull red");
        near(helper, 16, pan.contents().amountOf(LEAD), EPS, "All the galena is roasted and reduced");
        near(helper, 0.04, pan.contents().amountOf(SILVER), EPS, "The silver went into the lead");
        helper.assertTrue(pan.molten(), "Lead is molten over a campfire");
        helper.assertTrue(sulfurDioxide(helper, panPos) > 0, "The sulfur went into the air as SO2");

        use(helper, player, panPos, ItemStack.EMPTY, Direction.UP);
        ItemStack crude = find(player, LeadSilverModule.CRUDE_LEAD.get());
        helper.assertTrue(crude.getCount() == 1, "One ingot ladled out, and silver-bearing lead is crude lead");
        near(helper, 10, Compositions.of(crude).totalMoles(), EPS, "An ingot is 10 mol");
        near(helper, 0.13, LeadSmelting.silverPerHundredLead(Compositions.of(crude)), 0.01, "1.3 kg of silver in a tonne of lead");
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
        for (int i = 0; i < 12; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.NORTH);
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

    /** 铅管边、铅槽里的水带铅，喝下去算进铅负荷；酸不能装瓶喝。 */
    @GameTest(template = "empty")
    public static void leadedWaterPoisonsTheDrinker(GameTestHelper helper) {
        var player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "drinker"));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos vatPos = new BlockPos(2, 2, 2);
        for (VesselKind kind : new VesselKind[] {VesselKind.STONEWARE_VAT, VesselKind.LEAD_TANK}) {
            for (boolean piped : new boolean[] {false, true}) {
                helper.setBlock(vatPos.east(), piped ? FluidModule.LEAD_PIPE.get() : Blocks.AIR);
                helper.setBlock(vatPos, FluidModule.block(kind));
                VesselBlockEntity vessel = helper.getBlockEntity(vatPos);
                vessel.fill(Solution.water(1000));
                ItemStack bottle = com.trtr.leadsilver.LeadWater.bottle(helper.getLevel(), helper.absolutePos(vatPos), vessel);
                boolean lead = piped || kind == VesselKind.LEAD_TANK;
                helper.assertTrue(bottle.is(Items.POTION) && bottle.getOrDefault(com.trtr.leadsilver.LeadWater.LEADED.get(), false) == lead
                        && vessel.solution().volumeMb() < 1000, kind + (piped ? " on a lead pipe" : "") + ": " + bottle);
                double before = com.trtr.leadsilver.Toxicity.load(player, com.trtr.process.ChronicLoad.Kind.LEAD);
                com.trtr.leadsilver.LeadWater.onDrunk(new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish(
                        player, bottle, 0, ItemStack.EMPTY));
                double drunk = com.trtr.leadsilver.Toxicity.load(player, com.trtr.process.ChronicLoad.Kind.LEAD) - before;
                helper.assertTrue(lead == drunk > 0, "Lead taken in from " + kind + ": " + drunk);
                helper.setBlock(vatPos, Blocks.AIR);
            }
        }
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity acid = helper.getBlockEntity(vatPos);
        acid.fill(Solution.of(1000, com.trtr.chem.FluidSubstances.SULFURIC_ACID, 5));
        helper.assertTrue(com.trtr.leadsilver.LeadWater.bottle(helper.getLevel(), helper.absolutePos(vatPos), acid).isEmpty(), "Nobody bottles acid to drink");
        helper.succeed();
    }
}
