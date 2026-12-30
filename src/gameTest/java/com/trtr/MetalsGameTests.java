package com.trtr;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.SynthesisModule;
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
        for (int i = 0; i < 150; i++) arc.stepSecond();
        arc.setOn(false);
        use(helper, player, pos, ItemStack.EMPTY);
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
        helper.assertTrue(Math.abs(alloy.amountOf(ElectricSubstances.MANGANESE) - manganese) < 0.01, "All the manganese of the ore, none boiled off: " + alloy);

        ItemStack ferronickel = smelt(helper, player, arc, pos, GeoOres.chunk(OreType.GARNIERITE, Ores.Grade.MEDIUM), new ItemStack(Items.CHARCOAL));
        helper.assertTrue(Compositions.of(ferronickel).amountOf(ElectricSubstances.NICKEL) > 2, "Ferronickel: " + Compositions.of(ferronickel));

        LadleBlockEntity ladle = place(helper, pos.below(), SynthesisModule.STEEL_LADLE.get());
        smelt(helper, player, arc, pos, new ItemStack(Items.IRON_INGOT, 10), new ItemStack(Items.SAND), new ItemStack(Items.CHARCOAL));
        helper.assertTrue(ladle.molten() && ladle.melt().amountOf(IronworksChemistry.SILICON) > 3, "The metal runs into the ladle: " + ladle.melt());
        ItemStack ingot = ladle.cast().getFirst();
        ItemStack sheet = Workpieces.convert(Workpieces.stockFrom(ingot), ForgeModule.IRON_PLATE.get(), 4);
        helper.assertTrue(AlloySteel.coreLossFactor(Compositions.of(sheet)) < 0.51, "Three per cent silicon halves the core loss");

        ItemStack wire = new ItemStack(ElectricModule.OVERHEAD_WIRE.get());
        List<ItemStack> grid = List.of(sheet.copyWithCount(1), wire.copy(), sheet.copyWithCount(1), wire.copy(), sheet.copyWithCount(1),
                wire.copy(), sheet.copyWithCount(1), new ItemStack(Items.COPPER_INGOT), sheet.copyWithCount(1));
        CraftingInput input = CraftingInput.of(3, 3, grid);
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(recipe.isPresent(), "Silicon steel goes where the iron went in a motor");
        ItemStack motor = recipe.get().value().assemble(input, helper.getLevel().registryAccess());
        var build = motor.get(ElectricModule.BUILD.get());
        helper.assertTrue(motor.is(ElectricModule.ELECTRIC_MOTOR.asItem()) && build != null && build.core() < 0.51, "The motor remembers its core: " + build);
        helper.succeed();
    }
}
