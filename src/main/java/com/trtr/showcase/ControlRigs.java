package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;

import java.util.List;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.control.ControlBlock;
import com.trtr.control.ControlModule;
import com.trtr.control.NumericControllerBlockEntity;
import com.trtr.control.ProcessControllerBlockEntity;
import com.trtr.control.Program;
import com.trtr.control.RobotArmBlockEntity;
import com.trtr.control.SequencerBlockEntity;
import com.trtr.control.Tape;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.measure.Quantity;
import com.trtr.process.ControlRules;
import com.trtr.process.ElectricHeat;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/**
 * Automatic control: a loop that holds a furnace at a temperature, and a programmable controller that runs a batch
 * over and over with nobody there. Both are wired the same way, which is the way the guide tells a player to wire them:
 * the cabinet's back against the plant, the supply into its bottom, the contactor against the face it signals from.
 */
final class ControlRigs {
    /** Anode slime off the bottom of a refining cell: mostly silver, a little gold, the rest copper and muck. */
    private static ItemStack slime(int count) {
        return Compositions.with(ElectricModule.ANODE_SLIME.get(), Mixture.of(Heat.AMBIENT_K, ElectricSubstances.SILVER, 1.5)
                .plus(ElectricSubstances.GOLD, 0.15).plus(TRTRSubstances.COPPER, 2)).copyWithCount(count);
    }

    /**
     * The works both rigs share: water turbine, dynamo, a main along the back, and a resistance furnace fed through a
     * contactor. The cabinet stands east of the furnace with its back to it; the contactor is the block it faces.
     */
    private static void works(Rig rig, String cabinet) {
        rig.turbine(2, 1, 8);
        rig.set(2, 0, 2, "iron_shaft[axis=z]");
        rig.set(2, 0, 3, "dynamo");
        for (int x = 3; x <= 8; x++) rig.wire(x, 0, 3, "busbar");
        rig.wire(6, 0, 4, "busbar");  // up into the bottom of the cabinet: the cabinet joins the line nowhere else
        rig.wire(8, 0, 4, "busbar");
        rig.wire(8, 1, 4, "busbar");  // the live side of the contactor
        rig.set(7, 1, 4, "contactor");
        rig.set(6, 1, 4, cabinet + "[facing=east]");
        rig.set(5, 1, 4, "resistance_furnace");
        rig.set(5, 1, 3, "insulating_bricks");
        // Two graphite rods: nine times the heat of the bare winding, so a batch is hot in a minute and not in ten.
        for (int n = 0; n < 2; n++) rig.use(5, 1, 4, rig.stack("graphite_electrode"), net.minecraft.core.Direction.UP);
        for (int x = 5; x <= 7; x++) rig.wire(x, 1, 5, "busbar");  // the load side, round the back of the cabinet
        // The chute into the furnace; what feeds it differs between the two rigs. Silver and gold out into a chest
        // below, and the vessel beside it takes up the selenium.
        rig.set(5, 2, 4, "minecraft:hopper[facing=down]");
        rig.set(5, 0, 4, "minecraft:hopper[facing=south]");
        rig.set(5, 0, 5, "minecraft:chest");
        rig.vessel(4, 1, 4, "stoneware_vat", Solution.water(3000));
        ElectricFurnaceBlockEntity furnace = rig.be(5, 1, 4);
        furnace.setSetpoint(ElectricHeat.RESISTANCE_MAX_K);
        furnace.setOn(true);
        rig.check(rig.state(6, 1, 4).getValue(ControlBlock.FACING) == Direction.EAST, "the cabinet faces the wrong way");
        rig.supply(slime(64), new ItemStack(ElectricModule.ANODE_SLIME.get(), 16));
    }

