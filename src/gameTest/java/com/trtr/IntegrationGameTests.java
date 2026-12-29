package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.MasonryTags;
import com.trtr.process.Coking;
import com.trtr.process.Plating;
import com.trtr.synthesis.AmmoniaBurnerBlockEntity;
import com.trtr.synthesis.PlatinumGauzeRecipe;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 跨模块接线测试（docs/030 集成待办）。每条测试证明一处交接：上一个模块的产物，下一个模块真的收。
 * 只用各模块的公共接口和真实方块；炉窑用 stepSecond 推进。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class IntegrationGameTests {
    private static final double K = Heat.AMBIENT_K;

    static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "integration-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 0)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    static int count(FakePlayer player, Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    static List<ItemStack> findAll(FakePlayer player, Item item) {
        List<ItemStack> found = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) found.add(player.getInventory().getItem(slot));
        }
        return found;
    }

    static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    /** The one crafting recipe a grid matches; fails the test when none or several do. */
    static RecipeHolder<CraftingRecipe> craft(GameTestHelper helper, CraftingInput input, String what) {
        List<RecipeHolder<CraftingRecipe>> matches = helper.getLevel().getRecipeManager()
                .getAllRecipesFor(RecipeType.CRAFTING).stream().filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, what + ": exactly one recipe, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst();
    }

    static ItemStack crafted(GameTestHelper helper, CraftingInput input, String what) {
        return craft(helper, input, what).value().assemble(input, helper.getLevel().registryAccess());
    }

    static boolean registered(String id) {
        return BuiltInRegistries.ITEM.containsKey(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, id));
    }

    static void clearAbove(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 5, 0), new BlockPos(8, 15, 8))) {
            if (!helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.AIR);
        }
    }

    // ---- stand-ins retired

    /** 副产焦炉的焦油 → 煤沥青 → 生阳极 → 碳阳极；焦炭是炼铁模块的焦炭。替身物品不再登记。 */
    @GameTest(template = "empty")
    public static void cokeOvenTarBecomesThePitchThatBindsTheAnode(GameTestHelper helper) {
        clearAbove(helper);
        helper.assertTrue(!registered("coke_standin") && !registered("pitch_standin") && !registered("ground_bearing")
                && !registered("hearth_ash"), "The stand-ins are gone");
        BlockPos core = new BlockPos(4, 2, 4);
        BlockPos condenser = core.east();
        helper.setBlock(core, IronworksModule.BYPRODUCT_OVEN.get());
        BlockState wall = LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true);
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(core.above().relative(side), wall);
        helper.setBlock(core.above(2), wall);
        helper.setBlock(condenser, FluidModule.CONDENSER.get());
        helper.setBlock(condenser.below(), FluidModule.block(VesselKind.LARGE_BARREL));
        CokeOvenBlockEntity oven = helper.getBlockEntity(core);
        VesselBlockEntity barrel = helper.getBlockEntity(condenser.below());
        helper.assertTrue(oven.structureValid(), "Oven chamber: " + oven.scan().failure());
        FakePlayer player = player(helper);
        // Two charges of ten coal: 14 coke and 3.6 mol of tar.
        for (int charge = 0; charge < 2; charge++) {
            for (int i = 0; i < 10; i++) helper.assertTrue(oven.chargeCoal(), "Coal " + i);
            helper.assertTrue(oven.ignite(), "Lit");
            for (int second = 0; second < Coking.COKING_SECONDS; second++) oven.stepSecond();
        }
        use(helper, player, ItemStack.EMPTY, core);
        helper.assertTrue(count(player, IronworksModule.COKE.get()) == 14, "Fourteen coke drawn");
        double tar = 20 * Coking.tarMolPerCoal();
        // The tar does not dissolve: it goes to the bottom of the barrel under the ammonia liquor.
        for (int i = 0; i < 120 && barrel.sediment().amountOf(IronworksChemistry.COAL_TAR) < tar - 0.01; i++) barrel.stepSecond();
        helper.assertTrue(near(barrel.sediment().amountOf(IronworksChemistry.COAL_TAR), tar, 0.01),
                "The tar settles out: " + barrel.sediment() + " / " + barrel.solution().solutes() + " / " + barrel.solution().suspended());
        use(helper, player, ItemStack.EMPTY, condenser.below());
        int pitch = (int) Math.floor(tar / IronworksModule.PITCH_TAR_MOL);
        helper.assertTrue(pitch >= 1 && count(player, IronworksModule.COAL_TAR_PITCH.get()) == pitch, "Whole lumps of pitch: " + pitch);
        helper.assertTrue(near(barrel.sediment().amountOf(IronworksChemistry.COAL_TAR), tar - pitch * IronworksModule.PITCH_TAR_MOL, 0.01),
                "The odd tar stays in the barrel");

        // Eight coke round one pitch: the green anode, baked to a carbon anode in the kiln.
        ItemStack coke = new ItemStack(IronworksModule.COKE.get());
        ItemStack lump = new ItemStack(IronworksModule.COAL_TAR_PITCH.get());
        helper.assertTrue(coke.is(SynthesisModule.COKE) && lump.is(SynthesisModule.PITCH), "Both are in the material tags");
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i == 4 ? lump.copy() : coke.copy());
        ItemStack green = crafted(helper, CraftingInput.of(3, 3, grid), "green anode");
        helper.assertTrue(green.is(SynthesisModule.GREEN_ANODE.get()), "Coke and pitch press into a green anode");
        ItemStack anode = KilnRecipes.result(green, SynthesisModule.ANODE_BAKING_K + 10);
        helper.assertTrue(anode != null && anode.is(SynthesisModule.CARBON_ANODE.get()), "Baked to a carbon anode");
        // The same pitch binds the electric module's green electrode.
        ItemStack electrode = crafted(helper, CraftingInput.of(3, 1, List.of(coke.copy(), new ItemStack(Items.CHARCOAL), lump.copy())), "green electrode");
        helper.assertTrue(electrode.is(ElectricModule.GREEN_ELECTRODE.get()), "Carbon filler and pitch make a green electrode");
        clearAbove(helper);
        helper.succeed();
    }

    /** 阳极泥 → 电阻炉 → 铂粒 → 按量织成铂网 → 氨氧化炉收下。 */
    @GameTest(template = "empty")
    public static void anodeSlimePlatinumIsWovenIntoTheBurnerGauze(GameTestHelper helper) {
        BlockPos furnacePos = new BlockPos(2, 1, 2);
        BlockPos burnerPos = new BlockPos(5, 1, 2);
        helper.setBlock(furnacePos, ElectricModule.RESISTANCE_FURNACE.get());
        helper.setBlock(burnerPos, SynthesisModule.AMMONIA_BURNER.get());
        ElectricFurnaceBlockEntity furnace = helper.getBlockEntity(furnacePos);
        AmmoniaBurnerBlockEntity burner = helper.getBlockEntity(burnerPos);
        FakePlayer player = player(helper);
        // Three lots of slime, each with a little platinum: no one lot is enough for a gauze.
        for (int lot = 0; lot < 3; lot++) {
            Mixture slime = mix(ElectricSubstances.SILVER, 1.0, ElectricSubstances.PLATINUM, 0.02 + 0.005 * lot, TRTRSubstances.CHALCOCITE, 0.2);
            helper.assertTrue(furnace.insert(Compositions.with(ElectricModule.ANODE_SLIME.get(), slime)), "Slime lot " + lot);
        }
        furnace.setOn(true);
        furnace.supply(1.0);
        for (int i = 0; i < 400 && !furnace.inputs().isEmpty(); i++) {
            furnace.supply(1.0);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.inputs().isEmpty() && furnace.temperature() >= Plating.SLIME_ROAST_K, "All parted at " + furnace.temperature());
        List<ItemStack> grains = furnace.tap().stream().filter(PlatinumGauzeRecipe::isPlatinum).toList();
        helper.assertTrue(grains.size() == 3, "A platinum button from each lot: " + grains.size());
        double platinum = grains.stream().mapToDouble(grain -> Compositions.of(grain).amountOf(ElectricSubstances.PLATINUM)).sum();
        helper.assertTrue(near(platinum, 0.075 * Plating.PLATINUM_RECOVERY, 2e-3), "0.0675 mol of platinum in all: " + platinum);

        // Two buttons are short of a gauze: they only melt together.
        CraftingInput two = CraftingInput.of(2, 1, List.of(grains.get(0).copy(), grains.get(1).copy()));
        ItemStack merged = crafted(helper, two, "two buttons");
        helper.assertTrue(PlatinumGauzeRecipe.isPlatinum(merged) && near(Compositions.of(merged).totalMoles(),
                (0.02 + 0.025) * Plating.PLATINUM_RECOVERY, 2e-3), "Short of a gauze they become one button: " + Compositions.of(merged));
        // With the third there is enough; what is over stays on the table.
        CraftingInput enough = CraftingInput.of(2, 1, List.of(merged.copy(), grains.get(2).copy()));
        RecipeHolder<CraftingRecipe> weaving = craft(helper, enough, "gauze");
        ItemStack gauze = weaving.value().assemble(enough, helper.getLevel().registryAccess());
        helper.assertTrue(gauze.is(SynthesisModule.PLATINUM_GAUZE.get()), "Woven into a gauze");
        double left = weaving.value().getRemainingItems(enough).stream()
                .mapToDouble(stack -> Compositions.of(stack).amountOf(ElectricSubstances.PLATINUM)).sum();
        helper.assertTrue(near(left, platinum - PlatinumGauzeRecipe.GAUZE_PLATINUM_MOL, 1.5e-3), "Platinum is conserved: " + left);
        // Silver is not platinum.
        ItemStack silver = ElectricModule.metal(mix(ElectricSubstances.SILVER, 1));
        helper.assertTrue(helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .noneMatch(recipe -> recipe.value() instanceof PlatinumGauzeRecipe
                        && recipe.value().matches(CraftingInput.of(2, 1, List.of(silver.copy(), silver.copy())), helper.getLevel())),
                "Silver buttons do not weave");
        use(helper, player, gauze, burnerPos);
        helper.assertTrue(burner.gauzeOk(), "The burner takes the gauze");
        helper.succeed();
    }

    /** 草木灰只有一种：营火烧出来的、窑里攒下的都是 wood_ash，淋洗、施肥、上釉、配触媒都认它。 */
    @GameTest(template = "empty")
    public static void thereIsOneWoodAsh(GameTestHelper helper) {
        helper.assertTrue(FluidModule.HEARTH_ASH.get() == LimeModule.WOOD_ASH.get(), "One item");
        var campfire = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CAMPFIRE_COOKING).stream()
                .filter(recipe -> recipe.value().getResultItem(helper.getLevel().registryAccess()).is(LimeModule.WOOD_ASH.get())).toList();
        helper.assertTrue(campfire.size() == 1, "A log on the campfire leaves wood ash");
        ItemStack ash = new ItemStack(LimeModule.WOOD_ASH.get());
        Mixture content = Compositions.of(ash);
        helper.assertTrue(near(content.amountOf(LimeChemistry.POTASSIUM_CARBONATE), 0.3, 1e-9)
                && near(content.amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1.2, 1e-9), "One composition: " + content);
        // Leaching it in a vessel takes the potash into solution (fluids), three ashes and water give potash (lime).
        BlockPos tankPos = new BlockPos(2, 1, 2);
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LEACHING_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        tank.fill(com.trtr.chem.Solution.water(1000));
        FakePlayer player = player(helper);
        for (int i = 0; i < 4; i++) use(helper, player, ash.copy(), tankPos);
        for (int i = 0; i < 5; i++) tank.stepSecond();
        helper.assertTrue(near(tank.solution().solutes().amountOf(LimeChemistry.POTASSIUM_CARBONATE), 1.2, 1e-6),
                "Potash leaches out: " + tank.solution().solutes().asMap());
        ItemStack potash = crafted(helper, CraftingInput.of(2, 2, List.of(ash.copy(), ash.copy(), ash.copy(), new ItemStack(Items.WATER_BUCKET))), "potash");
        helper.assertTrue(potash.is(LimeModule.POTASH.get()), "Three ashes and water");
        ItemStack glazed = crafted(helper, CraftingInput.of(2, 1, List.of(new ItemStack(com.trtr.bronze.BronzeModule.JAR.get()), ash.copy())), "glazed jar");
        helper.assertTrue(glazed.is(FluidModule.UNFIRED_GLAZED_JAR.get()), "Ash glaze on a jar");
        helper.assertTrue(com.trtr.life.Soils.fertilizerOf(ash) != null, "Ash is a fertiliser");
        helper.succeed();
    }

    /** 消化只有一条反应：水溶液注册表里的就是石灰模块那一条。 */
    @GameTest(template = "empty")
    public static void limeSlakingIsOneReaction(GameTestHelper helper) {
        helper.assertTrue(FluidReactions.LIME_SLAKING == LimeChemistry.LIME_SLAKING, "The same object");
        long same = FluidReactions.AQUEOUS.all().stream().filter(reaction -> reaction.id().equals("lime_slaking")).count();
        helper.assertTrue(same == 1, "Registered once among the aqueous reactions: " + same);
        // Quicklime thrown into a vessel of water still slakes.
        BlockPos tankPos = new BlockPos(2, 1, 2);
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        tank.fill(com.trtr.chem.Solution.water(1000));
        tank.addSolids(mix(TRTRSubstances.CALCIUM_OXIDE, 1));
        for (int i = 0; i < 5; i++) tank.stepSecond();
        double slaked = tank.solution().solutes().amountOf(TRTRSubstances.CALCIUM_HYDROXIDE)
                + tank.solution().suspended().amountOf(TRTRSubstances.CALCIUM_HYDROXIDE) + tank.sediment().amountOf(TRTRSubstances.CALCIUM_HYDROXIDE);
        helper.assertTrue(near(slaked, 1, 1e-6), "CaO + H2O → Ca(OH)2 in the vessel: " + slaked);
        helper.succeed();
    }

    /** 发电机要的精度 4 零件就是炼铁模块磨床磨出的轴承。 */
    @GameTest(template = "empty")
    public static void theDynamoTakesTheGroundBearing(GameTestHelper helper) {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack wire = new ItemStack(ElectricModule.OVERHEAD_WIRE.get());
        ItemStack bearing = IronworksModule.machined(com.trtr.process.MachineTools.Tool.GRINDER, new ItemStack(IronworksModule.STEEL_SHAFT.get()), 0);
        helper.assertTrue(bearing.is(IronworksModule.BEARING.get()) && bearing.is(IronworksModule.precisionTag(4)), "The grinder makes a precision-4 bearing");
        ItemStack dynamo = crafted(helper, CraftingInput.of(3, 3, List.of(iron.copy(), wire.copy(), iron.copy(), wire.copy(), bearing,
                wire.copy(), iron.copy(), new ItemStack(Items.COPPER_INGOT), iron.copy())), "dynamo");
        helper.assertTrue(dynamo.is(ElectricModule.DYNAMO.asItem()), "Frame, windings and the bearing make a dynamo");
        helper.succeed();
    }
}
