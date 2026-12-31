package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Uranium;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.geology.GeoOres;
import com.trtr.process.Ores;
import com.trtr.process.PileRules;
import com.trtr.process.RadiationRules;
import com.trtr.process.geo.OreType;
import com.trtr.radiation.RadiationModule;
import com.trtr.reactor.Fuel;
import com.trtr.reactor.FuelChannelBlock;
import com.trtr.reactor.FuelRackBlockEntity;
import com.trtr.reactor.PileConsoleBlockEntity;
import com.trtr.reactor.ReactorModule;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** The nuclear hall: ore to yellowcake, radium and the instruments, a graphite pile that turns two generators, its pond, heavy water. */
final class NuclearRigs {
    static void register() {
        add(Hall.NUCLEAR, "yellowcake", 11, 5, rig -> {
            // Leach, precipitate and settle, fire: each step is already charged. The hopper under the tank lifts the yellowcake out.
            Mixture ore = GeoOres.composition(OreType.PITCHBLENDE, Ores.Grade.RICH);
            rig.vessel(1, 0, 1, "stoneware_vat", Solution.of(2200, FluidSubstances.SULFURIC_ACID, 10));
            ((VesselBlockEntity) rig.be(1, 0, 1)).addSolids(ore.plus(ElectricSubstances.PYROLUSITE, 2.5));
            rig.set(4, 0, 1, "minecraft:chest");
            rig.set(4, 1, 1, "minecraft:hopper[facing=down]");
            rig.vessel(4, 2, 1, "settling_tank", Solution.of(3000, FluidSubstances.AMMONIA, 30));
            ((VesselBlockEntity) rig.be(4, 2, 1)).fill(Solution.of(900, Uranium.URANYL_SULFATE, 8));
            rig.set(7, 0, 1, "kiln");
            rig.use(7, 0, 1, rig.stack("yellowcake", 16), Direction.NORTH);
            rig.use(4, 7, 0, 1, "minecraft:charcoal", Direction.NORTH);
            rig.use(7, 0, 1, rig.stack("minecraft:torch"), Direction.NORTH);
            rig.set(9, 0, 1, "pitchblende_ore[grade=rich]");
            rig.set(9, 1, 1, "carnotite_ore[grade=rich]");
            rig.supplies.add(GeoOres.chunk(OreType.PITCHBLENDE, Ores.Grade.MEDIUM).copyWithCount(16));
            rig.supply("yellowcake", 8);
        });
        add(Hall.NUCLEAR, "radium_and_counters", 12, 5, rig -> {
            // The same chest of radium seen by one monitor through air and by another through lead; a gauge reads a barrel through its side.
            rig.set(1, 0, 1, "minecraft:chest");
            if (rig.stage.level.getBlockEntity(rig.p(1, 0, 1)) instanceof Container chest) chest.setItem(13, rig.stack("radium_tube", 16));
            rig.set(3, 0, 1, "electroscope");
            monitor(rig, 1, 0, 3);
            rig.set(2, 0, 2, "lead_bricks");
            rig.set(3, 0, 2, "lead_bricks");
            rig.set(2, 1, 2, "lead_bricks");
            rig.set(2, 0, 3, "lead_bricks");
            monitor(rig, 3, 0, 3);
            rig.set(4, 0, 3, "minecraft:redstone_lamp");
            for (int turn = 0; turn < 4; turn++) rig.sneakUse(1, 0, 3, ItemStack.EMPTY, Direction.NORTH); // down to ten microsieverts an hour
            for (int turn = 0; turn < 4; turn++) rig.sneakUse(3, 0, 3, ItemStack.EMPTY, Direction.NORTH);
            rig.tub(6, 0, 1);
            rig.set(7, 0, 1, "gamma_gauge[facing=west]");
            rig.set(8, 0, 1, "minecraft:redstone_lamp");
            // a dark box with glowing plates, open to the street
            rig.shell(9, 0, 2, 11, 2, 4, rig.s("minecraft:polished_deepslate"), true);
            rig.set(10, 0, 2, "minecraft:air");
            rig.set(10, 1, 2, "minecraft:air");
            rig.set(10, 1, 3, "luminous_plate[face=wall,facing=north]");
            for (String item : new String[] {"geiger_counter", "scintillation_screen", "film_badge"}) rig.supply(item, 1);
            rig.supply("photographic_plate", 8);
            rig.supply("radium_tube", 2);
            rig.supply("dry_cell", 4);
        });
        hazard(Hall.NUCLEAR, "graphite_pile", 18, 17, NuclearRigs::pile);
        add(Hall.NUCLEAR, "heavy_water", 11, 6, rig -> {
            rig.turbine(2, 1, 4);
            rig.set(2, 0, 2, "iron_shaft[axis=z]");
            rig.set(2, 0, 3, "dynamo");
            for (int x = 3; x <= 5; x++) rig.wire(x, 0, 3, "busbar");
            rig.set(6, 0, 3, "heavy_water_cell[facing=north]");
            rig.use(4, 6, 0, 3, "minecraft:water_bucket", Direction.UP);
            rig.set(7, 0, 3, "gas_holder");
            rig.set(8, 0, 3, "heavy_water_tank");
            rig.supply("heavy_water_flask", 4);
            rig.supply("minecraft:water_bucket", 1);
        });
    }

    private static void monitor(Rig rig, int x, int y, int z) {
        rig.set(x, y, z, "radiation_monitor");
        rig.use(x, y, z, rig.stack("dry_cell"));
    }