    static void register() {
        // One loop, one value: the furnace is held at 1350 K, hot enough to part the slime and no hotter.
        add(Hall.AUTOMATION, "held_temperature", 12, 7, rig -> {
            works(rig, "process_controller");
            rig.set(5, 3, 4, "minecraft:chest");  // the slime runs in by itself: the loop only has to hold the heat
            FinalRigs.stock(rig, 5, 3, 4, slime(64));
            ProcessControllerBlockEntity controller = rig.be(6, 1, 4);
            controller.settings(Quantity.TEMPERATURE, 1350, 5, 30, 20, false);
            rig.supply(new ItemStack(ControlModule.PROCESS_CONTROLLER.get()), new ItemStack(com.trtr.circuit.CircuitModule.RELAY.get(), 4));
        });
        // A level held from across the room, over wire.
        add(Hall.AUTOMATION, "level_by_wire", 11, 5, ControlRigs::levelByWire);
        // Three motors behind three fuses, a main breaker behind them all, and the wall that watches them.
        add(Hall.AUTOMATION, "control_room", 15, 7, ControlRigs::controlRoom);
        // Nobody in it: a tape says what, an arm feeds and clears, a register counts.
        add(Hall.AUTOMATION, "machining_cell", 13, 7, ControlRigs::machiningCell);
        // A station that lives on its own current, and what it takes to bring it back.
        add(Hall.ELECTRIC, "black_start", 15, 8, ControlRigs::blackStart);
        // The same works run by a program card: charge, heat, hold, over again, with nobody at it. It never cools between
        // batches: what the walls hold heats the next charge.
        add(Hall.AUTOMATION, "unattended_batch", 12, 7, rig -> {
            works(rig, "programmable_controller");
            SequencerBlockEntity sequencer = rig.be(6, 1, 4);
            sequencer.setQuantity(Quantity.TEMPERATURE);
            // Output 1 (the face it looks at) is the contactor; output 2 (the top) locks the hopper standing on the
            // cabinet, which is the one that feeds the chute over the furnace, so charging is the step that lets go of it.
            sequencer.load(new Program(List.of(
                    new Program.Step(0b000, ControlRules.Test.WAIT, 8, 1),
                    new Program.Step(0b011, ControlRules.Test.ABOVE, 1350, 2),
                    new Program.Step(0b011, ControlRules.Test.WAIT, 30, 0)))
                    .on(new ItemStack(ControlModule.PROGRAM_CARD.get())));
            // The feed comes over the top of the cabinet: chest, then the hopper the cabinet's own top face locks
            // (a hopper stops while it is powered), then the chute into the furnace.
            rig.set(6, 3, 4, "minecraft:chest");
            FinalRigs.stock(rig, 6, 3, 4, slime(64));
            rig.set(6, 2, 4, "minecraft:hopper[facing=west]");
            rig.supply(new ItemStack(ControlModule.PROGRAMMABLE_CONTROLLER.get()), new ItemStack(ControlModule.PROGRAM_CARD.get(), 2));
        });
    }

