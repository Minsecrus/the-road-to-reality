package com.trtr;

import java.util.List;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.furnacegear.DamperBlock;
import com.trtr.furnacegear.FurnaceGearModule;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceTrial;
import com.trtr.process.WareFiring;
import com.trtr.crafting.KilnWares;
import com.trtr.civ.CivModule;
import com.trtr.scene.KilnMenu;
import com.trtr.scene.KilnScene;
import com.trtr.scene.KilnState;
import com.trtr.scene.ScenePayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 陶窑的界面（docs/054 C）：只经菜单的动作，从空窑烧到取出。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class KilnScreenGameTests {
    private static final BlockPos KILN = new BlockPos(3, 1, 3);

    private static void touch(ServerPlayer player, int part, int button, int arg) {
        KilnMenu menu = (KilnMenu) player.containerMenu;
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, button, false, arg, new byte[0]));
        menu.broadcastChanges();
    }

    private static KilnState charcoalUnder(int chimney, double air, ItemStack ware) {
        FurnaceModel furnace = new FurnaceModel();
        furnace.setFuel(FurnaceFuel.CHARCOAL, 4);
        return new KilnState(furnace, Heat.AMBIENT_K, chimney, air, KilnScene.NO_DAMPER,
                List.of(ware, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), new int[KilnBlockEntity.SLOTS], -1, -1, 0, 0);
    }

    private static void click(ServerPlayer player, Item item, ClickType how) {
        KilnMenu menu = (KilnMenu) player.containerMenu;
        for (int slot = 0; slot < menu.slots.size(); slot++) {
            if (!menu.getSlot(slot).getItem().is(item)) continue;
            menu.clicked(slot, 0, how, player);
            menu.broadcastChanges();
            return;
        }
        throw new net.minecraft.gametest.framework.GameTestAssertException("Nothing carried is " + item);
    }

    @GameTest(template = "empty")
    public static void aKilnIsLoadedFiredAndDrawnFromItsScreen(GameTestHelper helper) {
        helper.setBlock(KILN, TRTRBlocks.KILN.get());
        helper.setBlock(KILN.east(), FurnaceGearModule.DAMPER.get().defaultBlockState().setValue(DamperBlock.SETTING, 3));
        helper.setBlock(KILN.west(), FurnaceGearModule.DAMPER.get());
        KilnBlockEntity kiln = helper.getBlockEntity(KILN);
        ServerPlayer player = TestPlayers.mock(helper);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 beside = Vec3.atBottomCenterOf(helper.absolutePos(KILN.south(2)));
        player.setPos(beside);
        player.getInventory().setItem(9, new ItemStack(Items.CLAY_BALL, 20));
        player.getInventory().setItem(10, new ItemStack(BronzeModule.RAW_JAR.get(), 2));
        player.getInventory().setItem(11, new ItemStack(TRTRItems.FIREWOOD.get(), 30));
        player.getInventory().setItem(12, new ItemStack(Items.TORCH));
        BlockPos at = helper.absolutePos(KILN);
        helper.getBlockState(KILN).useWithoutItem(helper.getLevel(), player, new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
        helper.assertTrue(player.containerMenu instanceof KilnMenu, "An empty hand opens the screen");
        KilnMenu menu = (KilnMenu) player.containerMenu;

        // Clay by the handful and by the piece, the jars with a shift click.
        click(player, Items.CLAY_BALL, ClickType.PICKUP);
        touch(player, 1, 1, 0);
        touch(player, 0, 0, 0);
        helper.assertTrue(kiln.getItem(0).getCount() == KilnBlockEntity.SLOT_LIMIT && kiln.getItem(1).getCount() == 1 && menu.getCarried().getCount() == 3,
                "Sixteen and one, three left in the hand: " + menu.getCarried());
        player.setPos(beside.add(0, 0, 20));
        touch(player, 1, 0, 0);
        touch(player, KilnMenu.VENT, 0, 0);
        helper.assertTrue(!menu.stillValid(player) && kiln.getItem(1).getCount() == 1 && kiln.air() == 1, "Nobody reaches the kiln from over there");
        player.setPos(beside);
        player.getInventory().setItem(20, menu.getCarried());
        menu.setCarried(ItemStack.EMPTY);
        click(player, BronzeModule.RAW_JAR.get(), ClickType.QUICK_MOVE);
        helper.assertTrue(kiln.getItem(2).getCount() == 2, "The jars went in");

        // The handle works the narrower of the two dampers.
        touch(player, KilnMenu.VENT, 0, 1);
        helper.assertBlockProperty(KILN.west(), DamperBlock.SETTING, 1);
        helper.assertBlockProperty(KILN.east(), DamperBlock.SETTING, 3);

        // Half shut, firewood does not bake clay, however much of it there is: the trial says so, and he opens it again.
        helper.assertTrue(menu.kiln().trial(new WareFiring<>(KilnWares.RULES), FurnaceFuel.FIREWOOD, 0).plan().state() == FurnaceTrial.State.TOO_COOL, "Choked down it stays too cool");
        touch(player, KilnMenu.VENT, 0, 2);

        // What the client is sent is enough to work the whole firing out; the shift click adds just the firewood it asks for.
        WareFiring<ItemStack> firing = new WareFiring<>(KilnWares.RULES);
        FurnaceTrial.Plan plan = KilnState.read(menu.kiln().write(helper.getLevel().registryAccess()), helper.getLevel().registryAccess())
                .trial(firing, FurnaceFuel.FIREWOOD, 0).plan();
        helper.assertTrue(plan.state() == FurnaceTrial.State.SHORT && plan.missing() > 1, "Firewood wanted: " + plan);
        click(player, TRTRItems.FIREWOOD.get(), ClickType.QUICK_MOVE);
        helper.assertTrue(kiln.fuelCount() == plan.missing() && kiln.trial(FurnaceFuel.FIREWOOD).plan().state() == FurnaceTrial.State.READY,
                kiln.fuelCount() + " pieces in, " + plan.missing() + " asked for");
        touch(player, KilnMenu.FIRE, 1, 0);
        helper.assertTrue(kiln.fuelCount() == plan.missing() - 1 && player.getInventory().countItem(TRTRItems.FIREWOOD.get()) == 31 - plan.missing(),
                "An empty-handed right click takes one back out of a cold hearth");
        click(player, TRTRItems.FIREWOOD.get(), ClickType.QUICK_MOVE);
        helper.assertTrue(kiln.fuelCount() == plan.missing(), "And the one that is short goes in again");
        touch(player, KilnMenu.FIRE, 0, 0);
        helper.assertTrue(kiln.isLit(), "The torch in the pack lights it");

        for (int second = 1; second <= plan.outcome().firedAfter(); second++) {
            helper.assertTrue(kiln.getItem(0).is(Items.CLAY_BALL), "Fired already after " + (second - 1) + " s, not " + plan.outcome().firedAfter());
            kiln.stepSecond();
        }
        helper.assertTrue(kiln.getItem(0).is(Items.BRICK) && kiln.getItem(1).is(Items.BRICK) && kiln.getItem(2).is(BronzeModule.JAR.get()),
                "All fired when the trial said: " + plan.outcome());

        // Glowing bricks: the first click only warns, the second pulls them out and some crack. A jar comes out at once.
        touch(player, 2, 0, 0);
        helper.assertTrue(player.getInventory().countItem(BronzeModule.JAR.get()) == 2, "The jars stand sudden cold");
        touch(player, 0, 0, 0);
        helper.assertTrue(menu.kiln().armed() == 0 && kiln.getItem(0).getCount() == 16, "Warned first");
        touch(player, 0, 0, 0);
        int whole = player.getInventory().countItem(Items.BRICK);
        helper.assertTrue(kiln.getItem(0).isEmpty() && whole <= 16 && menu.kiln().shards() == (whole < 16 ? 0 : -1)
                && player.getInventory().countItem(CivModule.POTSHERD.get()) == 16 - whole, whole + " of sixteen whole, the rest in sherds");

        var chute = kiln.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, kiln.getBlockPos(), net.minecraft.core.Direction.DOWN);
        java.util.function.IntSupplier drawable = () -> java.util.stream.IntStream.range(0, chute.getSlots()).map(slot -> chute.extractItem(slot, 64, true).getCount()).sum();
        helper.assertTrue(drawable.getAsInt() == 0, "A hopper does not draw glowing bricks either");
        int second = plan.outcome().firedAfter();
        for (; kiln.cracksIfTaken(1); second++) kiln.stepSecond();
        helper.assertTrue(second > plan.outcome().firedAfter() + 10 && second <= plan.outcome().coolAfter(),
                "With most of the load out it cools no later than the trial said: " + second + " s, " + plan.outcome());
        helper.assertTrue(drawable.getAsInt() > 0, "But takes them cool");
        touch(player, 1, 0, 0);
        helper.assertTrue(player.getInventory().countItem(Items.BRICK) == whole + 1 && kiln.isEmpty(), "Cool when the trial said, and the last brick is whole");

        // Ore goes by its own rules: molybdenite is roasted at a dull red, and what it turns into boils away above 1400 K.
        ItemStack ore = Compositions.with(TRTRItems.CRUSHED_ORE.get(), Mixture.of(Heat.AMBIENT_K, RareMetals.MOLYBDENITE, 3).plus(TRTRSubstances.SILICA, 5));
        helper.assertTrue(!KilnRecipes.finished(ore) && KilnRecipes.finished(KilnRecipes.result(ore, 1000)), "Raw ore is not finished, roasted ore is");
        helper.assertTrue(charcoalUnder(0, 1, ore).trial(firing, FurnaceFuel.CHARCOAL, 0).plan().state() == FurnaceTrial.State.READY
                && charcoalUnder(3, DamperBlock.air(DamperBlock.WIDE_OPEN), ore).trial(firing, FurnaceFuel.CHARCOAL, 0).plan().state() == FurnaceTrial.State.TOO_HOT, "Four pieces of charcoal roast it, but not up a tall chimney with the damper wide open");
        player.getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
