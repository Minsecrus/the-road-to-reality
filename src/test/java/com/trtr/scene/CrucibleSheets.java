package com.trtr.scene;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.trtr.scene.CrucibleScene.Blower;
import com.trtr.scene.CrucibleScene.Die;
import com.trtr.scene.CrucibleScene.Hearth;
import com.trtr.scene.CrucibleScene.Pot;
import com.trtr.scene.CrucibleScene.Stuff;
import com.trtr.scene.CrucibleScene.View;

/** 坩埚炉的关键状态：四份中品位碎矿一路炼下来，再加几样容易认错的。 */
final class CrucibleSheets {
    // The colours ChargeLook.parts gives these charges: white gangue takes on the malachite, then the soot.
    private static final Stuff GANGUE = stone(0x98c8a8, 49.6, true), GREEN = stone(0x289868, 48, false), BLACKENED = stone(0x383838, 50, true),
            BLACK = stone(0x383838, 23, false), SOOTY = stone(0x988888, 49.6, true), COAL = new Stuff(Pal.COAL, 26, true, false);
    private static final int[] TIN = CrucibleScene.five(0xd9dde0), LEAD = CrucibleScene.five(0x6c7078), MATTE = CrucibleScene.five(0x5a4e48), BRONZE = CrucibleScene.five(0xcda074);

    private static Stuff stone(int rgb, double amount, boolean gangue) {
        return new Stuff(CrucibleScene.four(rgb), amount, false, gangue);
    }

    private static Pot pot(List<Stuff> charge, double full, double slag, double metal, double melted, boolean molten, int[] five, int room) {
        return new Pot(true, false, 20, full, charge, slag, metal, melted, molten, five, false, room, false);
    }

    private static Hearth hearth(boolean lit, boolean blown, int coal, int shortOf) {
        return new Hearth(lit, blown, coal, 0, shortOf, false, 0, 0);
    }

    private static Die mold(String shape) {
        return new Die(shape, true, false, 0, null, 0, false, null, 0, 0, false);
    }

    private static Die aimed(String shape, double sure, double most) {
        return new Die(shape, true, false, .4, null, 0, false, Pal.COPPER, Math.min(1, sure), Math.min(1, most), sure == most);
    }

    private static Die cast(String shape, int[] metal, double setting, boolean pouring, boolean mold) {
        return new Die(shape, mold, false, .9, metal, setting, pouring, null, 0, 0, false);
    }

    private static void sheet(Map<String, Consumer<SceneCanvas>> sheets, String name, double kelvin, Pot pot, Hearth hearth, double squeeze, boolean press,
            double reach, Die... dies) {
        sheets.put("crucible_" + name, c -> CrucibleScene.paint(c, 1.3, new View(kelvin, pot, hearth, squeeze < 0 ? Blower.NONE : Blower.HAND, Math.max(0, squeeze), press, reach, 1358, List.of(dies))));
    }

    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        Die sword = mold("sword"), axe = mold("axe"), ingot = mold("ingot");
        sheet(sheets, "raw", 293, pot(List.of(GANGUE, GREEN), .44, 69, 0, 0, false, Pal.COPPER, 2), hearth(false, false, 1, 6), 0, false, 1239, sword, axe, Die.EMPTY);
        sheet(sheets, "black", 1268, pot(List.of(BLACKENED, BLACK), .55, 89, 0, 0, false, Pal.COPPER, 2), hearth(true, false, 3, 0), 0, false, 1278, sword, axe, ingot);
        sheet(sheets, "beads", 1268, pot(List.of(SOOTY, COAL), .6, 49, 40, 0, false, Pal.COPPER, 0), hearth(true, false, 3, 0), 0, true, 1278,
                aimed("sword", 1, 1.2), aimed("axe", .9, 1.1), ingot);
        sheet(sheets, "molten", 1500, pot(List.of(SOOTY), .55, 49, 40, 40, true, Pal.COPPER, 0), hearth(true, true, 3, 0), .4, false, 1543,
                cast("sword", Pal.COPPER, 1, true, true), aimed("axe", .5, .5), cast("ingot", Pal.COPPER, .4, false, true));
        sheet(sheets, "cake", 700, pot(List.of(SOOTY), .55, 49, 40, 40, false, Pal.COPPER, 0), hearth(false, false, 0, 1), -1, false, 0,
                cast("sword", Pal.COPPER, 0, false, true), axe, cast("ingot", Pal.COPPER, 0, false, false));
        sheet(sheets, "half_cake", 1250, pot(List.of(SOOTY, GREEN, BLACK), .6, 30, 30, 15, false, Pal.COPPER, 1), hearth(true, false, 8, 0), 0, false, 1278,
                mold("pickaxe"), mold("shovel"), mold("hoe"));
        Pot shut = new Pot(false, false, 4, .5, List.of(), 0, 0, 0, false, Pal.COPPER, false, 0, false);
        sheets.put("crucible_shut", c -> CrucibleScene.paint(c, 1.3, new View(1420, shut, new Hearth(true, true, 4, 3, 0, false, 1.2, 0), Blower.SHAFT, .5, false, 1543, 1358,
                List.of(mold("knife"), mold("bell"), mold("plate")))));
        sheet(sheets, "tin", 720, pot(List.of(), .3, 2, 45, 45, true, TIN, 0), new Hearth(true, false, 0, 3, 1, true, .4, 0), 0, false, 1181,
                cast("ingot", TIN, 1, true, true), cast("knife", LEAD, 0, false, true), cast("bell", BRONZE, 0, false, false));
        sheet(sheets, "matte", 1380, pot(List.of(SOOTY), .5, 40, 30, 0, false, MATTE, 0), hearth(true, false, 2, 0), 0, false, 1278, sword, axe, ingot);
        Pot brim = new Pot(true, true, 0, 1, List.of(GANGUE, stone(0x3b2f2a, 50, false), COAL), 120, 0, 0, false, Pal.COPPER, true, 0, false);
        sheets.put("crucible_brim", c -> CrucibleScene.paint(c, 1.3, new View(293, brim, hearth(false, false, 4, 0), Blower.TREADLE, 0, false, 1100, 1358, List.of(sword, axe, ingot))));
    }

    private CrucibleSheets() {}
}