    /**
     * Boiler, engine, flywheel, clutch and alternator in a row; the feed pump hangs on the station's own bar, with a battery and a second motor
     * on its shaft for when that bar is dead. Town side, each behind a load switch: a lamp to the last, the homes behind a meter, a furnace that
     * goes early, and a flywheel set that only runs on spare power and keeps one lamp alight when everything else has gone.
     */
    private static void blackStart(Rig rig) {
        rig.spring(2, -1, 3); // a puddle is soon drunk up: a boiler of this size takes half a hundred litres every second
        rig.set(2, 0, 3, "pump[facing=up]");
        rig.set(2, 1, 3, "iron_boiler");
        for (String fitting : new String[] {"safety_valve", "pressure_gauge", "water_gauge"}) rig.use(2, 1, 3, rig.stack(fitting), Direction.UP);
        com.trtr.ironworks.BoilerBlockEntity boiler = rig.be(2, 1, 3);
        boiler.addWater(Solution.water(10_000));
        for (int i = 0; i < 10; i++) rig.use(2, 1, 3, new ItemStack(net.minecraft.world.item.Items.COAL), Direction.UP);
        rig.use(2, 1, 3, new ItemStack(net.minecraft.world.item.Items.TORCH), Direction.UP);
        ItemStack coal = new ItemStack(net.minecraft.world.item.Items.COAL, 64);
        rig.hopper(2, 2, 3, "down", coal, coal.copy(), coal.copy(), coal.copy(), coal.copy());
        for (int x = 3; x <= 5; x++) rig.set(x, 0, 3, "minecraft:bricks");
        rig.set(3, 1, 3, "high_pressure_engine[facing=north]");
        rig.use(3, 1, 3, rig.stack("centrifugal_governor"), Direction.UP);
        rig.set(4, 1, 3, "flywheel[axis=x]");
        rig.set(5, 1, 3, "clutch[axis=x]");
        rig.set(5, 0, 2, "minecraft:bricks");
        rig.set(5, 1, 2, "minecraft:bricks");
        rig.set(5, 2, 2, "minecraft:lever[face=floor,facing=south]"); // thrown, it lets go of the alternator: dark at a stroke
        rig.set(6, 1, 3, "alternator[facing=east]");

        // The pump's shaft: geared down five times, turned by the station's own current or by the battery.
        rig.set(2, 0, 4, "gearbox[axis=z,ratio=5]");
        rig.set(3, 0, 4, "induction_motor[facing=west]");
        rig.set(1, 0, 4, "electric_motor[facing=east]");
        rig.wire(1, 0, 5, "knife_switch");
        ((com.trtr.electric.ConductorBlockEntity) rig.be(1, 0, 5)).toggle();
        rig.set(1, 0, 6, "lead_acid_battery");
        com.trtr.electric.BatteryBlockEntity battery = rig.be(1, 0, 6);
        battery.fill();
        battery.setStoredJoules(battery.capacityJoules());
        rig.wire(4, 0, 4, "busbar");
        rig.wire(6, 0, 4, "busbar");
        branch(rig, 5, "south", com.trtr.process.LoadShedding.Grade.FIRST);

        for (int x = 6; x <= 14; x++) rig.wire(x, 0, 3, "busbar");
        branch(rig, 8, "east", com.trtr.process.LoadShedding.Grade.FIRST);
        rig.set(8, 0, 5, "incandescent_lamp");
        branch(rig, 10, "east", com.trtr.process.LoadShedding.Grade.SECOND);
        rig.wire(10, 0, 5, "energy_meter");
        rig.set(10, 0, 6, "incandescent_lamp");
        branch(rig, 12, "east", com.trtr.process.LoadShedding.Grade.THIRD);
        rig.set(12, 0, 5, "resistance_furnace");
        ElectricFurnaceBlockEntity furnace = rig.be(12, 0, 5);
        furnace.setSetpoint(ElectricHeat.RESISTANCE_MAX_K);
        furnace.setOn(true);
        branch(rig, 14, "east", com.trtr.process.LoadShedding.Grade.SPARE);
        rig.set(14, 0, 5, "induction_motor[facing=south]");
        rig.set(14, 0, 6, "gearbox[axis=z,ratio=3]");
        rig.set(14, 1, 6, "flywheel[axis=y]");
        rig.set(14, 0, 7, "dynamo[facing=south]");
        for (int[] fast : new int[][] {{4, 1, 3}, {2, 0, 4}, {14, 1, 6}, {14, 0, 6}}) rig.bearing(fast[0], fast[1], fast[2]); // a block of wood lasts twenty minutes at this speed
        rig.set(13, 0, 7, "incandescent_lamp");

        rig.supply("load_switch", 2);
        rig.supply("energy_meter", 1);
        rig.supply("dry_cell", 2);
        rig.supply("insulation_tester", 1);
        rig.supply(coal.copy(), new ItemStack(net.minecraft.world.item.Items.TORCH, 4));
    }

