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
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.power.ClutchBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.process.Fits;
import com.trtr.process.Size;
import com.trtr.process.SteamRules;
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
    /** 检修牌上的字：都好、缺备件。 */
    private static final int SOUND = 0x7BC96F, WANTING = 0xE04030;

    @GameTest(template = "empty", batch = "upkeep")
    public static void theFitterHearsItKnockAndChangesTheBearing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.STONE);
        FakePlayer owner = player(helper, "fitter-owner");
        Settlement settlement = settlement(helper, owner);
        // ---- a boiler, its engine, a clutch with a lever, and a second engine without steam for it to turn
        BlockPos source = new BlockPos(2, 2, 6), flywheel = source.east(), clutchAt = flywheel.east(), at = clutchAt.east(), lever = clutchAt.south(), board = new BlockPos(3, 2, 7);
        helper.setBlock(source.west(), IronworksModule.STEEL_BOILER.get());
        BoilerBlockEntity boiler = helper.getBlockEntity(source.west());
        for (BlockPos pos : new BlockPos[] {source, at}) {
            helper.setBlock(pos, IronworksModule.HIGH_PRESSURE_ENGINE.get());
            ((MechanicalBlockEntity) helper.getBlockEntity(pos)).applyComponentsFromItemStack(MatterGameTests.craft(level, 2, 2, List.of(
                    Parts.sized(new ItemStack(IronworksModule.STEEL_SHAFT.get()), new Size(0, 32)), new ItemStack(IronworksModule.CUT_GEAR.get()),
                    new ItemStack(IronworksModule.BORED_CYLINDER.get()), Parts.sized(new ItemStack(IronworksModule.MACHINED_FRAME.get()), new Size(0, 32)))));
        }
        helper.setBlock(flywheel, PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        helper.setBlock(clutchAt, PowerModule.CLUTCH.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
        helper.setBlock(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        for (int x = source.getX(); x <= at.getX(); x++) ((MechanicalBlockEntity) helper.getBlockEntity(new BlockPos(x, 2, 6))).ensureJoined();
        SteamEngineBlockEntity driving = helper.getBlockEntity(source), engine = helper.getBlockEntity(at);
        driving.fitGovernor(); // or it would race when the clutch is out
        Runnable second = () -> {
            boiler.boiler().restore(3000, SteamRules.BoilerTier.STEEL.maxFireWatts() * 5, 1e8, 0, 0, false, true, true, 0);
            MechanicalNetwork.settle(level, helper.absolutePos(source));
            MechanicalNetwork.settle(level, helper.absolutePos(at));
        };
        for (int i = 0; i < 6; i++) second.run();
        helper.assertTrue(engine.speed() > 1 && driving.stopped().equals("running"), "The second turns with the first: " + engine.speed() + driving.stopped());
        helper.setBlock(board, UpkeepModule.BOARD.get());
        RepairBoardBlockEntity notice = helper.getBlockEntity(board);
        // The board hears sixteen blocks, and so the worn machines other tests have done with: this batch is its own, they can go.
        notice.look().stream().filter(fault -> !helper.getBounds().contains(fault.at().getCenter())).forEach(fault -> level.removeBlock(fault.at(), false));
        helper.assertTrue(notice.look().isEmpty(), "Well fitted: nothing to mend: " + notice.lines());

        // ---- nobody has oiled it for a month: the board says so, and what it says is what the machine itself answers
        CompoundTag forgotten = engine.saveWithoutMetadata(level.registryAccess()), dry = forgotten.getCompound("oiling");
        dry.putDouble("oil", 0);
        forgotten.put("oiling", dry);
        engine.loadWithComponents(forgotten, level.registryAccess());
        helper.assertTrue(notice.look().size() == 1 && notice.lines().toString().contains("bearing.dry") && notice.colour() != SOUND, "It is dry: " + notice.lines());
        helper.assertTrue(notice.faults().getFirst().kind().equals(com.trtr.upkeep.Upkeep.due(engine).kind()) && engine.status().getString().contains("dry"), "One and the same judgement: " + engine.status().getString());
        helper.assertTrue(assign(helper, owner, settler(helper, settlement), board) != null, "The owner has never mended one");
        Mastery.grant(level, owner.getUUID(), "fitter");
        SettlerEntity fitter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, fitter, board) == null && fitter.profession() == Professions.get("fitter"), "A fitter at the board");

        // ---- no oil in the store either: it is asked for; and in the meantime the bearing runs itself out
        helper.assertTrue(!fitter.workStep(), "Nothing to oil it with");
        helper.assertTrue(Store.held(level, helper.absolutePos(CHEST)).stream().anyMatch(held -> held.sample().is(com.trtr.life.LifeModule.TALLOW.get())), "The store is to get tallow: " + Store.held(level, helper.absolutePos(CHEST)));
        for (int i = 0; i < 50_000 && !engine.bearingFeel().equals("knocking"); i++) {
            engine.spin(com.trtr.process.Shafting.LINE, 0);
            engine.settled(com.trtr.network.PowerSettlement.Result.turning(1));
        }
        helper.assertTrue(engine.bearingFeel().equals("knocking") && engine.status().getString().contains("dry"), "Dry, and now it knocks as well: " + engine.status().getString());
        // ---- tallow comes: he oils it as it turns, and nobody has to stop for that
        stock(helper, new ItemStack(com.trtr.life.LifeModule.TALLOW.get()));
        for (int i = 0; i < 4 && engine.journal().oiling().dryness() > 0; i++) fitter.workStep();
        helper.assertTrue(engine.journal().oiling().dryness() == 0 && !helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED), "Oiled while it runs: " + engine.journal().oiling());
        helper.assertTrue(notice.look().size() == 1 && notice.lines().toString().contains("bearing.knocking"), "It knocks all the same: " + notice.lines());

        // ---- no spare: it is asked for, on the board and in the store's book, and the book is in the save
        while (fitter.workStep()) {}
        helper.assertTrue(notice.colour() == WANTING, "Red on the board: a spare is missing");
        helper.assertTrue(Store.held(level, helper.absolutePos(CHEST)).stream().anyMatch(held -> held.sample().is(IronworksModule.TURNED_BUSHING.get()) && held.why().toString().contains("store.wanted")),
                "The store is to get a bushing: " + Store.held(level, helper.absolutePos(CHEST)));
        Settlement back = SettlementData.load(SettlementData.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess()).byId(settlement.id());
        helper.assertTrue(back.stockroom().save(level.registryAccess()).getList("wants", 10).size() == 3, "after a restart as well: the shell, and a hammer and grease to fit it with");

        // ---- it comes: he fetches it, throws out the clutch, waits for the engine to run down, changes the shell, throws it in again
        // The hard cast frame has eaten the shaft it ran on: a standard bush would hang slack on it, and these are left full, to be filed.
        stock(helper, Parts.sized(new ItemStack(IronworksModule.TURNED_BUSHING.get()), new Size(200, 50)).copyWithCount(3), new ItemStack(com.trtr.forge.ToolKind.FILE.tool()), new ItemStack(TRTRItems.STONE_HAMMER.get()),
                new ItemStack(com.trtr.life.LifeModule.TALLOW.get(), 8));
        helper.assertTrue(fitter.workStep() && fitter.carried(stack -> stack.is(IronworksModule.TURNED_BUSHING.get())) == 1 && fitter.carried(com.trtr.power.Journal::isHammer) == 1,
                "One is enough for one shaft, and the hammer to open it with");
        helper.assertTrue(fitter.workStep() && helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED), "He throws out the clutch: " + helper.getBlockState(clutchAt));
        // The shaft is reckoned once a second: until then it still looks driven, and he must not take that for a clutch that does nothing.
        helper.assertTrue(!fitter.workStep() && helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED) && !notice.lines().toString().contains("fault_turning"), "He gives it a moment: " + notice.lines());
        second.run();
        helper.assertTrue(engine.speed() > 0 && !fitter.workStep() && driving.opening() == 1, "and waits for it to run down, leaving the other to turn: " + engine.speed());
        for (int i = 0; i < 2000 && engine.speed() > 0; i++) second.run();
        helper.assertTrue(engine.speed() == 0 && driving.speed() > 1, "One stands, the other turns: " + engine.speed() + " " + driving.speed() + driving.stopped());
        helper.assertTrue(fitter.workStep() && !engine.bearingFeel().equals("knocking") && !engine.apart(), "A new shell: " + engine.bearingFeel());
        // One turned by eye goes on tight: he files it to the shaft, and only then throws the clutch in.
        int steps = 0;
        while (fitter.workStep() && steps++ < 40) second.run();
        helper.assertTrue(engine.journal().oiling().dryness() == 0 && java.util.Arrays.stream(Direction.values()).allMatch(side -> engine.journal().off(side) < com.trtr.process.Oiling.OFF_SEEN_MM),
                "trued up and greased: " + engine.journal().oiling());
        helper.assertTrue(!engine.bearingStuck() && !helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED) && engine.speed() > 1,
                "It turns freely, and the clutch is in again: " + engine.bearingFeel() + " " + notice.lines());
        helper.assertTrue(notice.look().isEmpty() && notice.colour() == SOUND, "and the board is green: " + notice.lines());

        // ---- the one that drives: its steam is shut off, and turned on again
        driving.refit(new Fits.Bearing(new Fits.Running(0.7 * Fits.WORN_OUT, 0), driving.bearing().journal(), 1, 293));
        for (int i = 0; i < 4 && driving.opening() > 0; i++) fitter.workStep();
        helper.assertTrue(driving.opening() == 0, "He shuts the stop valve");
        CompoundTag saved = new CompoundTag();
        fitter.addAdditionalSaveData(saved);
        helper.assertTrue(saved.toString().contains("halted"), "and it is written down that he did: " + saved);
        for (int i = 0; i < 2000 && driving.speed() > 0; i++) second.run();
        helper.assertTrue(driving.speed() == 0, "Shut, even a governed engine stops: " + driving.speed());
        for (steps = 0; fitter.workStep() && steps < 60; steps++) second.run();
        helper.assertTrue(driving.opening() == 1 && driving.speed() > 1 && notice.look().isEmpty(), "Mended, and running again: " + driving.speed() + " " + notice.lines());
        // ---- a shaft nobody has greased for years: it squeals, and he oils it and what else he can reach, while it turns
        MechanicalBlockEntity wheel = helper.getBlockEntity(flywheel);
        for (int i = 0; i < 400_000 && wheel.journal().oiling().dryness() < 0.5; i++) wheel.settled(com.trtr.network.PowerSettlement.Result.turning(4));
        helper.assertTrue(notice.look().size() == 1 && notice.lines().toString().contains("bearing.dry"), "It squeals: " + notice.lines());
        for (int i = 0; i < 4 && wheel.journal().oiling().dryness() > 0; i++) fitter.workStep();
        helper.assertTrue(wheel.journal().oiling().dryness() == 0 && helper.getBlockState(clutchAt).getValue(ClutchBlock.POWERED) == false, "Greased where it turns");
        while (fitter.workStep()) {}
        int shells = stored(helper, stack -> Parts.feature(stack) == Parts.Feature.SEAT);
        helper.assertTrue(shells == 1 && Store.held(level, helper.absolutePos(CHEST)).isEmpty(), "One left in the store, and nothing more is asked for: " + shells);

        // ---- a cart with its brake blocks worn through
        helper.setBlock(new BlockPos(7, 2, 2), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST));
        MinecartChest cart = helper.spawn(EntityType.CHEST_MINECART, new Vec3(7.5, 2.0625, 2.5));
        ItemStack thin = new ItemStack(HaulageModule.BRAKE_GEAR.get());
        thin.setDamageValue(thin.getMaxDamage() - 1);
        Brakes.fit(cart, thin);
        stock(helper, new ItemStack(HaulageModule.BRAKE_GEAR.get()));
        while (fitter.workStep()) {}
        helper.assertTrue(Brakes.wear(cart) == 0 && stored(helper, stack -> stack.is(HaulageModule.BRAKE_GEAR.get()) && stack.getDamageValue() == 0) == 0 && stored(helper, HaulageModule.BRAKE_GEAR.get()) == 1,
                "New blocks on the cart, and the thin ones in the store, as when anybody changes them: " + Brakes.wear(cart));
        cart.discard();
        finish(helper, settlement);
    }
}
