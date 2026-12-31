package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.circuit.Board;
import com.trtr.circuit.CircuitModule;
import com.trtr.circuit.Etching;
import com.trtr.circuit.MagnetWireRecipe;
import com.trtr.circuit.Making;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.life.LifeModule;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** 电路的查看器条目：纱包线、电工台上做的每种元件（取一个常用尺寸）、印刷板的蚀刻。 */
public final class CircuitProcesses {
    /** 每种元件拿哪个尺寸作代表。 */
    private static double[] usual(Making kind) {
        return switch (kind) {
            case RESISTOR -> new double[] {1000};
            case RHEOSTAT -> new double[] {1e4};
            case COIL -> new double[] {50, 8, 0};
            case SLIDER_COIL -> new double[] {80, 8};
            case CAPACITOR -> new double[] {100, 0.1};
            case VARIABLE_CAPACITOR -> new double[] {13};
            case RELAY -> new double[] {10000};
        };
    }

    public static List<ProcessEntry> all() {
        List<ProcessEntry> entries = new ArrayList<>();
        Mixture copper = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 1.25);
        entries.add(ProcessEntry.of(ProcessCategory.CIRCUITS, "magnet_wire")
                .in(Stacks.slot(Compositions.with(ElectricModule.OVERHEAD_WIRE, copper))).in(Stacks.slot(new ItemStack(LifeModule.THREAD.get())))
                .out(Stacks.slot(Compositions.with(CircuitModule.MAGNET_WIRE, copper.scaled(1.0 / MagnetWireRecipe.SPOOLS)).copyWithCount(MagnetWireRecipe.SPOOLS)))
                .cond("magnet_wire").build());
        for (Making kind : Making.values()) {
            Making.Recipe recipe = kind.nearest(usual(kind));
            ProcessEntry.Builder entry = ProcessEntry.of(ProcessCategory.CIRCUITS, "make_" + kind.getSerializedName());
            for (Making.Cost cost : kind.cost(recipe)) {
                List<ItemStack> any = new ArrayList<>();
                for (ItemStack stack : Ingredient.of(cost.tag()).getItems()) any.add(stack.copyWithCount(cost.count()));
                if (!any.isEmpty()) entry.in(Stacks.slot(any));
            }
            entries.add(entry.out(Stacks.slot(kind.stack(recipe, 1))).cond("bench_made").build());
        }
        ItemStack traced = new ItemStack(CircuitModule.COPPER_CLAD_BOARD.get()), etched = new ItemStack(CircuitModule.PRINTED_BOARD.get());
        Board drawn = Board.empty(Board.Kind.COPPER_CLAD).withWire(0, 1);
        traced.set(CircuitModule.BOARD.get(), drawn);
        etched.set(CircuitModule.BOARD.get(), new Board(Board.Kind.PRINTED, drawn.volts(), List.of(), drawn.wires()));
        entries.add(ProcessEntry.of(ProcessCategory.CIRCUITS, "etching").in(Stacks.slot(traced))
                .in(Slot.of(StackRef.liquid(Solution.of(500, Etching.FERRIC_CHLORIDE, 1)))).out(Stacks.slot(etched))
                .cond("etching", Arg.num(Etching.WEAKEST, 1)).reaction(Etching.COPPER_ETCHING.id()).build());
        return entries;
    }

    private CircuitProcesses() {}
}