    /**
     * Water turbine and dynamo; a screw lathe turned by its own motor with a numerical control at its back; an arm that takes bars from one barrel
     * and puts shafts in the other; a programmable controller beside the cabinet that counts the pieces and lights a lamp at every fourth.
     */
    private static void machiningCell(Rig rig) {
        rig.turbine(2, 1, 5);
        rig.set(2, 0, 2, "iron_shaft[axis=z]");
        rig.set(2, 0, 3, "dynamo");
        for (int x = 3; x <= 9; x++) rig.wire(x, 0, 3, "busbar");
        for (int x = 6; x <= 9; x++) rig.wire(x, 0, 4, "busbar");
        for (int x = 7; x <= 8; x++) rig.wire(x, 0, 5, "busbar");
        rig.set(6, 1, 4, "electric_motor[facing=east]");
        rig.set(7, 1, 4, "screw_lathe[facing=north]");
        com.trtr.ironworks.MachineToolBlockEntity lathe = rig.be(7, 1, 4);
        lathe.installScrew(rig.stack("precision_lead_screw"));
        lathe.installMeasure(rig.stack("micrometer"));
        lathe.installCutter(keen());
        rig.set(6, 0, 5, "minecraft:bricks");
        rig.set(6, 1, 5, "minecraft:redstone_block"); // a standing order: round and round the tape
        rig.set(7, 1, 5, "numeric_controller[facing=south]");
        NumericControllerBlockEntity cabinet = rig.be(7, 1, 5);
        cabinet.load(new Tape(List.of(new Tape.Line(com.trtr.ironworks.IronworksModule.STEEL_SHAFT.get(), 4)), 0).on(rig.stack("punched_tape")));
        cabinet.remember(rig.stack("memory_board"), rig.stack("dry_cell"));
        cabinet.home();
        cabinet.touch();
        cabinet.survey();
        rig.set(8, 1, 5, "programmable_controller[facing=south]");
        SequencerBlockEntity counter = rig.be(8, 1, 5);
        counter.remember(rig.stack("memory_board"), rig.stack("dry_cell"));
        counter.load(new Program(List.of(
                new Program.Step(0b000, ControlRules.Test.INPUT, 8, 1),
                new Program.Step(0b000, ControlRules.Test.WAIT, 7, 2, com.trtr.process.Registers.Op.COUNT, 0),
                new Program.Step(0b000, ControlRules.Test.REACHED, 4, 4, com.trtr.process.Registers.Op.CLEAR, 0),
                new Program.Step(0b000, ControlRules.Test.ALWAYS, 0, 0),
                new Program.Step(0b001, ControlRules.Test.WAIT, 5, 0))).on(rig.stack("program_card")));
        rig.set(8, 0, 6, "minecraft:bricks");
        rig.set(8, 1, 6, "minecraft:redstone_lamp");
        rig.set(9, 1, 4, "robot_arm");
        rig.set(9, 0, 2, "minecraft:bricks");
        rig.set(9, 1, 2, "minecraft:barrel[facing=up]");
        ItemStack steel = com.trtr.forge.Workpieces.barOf(Compositions.of(rig.stack("steel_shaft")).scaled(1 / com.trtr.process.MachineTools.SHAFT_KEPT));
        com.trtr.forge.Workpieces.setCarbon(steel, com.trtr.process.Carburising.Profile.uniform(0.45));
        com.trtr.forge.Workpieces.setSlag(steel, 0);
        for (int slot = 0; slot < 2; slot++) rig.<net.minecraft.world.level.block.entity.BarrelBlockEntity>be(9, 1, 2).setItem(slot, steel.copyWithCount(64));
        rig.set(10, 0, 5, "minecraft:bricks");
        rig.set(10, 1, 5, "minecraft:barrel[facing=up]");
        RobotArmBlockEntity arm = rig.be(9, 1, 4);
        arm.fit(rig.stack("jaw_gripper"));
        arm.teach(List.of(new RobotArmBlockEntity.Move(new net.minecraft.core.BlockPos(0, 0, -2), Direction.UP, RobotArmBlockEntity.Act.GRAB),
                new RobotArmBlockEntity.Move(new net.minecraft.core.BlockPos(-2, 0, 0), Direction.EAST, RobotArmBlockEntity.Act.PUT),
                new RobotArmBlockEntity.Move(new net.minecraft.core.BlockPos(-2, 0, 0), Direction.EAST, RobotArmBlockEntity.Act.GRAB),
                new RobotArmBlockEntity.Move(new net.minecraft.core.BlockPos(1, 0, 1), Direction.UP, RobotArmBlockEntity.Act.PUT)));
        rig.supply("teach_pendant", 1);
        rig.supply("suction_gripper", 1);
        rig.supply("magnet_gripper", 1);
        rig.supply("punched_tape", 1);
        rig.supply("micrometer", 1);
        rig.supply(keen(), new ItemStack(net.minecraft.world.item.Items.PAPER, 4), steel.copyWithCount(32));
    }

    private static ItemStack keen() {
        ItemStack cutter = new ItemStack(com.trtr.forge.ToolKind.CHISEL.head());
        com.trtr.forge.Workpieces.setTreatment(cutter, new com.trtr.chem.IronProperties.Treatment(com.trtr.chem.IronProperties.Quench.OIL, 500));
        return cutter;
    }

    private static void branch(Rig rig, int x, String facing, com.trtr.process.LoadShedding.Grade grade) {
        rig.set(x, 0, 4, "load_switch[facing=" + facing + "]");
        ((com.trtr.control.LoadSwitchBlockEntity) rig.be(x, 0, 4)).grade(grade);
    }

