package com.trtr.showcase;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

import com.trtr.fluid.VesselBlockEntity;
import com.trtr.mineworks.MineGearEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

/**
 * What the rigs without a status line have done by now (docs/035): how deep the drill is, whether the pumps have water at
 * their outlets, where the cart stands, whether the roof is up, how far the channels carry. Read for the headless report.
 */
final class ShowcaseChecks {
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    static String id(BlockState state) {
        return BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
    }

    static String value(BlockState state, String property) {
        for (Property<?> each : state.getProperties()) {
            if (each.getName().equals(property)) return String.valueOf(state.getValue(each));
        }
        return "-";
    }

    private static void check(List<String> lines, ServerLevel level, Hall hall, String rig, Function<BlockPos, String> reading) {
        BlockPos origin = Showcase.rigOrigin(level, hall, rig);
        String text;
        try {
            text = origin == null ? "not built" : reading.apply(origin);
        } catch (RuntimeException error) {
            text = "could not be read: " + error;
        }
        lines.add("CHECK " + hall.key() + "/" + rig + ": " + text);
    }

    static List<String> read(ServerLevel level) {
        List<String> lines = new ArrayList<>();
        check(lines, level, Hall.MINEWORKS, "wells", o -> {
            var drill = (MineGearEntities.WellBlockEntity) level.getBlockEntity(o.offset(3, 4, 3));
            var brine = (MineGearEntities.WellBlockEntity) level.getBlockEntity(o.offset(1, 0, 3));
            var frasch = (MineGearEntities.WellBlockEntity) level.getBlockEntity(o.offset(7, 0, 3));
            var vat = (VesselBlockEntity) level.getBlockEntity(o.offset(0, 0, 2));
            int sulfur = level.getBlockEntity(o.offset(8, 0, 3)) instanceof Container chest ? count(chest) : 0;
            return "drill " + drill.depth() + " deep, core " + drill.core() + "; brine well " + brine.depth() + " deep, struck=" + brine.struck()
                    + ", vat " + Math.round(vat.volumeMb()) + " mB with " + Showcase.amounts(vat.solution().solutes()) + "; Frasch well "
                    + frasch.depth() + " deep, struck=" + frasch.struck() + ", sulfur in the chest " + sulfur;
        });
        check(lines, level, Hall.MINEWORKS, "compressed_air", o -> "air in the receiver "
                + number(((MineGearEntities.AirReceiverBlockEntity) level.getBlockEntity(o.offset(4, 0, 3))).air()) + " mol");
        check(lines, level, Hall.MINEWORKS, "mine_pumps", o -> "screw pump: ditch " + water(level, o.offset(6, -1, 3)) + ", sump "
                + water(level, o.offset(4, -3, 3)) + "; piston pump: ditch " + water(level, o.offset(0, -1, 3)) + ", sump " + water(level, o.offset(2, -3, 3)));
        check(lines, level, Hall.FLUID, "water_works", o -> {
            java.util.function.ToDoubleFunction<BlockPos> flow = pos -> com.trtr.measure.Measures.truth(level, pos, com.trtr.measure.Quantity.FLOW, null);
            return "pump " + number(flow.applyAsDouble(o.offset(1, 3, 3))) + " L/s up, near tap " + number(flow.applyAsDouble(o.offset(2, 0, 5)) - flow.applyAsDouble(o.offset(5, 0, 5)))
                    + ", far tap " + number(flow.applyAsDouble(o.offset(7, 0, 5)));
        });
        check(lines, level, Hall.FLUID, "treatment_line", o -> {
            java.util.function.ToDoubleBiFunction<BlockPos, com.trtr.measure.Quantity> read = (pos, quantity) -> com.trtr.measure.Measures.truth(level, pos, quantity, null);
            var softener = (com.trtr.water.TreatmentBlockEntity) level.getBlockEntity(o.offset(6, 0, 2));
            return number(read.applyAsDouble(o.offset(7, 0, 2), com.trtr.measure.Quantity.FLOW)) + " L/s through, zeolite has taken " + number(softener.exchanged()) + " mol, phenol left "
                    + Showcase.amounts(((VesselBlockEntity) level.getBlockEntity(o.offset(5, 0, 5))).solution().solutes());
        });
        check(lines, level, Hall.FLUID, "pumped_storage", o -> {
            var set = (com.trtr.electric.TurbineBlockEntity) level.getBlockEntity(o.offset(1, 0, 6));
            return "upper tank " + number(com.trtr.water.Waters.stored(level, o.offset(2, 6, 6)) / 1000) + " blocks of 18, spent " + number(set.spent()) + " J, given back " + number(set.returned())
                    + " J, turning at " + number(set.speed() * 30 / Math.PI) + " r/min";
        });
        check(lines, level, Hall.SETTLER, "canal_lock", o -> {
            double[] upper = com.trtr.water.Waters.gauge(level, o.offset(12, -1, 1)), chamber = com.trtr.water.Waters.gauge(level, o.offset(7, -1, 1)), lower = com.trtr.water.Waters.gauge(level, o.offset(2, -1, 1));
            return "water stands at " + number(upper[0] - o.getY()) + " above, " + number(chamber[0] - o.getY()) + " in the chamber, " + number(lower[0] - o.getY()) + " below; barges "
                    + level.getEntitiesOfClass(com.trtr.barge.BargeEntity.class, AABB.encapsulatingFullBlocks(o, o.offset(16, 3, 3)).inflate(1)).size();
        });
        check(lines, level, Hall.MINEWORKS, "incline", o -> {
            List<String> carts = new ArrayList<>();
            for (AbstractMinecart cart : level.getEntitiesOfClass(AbstractMinecart.class, AABB.encapsulatingFullBlocks(o, o.offset(12, 8, 4)).inflate(1))) {
                carts.add("cart " + number(cart.getX() - o.getX()) + " along, " + number(cart.getY() - o.getY()) + " up");
            }
            return carts + " (started 1.5 along, 0.1 up; the top is 8 along, 6 up)";
        });
        check(lines, level, Hall.MINEWORKS, "haulage", o -> {
            var yard = AABB.encapsulatingFullBlocks(o, o.offset(13, 3, 6)).inflate(1);
            StringBuilder seen = new StringBuilder();
            for (var engine : level.getEntitiesOfClass(com.trtr.haulage.SteamLocomotive.class, yard)) {
                seen.append("locomotive ").append(number(engine.getX() - o.getX())).append(" along at ").append(number(engine.speed()))
                        .append(" m/s, ").append(engine.trainLength()).append(" carts, ").append(engine.status().getString());
            }
            for (var cart : level.getEntitiesOfClass(com.trtr.haulage.OxCart.class, yard)) seen.append("; ox cart hitched=").append(cart.animal() != null);
            return seen.toString();
        });
        check(lines, level, Hall.PETROLEUM, "motor_pool", o -> {
            StringBuilder seen = new StringBuilder();
            for (var vehicle : level.getEntitiesOfClass(com.trtr.engine.MotorVehicle.class, AABB.encapsulatingFullBlocks(o, o.offset(13, 3, 9)).inflate(1))) {
                seen.append(vehicle.getName().getString()).append(": ").append(vehicle.status().getString()).append("; ");
            }
            for (var engine : level.getEntitiesOfClass(com.trtr.engine.MotorLocomotive.class, AABB.encapsulatingFullBlocks(o, o.offset(13, 3, 9)).inflate(1))) {
                seen.append("locomotive ").append(number(engine.getX() - o.getX())).append(" along at ").append(number(engine.speed())).append(" m/s, ")
                        .append(engine.trainLength()).append(" carts, ").append(engine.status().getString());
            }
            return seen.toString();
        });
        check(lines, level, Hall.ROCKBREAK, "steel_supports", o -> {
            int roof = 0;
            for (BlockPos pos : BlockPos.betweenClosed(o.offset(0, 3, 0), o.offset(8, 3, 4))) {
                if (id(level.getBlockState(pos)).equals("soft_rock")) roof++;
            }
            return roof + " of 45 roof blocks up, roof collapse rule="
                    + level.getGameRules().getBoolean(com.trtr.rockbreak.RockBreakModule.roofCollapseRule());
        });
        check(lines, level, Hall.ROCKBREAK, "timbering", o -> {
            int roof = 0, unheld = 0;
            for (BlockPos pos : BlockPos.betweenClosed(o.offset(0, 3, 1), o.offset(10, 3, 3))) {
                if (id(level.getBlockState(pos)).equals("soft_rock")) roof++;
                if (com.trtr.rockbreak.RoofCollapse.isUnstable(level, pos)) unheld++;
            }
            return roof + " of 33 roof blocks up, " + unheld + " of them hang too far";
        });
        check(lines, level, Hall.LIFE, "paddy_and_channels", o -> {
            StringBuilder earth = new StringBuilder(), lined = new StringBuilder(), field = new StringBuilder();
            for (int x = 1; x <= 9; x++) earth.append(value(level.getBlockState(o.offset(x, -1, 2)), "reach")).append(' ');
            for (int x = 1; x <= 12; x++) lined.append(value(level.getBlockState(o.offset(x, -1, 8)), "reach")).append(' ');
            for (int x = 1; x <= 12; x++) field.append(value(level.getBlockState(o.offset(x, -1, 9)), "moisture")).append(' ');
            return "earthen channel reach " + earth + "; lined " + lined + "; moisture of the field beside the lined one " + field;
        });
        check(lines, level, Hall.LIFE, "weir_wheel_and_ice", o -> {
            BlockState weir = level.getBlockState(o.offset(3, -1, 1));
            StringBuilder box = new StringBuilder();
            if (level.getBlockEntity(o.offset(8, 0, 1)) instanceof Container cellar) {
                for (int slot = 0; slot < 3; slot++) {
                    ItemStack stack = cellar.getItem(slot);
                    box.append(stack).append(" made day ").append(stack.get(com.trtr.life.LifeModule.MADE_DAY.get())).append(", ");
                }
            }
            return "weir " + id(weir) + " fish=" + value(weir, "fish") + "; ice box: " + box + "today is day " + level.getDayTime() / 24000;
        });
        check(lines, level, Hall.IRONWORKS, "blast_furnace", o -> "pigs in the chest "
                + (level.getBlockEntity(o.offset(6, 0, 1)) instanceof Container pigs ? count(pigs) : 0) + ", slag in the chest "
                + (level.getBlockEntity(o.offset(1, 0, 4)) instanceof Container slag ? count(slag) : 0) + "; gun line " + level.getBlockState(o.offset(3, 1, 1))
                + " " + level.getBlockState(o.offset(2, 1, 1)) + " " + level.getBlockState(o.offset(3, 1, 0)) + "; slag line " + level.getBlockState(o.offset(1, 1, 3))
                + " " + level.getBlockState(o.offset(0, 1, 3)));
        check(lines, level, Hall.IRONWORKS, "power_and_heat", o -> {
            var turbine = (com.trtr.ironworks.SteamEngineBlockEntity) level.getBlockEntity(o.offset(5, 0, 3));
            var boiler = (com.trtr.ironworks.BoilerBlockEntity) level.getBlockEntity(o.offset(2, 0, 3));
            if (turbine == null || boiler == null) return "the boiler house is gone";
            double warmth = 0;
            for (int x : new int[] {10, 11, 12, 16}) warmth += ((com.trtr.heat.RoomHeater) level.getBlockEntity(o.offset(x, 1, 4))).watts();
            var home = (com.trtr.fluid.VesselBlockEntity) level.getBlockEntity(o.offset(1, 0, 3));
            var tank = (com.trtr.fluid.VesselBlockEntity) level.getBlockEntity(o.offset(16, 1, 6));
            return "turbine " + turbine.stopped() + " " + number(turbine.output()) + " W, condenser " + number(turbine.exhaustK()) + " K, cooling tower "
                    + number(((com.trtr.heat.CoolingTower) level.getBlockEntity(o.offset(5, 2, 4))).watts()) + " W, steam drawn off " + number(turbine.heating()) + " W, through the reducing valve "
                    + number(((com.trtr.heat.SteamDevices.Reducer) level.getBlockEntity(o.offset(8, 0, 2))).passing()) + " W; boiler " + number(boiler.boiler().gaugeAtm())
                    + " atm, main " + number(com.trtr.heat.SteamMains.atm(level, o.offset(12, 1, 3))) + " atm abs; radiators " + number(warmth) + " W; condensate home "
                    + number(home.volumeMb()) + " mB at " + number(home.solution().temperatureK()) + " K; hot water " + number(tank.solution().temperatureK()) + " K; rack "
                    + level.getBlockState(o.offset(11, 2, 4)) + ", stack " + level.getBlockState(o.offset(13, 2, 3)).getBlock();
        });
        check(lines, level, Hall.IRONWORKS, "automation", o -> "kiln lamp lit="
                + level.getBlockState(o.offset(3, 0, 1)).getValue(BlockStateProperties.LIT));
        check(lines, level, Hall.GRID, "two_lines", o -> "front line " + line(level, o.offset(20, 4, 1)) + "; back line " + line(level, o.offset(20, 4, 5)));
        check(lines, level, Hall.GRID, "substation", o -> "high-voltage line " + line(level, o.offset(9, 4, 4)) + "; works " + line(level, o.offset(19, 0, 4))
                + ", power factor " + number(((com.trtr.electric.ConductorBlockEntity) level.getBlockEntity(o.offset(19, 0, 4))).lastResult().powerFactor())
                + "; cells " + line(level, o.offset(27, 1, 2)) + "; copper on a cathode "
                + number(((com.trtr.electric.CellBlockEntity) level.getBlockEntity(o.offset(32, 1, 1))).deposit().totalMoles()) + " mol; ground clinker "
                + (level.getBlockEntity(o.offset(21, 0, 7)) instanceof Container ground ? count(ground) : 0));
        check(lines, level, Hall.GRID, "in_step", o -> "lamps at " + value(level.getBlockState(o.offset(8, 0, 2)), "level") + ", left " + line(level, o.offset(3, 0, 3))
                + ", right " + line(level, o.offset(12, 0, 3)));
        check(lines, level, Hall.GRID, "line_alarm", o -> "signal at the near telegraph="
                + ((com.trtr.electric.ApplianceBlockEntity) level.getBlockEntity(o.offset(5, 0, 2))).isReceiving()
                + ", torch lit=" + value(level.getBlockState(o.offset(2, 0, 2)), "lit") + ", switch open=" + value(level.getBlockState(o.offset(7, 0, 2)), "open")
                + "; " + ((com.trtr.electric.BatteryBlockEntity) level.getBlockEntity(o.offset(6, 0, 2))).status().getString());
        check(lines, level, Hall.ELECTRONICS, "wireless", o -> {
            StringBuilder heard = new StringBuilder("lamp of the coherer set lit=" + level.getBlockState(o.offset(16, 0, 4)).getValue(BlockStateProperties.LIT));
            var senders = List.copyOf(com.trtr.circuit.Ether.of(level).stations());
            for (int x : new int[] {17, 20, 23}) {
                if (!(level.getBlockEntity(o.offset(x, 0, 4)) instanceof com.trtr.circuit.ReceiverBlockEntity set)) continue;
                heard.append("; set at ").append(x).append(':');
                for (var sender : senders) heard.append(' ').append(set.reception(sender));
                heard.append(" book ").append(set.log());
            }
            return heard.toString();
        });
        check(lines, level, Hall.CHEMWORKS, "cold_works", o -> {
            var set = (com.trtr.cold.CompressionSetBlockEntity) level.getBlockEntity(o.offset(2, 0, 4));
            var jacket = (com.trtr.cold.EvaporatorBlockEntity) level.getBlockEntity(o.offset(8, 0, 3));
            var store = (com.trtr.cold.EvaporatorBlockEntity) level.getBlockEntity(o.offset(11, 0, 7));
            var cabinet = (com.trtr.cold.RefrigeratorBlockEntity) level.getBlockEntity(o.offset(8, 0, 6));
            var plant = (com.trtr.cold.IcePlantBlockEntity) level.getBlockEntity(o.offset(5, 1, 8));
            var pond = (VesselBlockEntity) level.getBlockEntity(o.offset(8, 0, 2));
            int cellar = level.getBlockEntity(o.offset(5, 0, 7)) instanceof Container box ? box.countItem(net.minecraft.world.item.Items.ICE) : -1;
            return set.status().getString() + "; moved " + Math.round(set.movedJoules() / 1e6) + " MJ in all"
                    + "; jacket " + jacket.status().getString() + "; store " + store.status().getString()
                    + "; cabinet " + Math.round(cabinet.insideK()) + " K"
                    + "; plant " + plant.status().getString() + ", ice in the cellar " + cellar
                    + "; pond " + Math.round(pond.solution().temperatureK()) + " K, crop "
                    + number(pond.sediment().totalMoles()) + " mol";
        });
        check(lines, level, Hall.ELECTRIC, "power_station", o -> {
            var dynamo = (com.trtr.electric.DynamoBlockEntity) level.getBlockEntity(o.offset(2, 0, 2));
            var meter = (com.trtr.electric.ConductorBlockEntity) level.getBlockEntity(o.offset(5, 0, 3));
            var battery = (com.trtr.electric.BatteryBlockEntity) level.getBlockEntity(o.offset(6, 0, 2));
            return "dynamo at " + Math.round(100 * dynamo.ratio()) + "% speed, sends " + Math.round(meter.lastResult().generation()) + " W for " + Math.round(meter.lastResult().demand())
                    + " W wanted, lamps at " + Math.round(100 * meter.lastResult().ratio()) + "%, battery " + Math.round(100 * battery.storedJoules() / battery.capacityJoules()) + "% full";
        });
        check(lines, level, Hall.ELECTRIC, "black_start", o -> {
            var boiler = (com.trtr.ironworks.BoilerBlockEntity) level.getBlockEntity(o.offset(2, 1, 3));
            var alternator = (com.trtr.electric.AlternatorBlockEntity) level.getBlockEntity(o.offset(6, 1, 3));
            var meter = (com.trtr.electric.ConductorBlockEntity) level.getBlockEntity(o.offset(10, 0, 5));
            var wheel = (com.trtr.power.FlywheelBlockEntity) level.getBlockEntity(o.offset(14, 1, 6));
            StringBuilder on = new StringBuilder();
            for (int x : new int[] {5, 8, 10, 12, 14}) on.append(level.getBlockEntity(o.offset(x, 0, 4)) instanceof com.trtr.control.LoadSwitchBlockEntity branch && branch.closed() ? "1" : "0");
            return number(alternator.measuredHertz()) + " Hz, sends " + Math.round(alternator.sentWatts()) + " W, branches closed (pump, lamp, homes, furnace, spare) " + on + "; boiler " + Math.round(100 * boiler.boiler().waterFraction())
                    + "% water, " + number(boiler.boiler().gaugeAtm()) + " atm; homes have used " + number(meter.measuredJoules() / 1e6) + " MJ; flywheel holds " + Math.round(wheel.joules() / 1000) + " kJ, its lamp "
                    + value(level.getBlockState(o.offset(13, 0, 7)), "level");
        });
        check(lines, level, Hall.AUTOMATION, "machining_cell", o -> {
            var lathe = (com.trtr.ironworks.MachineToolBlockEntity) level.getBlockEntity(o.offset(7, 1, 4));
            var cabinet = (com.trtr.control.NumericControllerBlockEntity) level.getBlockEntity(o.offset(7, 1, 5));
            var counter = (com.trtr.control.SequencerBlockEntity) level.getBlockEntity(o.offset(8, 1, 5));
            var arm = (com.trtr.control.RobotArmBlockEntity) level.getBlockEntity(o.offset(9, 1, 4));
            return cabinet.status().getString() + "; tool " + Math.round(100 * lathe.dullness()) + "% worn; arm " + arm.status().getString() + "; counter at " + counter.registers().get(0) + "; "
                    + (level.getBlockEntity(o.offset(10, 1, 5)) instanceof Container won ? count(won) : 0) + " in the barrel, " + (level.getBlockEntity(o.offset(9, 1, 2)) instanceof Container left ? count(left) : 0) + " bars left";
        });
        check(lines, level, Hall.AUTOMATION, "held_temperature", o -> {
            var controller = (com.trtr.control.ProcessControllerBlockEntity) level.getBlockEntity(o.offset(6, 1, 4));
            var furnace = (com.trtr.electric.ElectricFurnaceBlockEntity) level.getBlockEntity(o.offset(5, 1, 4));
            return "furnace " + Math.round(furnace.temperature()) + " K, setpoint " + Math.round(controller.setpoint())
                    + " K, opening " + Math.round(100 * controller.output()) + "%, contactor open="
                    + value(level.getBlockState(o.offset(7, 1, 4)), "open") + "; silver and gold in the chest "
                    + (level.getBlockEntity(o.offset(5, 0, 5)) instanceof Container won ? count(won) : 0);
        });
        check(lines, level, Hall.AUTOMATION, "level_by_wire", o -> {
            var controller = (com.trtr.control.ProcessControllerBlockEntity) level.getBlockEntity(o.offset(8, 1, 2));
            var recorder = (com.trtr.control.RecorderBlockEntity) level.getBlockEntity(o.offset(7, 1, 3));
            var valve = (com.trtr.fluid.ValveBlockEntity) level.getBlockEntity(o.offset(3, 1, 2));
            return "controller reads " + number(controller.reading()) + "%, recorder " + number(recorder.reading()) + "%, line at "
                    + number(recorder.milliamps()) + " mA, opening wanted " + Math.round(100 * controller.output()) + "%, valve " + Math.round(100 * valve.opening()) + "% open";
        });
        check(lines, level, Hall.AUTOMATION, "control_room", o -> {
            var main = (com.trtr.grid.OilBreakerBlockEntity) level.getBlockEntity(o.offset(3, 0, 3));
            var volts = (com.trtr.control.WallMeterBlockEntity) level.getBlockEntity(o.offset(11, 1, 4));
            var events = (com.trtr.control.EventRecorderBlockEntity) level.getBlockEntity(o.offset(12, 1, 4));
            var third = (com.trtr.electric.MotorBlockEntity) level.getBlockEntity(o.offset(9, 0, 0));
            var running = (com.trtr.control.WallLampBlockEntity) level.getBlockEntity(o.offset(13, 2, 4));
            return "main " + (main.isOpen() ? "open" : "closed") + ", wall reads " + number(volts.reading()) + " V, third motor at " + number(third.measuredVolts()) + " V and its lamp "
                    + (running.closed() ? "lit" : "dark") + ", " + events.log().lanes().size() + " lanes on the record, " + (events.log().triggered() ? "first to go: " + events.first().getString() : "nothing has gone");
        });
        check(lines, level, Hall.AUTOMATION, "unattended_batch", o -> {
            var sequencer = (com.trtr.control.SequencerBlockEntity) level.getBlockEntity(o.offset(6, 1, 4));
            var furnace = (com.trtr.electric.ElectricFurnaceBlockEntity) level.getBlockEntity(o.offset(5, 1, 4));
            return "step " + (sequencer.at() + 1) + " of " + sequencer.program().steps().size() + ", " + sequencer.rounds()
                    + " batches done, furnace " + Math.round(furnace.temperature()) + " K; out of it "
                    + (level.getBlockEntity(o.offset(5, 0, 5)) instanceof Container won ? count(won) : 0) + " item(s), feed left "
                    + (level.getBlockEntity(o.offset(6, 3, 4)) instanceof Container feed ? count(feed) : 0);
        });
        check(lines, level, Hall.SETTLER, "settlement", o -> {
            StringBuilder heading = new StringBuilder();
            for (int z = 18; z <= 23; z++) {
                heading.append(" [");
                for (int x = 38; x <= 40; x++) heading.append(id(level.getBlockState(o.offset(x, 0, z)))).append(x < 40 ? "," : "]");
            }
            StringBuilder tools = new StringBuilder();
            for (BlockPos chest : new BlockPos[] {o.offset(22, 0, 8), o.offset(23, 0, 8), o.offset(23, 0, 9), o.offset(24, 0, 8)}) {
                if (level.getBlockEntity(chest) instanceof Container box) {
                    for (int slot = 0; slot < box.getContainerSize(); slot++) if (!box.getItem(slot).isEmpty()) tools.append(box.getItem(slot)).append(", ");
                }
                tools.append("| ");
            }
            String copying = com.trtr.settler.SettlementData.get(level).all().stream().map(place -> place.desk(o.offset(41, 0, 3))).filter(java.util.Objects::nonNull)
                    .map(desk -> desk.current() + " at page " + Math.round(desk.pages()) + ", ordered " + desk.orders()).findFirst().orElse("no desk");
            return "miner's heading:" + heading + "; chests: " + tools + "; scribe: " + copying;
        });
        check(lines, level, Hall.SETTLER, "site_store", o -> {
            var site = (Container) level.getBlockEntity(o.offset(10, 0, 3));
            var barrel = (Container) level.getBlockEntity(o.offset(7, 0, 3));
            return "charcoal in the site chest " + site.countItem(net.minecraft.world.item.Items.CHARCOAL) + ", all pieces there " + count(site)
                    + "; firewood left in the barrel " + barrel.countItem(com.trtr.TRTRItems.FIREWOOD.get());
        });
        check(lines, level, Hall.MINEWORKS, "transfer_yard", o -> {
            int wagon = level.getEntitiesOfClass(net.minecraft.world.entity.vehicle.MinecartChest.class, new AABB(o).expandTowards(13, 1, 0)).stream().mapToInt(ShowcaseChecks::count).sum();
            int cart = level.getEntitiesOfClass(com.trtr.haulage.OxCart.class, new AABB(o).expandTowards(13, 1, 7)).stream().mapToInt(ShowcaseChecks::count).sum();
            return "pieces left in the wagon " + wagon + ", on the stands " + (count((Container) level.getBlockEntity(o.offset(7, 0, 2))) + count((Container) level.getBlockEntity(o.offset(8, 0, 2))))
                    + ", on the ox cart " + cart + "; boards: " + said(level, o.offset(6, 0, 2)) + " | " + said(level, o.offset(9, 0, 2));
        });
        check(lines, level, Hall.MINEWORKS, "single_line", o -> {
            StringBuilder text = new StringBuilder();
            for (net.minecraft.network.chat.Component line : com.trtr.haulage.Sections.get(level).tell(level, o.offset(6, 0, 1))) text.append(line.getString()).append("; ");
            for (var engine : level.getEntitiesOfClass(com.trtr.haulage.SteamLocomotive.class, new AABB(o).expandTowards(20, 1, 3))) {
                text.append("engine at ").append(number(engine.getX() - o.getX())).append(", regulator ").append(engine.regulator()).append(", speed ").append(number(engine.speed()));
            }
            return text.toString();
        });
        check(lines, level, Hall.SETTLER, "repair_shop", o -> said(level, o.offset(5, 1, 1)) + "; the saw's bearing is "
                + (level.getBlockEntity(o.offset(2, 0, 3)) instanceof com.trtr.power.MechanicalBlockEntity saw ? saw.bearingFeel() + ", speed " + number(saw.speed()) : "gone"));
        check(lines, level, Hall.SETTLER, "settlement", o -> "the town board: " + said(level, o.offset(8, 0, 8)));
        check(lines, level, Hall.SETTLER, "town_works", o -> said(level, o.offset(5, 0, 1)) + "; the tap holds "
                + (level.getBlockEntity(o.offset(2, 0, 1)) instanceof com.trtr.town.StandpipeBlockEntity tap ? Math.round(tap.volume()) + " mB" : "gone"));
        check(lines, level, Hall.LIFE, "bolting_mill", o -> level.getBlockEntity(o.offset(3, 0, 3)) instanceof com.trtr.life.Bolter.Box box
                ? box.reading() : "no bolting chest");
        check(lines, level, Hall.LIFE, "glasshouse", o -> {
            BlockPos inside = o.offset(2, 1, 2), outside = o.offset(8, 1, 7);
            return "glasshouse=" + com.trtr.life.Greenhouses.inside(level, inside) + String.format(Locale.ROOT,
                    ", day mean %.1f K inside against %.1f K outside, humidity %.2f against %.2f", com.trtr.fluid.Atmosphere.dailyK(level, inside),
                    com.trtr.fluid.Atmosphere.dailyK(level, outside), com.trtr.fluid.Atmosphere.dailyHumidity(level, inside),
                    com.trtr.fluid.Atmosphere.dailyHumidity(level, outside)) + ", leaves " + com.trtr.life.FieldLooks.look(level, o.offset(2, -1, 2)).leaf();
        });
        check(lines, level, Hall.LIFE, "crock_and_pond", o -> {
            String crock = level.getBlockEntity(o.offset(1, 0, 2)) instanceof com.trtr.life.Crock.Pot pot
                    ? pot.content() + " " + pot.batch() : "no crock";
            BlockPos water = o.offset(8, -1, 2);
            return "crock " + crock + "; pond holds " + number(com.trtr.life.Fisheries.capacity(level, water)) + " kg, has "
                    + number(com.trtr.life.Fisheries.settle(level, water)) + " kg, weir " + value(level.getBlockState(o.offset(7, -1, 2)), "fish");
        });
        check(lines, level, Hall.LIFE, "coppice_and_tapping", o -> "stool " + value(level.getBlockState(o.offset(1, 0, 2)), "shoots")
                + ", birch " + id(level.getBlockState(o.offset(3, 0, 2)))
                + ", resin in the cup " + number(com.trtr.life.Woodland.inCup(level, o.offset(6, 1, 2), com.trtr.process.Tapping.Kind.RESIN)) + " kg"
                + " (ready=" + value(level.getBlockState(o.offset(6, 1, 2)), "ready") + ", dry=" + value(level.getBlockState(o.offset(6, 1, 2)), "dry") + ")"
                + ", latex in the cup " + number(com.trtr.life.Woodland.inCup(level, o.offset(9, 1, 2), com.trtr.process.Tapping.Kind.LATEX)) + " mL"
                + " (ready=" + value(level.getBlockState(o.offset(9, 1, 2)), "ready") + ")");
        return lines;
    }

    private static String line(ServerLevel level, BlockPos pos) {
        var wire = (com.trtr.electric.ConductorBlockEntity) level.getBlockEntity(pos);
        var grid = wire.lastResult();
        return number(grid.supply().volts()) + " V " + number(grid.supply().hertz()) + " Hz " + number(wire.amperes()) + " A, delivers "
                + Math.round(grid.delivered()) + " W, loses " + Math.round(grid.lineLoss()) + " W";
    }

    private static String water(ServerLevel level, BlockPos pos) {
        var fluid = level.getFluidState(pos);
        return fluid.isEmpty() ? "dry" : fluid.isSource() ? "full" : "wet";
    }

    private static String said(ServerLevel level, BlockPos board) {
        return level.getBlockEntity(board) instanceof com.trtr.yard.Notice notice ? String.join(" / ", notice.lines().stream().map(net.minecraft.network.chat.Component::getString).toList()) : "no board";
    }

    private static int count(Container chest) {
        int total = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) total += chest.getItem(slot).getCount();
        return total;
    }

    private ShowcaseChecks() {}
}
