package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.TransformerCoilBlockEntity;
import com.trtr.grid.GridModule;
import com.trtr.grid.LineData;
import com.trtr.grid.LineSpan;
import com.trtr.grid.OilBreakerBlockEntity;
import net.minecraft.world.item.ItemStack;

/** Overhead lines in the hall of alternating current: one that carries power from a turbine to its lamps, one that lies on the ground, one that rings when it breaks. */
final class PowerLineRigs {
    private static final Mixture COPPER = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, Compositions.INGOT_MOL);

    private static ItemStack coils(int count) {
        return Compositions.with(GridModule.CONDUCTOR_COIL.get(), COPPER).copyWithCount(count);
    }

    /** A mast of the given height with its crossarm and layers of insulators, put up from the ground. */
    private static void support(Rig rig, int x, int z, int height, String mast, String head, int layers) {
        for (int y = 0; y < height; y++) rig.set(x, y, z, mast + "[foot=" + (y == 0) + "]");
        rig.set(x, height, z, head);
        for (int layer = 0; layer < layers; layer++) rig.use(x, height, z, rig.stack("porcelain_insulator", 3), UP);
    }

    private static void bushing(Rig rig, int x, int y, int z, int layers) {
        rig.set(x, y, z, "line_bushing[facing=up]");
        for (int layer = 0; layer < layers; layer++) rig.use(x, y, z, rig.stack("porcelain_insulator"), UP);
    }

    private static void string(Rig rig, ItemStack line, int x0, int y0, int z0, int x1, int y1, int z1) {
        rig.use(x1, y1, z1, rig.use(x0, y0, z0, line, UP), UP);
    }

    /** Two coils side by side, cores together, the first at x: the west one with so many wires, the east one with so many. */
    private static void transformer(Rig rig, int x, int y, int z, int west, int east) {
        rig.set(x, y, z, "transformer_coil[facing=west]");
        rig.set(x + 1, y, z, "transformer_coil[facing=east]");
        ((TransformerCoilBlockEntity) rig.be(x, y, z)).wind(west, COPPER.scaled(0.125));
        ((TransformerCoilBlockEntity) rig.be(x + 1, y, z)).wind(east, COPPER.scaled(0.125));
    }

    static void register() {
        add(Hall.GRID, "power_line", 43, 10, rig -> {
            // Turbine and alternator at 110 V, up to 2200 V, breaker, bushing, pole, tower, bushing, down again, lamps.
            // The high-voltage ends stand on plinths: nobody walks into them.
            rig.turbine(1, 8, 4);
            rig.set(1, 0, 7, "iron_shaft[axis=z]");
            rig.set(1, 0, 6, "alternator");
            for (int y = 1; y <= 3; y++) rig.wire(1, y, 6, "overhead_wire");
            rig.fill(2, 0, 6, 5, 2, 6, "minecraft:stone_bricks");
            transformer(rig, 2, 3, 6, 2, 40);
            rig.set(4, 3, 6, "oil_circuit_breaker[facing=north]");
            rig.use(4, 3, 6, rig.stack("plant_oil", OilBreakerBlockEntity.OIL), UP);
            bushing(rig, 5, 3, 6, 3);
            support(rig, 12, 3, 5, "utility_pole", "pole_crossarm", 3);
            support(rig, 28, 3, 8, "lattice_mast", "tower_crossarm", 4);
            rig.fill(36, 0, 4, 38, 2, 4, "minecraft:stone_bricks");
            bushing(rig, 36, 3, 4, 3);
            string(rig, coils(16), 5, 3, 6, 12, 5, 3);
            string(rig, coils(16), 12, 5, 3, 28, 8, 3);
            string(rig, coils(16), 28, 8, 3, 36, 3, 4);
            string(rig, rig.stack("wire_rope", 4), 12, 5, 3, 28, 8, 3);
            transformer(rig, 37, 3, 4, 40, 2);
            for (int y = 1; y <= 3; y++) rig.wire(39, y, 4, "overhead_wire");
            for (int x = 39; x <= 41; x++) {
                rig.wire(x, 0, 4, "overhead_wire");
                rig.set(x, 0, 5, "arc_lamp");
            }
            rig.wire(39, 0, 3, "voltmeter");
            rig.set(41, 0, 3, "incandescent_lamp");
            OilBreakerBlockEntity breaker = rig.be(4, 3, 6);
            rig.check(breaker.command() == null, "the breaker does not close: " + breaker.status().getString());
            rig.supply("utility_pole", 16);
            rig.supply("pole_crossarm", 4);
            rig.supply("lattice_mast", 16);
            rig.supply("tower_crossarm", 2);
            rig.supply("line_bushing", 4);
            rig.supply("porcelain_insulator", 64);
            rig.supply(coils(32));
            rig.supply("wire_rope", 8);
            rig.supply("plant_oil", 8);
        });
        add(Hall.GRID, "fallen_line", 16, 4, rig -> {
            // Ice has brought this one down: a coil of the same copper splices it.
            support(rig, 1, 2, 4, "utility_pole", "pole_crossarm", 1);
            support(rig, 14, 2, 4, "utility_pole", "pole_crossarm", 1);
            string(rig, coils(2), 1, 4, 2, 14, 4, 2);
            LineData data = LineData.get(rig.stage.level);
            var spans = data.support(rig.p(1, 4, 2)).spans();
            rig.check(spans.size() == 1, "the span was not strung");
            data.fall(spans.getFirst(), LineSpan.Down.ICE);
            rig.supply(coils(2));
            rig.supply("minecraft:stick", 1);
        });
        add(Hall.GRID, "line_alarm", 24, 7, rig -> {
            // The far telegraph on the right holds its key down; while the near one hears it the torch stays out. Where one can walk
            // the current runs in cable: bare wire would shock. The battery alone would last five hours, so a wheel and a dynamo top it up.
            support(rig, 9, 2, 4, "utility_pole", "pole_crossarm", 1);
            support(rig, 21, 2, 4, "utility_pole", "pole_crossarm", 1);
            string(rig, coils(2), 9, 4, 2, 21, 4, 2);
            rig.check(LineData.get(rig.stage.level).support(rig.p(9, 4, 2)).spans().size() == 1, "the span was not strung");
            for (int y = 0; y <= 4; y++) rig.wire(8, y, 2, "insulated_cable");
            for (int y = 1; y <= 4; y++) rig.wire(22, y, 2, "insulated_cable");
            rig.set(22, 0, 2, "telegraph");
            rig.<ApplianceBlockEntity>be(22, 0, 2).setKey(true);
            rig.wire(7, 0, 2, "knife_switch[open=false]");
            rig.set(6, 0, 2, "lead_acid_battery");
            BatteryBlockEntity battery = rig.be(6, 0, 2);
            battery.fill();
            battery.setStoredJoules(battery.capacityJoules());
            rig.wheel(6, 5, 2);
            rig.set(6, 0, 4, "gearbox[axis=z,ratio=5]");
            rig.set(7, 0, 4, "dynamo[facing=south]");
            rig.wire(7, 0, 3, "insulated_cable");
            rig.set(5, 0, 2, "telegraph");
            rig.set(3, 0, 2, "minecraft:stone");
            FinalRigs.dust(rig, new int[][] {{4, 0, 2}});
            rig.set(2, 0, 2, "minecraft:redstone_wall_torch[facing=west]");
            rig.set(1, 0, 2, "minecraft:bell");
            rig.supply("telegraph", 2);
            rig.supply("knife_switch", 1);
            rig.supply("minecraft:redstone", 4);
            rig.supply("minecraft:redstone_torch", 1);
            rig.supply("minecraft:bell", 1);
            rig.supply("utility_pole", 8);
            rig.supply("pole_crossarm", 2);
            rig.supply("porcelain_insulator", 4);
            rig.supply(coils(2));
        });
    }

    private PowerLineRigs() {}
}
