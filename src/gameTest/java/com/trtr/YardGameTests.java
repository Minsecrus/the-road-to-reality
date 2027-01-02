package com.trtr;

import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.work;

import java.util.Optional;

import com.trtr.component.Weights;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.process.HaulageRules;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.storage.StorageModule;
import com.trtr.storage.ToteItem;
import com.trtr.storage.ToteLabel;
import com.trtr.yard.CraneBlockEntity;
import com.trtr.yard.YardBoardBlock;
import com.trtr.yard.YardBoardBlockEntity;
import com.trtr.yard.YardBoardBlockEntity.State;
import com.trtr.yard.YardModule;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 换装站：矿车卸下的货由牛车接走，货等谁、堵在哪儿写在牌子上，件数一件不差。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class YardGameTests {
    private static State look(YardBoardBlockEntity board) {
        board.look();
        return board.state();
    }

    private static int all(net.minecraft.world.item.Item item, Container... holds) {
        int count = 0;
        for (Container hold : holds) count += hold.countItem(item);
        return count;
    }

    @GameTest(template = "plant")
    public static void whatTheTrainBringsTheCartTakesOn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        FakePlayer owner = player(helper, "yard-owner");
        Settlement settlement = settlement(helper, owner);
        settlement.setRadius(16);
        // ---- rails on one side, a road on the other, two barrels between, and a board for each
        for (int x = 7; x < 15; x++) helper.setBlock(new BlockPos(x, 2, 7), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        BlockPos in = new BlockPos(9, 2, 9), out = new BlockPos(12, 2, 9);
        BarrelBlockEntity[] stands = new BarrelBlockEntity[2];
        for (int i = 0; i < 2; i++) {
            helper.setBlock(new BlockPos(10 + i, 2, 9), Blocks.BARREL);
            stands[i] = helper.getBlockEntity(new BlockPos(10 + i, 2, 9));
        }
        helper.setBlock(in, YardModule.BOARD.get().defaultBlockState().setValue(YardBoardBlock.LOADING, false));
        helper.setBlock(out, YardModule.BOARD.get());
        YardBoardBlockEntity unloading = helper.getBlockEntity(in), loading = helper.getBlockEntity(out);
        helper.assertTrue(look(unloading) == State.IDLE && look(loading) == State.IDLE, "Nothing here yet: " + unloading.lines() + loading.lines());

        MinecartChest wagon = helper.spawn(EntityType.CHEST_MINECART, new Vec3(10.5, 2.0625, 7.5));
        for (int slot = 0; slot < 8; slot++) wagon.setItem(slot, new ItemStack(Items.RAW_IRON, 64));
        ItemStack elsewhere = new ItemStack(StorageModule.TOTE_ITEM.get());
        ToteItem.insert(elsewhere, new ItemStack(Items.GOLD_INGOT, 3), false);
        elsewhere.set(StorageModule.TOTE_LABEL.get(), new ToteLabel(Optional.empty(), Component.literal("Port"), 0, BlockPos.ZERO));
        wagon.setItem(8, elsewhere);
        int iron = 8 * 64;
        for (int i = 0; i < 16; i++) unloading.look();
        helper.assertTrue(unloading.state() == State.WORKING || unloading.state() == State.NO_HANDS, "A wagon with ore stands at the board: " + unloading.state());

        // ---- a stevedore empties the wagon; the sealed box addressed to another yard stays aboard
        SettlerEntity hand = settler(helper, settlement), second = settler(helper, settlement);
        hand.assign(com.trtr.settler.Professions.get("stevedore"), helper.absolutePos(in));
        int steps = work(helper, hand);
        helper.assertTrue(all(Items.RAW_IRON, stands) == iron && all(Items.RAW_IRON, wagon) == 0, "All the ore is ashore: " + all(Items.RAW_IRON, stands));
        helper.assertTrue(steps == 2 * Math.ceil(iron * Weights.kgEach(new ItemStack(Items.RAW_IRON)) / 149), "a truck's load at a time, there and back: " + steps);
        helper.assertTrue(wagon.countItem(StorageModule.TOTE_ITEM.get()) == 1 && look(unloading) == State.NO_GOODS, "The box for the port stays aboard: " + unloading.state());

        helper.assertTrue(look(loading) == State.NO_VEHICLE && loading.lines().toString().contains("kind.train"), "The ore waits for something to carry it: " + loading.lines());
        wagon.discard();
        OxCart cart = new OxCart(HaulageModule.OX_CART.get(), level);
        cart.moveTo(helper.absoluteVec(new Vec3(12.5, 2, 12.5)));
        level.addFreshEntity(cart);
        helper.assertTrue(loading.move(1, true) > 0, "The cart can be loaded");

        // ---- the crane does it by the work: so many joules to the ton
        helper.setBlock(new BlockPos(14, 2, 9), YardModule.CRANE.get());
        CraneBlockEntity crane = helper.getBlockEntity(new BlockPos(14, 2, 9));
        int seconds = 0;
        while (all(Items.RAW_IRON, cart) < iron && seconds++ < 400) {
            crane.resistance();
            crane.settled(com.trtr.network.PowerSettlement.Result.turning(1));
        }
        double joules = HaulageRules.liftJoules(iron * Weights.kgEach(new ItemStack(Items.RAW_IRON)));
        helper.assertTrue(all(Items.RAW_IRON, cart) == iron && all(Items.RAW_IRON, stands) == 0, "The crane has put it all on the cart in " + seconds + " s: " + all(Items.RAW_IRON, cart));
        helper.assertTrue(seconds * CraneBlockEntity.WATTS >= joules && seconds * CraneBlockEntity.WATTS < 3 * joules, "for the work of lifting it: " + seconds + " s for " + joules + " J");

        // ---- no room: the board of the unloading side goes red, and says so
        for (BarrelBlockEntity stand : stands) for (int slot = 0; slot < 27; slot++) stand.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        loading.only(new ItemStack(Items.RAW_COPPER));
        loading.look();
        helper.assertTrue(look(loading) == State.NO_GOODS, "That board is for copper only: " + loading.state());
        helper.setBlock(out, Blocks.AIR); // now the cart belongs to the other board
        helper.assertTrue(look(unloading) == State.FULL && unloading.saveWithoutMetadata(level.registryAccess()).contains("moved"), "The cart cannot be unloaded, the stands are full: " + unloading.state() + unloading.lines());
        cart.discard();
        second.discard();
        finish(helper, settlement);
    }
}
