package com.trtr.scene;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import com.trtr.scene.KilnScene.Look;
import com.trtr.scene.KilnScene.Shape;
import com.trtr.scene.KilnScene.View;
import com.trtr.scene.KilnScene.Ware;

/** 陶窑的关键状态，从冷窑缺柴到凉透。 */
final class KilnSheets {
    static void register(Map<String, Consumer<SceneCanvas>> sheets) {
        Look jar = Look.raw(Shape.JAR), fired = Look.fired(Shape.JAR), clay = Look.raw(Shape.BRICKS), brick = Look.fired(Shape.BRICKS);
        sheets.put("kiln_short_of_fuel", c -> KilnScene.paint(c, new View(293, false, false, 0, 0, .9, 0, 1, KilnScene.NO_DAMPER,
                Arrays.asList(new Ware(jar, fired, 0, 2, false), new Ware(clay, brick, 0, 16, false), new Ware(Look.mold("sword", false), Look.mold("sword", true), 0, 1, false), null),
                Look.mold("ingot", false), 3, -1, 2, true, new double[] {1050}, 1120, false), 1.3));
        sheets.put("kiln_too_cool", c -> KilnScene.paint(c, new View(420, false, false, 3, 0, 1.3, 1, 1, 2,
                Arrays.asList(new Ware(Look.raw(Shape.CRUCIBLE), Look.fired(Shape.CRUCIBLE), 0, 2, false), null, null, null), null, -1, -1,
                0, true, new double[] {1250}, 1187, true), .3));
        sheets.put("kiln_firing", c -> KilnScene.paint(c, new View(1210, true, true, 1, 2, .5, 2, 1, 2,
                Arrays.asList(new Ware(jar, fired, .5, 2, false), new Ware(clay, brick, .8, 16, false), new Ware(Look.mold("axe", false), Look.mold("axe", true), .3, 1, false),
                        new Ware(picture("raw_crock"), picture("crock"), .5, 3, false)),
                null, -1, -1, 0, true, new double[] {1050}, 1290, false), 2));
        sheets.put("kiln_no_air", c -> {
            KilnScene.paint(c, new View(1050, true, false, 4, 0, .5, 3, .35, 0, Arrays.asList(new Ware(Look.mold("hoe", false), Look.mold("hoe", true), .5, 1, false), null,
                    new Ware(picture("raw_steamer"), picture("steamer"), 0, 12, false), null), null, -1, -1, 0, true, new double[] {700, 1050}, 1090, false), 2);
            KilnScene.damperArrows(c, 0);
        });
        sheets.put("kiln_done_hot", c -> KilnScene.paint(c, new View(1010, false, false, 0, 0, 1.6, 0, 1.25, 3,
                Arrays.asList(new Ware(fired, null, 0, 2, false), new Ware(brick, null, 0, 16, true), null, null), null, -1, 2, 0, true, new double[] {}, 0, false), 2));
        sheets.put("kiln_done_cold", c -> KilnScene.paint(c, new View(320, false, false, 0, 1, .2, 0, 1.25, 1,
                Arrays.asList(new Ware(fired, null, 0, 2, false), new Ware(brick, null, 0, 16, false), new Ware(Look.mold("ingot", true), null, 0, 16, false),
                        new Ware(Look.fired(Shape.CRUCIBLE), null, 0, 1, false)), null, -1, -1, 0, true, new double[] {}, 1300, false), 2));
    }

    /** 物品贴图的 16×16 像素，和客户端从图集里取到的一样。 */
    private static Look picture(String item) {
        try {
            BufferedImage image = ImageIO.read(Path.of("src/main/resources/assets/trtr/textures/item", item + ".png").toFile());
            return Look.picture(image.getRGB(0, 0, 16, 16, null, 0, 16));
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    private KilnSheets() {}
}
