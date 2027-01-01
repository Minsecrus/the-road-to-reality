package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.life.LifeBlockEntities;
import com.trtr.life.LifeGaps;
import com.trtr.life.LifeModule;
import com.trtr.life.Perishables;
import com.trtr.life.Provisions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What wears out, overflows or spoils must give back what it held. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class FinalEarlyGameTests {
    private static final BlockPos FURNACE = new BlockPos(3, 2, 3);
    private static final BlockPos KILN = new BlockPos(5, 2, 3);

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
    public static void aCrackedCrucibleGivesItsFrozenMetalBack(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "final-early"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;

        // Tin melted in the crucible lines plates and pots; each dip takes its tin.
        helper.setBlock(FURNACE, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(FURNACE);
        use(helper, player, FURNACE, ItemStack.EMPTY, Direction.UP);
        use(helper, player, FURNACE, new ItemStack(BronzeModule.TIN_INGOT.get()), Direction.UP);
        for (int i = 0; i < 2; i++) furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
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

        helper.succeed();
    }

    /**
     * Real hoppers feeding furnaces that fill up, and one drawing from the kiln: whatever goes in is still there or came out.
     * Beside them an ice cellar that nobody looked at for ten days.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void hoppersLoseNothingAndTheIceCellarKeepsFood(GameTestHelper helper) {
        BlockPos crucible = new BlockPos(1, 3, 3), kilnAt = new BlockPos(4, 3, 3), cellar = new BlockPos(6, 2, 6);
        helper.setBlock(crucible, TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.setBlock(kilnAt, TRTRBlocks.KILN.get());
        BlockState down = Blocks.HOPPER.defaultBlockState();
        for (BlockPos at : List.of(crucible.above(), kilnAt.above(), kilnAt.below())) helper.setBlock(at, down);
        Container overKiln = helper.getBlockEntity(kilnAt.above());
        Container underKiln = helper.getBlockEntity(kilnAt.below());
        Container overCrucible = helper.getBlockEntity(crucible.above());
        KilnBlockEntity kiln = helper.getBlockEntity(kilnAt);
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(crucible);
        // The kiln is one piece short of full, the crucible one ingot short.
        kiln.insert(new ItemStack(Items.CLAY_BALL, KilnBlockEntity.SLOTS * KilnBlockEntity.SLOT_LIMIT - 1));
        overKiln.setItem(0, new ItemStack(Items.CLAY_BALL, 12));
        int clay = KilnBlockEntity.SLOTS * KilnBlockEntity.SLOT_LIMIT + 11;
        // Ore alone never fills the pot: room is kept for its charcoal, and what is dug out cold goes back in piece by piece.
        ItemStack ore = Compositions.with(TRTRItems.ORE_CONCENTRATE.get(),
                com.trtr.process.OreDressing.wash(com.trtr.process.Ores.malachite(com.trtr.process.Ores.Grade.MEDIUM)));
        while (furnace.charge(ore)) { }
        helper.assertTrue(furnace.charcoalWantedFor(ore) > 0 && furnace.wouldCharge(new ItemStack(Items.CHARCOAL)),
                "Full of ore, it still takes charcoal and says so");
        ItemStack dug = furnace.skim();
        helper.assertTrue(furnace.crucible().isEmpty() && dug.getCount() > 1 && furnace.charge(dug.copyWithCount(1)),
                "Dug out unmelted in pieces that go back in: " + dug.getCount());
        furnace.crucible().dump();
        while (furnace.wouldCharge(new ItemStack(Items.COPPER_INGOT))) furnace.charge(new ItemStack(Items.COPPER_INGOT));
        furnace.crucible().setContents(furnace.crucible().contents().scaled(0.9));
        double copper = furnace.crucible().contents().amountOf(TRTRSubstances.COPPER) + 5 * Compositions.INGOT_MOL;
        overCrucible.setItem(0, new ItemStack(Items.COPPER_INGOT, 5));

        helper.setBlock(cellar, LifeGaps.ICE_BOX.get());
        LifeBlockEntities.StorageBlockEntity box = helper.getBlockEntity(cellar);
        long today = Perishables.today(helper.getLevel());
        ItemStack beef = new ItemStack(Items.BEEF);
        beef.set(LifeModule.MADE_DAY.get(), today - 10);
        box.setItem(0, beef);
        box.setItem(1, new ItemStack(Items.ICE, 16));
        LifeGaps.IceBoxBlock.settle(helper.getLevel(), box, helper.getLevel().random);
        helper.assertTrue(box.getItem(0).get(LifeModule.MADE_DAY.get()) == today - 10, "Nothing passes before the first look");
        long tenDaysAgo = helper.getLevel().getDayTime() - 10L * com.trtr.process.Freshness.TICKS_PER_DAY;
        box.getPersistentData().putLong("trtrIceSettled", tenDaysAgo);
        LifeGaps.IceBoxBlock.settle(helper.getLevel(), box, helper.getLevel().random);
        helper.assertTrue(box.getItem(0).get(LifeModule.MADE_DAY.get()) == today - 1 && box.getItem(1).getCount() == 6,
                "Ten days on ice age the beef by one and melt ten blocks: " + box.getItem(0).get(LifeModule.MADE_DAY.get()) + ", " + box.getItem(1));

        helper.runAfterDelay(100, () -> {
            helper.assertTrue(overKiln.countItem(Items.CLAY_BALL) == 11, "The full kiln takes one and no more: " + overKiln.getItem(0));
            helper.assertTrue(furnaceCopper(furnace, overCrucible) > copper - 1e-3, "Copper: " + furnaceCopper(furnace, overCrucible) + " of " + copper);
            for (int i = 0; i < 16; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
            kiln.ignite();
            for (int i = 0; i < 3600 && (kiln.isLit() || kiln.cracksIfTaken(0)); i++) kiln.stepSecond(); // hoppers let glowing bricks be
        });
        helper.runAfterDelay(300, () -> {
            int inKiln = 0;
            for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) inKiln += kiln.getItem(slot).getCount();
            int out = underKiln.countItem(Items.BRICK);
            int total = overKiln.countItem(Items.CLAY_BALL) + inKiln + out;
            helper.assertTrue(out > 0 && total == clay, out + " bricks drawn, " + total + " pieces of " + clay);
            helper.assertTrue(furnaceCopper(furnace, overCrucible) > copper - 1e-3, "Copper: " + furnaceCopper(furnace, overCrucible) + " of " + copper);
            helper.succeed();
        });
    }

    private static double furnaceCopper(CrucibleFurnaceBlockEntity furnace, Container hopper) {
        return furnace.crucible().contents().amountOf(TRTRSubstances.COPPER) + hopper.countItem(Items.COPPER_INGOT) * Compositions.INGOT_MOL;
    }
}
