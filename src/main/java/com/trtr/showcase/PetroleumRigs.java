package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static com.trtr.showcase.Rigs.hazard;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.petroleum.ColumnBlockEntity;
import com.trtr.petroleum.OilWellBlockEntity;
import com.trtr.petroleum.PetroleumEntities;
import com.trtr.process.PetroleumRules;

/** The petroleum hall (docs/039): a well on its field, the column, cracking and sweetening, and the first uses. */
final class PetroleumRigs {

    static void register() {
        // A derrick over a buried pay zone: the wheel sinks it during the soak, the strike turns it into a flowing
        // well, the separator parts the stream, oil gathers in the tank, gas in the holder.
        add(Hall.PETROLEUM, "oil_well", 14, 8, rig -> {
            rig.wheel(2, 1, 4);
            rig.set(2, 0, 2, "wooden_shaft[axis=z]");
            rig.set(2, 0, 3, "gearbox[axis=z,ratio=5]");
            rig.set(3, 0, 3, "iron_shaft[axis=x]");
            rig.set(4, 0, 3, "gearbox");
            rig.bearing(4, 0, 3);
            rig.set(5, 0, 3, "oil_derrick[facing=north]");
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    rig.show(5 + dx, -3, 3 + dz, "oil_sandstone");
                    rig.show(5 + dx, -2, 3 + dz, "oil_sandstone");
                }
            }
            OilWellBlockEntity well = rig.be(5, 0, 3);
            well.charge(1, PetroleumRules.BLOCKS_PER_BIT, 1000,
                    Mixture.of(Heat.AMBIENT_K, TRTRSubstances.KAOLINITE, 2));
            // the wellhead line to the separator; brine drops into the vat sunk under it
            rig.set(6, 0, 3, "cast_iron_pipe");
            rig.set(7, 0, 3, "oil_separator[facing=north]");
            rig.vessel(7, -1, 3, "stoneware_vat", null);
            rig.set(8, 0, 3, "cast_iron_pipe");
            rig.vessel(9, -1, 3, "iron_tank", null);
            rig.set(9, 0, 3, "cast_iron_pipe");
            // the casing-head gas line up through the derrick, and the separator's own gas off its top,
            // into one holder
            rig.set(5, 1, 3, "gas_pipe");
            rig.set(5, 2, 3, "gas_pipe");
            rig.set(6, 2, 3, "gas_pipe");
            rig.set(7, 1, 3, "gas_pipe");
            rig.set(7, 2, 3, "gas_pipe");
            rig.set(8, 2, 3, "gas_holder");
            rig.set(8, 0, 4, "minecraft:chest");
            rig.supply("drill_pipe", 4);
            rig.supply("drill_bit", 1);
            rig.supply("pump_jack", 1);
            rig.supply("minecraft:clay_ball", 8);
            rig.supply("minecraft:water_bucket", 1);
        });

        // The column: a campfire under the reboiler, eight trays, three cuts piped to their own vats; the overhead
        // gas caught in a holder. Charged with one field's crude, brine and gas already taken out.
        add(Hall.PETROLEUM, "refinery", 12, 8, rig -> {
            rig.campfire(3, 0, 3);
            rig.set(3, 1, 3, "column_reboiler[facing=north]");
            for (int y = 2; y <= 9; y++) rig.set(3, y, 3, "column_tray[facing=north]");
            ColumnBlockEntity reboiler = rig.be(3, 1, 3);
            PetroleumRules.Field field = new PetroleumRules.Field(PetroleumRules.Character.PARAFFINIC, 0.105, 0, 0.004, 0);
            reboiler.fill(Oils.of(field.crude(30, Heat.AMBIENT_K)));
            // over a campfire (900 K) the cuts land so: wax on the fourth tray, lube on the fifth, gas oil
            // on the sixth, kerosene (and its sulfur) on the seventh, petrol on the eighth. Each run steps one
            // block clear of the column before it drops, or every tray would feed every vat through the pipework.
            rig.set(4, 7, 3, "cast_iron_pipe");
            rig.set(5, 7, 3, "cast_iron_pipe");
            for (int y = 1; y <= 6; y++) rig.set(5, y, 3, "cast_iron_pipe");
            rig.vessel(5, 0, 3, "stoneware_vat", null);
            rig.set(2, 8, 3, "cast_iron_pipe");
            rig.set(1, 8, 3, "cast_iron_pipe");
            for (int y = 1; y <= 7; y++) rig.set(1, y, 3, "cast_iron_pipe");
            rig.vessel(1, 0, 3, "stoneware_vat", null);
            rig.set(3, 9, 4, "cast_iron_pipe");
            rig.set(3, 9, 5, "cast_iron_pipe");
            for (int y = 1; y <= 8; y++) rig.set(3, y, 5, "cast_iron_pipe");
            rig.vessel(3, 0, 5, "stoneware_vat", null);
            // the residue line out of the reboiler's foot
            rig.set(3, 1, 2, "cast_iron_pipe");
            rig.vessel(3, 0, 2, "iron_tank", null);
            // overhead gas
            rig.set(3, 10, 3, "gas_pipe");
            rig.set(4, 10, 3, "gas_pipe");
            rig.set(4, 9, 3, "gas_holder");
            rig.supply("minecraft:campfire", 1);
        });

        // Cracking and sweetening: the still over its fire with burnt clay in it, the hydrotreater with hydrogen
        // aboard, the sour gas caught in a holder for the acid works.
        add(Hall.PETROLEUM, "cracking", 12, 7, rig -> {
            rig.campfire(2, 0, 3);
            rig.set(2, 1, 3, "cracking_still[facing=north]");
            PetroleumEntities.CrackingStillBlockEntity still = rig.be(2, 1, 3);
            still.fill(Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.HEXADECANE, 4)));
            rig.use(2, 1, 3, rig.stack("grog"), net.minecraft.core.Direction.NORTH);
            rig.set(2, 2, 3, "gas_pipe");
            rig.set(3, 2, 3, "gas_pipe");
            rig.set(3, 2, 4, "gas_holder");
            rig.campfire(6, 0, 3);
            rig.set(6, 1, 3, "hydrotreater[facing=north]");
            PetroleumEntities.HydrotreaterBlockEntity treater = rig.be(6, 1, 3);
            treater.fill(Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.DODECANE, 8)
                    .plus(PetroleumSubstances.BENZOTHIOPHENE, 0.3)));
            treater.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 10));
            rig.set(6, 2, 3, "gas_pipe");
            rig.set(7, 2, 3, "gas_pipe");
            rig.set(7, 2, 4, "gas_holder");
            rig.set(7, 1, 3, "cast_iron_pipe");
            rig.vessel(7, 0, 3, "iron_tank", null);
            rig.supply("grog", 4);
        });

        // The first uses: a lamp and a heater with a pan on it, the burner on a boiler, oiled line shafting,
        // an asphalt footpath, candles.
        add(Hall.PETROLEUM, "oil_uses", 14, 7, rig -> {
            rig.set(1, 0, 3, "kerosene_lamp[facing=south]");
            PetroleumEntities.KeroseneBurnerBlockEntity lamp = rig.be(1, 0, 3);
            lamp.use(rig.player, net.minecraft.world.InteractionHand.MAIN_HAND, keroseneJar(rig));
            rig.use(1, 0, 3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL),
                    net.minecraft.core.Direction.UP);
            rig.set(3, 0, 3, "kerosene_heater[facing=south]");
            PetroleumEntities.KeroseneBurnerBlockEntity heater = rig.be(3, 0, 3);
            heater.use(rig.player, net.minecraft.world.InteractionHand.MAIN_HAND, keroseneJar(rig));
            rig.use(3, 0, 3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL),
                    net.minecraft.core.Direction.UP);
            rig.vessel(3, 1, 3, "evaporating_pan", com.trtr.chem.Solution.water(400));
            // fuel oil into a boiler, with a spring under it and a pump to feed it: an oil flame does not wait for water
            rig.spring(6, -1, 3);
            rig.set(6, 0, 3, "steel_boiler");
            for (int i = 0; i < 12; i++) rig.use(6, 0, 3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.WATER_BUCKET),
                    net.minecraft.core.Direction.UP);
            for (String part : new String[] {"safety_valve", "pressure_gauge", "water_gauge", "boiler_feed_pump"}) {
                rig.use(6, 0, 3, rig.stack(part), net.minecraft.core.Direction.UP);
            }
            for (int i = 0; i < 4; i++) rig.use(6, 0, 3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL),
                    net.minecraft.core.Direction.UP);
            rig.use(6, 0, 3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH),
                    net.minecraft.core.Direction.UP);
            rig.set(7, 0, 3, "oil_burner[facing=west]");
            PetroleumEntities.OilBurnerBlockEntity burner = rig.be(7, 0, 3);
            burner.fill(Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.HEXADECANE, 2)
                    .plus(PetroleumSubstances.ICOSANE, 0.5)));
            // an oiled gearbox beside a dry one, for the status line
            rig.set(9, 0, 3, "gearbox");
            rig.set(10, 0, 3, "gearbox");
            // the asphalt footpath along the front
            for (int x = 1; x <= 11; x++) rig.set(x, -1, 1, "asphalt_road");
            rig.set(11, 0, 3, "minecraft:candle[candles=3,lit=true]");
            rig.set(11, -1, 3, "minecraft:smooth_stone");
            rig.set(9, 0, 4, "minecraft:chest");
            rig.supply("oil_can", 1);
            rig.supply("paraffin_wax", 4);
            rig.supply("asphalt", 8);
            rig.supply("minecraft:flint_and_steel", 1);
        });

        // Hazard: a derrick standing over a gas cap with nothing but water in the pit, a lantern burning at its
        // foot. Drill in and the well blows out and takes fire; kill it with weighted mud after a charge snuffs it.
        hazard(Hall.PETROLEUM, "blowout", 9, 8, rig -> {
            rig.set(4, 0, 3, "oil_derrick[facing=north]");
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    rig.show(4 + dx, -3, 3 + dz, "gas_sandstone");
                    rig.show(4 + dx, -2, 3 + dz, "oil_sandstone");
                }
            }
            OilWellBlockEntity well = rig.be(4, 0, 3);
            well.charge(1, PetroleumRules.BLOCKS_PER_BIT, 1000, Mixture.empty(Heat.AMBIENT_K));
            rig.set(6, 0, 3, "minecraft:lantern");
            rig.set(2, 0, 3, "minecraft:chest");
            rig.supply("minecraft:clay_ball", 16);
            rig.supply("drill_pipe", 2);
        });
    }

    private static net.minecraft.world.item.ItemStack keroseneJar(Rig rig) {
        net.minecraft.world.item.ItemStack jar = rig.stack("glazed_jar");
        com.trtr.fluid.FluidItems.setContent(jar, Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.DODECANE,
                PetroleumRules.LAMP_TANK_MB / 1000 * 4.3))); // 250 mB 的十二烷约 4.3 mol
        return jar;
    }

    private PetroleumRigs() {}
}