    /** Seven metres of graphite on a side. The channels run east and west, so the street sees the solid side of the pile. */
    private static void pile(Rig rig) {
        for (int x = 7; x <= 13; x++) for (int y = 0; y <= 6; y++) for (int z = 4; z <= 10; z++) {
            boolean channel = y % 2 == 1 && z % 2 == 1, rod = x % 2 == 0 && (z == 6 || z == 8);
            rig.set(x, y, z, channel ? "fuel_channel[axis=x]" : rod ? "rod_channel" : "nuclear_graphite");
        }
        for (int x = 8; x <= 12; x += 2) {
            rig.set(x, 7, 6, "rod_drive");
            rig.set(x, 7, 8, "rod_drive");
            rig.set(x, 7, 7, "minecraft:redstone_block"); // leave to lift the rods: take one away and two of them fall
        }
        // the pond under the discharge face, glazed; one rack to each row of channels, already holding fuel of three ages
        rig.fill(14, 0, 4, 15, 3, 10, "minecraft:glass");
        for (int z = 5; z <= 9; z++) for (int y = 3; y >= 0; y--) {
            if (y == 0 && z % 2 == 1) rig.set(14, 0, z, "fuel_rack[waterlogged=true]");
            else rig.loose(14, y, z, rig.s("minecraft:water"));
        }
        long now = rig.stage.level.getGameTime();
        for (int z = 5; z <= 9; z += 2) {
            FuelRackBlockEntity rack = rig.be(14, 0, z);
            for (int i = 0; i < 12; i++) rack.add(new Fuel(true, PileRules.SLUG_LIFE, now - (long) ((z - 5) * 30 * RadiationRules.TICKS_PER_DAY), false).on(rig.stack("metal_fuel_slug")));
        }
        rig.set(16, 0, 9, "fuel_cask");
        rig.fill(5, 0, 4, 5, 6, 10, "lead_bricks"); // in front of the charging mouths
        // station service: a water turbine and its alternator feed the fans, the drives and the console
        rig.turbine(1, 13, 4);
        rig.set(1, 0, 12, "iron_shaft[axis=z]");
        rig.set(1, 0, 11, "alternator");
        for (int x = 2; x <= 10; x++) rig.wire(x, 0, 11, "busbar");
        for (int y = 1; y <= 8; y++) rig.wire(6, y, 11, "overhead_wire");
        for (int z = 6; z <= 10; z++) rig.wire(6, 8, z, "overhead_wire");
        for (int x = 7; x <= 12; x++) {
            rig.wire(x, 8, 6, "overhead_wire");
            rig.wire(x, 8, 8, "overhead_wire");
        }
        for (int z = 2; z <= 10; z++) rig.wire(6, 0, z, "overhead_wire");
        rig.wire(7, 0, 2, "overhead_wire");
        rig.set(8, 0, 2, "pile_console[facing=north]");
        // two fans, two boilers, two turbines, each with its own generator and lamp
        rig.wire(12, 0, 11, "busbar");
        for (int x = 11; x <= 13; x += 2) {
            rig.set(x, 0, 11, "pile_circulator[facing=north]");
            rig.set(x, 0, 12, "steel_boiler");
            for (String part : new String[] {"safety_valve", "pressure_gauge", "water_gauge", "boiler_feed_pump"}) rig.use(x, 0, 12, rig.stack(part));
            rig.use(4, x, 0, 12, "minecraft:water_bucket", Direction.UP);
            rig.tub(x == 11 ? 10 : 14, 0, 12);
            rig.set(x, 0, 13, "steam_turbine[facing=south]");
            rig.use(x, 0, 13, rig.stack("centrifugal_governor"), Direction.SOUTH); // a lamp is a light load: without it the turbine races and trips
        }
        rig.set(11, 0, 14, "alternator[facing=south]");
        rig.wire(11, 0, 15, "overhead_wire");
        rig.set(11, 1, 15, "arc_lamp");
        rig.set(13, 0, 14, "dynamo[facing=south]");
        rig.wire(13, 0, 15, "busbar");
        // clear of the lamp's wire: one line carries alternating current, the other direct
        rig.set(14, 0, 15, "heavy_water_cell[facing=south]");
        rig.set(13, 0, 16, "heavy_water_cell[facing=south]");
        rig.use(4, 14, 0, 15, "minecraft:water_bucket", Direction.UP);
        rig.use(4, 13, 0, 16, "minecraft:water_bucket", Direction.UP);
        for (int y = 1; y <= 5; y += 2) for (int z = 5; z <= 9; z += 2) for (int i = 0; i < 7 * PileRules.SLUGS_PER_CHANNEL; i++) {
            FuelChannelBlock.push(rig.stage.level, rig.p(7, y, z), Direction.EAST, Fuel.INSPECTED.on(rig.stack("metal_fuel_slug")));
        }
        rig.use(8, 0, 2, rig.stack("neutron_source"), Direction.NORTH);
        PileConsoleBlockEntity console = rig.be(8, 0, 2);
        console.survey();
        rig.check(console.lattice().cold() > 1.02, "the pile would not go critical: " + console.lattice());
        console.change(6);
        rig.supplies.add(Fuel.INSPECTED.on(new ItemStack(ReactorModule.METAL_SLUG.get(), 16)));
        rig.supply("sulfur_capsule", 2);
        rig.supply("geiger_counter", 1);
        rig.supplies.add(new ItemStack(RadiationModule.FILM_BADGE.get()));
    }

    private NuclearRigs() {}
}