    /**
     * The same idea with nothing touching: the level of the lower tank goes down a pair of wires to a controller and a
     * recorder in one loop, and the opening comes back on a red pair to an actuator on the valve that fills it.
     */
    private static void levelByWire(Rig rig) {
        rig.set(1, 0, 2, "minecraft:bricks");
        rig.vessel(1, 1, 2, "large_barrel", Solution.water(8000));
        rig.set(2, 1, 2, "ceramic_pipe");
        rig.set(3, 1, 2, "valve");
        rig.set(4, 1, 2, "ceramic_pipe");
        rig.vessel(4, 0, 2, "large_barrel", Solution.water(1000));
        for (int x = 3; x <= 8; x++) rig.wire(x, 0, 1, "busbar");
        rig.wire(8, 0, 2, "busbar");
        rig.wire(7, 0, 3, "busbar");
        rig.set(8, 0, 3, "lead_acid_battery");
        com.trtr.electric.BatteryBlockEntity battery = rig.be(8, 0, 3);
        battery.fill();
        battery.setStoredJoules(battery.capacityJoules());
        // out of the tank: head, wire, and both cabinets with their backs to it
        rig.set(5, 0, 2, "transmitter[facing=west]");
        com.trtr.control.SenderBlockEntity head = rig.be(5, 0, 2);
        head.dial(Quantity.LEVEL, 0);
        rig.set(6, 0, 2, "signal_wire");
        rig.set(6, 1, 2, "signal_wire");
        rig.set(7, 1, 2, "signal_wire");
        rig.set(8, 1, 2, "process_controller[facing=east]");
        ProcessControllerBlockEntity controller = rig.be(8, 1, 2);
        controller.settings(Quantity.LEVEL, 50, 40, 0, 10, false);
        rig.set(7, 1, 3, "chart_recorder[facing=south]");
        com.trtr.control.RecorderBlockEntity recorder = rig.be(7, 1, 3);
        recorder.settings(Quantity.LEVEL, 0, com.trtr.control.RecorderBlockEntity.Feed.LEVEL, 1);
        // and back to the valve
        rig.set(8, 2, 2, "signal_wire[color=red]");
        rig.set(8, 3, 2, "signal_wire[color=red]");
        for (int x = 3; x <= 8; x++) rig.set(x, 3, 1, "signal_wire[color=red]");
        rig.set(3, 2, 1, "signal_wire[color=red]");
        rig.set(3, 1, 1, "positioner[facing=north]");
        rig.check(rig.be(3, 1, 1) instanceof com.trtr.control.PositionerBlockEntity motor && motor.target() != null, "the actuator has no valve behind it");
        rig.supply(new ItemStack(com.trtr.signal.SignalModule.TEST_LEADS.get()), new ItemStack(com.trtr.signal.SignalModule.SIGNAL_WIRE.get(), 16),
                new ItemStack(net.minecraft.world.item.Items.PAPER, 4));
    }

