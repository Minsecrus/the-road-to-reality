package com.trtr;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.cold.ColdModule;
import com.trtr.cold.ColdRooms;
import com.trtr.cold.CompressionSetBlockEntity;
import com.trtr.cold.EvaporatorBlockEntity;
import com.trtr.cold.IcePlantBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.life.LifeGaps;
import com.trtr.life.LifeModule;
import com.trtr.life.Perishables;
import com.trtr.network.PowerSettlement;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 制冷链的两条端到端测试（docs/051）。数值由 RefrigerationRulesTest 盖住；这里只验流程走通：
 * 一条是回路 → 制冰机 → 漏斗 → 冰窖，外加把回路拆开的泄漏；另一条是回路 → 冷库 → 库里的肉少坏。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ColdGameTests {
    private static final PowerSettlement.Result FULL = PowerSettlement.Result.turning(1);

    private static void line(GameTestHelper helper, int... cells) {
        BlockState line = ColdModule.REFRIGERANT_LINE.get().defaultBlockState();
        for (int i = 0; i < cells.length; i += 3) {
            helper.setBlock(new BlockPos(cells[i], cells[i + 1], cells[i + 2]), line);
        }
        for (int i = 0; i < cells.length; i += 3) {
            BlockPos pos = helper.absolutePos(new BlockPos(cells[i], cells[i + 1], cells[i + 2]));
            helper.getLevel().setBlock(pos, Block.updateFromNeighbourShapes(helper.getLevel().getBlockState(pos),
                    helper.getLevel(), pos), Block.UPDATE_ALL);
        }
    }

    private static void facing(GameTestHelper helper, BlockPos at, net.neoforged.neoforge.registries.DeferredBlock<?> block) {
        helper.setBlock(at, block.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                        net.minecraft.core.Direction.EAST));
    }

    /**
     * 压缩机 → 冷凝器 → 膨胀阀 → 蒸发器 → 压缩机。回路沿 z = 1 从西向东排，回气走 y = 4 的那一层，
     * 蒸发器停在 (7, 2, 1)，它的南边 (7, 2, 2) 留给用冷的设备。
     */
    static CompressionSetBlockEntity plant(GameTestHelper helper, String setting) {
        // The condenser rejects into the water under it: 30 °C, the best the cycle gets. The water sits in a pit
        // so that it stays where it is put.
        BlockState panel = ColdModule.INSULATING_PANEL.get().defaultBlockState();
        for (BlockPos pos : new BlockPos[] {new BlockPos(3, 0, 1), new BlockPos(2, 1, 1), new BlockPos(4, 1, 1),
                new BlockPos(3, 1, 0), new BlockPos(3, 1, 2)}) {
            helper.setBlock(pos, panel);
        }
        helper.setBlock(new BlockPos(3, 1, 1), Blocks.WATER);
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(new BlockPos(3, 1, 1)), 400_000);
        facing(helper, new BlockPos(1, 2, 1), ColdModule.AMMONIA_COMPRESSOR);
        facing(helper, new BlockPos(3, 2, 1), ColdModule.REFRIGERANT_CONDENSER);
        helper.setBlock(new BlockPos(5, 2, 1), ColdModule.EXPANSION_VALVE.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,
                        net.minecraft.core.Direction.EAST)
                .setValue(com.trtr.cold.ExpansionValveBlock.SETTING, com.trtr.cold.ValveSetting.valueOf(setting)));
        facing(helper, new BlockPos(7, 2, 1), ColdModule.EVAPORATOR_COIL);
        line(helper, 2, 2, 1, 4, 2, 1, 6, 2, 1,
                8, 2, 1, 8, 3, 1, 8, 4, 1, 7, 4, 1, 6, 4, 1, 5, 4, 1, 4, 4, 1, 3, 4, 1, 2, 4, 1, 1, 4, 1,
                0, 4, 1, 0, 3, 1, 0, 2, 1);
        return helper.getBlockEntity(new BlockPos(1, 2, 1));
    }

    /** The chunk of the coil is saved, stands still for an hour and comes back; the machine had been off for idle ticks before. */
    private static void away(GameTestHelper helper, EvaporatorBlockEntity coil, int idle) {
        var registries = helper.getLevel().registryAccess();
        var tag = coil.saveWithoutMetadata(registries);
        tag.putLong("stepped", tag.getLong("stepped") - 72_000);
        tag.putLong("fed_at", tag.getLong("stepped") - idle);
        coil.loadWithComponents(tag, registries);
        coil.stepSecond();
    }

    /** 一秒：压缩机报需求、按满功率干活，再让盘管走自己的一步。 */
    static void second(CompressionSetBlockEntity set, EvaporatorBlockEntity... coils) {
        set.demandWatts();
        set.settled(FULL);
        for (EvaporatorBlockEntity coil : coils) coil.stepSecond();
    }

    @GameTest(template = "plant", timeoutTicks = 400)
    public static void theCycleFreezesIceAndTheCellarTakesIt(GameTestHelper helper) {
        CompressionSetBlockEntity set = plant(helper, "BRINE");
        helper.setBlock(new BlockPos(7, 2, 2), ColdModule.ICE_PLANT.get());
        IcePlantBlockEntity ice = helper.getBlockEntity(new BlockPos(7, 2, 2));
        helper.setBlock(new BlockPos(7, 1, 2), Blocks.HOPPER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.HopperBlock.FACING, net.minecraft.core.Direction.SOUTH));
        helper.setBlock(new BlockPos(7, 1, 3), LifeGaps.ICE_BOX.get());
        EvaporatorBlockEntity coil = helper.getBlockEntity(new BlockPos(7, 2, 1));

        set.demandWatts(); // the trace is read once a second by the network; make it look now
        helper.assertTrue(set.trace().ok(), "The loop is closed: " + set.trace().fault());
        // An open loop takes no charge; a closed one does.
        Mixture charge = Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, Refrigeration.CHARGE_MOL);
        helper.assertTrue(set.receiveGas(charge).totalMoles() < 1e-6, "The closed loop takes the whole charge");
        helper.assertTrue(set.refrigerant() == Refrigeration.Refrigerant.AMMONIA, "Charged with ammonia");

        ice.fill(Solution.water(Refrigeration.ICE_CAN_MB));
        helper.assertTrue(coil.serves() == EvaporatorBlockEntity.Serves.ICE_PLANT, "The coil serves the plant: " + coil.serves());
        helper.assertTrue(set.demandWatts() > 0, "A plant with water in it asks for power");
        for (int i = 0; i < 900 && ice.ice() == 0; i++) {
            second(set, coil);
            ice.stepSecond(); // the plant's own ticker does not run inside a single tick
        }
        helper.assertTrue(ice.ice() > 0, "A can freezes through: " + ice.status().getString());

        // The hopper under it carries the cans into the ice cellar.
        Container cellar = helper.getBlockEntity(new BlockPos(7, 1, 3));
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(cellar.countItem(Items.ICE) > 0, "The cellar is stocked with the plant's ice");
            // Breaking the charged loop blows the whole charge out where the machine stands.
            helper.setBlock(new BlockPos(4, 2, 1), Blocks.AIR);
            second(set);
            helper.assertTrue(set.charge() < 1e-6, "The broken loop lost its charge: " + set.charge());
            helper.assertTrue(Atmosphere.concentration(helper.getLevel(), helper.absolutePos(new BlockPos(1, 3, 1)),
                    TRTRSubstances.byId("ammonia")) > 0, "The ammonia is in the air");
            helper.succeed();
        });
    }

    @GameTest(template = "plant", timeoutTicks = 600)
    public static void aColdStoreHoldsItsRoomAndSlowsSpoiling(GameTestHelper helper) {
        CompressionSetBlockEntity set = plant(helper, "CHILL");
        EvaporatorBlockEntity coil = helper.getBlockEntity(new BlockPos(7, 2, 1));
        // A room round the coil: walls of insulating panel, a basket of today's beef inside it.
        BlockState panel = ColdModule.INSULATING_PANEL.get().defaultBlockState();
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(6, 1, 2), new BlockPos(9, 4, 5))) {
            boolean wall = pos.getX() == 6 || pos.getX() == 9 || pos.getZ() == 2 || pos.getZ() == 5
                    || pos.getY() == 1 || pos.getY() == 4;
            if (wall) helper.setBlock(pos, panel);
        }
        // The coil stands in the wall: its only open face is the one looking into the room.
        helper.setBlock(new BlockPos(7, 2, 2), Blocks.AIR);
        helper.setBlock(new BlockPos(7, 1, 1), panel);
        helper.setBlock(new BlockPos(7, 3, 1), panel);
        helper.setBlock(new BlockPos(7, 2, 0), panel);
        helper.setBlock(new BlockPos(8, 2, 3), LifeGaps.ICE_BOX.get());
        Container basket = helper.getBlockEntity(new BlockPos(8, 2, 3));
        long today = Perishables.today(helper.getLevel());
        ItemStack beef = new ItemStack(Items.BEEF, 4);
        beef.set(LifeModule.MADE_DAY.get(), today - 2);
        basket.setItem(0, beef);

        set.receiveGas(Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, Refrigeration.CHARGE_MOL));
        helper.assertTrue(coil.serves() == EvaporatorBlockEntity.Serves.ROOM, "The coil makes a cold store: " + coil.serves());
        for (int i = 0; i < 300; i++) second(set, coil);
        BlockPos inside = helper.absolutePos(new BlockPos(7, 2, 3));
        helper.assertTrue(coil.roomK() < 280, "The store is pulled down: " + coil.roomK() + " K");
        helper.assertTrue(ColdRooms.coldStore(helper.getLevel(), inside), "The room counts as a cold store");
        helper.assertTrue(Refrigeration.spoilageFactor(coil.roomK()) > 4, "Keeping is several times longer");
        // Two days in the cold, whether anybody was there or not, age the beef by a fraction of them.
        var shelf = helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(8, 2, 3)));
        com.trtr.life.Larder.visit(helper.getLevel(), shelf);
        com.trtr.life.Larder.backdate(shelf, 2 * 24000);
        com.trtr.life.Larder.visit(helper.getLevel(), shelf);
        helper.assertTrue(Perishables.madeDay(basket.getItem(0)) == today - 1,
                "The cold gave the beef a day back: " + Perishables.madeDay(basket.getItem(0)) + " of " + (today - 2));
        // The world stops for an hour and the store is still as cold as the running machine left it; switched off first, it has warmed.
        double left = coil.roomK();
        away(helper, coil, 0);
        helper.assertTrue(Math.abs(coil.roomK() - left) < 0.5, "Still cold on the way back: " + coil.roomK() + " of " + left);
        away(helper, coil, 200);
        helper.assertTrue(coil.roomK() > left + 2 && coil.roomK() < Heat.AMBIENT_K, "An idle store warms while nobody looks: " + coil.roomK() + " from " + left);

        // The same machine, laid against a vessel, is a brine jacket: a hot liquor is pulled below the ambient.
        helper.setBlock(new BlockPos(7, 2, 0), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.CRYSTALLISING_POND));
        VesselBlockEntity pond = helper.getBlockEntity(new BlockPos(7, 2, 0));
        pond.setSolution(Solution.of(1000, Mixture.of(360, FluidSubstances.ALUM, 6), 360));
        helper.assertTrue(coil.serves() == EvaporatorBlockEntity.Serves.JACKET, "A vessel beside it wins the duty: " + coil.serves());
        for (int i = 0; i < 200; i++) {
            second(set, coil);
            pond.stepSecond();
        }
        helper.assertTrue(pond.solution().temperatureK() < Heat.AMBIENT_K,
                "The jacket takes the liquor below the ambient: " + pond.solution().temperatureK());
        helper.assertTrue(pond.sediment().amountOf(FluidSubstances.ALUM) > 0, "and the crop comes down");
        helper.succeed();
    }
}
