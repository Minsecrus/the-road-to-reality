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
import com.trtr.measure.Quantity;
import com.trtr.control.ProcessControllerBlockEntity;
import com.trtr.control.Program;
import com.trtr.control.SequencerBlockEntity;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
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

    private ControlRigs() {}
}
