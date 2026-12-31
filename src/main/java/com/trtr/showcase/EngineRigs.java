package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.engine.EngineBlockEntity;
import com.trtr.engine.EngineModule;
import com.trtr.engine.MotorLocomotive;
import com.trtr.engine.MotorVehicle;
import com.trtr.engine.StarterBatteryItem;
import com.trtr.engine.Tractor;
import com.trtr.process.EngineRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** 内燃机的装置：煤气机带着自己的发生炉，汽油机和柴油机的发电机组，车场，关着门的机房。 */
final class EngineRigs {
    private static Solution litres(Substance oil, double litres) {
        return Oils.of(Mixture.of(Heat.AMBIENT_K, oil, litres * 1000 * oil.density() / oil.molarMass()));
    }

    static ItemStack jar(Rig rig, Substance oil) {
        ItemStack jar = rig.stack("glazed_jar");
        com.trtr.fluid.FluidItems.setContent(jar, litres(oil, com.trtr.fluid.FluidItems.capacity(jar) / 1000.0));
        return jar;
    }

    /** Oiled, watered, with a radiator, a governor, a starter and a charged battery. */
    private static EngineBlockEntity fitOut(Rig rig, int x, int y, int z) {
        for (int i = 0; i < 4; i++) rig.use(x, y, z, rig.stack("plant_oil"), UP);
        for (int i = 0; i < 8; i++) rig.use(x, y, z, new ItemStack(Items.WATER_BUCKET), UP);
        rig.use(x, y, z, rig.stack("radiator"), UP);
        rig.use(x, y, z, rig.stack("centrifugal_governor"), UP);
        rig.use(x, y, z, rig.stack("starter_motor"), UP);
        rig.use(x, y, z, StarterBatteryItem.charged(EngineRules.BATTERY_JOULES), UP);
        return rig.be(x, y, z);
    }

    private static void start(Rig rig, EngineBlockEntity engine) {
        rig.join();
        rig.check(engine.electricStart(), "the engine did not start: " + engine.status().getString());
    }

    private static <T extends MotorVehicle> T park(Rig rig, EntityType<T> type, double x, double z, float yaw) {
        BlockPos at = rig.p(0, 0, 0);
        for (MotorVehicle old : rig.stage.level.getEntitiesOfClass(MotorVehicle.class, new AABB(at).move(x, 0, z).inflate(8), old -> old.getType() == type)) old.discard();
        T vehicle = type.create(rig.stage.level);
        vehicle.moveTo(at.getX() + x, at.getY() + 0.01, at.getZ() + z, yaw, 0);
        vehicle.motor().addWater(2000);
        vehicle.motor().addOil(1000);
        vehicle.motor().setStarter(true);
        vehicle.motor().setCharge(EngineRules.BATTERY_JOULES);
        rig.stage.level.addFreshEntity(vehicle);
        return vehicle;
    }

