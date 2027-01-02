package com.trtr;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.geo.GeoSubstances;
import com.trtr.process.geo.OreType;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 铁合金、硅钢片、钨钼硒（docs/014 合金钢）：从矿石到用上它的东西，两条线。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MetalsGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "metals-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        var state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return (T) helper.getBlockEntity(pos);
    }

    private static ItemStack carried(FakePlayer player, net.minecraft.world.item.Item item) {
        for (ItemStack stack : player.getInventory().items) if (stack.is(item)) return stack;
        return ItemStack.EMPTY;
    }

    private static ItemStack smelt(GameTestHelper helper, FakePlayer player, ElectricFurnaceBlockEntity arc, BlockPos pos, ItemStack... charge) {
        player.getInventory().clearContent();
        for (ItemStack stack : charge) {
            while (!stack.isEmpty()) {
                int before = stack.getCount();
                use(helper, player, pos, stack);
                helper.assertTrue(stack.getCount() < before, "The arc furnace takes " + stack);
            }
        }
        arc.setSetpoint(2000);
        arc.setOn(true);
        arc.supply(1);
        for (int i = 0; i < 400; i++) arc.stepSecond();
        arc.setOn(false);
        for (ItemStack made : arc.tap()) player.getInventory().add(made);
        return carried(player, ElectricModule.METAL_BUTTON.get());
    }

    /** 软锰矿不再当气体跑掉；硅钢从电弧炉经钢包、锻炉的条料、轧出的板，到一台效率更高的发电机。 */
    @GameTest(template = "empty")
    public static void theArcFurnaceMakesFerroalloysAndSiliconSteelForADynamo(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pos = new BlockPos(2, 2, 2);
        ElectricFurnaceBlockEntity arc = place(helper, pos, ElectricModule.ARC_FURNACE.get());
        for (int i = 0; i < 2; i++) use(helper, player, pos, new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));

        Mixture ore = Compositions.of(GeoOres.chunk(OreType.PYROLUSITE, Ores.Grade.MEDIUM));
        Mixture alloy = Compositions.of(smelt(helper, player, arc, pos, GeoOres.chunk(OreType.PYROLUSITE, Ores.Grade.MEDIUM), new ItemStack(Items.CHARCOAL)));
        double manganese = ore.amountOf(ElectricSubstances.PYROLUSITE);
        helper.assertTrue(Math.abs(alloy.amountOf(ElectricSubstances.MANGANESE) - manganese) < 0.01, "All the manganese of the ore, none boiled off: " + manganese + " of " + alloy.asMap());

        ItemStack ferronickel = smelt(helper, player, arc, pos, GeoOres.chunk(OreType.GARNIERITE, Ores.Grade.MEDIUM), new ItemStack(Items.CHARCOAL));
        helper.assertTrue(Compositions.of(ferronickel).amountOf(ElectricSubstances.NICKEL) > 2, "Ferronickel: " + Compositions.of(ferronickel));

        LadleBlockEntity ladle = place(helper, pos.below(), SynthesisModule.STEEL_LADLE.get());
        smelt(helper, player, arc, pos, new ItemStack(Items.IRON_INGOT, 10), new ItemStack(Items.SAND, 2), new ItemStack(Items.CHARCOAL, 2));
        helper.assertTrue(ladle.molten() && ladle.melt().amountOf(IronworksChemistry.SILICON) > 3, "The metal runs into the ladle: " + ladle.melt());
        ItemStack ingot = ladle.cast().getFirst();
        ItemStack sheet = Workpieces.convert(Workpieces.stockFrom(ingot), ForgeModule.IRON_PLATE.get(), 4);
        helper.assertTrue(AlloySteel.coreLossFactor(Compositions.of(sheet)) < 0.51, "Three per cent silicon halves the core loss: " + AlloySteel.silicon(Compositions.of(sheet)) + "%");

        ItemStack wire = new ItemStack(ElectricModule.OVERHEAD_WIRE.get());
        List<ItemStack> grid = List.of(sheet.copyWithCount(1), wire.copy(), sheet.copyWithCount(1), wire.copy(), sheet.copyWithCount(1),
                wire.copy(), sheet.copyWithCount(1), new ItemStack(Items.COPPER_INGOT), sheet.copyWithCount(1));
        CraftingInput input = CraftingInput.of(3, 3, grid);
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(recipe.isPresent(), "Silicon steel goes where the iron went in a motor");
        ItemStack motor = recipe.get().value().assemble(input, helper.getLevel().registryAccess());
        Double core = motor.get(ElectricModule.CORE_LOSS.get());
        helper.assertTrue(motor.is(ElectricModule.ELECTRIC_MOTOR.asItem()) && core != null && core < 0.51, "The motor remembers its core: " + core);
        helper.succeed();
    }

    private static VesselBlockEntity vat(GameTestHelper helper, BlockPos pos, Solution solution) {
        VesselBlockEntity vat = place(helper, pos, FluidModule.block(VesselKind.STONEWARE_VAT));
        vat.setSolution(solution);
        return vat;
    }

    private static Mixture solids(VesselBlockEntity vessel) {
        return vessel.sediment().plusAll(vessel.solution().suspended());
    }

    /** Hydrogen over the boat at a lit furnace's heat, a second at a time. */
    private static Mixture reduce(GameTestHelper helper, FakePlayer player, BlockPos pos, ItemStack oxide) {
        helper.setBlock(pos.below(), Blocks.FURNACE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
        TubeFurnaceBlockEntity tube = place(helper, pos, SynthesisModule.TUBE_FURNACE.get());
        use(helper, player, pos, oxide);
        for (int i = 0; i < 300; i++) {
            if (i > 200) tube.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 6));
            tube.stepSecond();
        }
        return tube.charge();
    }

    /** 锡石脉里的黑钨矿：热碱溶出、酸沉、煅烧、氢还原，一路到钨粉；锡石留在槽底。 */
    @GameTest(template = "empty")
    public static void rareMetalsFromTheOreToTheMetal(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos vatPos = new BlockPos(2, 2, 2);
        helper.setBlock(vatPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity vat = vat(helper, vatPos, Solution.of(2000, FluidSubstances.SODIUM_HYDROXIDE, 4));
        Mixture ore = Compositions.of(GeoOres.chunk(OreType.CASSITERITE_QUARTZ, Ores.Grade.MEDIUM));
        double tungsten = 5 * ore.amountOf(SynthesisSubstances.WOLFRAMITE);
        use(helper, player, vatPos, Compositions.with(TRTRItems.CRUSHED_ORE.get(), ore).copyWithCount(5));
        while (!player.getMainHandItem().isEmpty()) use(helper, player, vatPos, player.getMainHandItem());
        for (int i = 0; i < 200; i++) vat.stepSecond();
        helper.assertTrue(near(vat.solution().solutes().amountOf(RareMetals.SODIUM_TUNGSTATE), tungsten), "All the tungsten is in the liquor: " + vat.solution());
        Mixture mud = solids(vat);
        helper.assertTrue(near(mud.amountOf(GeoSubstances.get("cassiterite")), 5 * ore.amountOf(GeoSubstances.get("cassiterite"))), "The tin stays below: " + mud);
        VesselBlockEntity acid = vat(helper, new BlockPos(4, 1, 2), vat.solution().withSuspended(Mixture.empty(Heat.AMBIENT_K)));
        acid.fill(Solution.of(500, FluidSubstances.HYDROCHLORIC_ACID, 8));
        for (int i = 0; i < 5; i++) acid.stepSecond();
        ItemStack yellow = FluidItems.crystals(solids(acid).atTemperature(Heat.AMBIENT_K));
        ItemStack oxide = KilnRecipes.result(yellow, 1100);
        helper.assertTrue(oxide != null && near(Compositions.of(oxide).amountOf(SynthesisSubstances.TUNGSTEN_TRIOXIDE), tungsten), "Tungstic acid burns to the oxide: " + yellow);
        helper.assertTrue(near(reduce(helper, player, new BlockPos(6, 2, 2), oxide).amountOf(SynthesisSubstances.TUNGSTEN), tungsten), "And hydrogen makes it tungsten");

        ItemStack molybdenite = Compositions.with(TRTRItems.CRUSHED_ORE.get(), Compositions.of(GeoOres.chunk(OreType.MOLYBDENITE, Ores.Grade.MEDIUM)));
        double molybdenum = Compositions.of(molybdenite).amountOf(RareMetals.MOLYBDENITE);
        ItemStack roasted = KilnRecipes.result(molybdenite, 1100);
        helper.assertTrue(roasted != null && near(Compositions.of(roasted).amountOf(RareMetals.MOLYBDENUM_TRIOXIDE), molybdenum), "Molybdenite roasts to the oxide");
        VesselBlockEntity ammonia = vat(helper, new BlockPos(4, 1, 4), Solution.of(2000, FluidSubstances.AMMONIA, 4));
        use(helper, player, new BlockPos(4, 1, 4), roasted.copy());
        for (int i = 0; i < 10; i++) ammonia.stepSecond();
        helper.assertTrue(near(ammonia.solution().solutes().amountOf(RareMetals.AMMONIUM_MOLYBDATE), molybdenum), "Ammonia water takes the oxide up: " + ammonia.solution());
        Mixture steel = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, 97).plus(ElectricSubstances.CHROMIUM, 1.5)
                .plusAll(reduce(helper, player, new BlockPos(6, 2, 5), roasted.copy()).filter(RareMetals.MOLYBDENUM::equals));
        helper.assertTrue(AlloySteel.resistsHydrogen(steel) && !AlloySteel.resistsHydrogen(steel.plus(RareMetals.MOLYBDENUM, -molybdenum)),
                "Chromium-molybdenum steel stands hot hydrogen; without the molybdenum it does not: " + steel);

        // Selenium: from the slime under a copper cell, through a vat of water, to a cell that sees a lamp.
        BlockPos roasterPos = new BlockPos(1, 1, 6);
        ElectricFurnaceBlockEntity roaster = place(helper, roasterPos, ElectricModule.RESISTANCE_FURNACE.get());
        VesselBlockEntity trap = vat(helper, new BlockPos(2, 1, 6), Solution.water(500));
        use(helper, player, roasterPos, Compositions.with(ElectricModule.ANODE_SLIME.get(),
                Mixture.of(Heat.AMBIENT_K, ElectricSubstances.SILVER, 0.2).plus(RareMetals.COPPER_SELENIDE, 0.3)));
        roaster.setOn(true);
        roaster.supply(1);
        for (int i = 0; i < 400; i++) roaster.stepSecond();
        trap.stepSecond();
        helper.assertTrue(near(trap.solution().solutes().amountOf(RareMetals.SELENIUM_DIOXIDE), 0.3), "The water holds the selenium: " + trap.solution());
        trap.fill(Solution.of(500, TRTRSubstances.SULFUR_DIOXIDE, 0.7));
        for (int i = 0; i < 5; i++) trap.stepSecond();
        helper.assertTrue(near(solids(trap).amountOf(RareMetals.SELENIUM), 0.3), "Red selenium: " + trap.solution());
        helper.succeed();
    }

    private static boolean near(double a, double b) {
        return b > 0 && Math.abs(a - b) < 0.01;
    }
}
