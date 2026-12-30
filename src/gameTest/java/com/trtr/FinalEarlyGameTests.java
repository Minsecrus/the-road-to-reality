package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.ChromeSalts;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.life.Provisions;
import com.trtr.life.SoilEvents;
import com.trtr.life.Soils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Final round, line A (docs/034): one walk through what it added, each step on the real blocks. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class FinalEarlyGameTests {
    private static final BlockPos FURNACE = new BlockPos(3, 2, 3);
    private static final BlockPos KILN = new BlockPos(5, 2, 3);
    private static final BlockPos FIELD = new BlockPos(1, 2, 5);

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos at, ItemStack held, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(at);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
        var click = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        if (NeoForge.EVENT_BUS.post(click).isCanceled()) return;
        BlockState state = helper.getBlockState(at);
        if (state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit)
                == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void tinningCrucibleWearChromeAndSoilAccount(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "final-early"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;

        // Tin melted in the crucible lines plates and pots; each dip takes its tin.
        helper.setBlock(FURNACE, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(FURNACE);
        use(helper, player, FURNACE, ItemStack.EMPTY, Direction.UP);
        use(helper, player, FURNACE, new ItemStack(BronzeModule.TIN_INGOT.get()), Direction.UP);
        furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        furnace.ignite();
        for (int i = 0; i < 60; i++) furnace.stepSecond();
        double tin = furnace.crucible().metal().amountOf(TRTRSubstances.TIN);
        use(helper, player, FURNACE, new ItemStack(ForgeModule.IRON_PLATE.get()), Direction.UP);
        use(helper, player, FURNACE, new ItemStack(Provisions.COPPER_POT.get()), Direction.UP);
        helper.assertTrue(player.getInventory().countItem(Provisions.TINPLATE.get()) == 1
                && player.getInventory().countItem(Provisions.TINNED_COPPER_POT.get()) == 1, "Dipped in the molten tin");
        helper.assertTrue(Math.abs(tin - 2 * Provisions.TIN_PER_DIP - furnace.crucible().metal().amountOf(TRTRSubstances.TIN)) < 1e-6,
                "The tin is accounted for");

        // Heated and cooled time after time the crucible cracks, holding its frozen metal; a new one gives it back.
        for (int heat = 0; heat < CrucibleFurnaceBlockEntity.CRUCIBLE_HEATS; heat++) {
            furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
            furnace.ignite();
            do furnace.stepSecond(); while (furnace.isLit() || furnace.temperature() > CrucibleFurnaceBlockEntity.COLD_K);
        }
        helper.assertTrue(furnace.cracked() && !furnace.charge(new ItemStack(BronzeModule.TIN_INGOT.get())), "Worn out");
        use(helper, player, FURNACE, new ItemStack(TRTRItems.CRUCIBLE.get()), Direction.UP);
        helper.assertTrue(!furnace.cracked() && player.getInventory().countItem(TRTRItems.SLAG.get()) == 1, "Swapped, and the metal returned");

        // Chromite and soda fired in the kiln; the yellow liquor reduces to the salt the tanner wants.
        helper.setBlock(KILN, TRTRBlocks.KILN.get());
        for (int i = 1; i <= 3; i++) helper.setBlock(KILN.above(i), Blocks.BRICKS);
        KilnBlockEntity kiln = helper.getBlockEntity(KILN);
        kiln.insert(Compositions.with(ChromeSalts.CHROME_CHARGE.get(), Mixture.of(293, SynthesisSubstances.CHROMITE, 5)
                .plus(FluidSubstances.SODIUM_CARBONATE, 4)));
        for (int i = 0; i < 3; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.ignite();
        for (int i = 0; i < 200; i++) kiln.stepSecond();
        ItemStack clinker = kiln.takeOut();
        Mixture clinkerMix = Compositions.of(clinker);
        helper.assertTrue(clinker.is(ChromeSalts.CHROME_CLINKER.get())
                && Math.abs(clinkerMix.amountOf(ChromeSalts.SODIUM_CHROMATE) - 4) < 1e-3, "Clinker: " + clinkerMix);
        Mixture green = FluidReactions.AQUEOUS.settle(Mixture.of(293, ChromeSalts.SODIUM_CHROMATE, 4)
                .plus(TRTRSubstances.SULFUR_DIOXIDE, 6).plus(FluidSubstances.SULFURIC_ACID, 2).plus(TRTRSubstances.WATER, 500));
        helper.assertTrue(Math.abs(green.amountOf(ChromeSalts.CHROME_SULFATE) - 4) < 1e-3, "Chrome salt: " + green);

        // One settlement for every harvester: the crop and the cane both draw on the ground they stand in.
        helper.setBlock(FIELD.below(), Blocks.FARMLAND);
        BlockState ripe = ((CropBlock) Blocks.WHEAT).getStateForAge(7);
        BlockPos wheat = helper.absolutePos(FIELD);
        helper.getLevel().setBlock(wheat, ripe, 2);
        double before = Soils.get(helper.getLevel(), wheat.below()).n();
        SoilEvents.settleHarvest(helper.getLevel(), wheat, ripe, List.of(new ItemStack(Items.WHEAT), new ItemStack(Items.WHEAT_SEEDS)));
        helper.assertTrue(Soils.get(helper.getLevel(), wheat.below()).n() < before, "Wheat takes nitrogen");
        BlockPos sand = helper.absolutePos(FIELD.east(2).below());
        helper.getLevel().setBlock(sand, Blocks.SAND.defaultBlockState(), 2);
        before = Soils.get(helper.getLevel(), sand).n();
        SoilEvents.settleHarvest(helper.getLevel(), sand.above(2), Blocks.SUGAR_CANE.defaultBlockState(), List.of(new ItemStack(Items.SUGAR_CANE)));
        helper.assertTrue(Soils.get(helper.getLevel(), sand).n() < before, "Cane takes nitrogen from under its root");
        helper.succeed();
    }
}
