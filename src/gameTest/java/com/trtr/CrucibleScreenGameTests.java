package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CastingDies;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.environment.Pollution;
import com.trtr.process.Ores;
import com.trtr.scene.CrucibleMenu;
import com.trtr.scene.ScenePayloads;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.ChargeSheets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 坩埚炉界面（docs/056）：只用界面里的动作，从冷炉炼到取出铸件。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CrucibleScreenGameTests {
    private static final BlockPos FURNACE = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = Vec3.atCenterOf(helper.absolutePos(FURNACE.east(2)));
        player.setPos(at.x, at.y, at.z);
        return player;
    }

    private static void click(CrucibleMenu menu, FakePlayer player, int part, int button) {
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, button, false, 0, new byte[0]));
    }

    private static void click(CrucibleMenu menu, FakePlayer player, int part) {
        click(menu, player, part, 0);
    }

    private static int carried(FakePlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static double copper(ItemStack stack) {
        return copper(Compositions.of(stack)) * stack.getCount();
    }

    private static double copper(Mixture mixture) {
        return mixture.asMap().entrySet().stream().mapToDouble(part -> part.getKey().formula().atoms().getOrDefault(Element.CU, 0) * part.getValue()).sum();
    }

    @GameTest(template = "empty")
    public static void theCrucibleScreenTakesAColdChargeToFinishedCastings(GameTestHelper helper) {
        helper.setBlock(FURNACE, TRTRBlocks.CRUCIBLE_FURNACE.get());
        BlockState bellows = TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH);
        helper.setBlock(FURNACE.south(), bellows);
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(FURNACE);
        BlockPos pos = helper.absolutePos(FURNACE);
        FakePlayer player = player(helper, "founder"), other = player(helper, "looker-on");
        Item swordMold = TRTRItems.CastShape.SWORD.mold(), ingotMold = TRTRItems.CastShape.INGOT.mold();
        ItemStack ore = Compositions.with(TRTRItems.CRUSHED_ORE.get(), Ores.malachite(Ores.Grade.MEDIUM)).copyWithCount(4);
        double mined = copper(ore);
        // The menu's first slots are the three rows of the pack, which begin at inventory slot 9.
        player.getInventory().setItem(9, ore);
        player.getInventory().setItem(10, new ItemStack(Items.CHARCOAL, 10));
        player.getInventory().setItem(11, new ItemStack(swordMold));
        player.getInventory().setItem(12, new ItemStack(Items.TORCH));
        CrucibleMenu menu = new CrucibleMenu(1, player.getInventory(), pos), seen = new CrucibleMenu(2, other.getInventory(), pos);
        helper.assertTrue(menu.stillValid(player) && ChargeSheets.arm(helper.getLevel(), pos, player), "The furnace is in reach, and the batch is put on a sheet");

        menu.quickMoveStack(player, 0);
        helper.assertTrue(furnace.crucible().isEmpty() && carried(player, TRTRItems.CRUSHED_ORE.get()) == 4, "Nothing goes in under the lid");
        click(menu, player, CrucibleMenu.LID);
        menu.quickMoveStack(player, 0);
        menu.quickMoveStack(player, 1);
        helper.assertTrue(furnace.crucible().carbon() == 20 && carried(player, Items.CHARCOAL) == 8, "The pot takes the two pieces the ore wants: " + furnace.crucible().carbon());
        menu.setCarried(player.getInventory().removeItemNoUpdate(10));
        click(menu, player, CrucibleMenu.COALS, 1);
        helper.assertTrue(furnace.fuelCount() == 1 && menu.getCarried().getCount() == 7, "A right click puts one under it");
        click(menu, player, CrucibleMenu.COALS);
        helper.assertTrue(furnace.fuelCount() == 8 && menu.getCarried().isEmpty(), "A left click all that are held");
        menu.quickMoveStack(player, 2);
        menu.setCarried(new ItemStack(ingotMold));
        click(menu, player, CrucibleMenu.DIE + 2);
        click(menu, player, CrucibleMenu.LID);
        click(menu, player, CrucibleMenu.COALS); // empty-handed, with a torch in the pack
        helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.LIT, true);

        for (int second = 0; second < 120; second++) furnace.stepSecond();
        helper.assertTrue(furnace.crucible().metal().totalMoles() > 39 && furnace.crucible().onceMolten() == 0, "Copper, not yet run together");
        click(menu, player, CrucibleMenu.DIE);
        helper.assertTrue(furnace.dies().get(0).casting().isEmpty(), "A closed, unmelted pot pours nothing");
        click(menu, player, CrucibleMenu.BELLOWS);
        click(seen, other, CrucibleMenu.BELLOWS);
        helper.assertTrue(furnace.blastSeconds() == 5, "One bag, one breath: it has to fill again before anyone can press it, got " + furnace.blastSeconds());
        for (int second = 0; second < 45; second++) {
            if (second % 5 == 0) {
                helper.setBlock(FURNACE.south(), bellows); // the whole batch runs within one tick, so the bag is put back by hand
                click(menu, player, CrucibleMenu.BELLOWS);
            }
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.crucible().onceMolten() > 39, "The blast melts it, at " + furnace.temperature());
        click(menu, player, CrucibleMenu.LID);
        click(menu, player, CrucibleMenu.DIE);
        click(menu, player, CrucibleMenu.DIE + 2);
        CastingDies dies = furnace.dies();
        helper.assertTrue(dies.get(0).mold().getDamageValue() == 1 && dies.get(2).mold().getDamageValue() == 1, "Each pour wears its mould once");
        helper.assertTrue(Math.abs(furnace.crucible().onceMolten() - (mined - 30)) < 1e-6, "Three ingots' worth is out of the pot: " + furnace.crucible().onceMolten());
        click(seen, other, CrucibleMenu.DIE + 2);
        helper.assertTrue(other.getInventory().isEmpty(), "It is still setting");

        click(menu, player, CrucibleMenu.LID); // left open, the air would burn what is left in the pot while the castings set

        // Saved and loaded with the castings in the moulds.
        var registries = helper.getLevel().registryAccess();
        furnace.loadWithComponents(furnace.saveWithoutMetadata(registries), registries);
        helper.assertTrue(dies.get(0).mold().is(swordMold) && dies.get(0).mold().getDamageValue() == 1 && dies.get(0).setting() == CastingDies.SETTING_SECONDS
                && dies.get(1).shape() == null && dies.get(2).casting().is(Items.COPPER_INGOT), "The moulds and what is in them come back");
        for (int second = 0; second < CastingDies.SETTING_SECONDS; second++) furnace.stepSecond();
        double melted = furnace.crucible().onceMolten();
        furnace.loadWithComponents(furnace.saveWithoutMetadata(registries), registries);
        helper.assertTrue(melted > 9 && furnace.crucible().onceMolten() == melted, "So does the mark of having been molten");
        click(menu, player, CrucibleMenu.DIE);
        click(menu, player, CrucibleMenu.DIE + 2);
        click(seen, other, CrucibleMenu.DIE + 2);
        ItemStack blade = player.getInventory().items.stream().filter(stack -> stack.is(TRTRItems.CastShape.SWORD.head())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(blade.getCount() == 1 && carried(player, Items.COPPER_INGOT) == 1 && other.getInventory().isEmpty()
                && dies.get(2).casting().isEmpty(), "Both castings go to the one who took them");
        ItemStack ingot = player.getInventory().items.stream().filter(stack -> stack.is(Items.COPPER_INGOT)).findFirst().orElseThrow();
        double out = copper(blade) + copper(ingot) + copper(furnace.crucible().contents());
        helper.assertTrue(Math.abs(out - mined) < 1e-6, "No copper made or lost: " + mined + " in, " + out + " out");

        ChargeSheet sheet = ChargeSheets.finish(helper.getLevel(), pos);
        helper.assertTrue(sheet != null && sheet.summary().charge().equals(java.util.Map.of("trtr:crushed_ore", 4, "minecraft:charcoal", 2))
                && sheet.summary().fuel().equals(java.util.Map.of("minecraft:charcoal", 8)) && sheet.summary().molds().equals(List.of("sword", "ingot")),
                "What was done in the screen is on the sheet: " + (sheet == null ? null : sheet.summary()));

        // A worn copper tool goes back into the pot, and its handle into the very slot the tool came out of.
        click(menu, player, CrucibleMenu.LID);
        for (int slot = 0; slot < 9; slot++) player.getInventory().setItem(slot, new ItemStack(Items.DIRT));
        player.getInventory().setItem(9, new ItemStack(TRTRItems.COPPER_SHOVEL.get()));
        menu.quickMoveStack(player, 0);
        helper.assertTrue(player.getInventory().getItem(9).is(Items.STICK), "The handle is not lost: " + player.getInventory().getItem(9));
        // Skimmed with the shovel, as at the furnace itself; the sulfur an unroasted charge gives off goes into the air.
        menu.setCarried(new ItemStack(TRTRItems.FLINT_SHOVEL.get()));
        click(menu, player, CrucibleMenu.POT);
        helper.assertTrue(carried(player, TRTRItems.SLAG.get()) > 0 && menu.getCarried().getDamageValue() == 1, "The shovel clears the pot and wears");
        furnace.crucible().setContents(Ores.chalcocite());
        furnace.furnace().restore(1500, null, 0, false, 0, 0);
        double before = Pollution.at(helper.getLevel(), pos).acidGas();
        for (int second = 0; second < 30; second++) furnace.stepSecond();
        helper.assertTrue(Pollution.at(helper.getLevel(), pos).acidGas() > before, "Blowing matte smells of sulfur");

        helper.setBlock(FURNACE, Blocks.AIR);
        helper.assertItemEntityPresent(swordMold, FURNACE, 2);
        helper.assertItemEntityPresent(ingotMold, FURNACE, 2);
        helper.assertTrue(!menu.stillValid(player), "With the furnace gone the screen closes");
        helper.succeed();
    }
}