    static void register() {
        add(Hall.PETROLEUM, "suction_gas", 12, 6, rig -> {
            // The engine blows its own producer: gas from the top of the fire to the engine, the camshaft beside it to the bellows.
            rig.set(2, 0, 4, "gas_producer[facing=west]");
            rig.use(4, 2, 0, 4, "minecraft:charcoal", UP);
            rig.use(2, 0, 4, new ItemStack(Items.FLINT_AND_STEEL), UP);
            rig.set(1, 1, 4, "minecraft:chest");
            if (rig.stage.level.getBlockEntity(rig.p(1, 1, 4)) instanceof net.minecraft.world.Container chest) {
                for (int slot = 0; slot < 27; slot++) chest.setItem(slot, new ItemStack(Items.CHARCOAL, 64));
            }
            rig.set(1, 0, 4, "minecraft:hopper[facing=east]");
            for (int[] at : new int[][] {{2, 1, 4}, {2, 1, 3}, {2, 1, 2}, {3, 1, 2}, {4, 1, 2}, {4, 0, 2}, {4, 0, 1}}) rig.set(at[0], at[1], at[2], "gas_pipe");
            for (int y = 1; y <= 6; y++) rig.set(4, y, 1, "chimney");
            rig.set(5, 0, 2, "gas_engine[facing=north]");
            for (int y = 1; y <= 4; y++) rig.set(5, y, 2, "chimney");
            rig.set(5, 0, 3, "gearbox");
            rig.set(4, 0, 3, "camshaft[axis=x]");
            rig.set(3, 0, 3, "camshaft[axis=x]");
            rig.set(3, 0, 4, "powered_bellows[facing=west]");
            rig.set(6, 0, 2, "flywheel[axis=x]");
            rig.set(7, 0, 2, "dynamo[facing=north]");
            for (int x = 8; x <= 9; x++) rig.wire(x, 0, 2, "overhead_wire");
            rig.set(10, 0, 2, "arc_lamp");
            EngineBlockEntity engine = fitOut(rig, 5, 0, 2);
            engine.motor().takeGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_MONOXIDE, 20));
            start(rig, engine);
            rig.chain(6, 5, "engine_piston", "bored_cylinder", "gas_engine");
            rig.supply("minecraft:charcoal", 64);
            rig.supply("engine_piston", 1);
            rig.supply("plant_oil", 4);
        });
        add(Hall.PETROLEUM, "generating_sets", 13, 8, rig -> {
            // In front petrol and direct current: magneto, a dynamo, lamps. Behind diesel and alternating current: a flywheel, an alternator, a motor on the saw.
            rig.set(2, 0, 2, "petrol_engine[facing=north]");
            rig.set(3, 0, 2, "dynamo[facing=north]");
            for (int x = 4; x <= 6; x++) rig.wire(x, 0, 2, "overhead_wire");
            rig.set(7, 0, 2, "arc_lamp");
            rig.set(5, 0, 1, "incandescent_lamp");
            tank(rig, 0, 2, Oils.OCTANE);
            rig.set(1, 0, 2, "ceramic_pipe");
            start(rig, fuelled(fitOut(rig, 2, 0, 2), Oils.OCTANE));

            rig.set(2, 0, 5, "diesel_engine[facing=north]");
            rig.set(3, 0, 5, "flywheel[axis=x]");
            rig.set(4, 0, 5, "alternator[facing=north]");
            for (int x = 5; x <= 7; x++) rig.wire(x, 0, 5, "overhead_wire");
            rig.set(8, 0, 5, "induction_motor[facing=north]");
            rig.set(9, 0, 5, "gearbox");
            rig.set(9, 1, 5, "gearbox");
            rig.set(6, 0, 4, "incandescent_lamp");
            rig.set(11, 0, 5, "minecraft:chest");
            rig.hopper(10, 0, 5, "east");
            rig.set(10, 1, 5, "millstone");
            ItemStack wheat = new ItemStack(Items.WHEAT, 64);
            rig.hopper(10, 2, 5, "down", wheat, wheat, wheat, wheat, wheat);
            tank(rig, 0, 5, Oils.HEXADECANE);
            rig.set(1, 0, 5, "ceramic_pipe");
            start(rig, fuelled(fitOut(rig, 2, 0, 5), Oils.HEXADECANE));
            rig.chain(1, 7, "magneto", "spark_plug", "carburettor", "injection_pump", "radiator", "starter_motor", "starter_battery", "starting_handle");
            rig.supply(jar(rig, Oils.OCTANE), jar(rig, Oils.HEXADECANE), jar(rig, Oils.DODECANE));
            rig.supply("glazed_jar", 2);
            rig.supply("centrifugal_governor", 1);
            rig.supply("engine_piston", 2);
        });
        add(Hall.PETROLEUM, "motor_pool", 13, 9, rig -> {
            // In front a diesel locomotive shuttles a cart between live activator rails; a lorry on a slab road beside its pump;
            // a tractor at the edge of a field with the plough down behind it.
            for (int x = 1; x <= 11; x++) rig.set(x, 0, 0, "minecraft:rail[shape=east_west]");
            for (int x : new int[] {0, 12}) {
                rig.set(x, 0, 1, "minecraft:redstone_block");
                rig.set(x, 0, 0, "minecraft:activator_rail[shape=east_west,powered=true]");
            }
            var level = rig.stage.level;
            for (var old : level.getEntitiesOfClass(AbstractMinecart.class, new AABB(rig.p(0, 0, 0)).inflate(1).expandTowards(12, 0, 0))) old.discard();
            MotorLocomotive engine = MotorLocomotive.onRail(level, rig.p(6, 0, 0), -90);
            engine.motor().addFuel(litres(Oils.HEXADECANE, 8).solutes());
            engine.motor().addWater(2000);
            engine.motor().addOil(1000);
            engine.motor().setStarter(true);
            engine.motor().setCharge(EngineRules.BATTERY_JOULES);
            level.addFreshEntity(engine);
            var cart = EntityType.CHEST_MINECART.create(level);
            BlockPos line = rig.p(0, 0, 0);
            cart.moveTo(line.getX() + 4.7, line.getY() + 0.0625, line.getZ() + 0.5);
            cart.setItem(0, new ItemStack(Items.IRON_ORE, 64));
            level.addFreshEntity(cart);
            engine.couple();
            engine.setRegulator(1);
            rig.fill(1, -1, 2, 11, -1, 3, "stone_slab_road");
            var lorry = park(rig, EngineModule.LORRY.get(), 4.5, 3, -90);
            lorry.motor().addFuel(litres(Oils.OCTANE, 6).solutes());
            lorry.fitTyres(rig.stack("sbr_tyre", 4)); // 丁苯胎：铺装路上的快胎（docs/046）
            for (int slot = 0; slot < 12; slot++) lorry.setItem(slot, new ItemStack(Items.IRON_ORE, 64));
            rig.vessel(9, 0, 1, "large_barrel", litres(Oils.OCTANE, 4));
            for (int x = 1; x <= 11; x++) {
                for (int z = 5; z <= 8; z++) rig.loose(x, -1, z, x <= 3 ? "minecraft:farmland[moisture=0]" : "minecraft:grass_block");
            }
            Tractor tractor = park(rig, EngineModule.TRACTOR.get(), 6, 6.5, -90);
            tractor.motor().addFuel(litres(Oils.HEXADECANE, 6).solutes());
            rig.player.setItemInHand(InteractionHand.MAIN_HAND, rig.stack("tractor_plough"));
            tractor.interact(rig.player, InteractionHand.MAIN_HAND);
            rig.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            tractor.lower(true);
            tractor.setItem(0, new ItemStack(Items.WHEAT_SEEDS, 64));
            rig.supply("tractor_reaper", 1);
            rig.supply("starting_handle", 1);
            rig.supply("leather_tyre", 8);
            rig.supply("motor_locomotive", 1);
            rig.supply(jar(rig, Oils.OCTANE), jar(rig, Oils.HEXADECANE));
            rig.supply("minecraft:wheat_seeds", 64);
        });
        hazard(Hall.PETROLEUM, "shut_garage", 7, 6, rig -> {
            // Glass on all sides and no flue. The engine stands: start it from the door and the air is foul within a minute.
            rig.shell(0, 0, 1, 6, 3, 5, rig.s("minecraft:glass"), true);
            rig.fill(1, 0, 2, 5, 0, 4, "minecraft:stone_bricks");
            rig.set(3, 1, 1, "minecraft:oak_door[facing=south,half=lower]");
            rig.set(3, 2, 1, "minecraft:oak_door[facing=south,half=upper]");
            rig.set(3, 1, 3, "petrol_engine[facing=north]");
            rig.set(4, 1, 3, "dynamo[facing=north]");
            rig.set(4, 1, 4, "arc_lamp");
            fuelled(fitOut(rig, 3, 1, 3), Oils.OCTANE);
            rig.supply("flue", 4);
        });
    }

    private static EngineBlockEntity fuelled(EngineBlockEntity engine, Substance oil) {
        engine.fill(litres(oil, 2));
        return engine;
    }

    /** A tank on posts, its pipe coming down beside the engine at (2, 0, z). */
    private static void tank(Rig rig, int x, int z, Substance oil) {
        rig.vessel(x, 2, z, "large_barrel", litres(oil, 7));
        rig.set(x, 1, z, "ceramic_pipe");
        rig.set(x, 0, z, "ceramic_pipe");
    }

    private EngineRigs() {}
}
