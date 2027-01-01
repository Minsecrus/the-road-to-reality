package com.trtr.process;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.ChargeLook.Kind;
import com.trtr.process.ChargeLook.Shape;
import org.junit.jupiter.api.Test;

/**
 * 揭开盖能不能分清 docs/056 的几步：绿矿、烧黑没还原、出了铜粒、化成液面、化过又凝住。用真的炉子模型一秒一秒烧出来。
 * 顺手把每一步画的块写到 build/looks/charges.json，scripts/render_furnace_looks.py 照它拼对照图。
 */
class ChargeLookTest {
    private final FurnaceParams params = FurnaceParams.crucibleFurnace();
    private final Map<String, String> pictures = new LinkedHashMap<>();

    /** 一座坩埚炉：火膛四块木炭，合着盖。 */
    private final class Fire {
        final FurnaceModel furnace = new FurnaceModel();
        final Crucible crucible = new Crucible(furnace);

        Fire(Mixture ore, int count, int charcoal) {
            for (int i = 0; i < count; i++) assertTrue(crucible.add(ore));
            if (charcoal > 0) assertTrue(crucible.add(Mixture.of(293, TRTRSubstances.CARBON, 10.0 * charcoal)));
        }

        Fire preheat() {
            for (int i = 0; i < 16; i++) furnace.addFuel(FurnaceFuel.CHARCOAL, params);
            assertTrue(furnace.ignite());
            return run(120);
        }

        Fire run(int seconds) {
            for (int i = 0; i < seconds; i++) {
                furnace.step(params, false);
                crucible.noteMelt(furnace.temperature());
            }
            return this;
        }

        Fire blow(int seconds) {
            for (int i = 0; i < seconds; i += 5) {
                furnace.pump();
                run(5);
            }
            return this;
        }

        Fire coolTo(double kelvin) {
            furnace.extinguish();
            while (furnace.temperature() > kelvin) run(1);
            return this;
        }

        ChargeLook look() {
            return ChargeLook.of(crucible, furnace.temperature());
        }

        /** 记下这一步的画面，返回图样。 */
        ChargeLook shoot(String name) {
            ChargeLook look = look();
            assertEquals(look, ChargeLook.decode(look.encode()), "the client is sent the same picture");
            int heat = SensoryCues.heatStep(furnace.temperature());
            StringBuilder out = new StringBuilder("{\"kelvin\":" + Math.round(furnace.temperature()) + ",\"heat\":" + heat
                    + ",\"kind\":\"" + look.kind() + "\",\"level\":" + look.level() + ",\"lit\":" + furnace.isLit() + ",\"boxes\":[");
            for (ChargeLook.Box box : look.boxes(heat)) {
                if (out.charAt(out.length() - 1) != '[') out.append(',');
                out.append("{\"from\":[" + box.x0() + "," + box.y0() + "," + box.z0() + "],\"to\":[" + box.x1() + "," + box.y1() + "," + box.z1()
                        + "],\"texture\":\"" + box.texture() + "\",\"tint\":" + box.tint() + ",\"glow\":" + box.glow() + ",\"u\":" + box.u()
                        + ",\"v\":" + box.v() + ",\"texels\":" + box.texels() + ",\"top\":" + box.topOnly() + "}");
            }
            pictures.put(name, out.append("]}").toString());
            return look;
        }
    }

    private static boolean holds(ChargeLook look, Shape shape) {
        return look.grains().stream().anyMatch(grain -> grain.shape() == shape);
    }

    private static boolean green(ChargeLook look) {
        return look.grains().stream().anyMatch(grain -> (grain.tint() >> 8 & 255) > (grain.tint() >> 16 & 255) + 40);
    }

    @Test
    void everyStepOfTheFirstCopperLooksDifferent() throws IOException {
        Mixture ore = Ores.malachite(Ores.Grade.MEDIUM);
        assertEquals(Kind.EMPTY, new Fire(ore, 0, 0).shoot("empty").kind());

        ChargeLook charged = new Fire(ore, 2, 1).shoot("ore");
        assertTrue(charged.kind() == Kind.LOOSE && green(charged) && holds(charged, Shape.COAL) && !holds(charged, Shape.BEAD), charged.toString());

        // 没拌炭：烧到化得开铜的温度也只是黑的。
        Fire bare = new Fire(ore, 2, 0).preheat().blow(120);
        ChargeLook black = bare.shoot("black_hot");
        assertTrue(black.kind() == Kind.LOOSE && !green(black) && !holds(black, Shape.BEAD), black.toString());
        bare.coolTo(300).shoot("black_cold");

        // 拌了炭，没鼓风：铜粒出来了，还各是各的。
        Fire fire = new Fire(ore, 4, 2).preheat();
        ChargeLook beads = fire.shoot("beads_hot");
        assertTrue(beads.kind() == Kind.LOOSE && holds(beads, Shape.BEAD) && !green(beads) && fire.crucible.onceMolten() == 0, beads.toString());
        new Fire(ore, 4, 2).preheat().coolTo(300).shoot("beads_cold");

        ChargeLook melt = fire.blow(120).shoot("melt_4");
        assertEquals(Kind.MELT, melt.kind());
        ChargeLook low = new Fire(ore, 1, 1).preheat().blow(120).shoot("melt_1");
        ChargeLook full = new Fire(OreDressing.wash(ore), 10, 5).preheat().blow(120).shoot("melt_10");
        assertTrue(low.kind() == Kind.MELT && low.level() < melt.level() && melt.level() < full.level(), "the level follows the metal");

        // 离开一会儿回来，凝住了：看得出化过；浇掉的跟着减，加新料不清零，铲走清零。
        fire.crucible.pour(10);
        double left = fire.crucible.metal().totalMoles();
        assertEquals(Kind.FROZEN, fire.coolTo(1250).shoot("frozen_hot").kind());
        assertEquals(Kind.FROZEN, fire.coolTo(300).shoot("frozen_cold").kind());
        assertEquals(left, fire.crucible.onceMolten(), 1e-9);
        assertTrue(fire.crucible.add(Mixture.of(293, TRTRSubstances.COPPER, 10)) && fire.crucible.add(ore));
        ChargeLook topped = fire.shoot("frozen_topped_up");
        assertTrue(topped.kind() == Kind.FROZEN && holds(topped, Shape.BEAD) && green(topped), topped.toString());
        assertEquals(left, fire.crucible.onceMolten(), 1e-9);
        fire.crucible.dump();
        assertTrue(fire.crucible.onceMolten() == 0 && fire.look().kind() == Kind.EMPTY);

        Path file = Path.of("build", "looks", "charges.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\n" + String.join(",\n", pictures.entrySet().stream().map(entry -> "\"" + entry.getKey() + "\": " + entry.getValue()).toList()) + "\n}\n");
    }
}