    /**
     * Graded protection and a wall to see it on. Dynamo - main breaker at 200 A - leakage relay that can trip it - bar - three
     * feeders of 60 A. The middle motor has a hole burnt in its winding and waits behind an open switch: closing it is the show.
     * Every wire to the wall has its own colour; the wall lives off the bar, and a battery on the bar keeps both up when the dynamo is off.
     */
    private static void controlRoom(Rig rig) {
        rig.turbine(2, 5, 5);
        rig.set(2, 0, 4, "iron_shaft[axis=z]");
        rig.set(2, 0, 3, "dynamo");
        rig.set(3, 0, 3, "oil_circuit_breaker[facing=south]");
        rig.use(3, 0, 3, rig.stack("plant_oil", com.trtr.grid.OilBreakerBlockEntity.OIL), Direction.UP);
        rig.wire(4, 0, 3, "leakage_relay");
        for (int x = 5; x <= 11; x++) rig.wire(x, 0, 3, "busbar");
        rig.wire(9, 0, 4, "busbar");
        rig.wire(11, 1, 3, "busbar"); // up behind the voltmeter on the wall
        rig.set(8, 0, 4, "lead_acid_battery");
        com.trtr.electric.BatteryBlockEntity battery = rig.be(8, 0, 4);
        battery.fill();
        battery.setStoredJoules(battery.capacityJoules());
        rig.set(4, -1, 4, "minecraft:clay");
        rig.set(4, -2, 4, "minecraft:clay");
        rig.set(4, 0, 4, "earth_electrode");
        for (int x : new int[] {5, 7, 9}) rig.wire(x, 0, 2, "fuse_box");
        rig.set(5, 0, 1, "electric_motor[facing=south]");
        rig.wire(7, 0, 1, "knife_switch");
        rig.set(7, 0, 0, "electric_motor[facing=south]");
        rig.wire(9, 0, 1, "contactor");
        rig.set(9, 0, 0, "electric_motor[facing=south]");
        ((com.trtr.electric.Insulated) ((com.trtr.electric.ElectricEndpoint) rig.be(7, 0, 0)).electricNode()).skin().rules().breakDown(true);
        ((com.trtr.electric.ConductorBlockEntity) rig.be(7, 0, 1)).toggle();

        for (int x = 10; x <= 13; x++) rig.set(x, 0, 4, "mimic_panel[facing=south,up=" + (x < 13) + ",left=" + (x > 10) + ",right=" + (x < 13) + "]");
        rig.set(10, 1, 4, "signal_lamp[facing=south,tint=yellow]");
        rig.set(11, 1, 4, "wall_meter[facing=south]");
        rig.set(12, 1, 4, "event_recorder[facing=south]");
        rig.set(13, 1, 4, "wall_button[facing=south,tint=green]");
        for (int x = 10; x <= 12; x++) rig.set(x, 2, 4, "signal_lamp[facing=south,tint=red]");
        rig.set(13, 2, 4, "signal_lamp[facing=south,tint=green]");
        rig.set(4, 1, 3, "signal_wire[color=white]"); // the leakage relay's contact, along over the bar
        for (int x = 5; x <= 10; x++) rig.set(x, 1, 3, "signal_wire[color=white]");
        pair(rig, "red", new int[][] {{5, 1, 2}, {5, 2, 2}, {5, 3, 2}, {6, 3, 2}, {7, 3, 2}, {8, 3, 2}, {9, 3, 2}, {10, 3, 2}, {10, 3, 3}, {10, 2, 3}});
        pair(rig, "orange", new int[][] {{7, 1, 2}, {7, 2, 2}, {8, 2, 2}, {9, 2, 2}, {10, 2, 2}, {11, 2, 2}, {11, 2, 3}});
        pair(rig, "yellow", new int[][] {{9, 1, 2}, {10, 1, 2}, {11, 1, 2}, {12, 1, 2}, {12, 2, 2}, {12, 2, 3}});
        pair(rig, "green", new int[][] {{13, 1, 3}, {13, 1, 2}, {13, 1, 1}, {13, 0, 1}, {12, 0, 1}, {11, 0, 1}, {10, 0, 1}});
        pair(rig, "lime", new int[][] {{9, 1, 1}, {9, 2, 1}, {10, 2, 1}, {11, 2, 1}, {12, 2, 1}, {13, 2, 1}, {13, 2, 2}, {13, 2, 3}});

        com.trtr.grid.OilBreakerBlockEntity main = rig.be(3, 0, 3);
        main.set(200);
        rig.check(main.command() == null, "the main does not close: " + main.status().getString());
        com.trtr.control.WallMeterBlockEntity volts = rig.be(11, 1, 4);
        volts.settings(Quantity.VOLTAGE, 0);
        volts.limits(0.5, 1);
        com.trtr.control.WallButtonBlockEntity start = rig.be(13, 1, 4);
        start.locking(true);
        start.push();
        rig.supply(new ItemStack(ElectricModule.INSULATION_TESTER.get()), new ItemStack(ElectricModule.FUSE_LINK.get(), 8), new ItemStack(ElectricModule.ELECTRIC_MOTOR.asItem()),
                new ItemStack(ControlModule.WALL_LAMP.asItem(), 4), new ItemStack(com.trtr.signal.SignalModule.SIGNAL_WIRE.get(), 16));
    }

    private static void pair(Rig rig, String colour, int[][] cells) {
        for (int[] at : cells) rig.set(at[0], at[1], at[2], "signal_wire[color=" + colour + "]");
    }

    private ControlRigs() {}
}
