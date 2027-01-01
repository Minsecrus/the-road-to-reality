package com.trtr;

import static com.trtr.SettlerGameTests.CHEST;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;

import java.util.List;

import com.trtr.fit.Parts;
import com.trtr.haulage.Brakes;
import com.trtr.haulage.HaulageModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.power.ClutchBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.process.Fits;
import com.trtr.process.Size;
import com.trtr.settler.Mastery;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import com.trtr.upkeep.RepairBoardBlockEntity;
import com.trtr.upkeep.UpkeepModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 维修班：咯噔响的机器，仓里没备件就挂出来要；有了就扳开离合器、换瓦、再合上。换下来的旧瓦和新瓦一共还是那么多。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class UpkeepGameTests {
    @GameTest(template = "empty")
    public static void theFitterHearsItKnockAndChangesTheBearing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.STONE);
        FakePlayer owner = player(helper, "fitter-owner");
        Settlement settlement = settlement(helper, owner);
        ItemStack built = MatterGameTests.craft(level, 2, 2, List.of(Parts.sized(new ItemStack(IronworksModule.STEEL_SHAFT.get()), new Size(0, 32)), new ItemStack(IronworksModule.CUT_GEAR.get()),
                new ItemStack(IronworksModule.BORED_CYLINDER.get()), Parts.sized(new ItemStack(IronworksModule.MACHINED_FRAME.get()), new Size(0, 32))));
        BlockPos at = new BlockPos(5, 2, 6), clutchAt = at.east(), lever = clutchAt.south(), board = new BlockPos(3, 2, 7);
        helper.setBlock(at, IronworksModule.HIGH_PRESSURE_ENGINE.get());
        MechanicalBlockEntity engine = helper.getBlockEntity(at);
        engine.applyComponentsFromItemStack(built);
        helper.setBlock(clutchAt, PowerModule.CLUTCH.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        helper.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        engine.ensureJoined();
        ((MechanicalBlockEntity) helper.getBlockEntity(clutchAt)).ensureJoined();
        helper.assertTrue(engine.networkComponent() == ((MechanicalBlockEntity) helper.getBlockEntity(clutchAt)).networkComponent(), "Engine and clutch are on one shaft");
        helper.setBlock(board, UpkeepModule.BOARD.get());
        RepairBoardBlockEntity notice = helper.getBlockEntity(board);
        helper.assertTrue(notice.look().isEmpty(), "Well fitted: nothing to mend");

        engine.refit(new Fits.Bearing(new Fits.Running(0.7 * Fits.WORN_OUT, 0), engine.bearing().journal(), 1, 293));
        engine.spin(10, 0);
        helper.assertTrue(notice.look().size() == 1 && notice.lines().toString().contains("bearing.knocking"), "It knocks: " + notice.lines());
        helper.assertTrue(com.trtr.settler.Mastery.has(level, owner.getUUID(), "fitter") || assign(helper, owner, settler(helper, settlement), board) != null, "The owner has never mended one");
        Mastery.grant(level, owner.getUUID(), "fitter");
        SettlerEntity fitter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, fitter, board) == null && fitter.profession() == Professions.get("fitter"), "A fitter at the board");

        // ---- no spare: it is asked for, on the board and in the store's book, and the book is in the save
        helper.assertTrue(!fitter.workStep(), "Nothing to mend it with");
        helper.assertTrue(Store.held(level, helper.absolutePos(CHEST)).stream().anyMatch(held -> held.sample().is(IronworksModule.TURNED_BUSHING.get()) && held.why().toString().contains("store.wanted")),
                "The store is to get a bushing: " + Store.held(level, helper.absolutePos(CHEST)));
        Settlement back = SettlementData.load(SettlementData.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess()).byId(settlement.id());
        helper.assertTrue(back.stockroom().save(level.registryAccess()).getList("wants", 10).size() == 1, "after a restart as well");

        // ---- it comes: he fetches it, throws out the clutch, waits for the engine to run down, changes the shell, throws it in again
        stock(helper, new ItemStack(IronworksModule.TURNED_BUSHING.get(), 3), new ItemStack(com.trtr.forge.ToolKind.FILE.tool()));
        helper.assertTrue(fitter.workStep() && fitter.carried(stack -> stack.is(IronworksModule.TURNED_BUSHING.get())) == 1, "One is enough for one shaft");
        helper.assertTrue(fitter.workStep() && helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED), "He throws out the clutch: " + helper.getBlockState(clutchAt));
        helper.assertTrue(!fitter.workStep(), "and waits for it to run down");
        engine.spin(0, 0);
        helper.assertTrue(fitter.workStep() && !engine.bearingFeel().equals("knocking"), "A new shell: " + engine.bearingFeel());
        // One turned by eye goes on tight: he files it to the shaft, and only then throws the clutch in.
        int steps = 0;
        while (fitter.workStep() && steps++ < 40) {}
        helper.assertTrue(!engine.bearingStuck() && !helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED), "It turns freely, and the clutch is in again: " + engine.bearingFeel() + " " + notice.lines());
        int shells = stored(helper, stack -> Parts.feature(stack) == Parts.Feature.SEAT);
        helper.assertTrue(notice.look().isEmpty() && shells == 2 && Store.held(level, helper.absolutePos(CHEST)).isEmpty(), "Mended; two left in the store, and nothing more is asked for: " + shells);

        // ---- a cart with its brake blocks worn through
        helper.setBlock(new BlockPos(7, 2, 2), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST));
        MinecartChest cart = helper.spawn(EntityType.CHEST_MINECART, new Vec3(7.5, 2.0625, 2.5));
        ItemStack thin = new ItemStack(HaulageModule.BRAKE_GEAR.get());
        thin.setDamageValue(thin.getMaxDamage() - 1);
        Brakes.fit(cart, thin);
        stock(helper, new ItemStack(HaulageModule.BRAKE_GEAR.get()));
        while (fitter.workStep()) {}
        helper.assertTrue(Brakes.wear(cart) == 0 && stored(helper, HaulageModule.BRAKE_GEAR.get()) == 0, "New blocks on the cart: " + Brakes.wear(cart));
        cart.discard();
        finish(helper, settlement);
    }
}
