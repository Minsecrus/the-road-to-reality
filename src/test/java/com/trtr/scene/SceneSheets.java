package com.trtr.scene;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

/**
 * 不开客户端就把机器界面的画面画成图片来看：每个名字一张 build/scenes/名字.png，放大三倍。
 * <pre>java -cp "build/classes/java/main;build/classes/java/test" com.trtr.scene.SceneSheets [名字…]</pre>
 * 画面类只用 JDK 就是为了这个。
 */
public final class SceneSheets {
    private static final Map<String, Consumer<SceneCanvas>> SHEETS = new LinkedHashMap<>();

    static {
        SHEETS.put("kit", c -> {
            c.push();
            c.translate(-8, 0);
            SceneArt.workshop(c);
            c.pop();
            SceneArt.fire(c, 1.3, true);
            SceneArt.vessel(c, 60, 40, 15, Pal.RAW, true);
            SceneArt.vessel(c, 100, 40, 15, Pal.hot(Pal.FIRED, 1250), true);
            SceneArt.bar(c, 20, 110, 42, 10, Pal.FIRED);
            SceneArt.blade(c, 20, 90, 70, 8, Pal.COPPER);
            SceneArt.axeHead(c, 90, 100, 30, 8, Pal.COPPER);
            SceneArt.log(c, 20, 130, 58, 7);
            SceneArt.smoke(c, 2, 250, 60, false, 7);
            SceneArt.fireScale(c, 0, 280, 10, 138, 1120, 1190, 1250);
            SceneArt.fireScale(c, 0, 315, 10, 138, 1200, 1320, 1050);
        });
        kiln();
    }

    // ---- 陶窑

    private static void kiln() {
        var jar = KilnScene.Look.raw(KilnScene.Shape.JAR);
        var clay = KilnScene.Look.raw(KilnScene.Shape.BRICKS);
        var brick = KilnScene.Look.fired(KilnScene.Shape.BRICKS);
        var mold = KilnScene.Look.raw(KilnScene.Shape.MOLD_SWORD);
        var pot = KilnScene.Look.raw(KilnScene.Shape.CRUCIBLE);
        List<KilnScene.Ware> green = Arrays.asList(new KilnScene.Ware(jar, KilnScene.Look.fired(KilnScene.Shape.JAR), 0, 2, false),
                new KilnScene.Ware(clay, brick, 0, 16, false), new KilnScene.Ware(mold, KilnScene.Look.fired(KilnScene.Shape.MOLD_SWORD), 0, 1, false), null);
        SHEETS.put("kiln_short_of_fuel", c -> KilnScene.paint(c, new KilnScene.View(293, false, false, 0, 0, .9, 0, 1, KilnScene.NO_DAMPER,
                green, KilnScene.Look.raw(KilnScene.Shape.MOLD_INGOT), 3, -1, 2, true, new double[] {1050}, 1120, false), 1.3));
        SHEETS.put("kiln_too_cool", c -> {
            KilnScene.paint(c, new KilnScene.View(420, false, false, 3, 0, 1.3, 1, 1, 2,
                    Arrays.asList(new KilnScene.Ware(pot, KilnScene.Look.fired(KilnScene.Shape.CRUCIBLE), 0, 2, false), null, null, null), null, -1, -1,
                    0, true, new double[] {1250}, 1187, true), .3);
            KilnScene.damperArrows(c, 2);
        });
        SHEETS.put("kiln_firing", c -> KilnScene.paint(c, new KilnScene.View(1210, true, true, 1, 2, .5, 2, 1, 2,
                Arrays.asList(new KilnScene.Ware(jar, KilnScene.Look.fired(KilnScene.Shape.JAR), .5, 2, false), new KilnScene.Ware(clay, brick, .8, 16, false),
                        new KilnScene.Ware(KilnScene.Look.raw(KilnScene.Shape.MOLD_AXE), KilnScene.Look.fired(KilnScene.Shape.MOLD_AXE), .3, 1, false),
                        new KilnScene.Ware(KilnScene.Look.picture(picture("raw_crock")), KilnScene.Look.picture(picture("crock")), .5, 3, false)),
                null, -1, -1, 0, true, new double[] {1050}, 1290, false), 2));
        SHEETS.put("kiln_smothered", c -> KilnScene.paint(c, new KilnScene.View(1050, true, false, 4, 0, .5, 3, .35, 0,
                Arrays.asList(new KilnScene.Ware(KilnScene.Look.picture(picture("raw_hoe_mold")), KilnScene.Look.picture(picture("hoe_mold")), .5, 1, false), null,
                        new KilnScene.Ware(KilnScene.Look.picture(picture("tint/crushed_ore")), null, 0, 12, false), null),
                null, -1, -1, 0, true, new double[] {700, 1050}, 1090, false), 2));
        SHEETS.put("kiln_done_hot", c -> KilnScene.paint(c, new KilnScene.View(1010, false, false, 0, 0, 1.6, 0, 1.25, 3,
                Arrays.asList(new KilnScene.Ware(KilnScene.Look.fired(KilnScene.Shape.JAR), null, 0, 2, false), new KilnScene.Ware(brick, null, 0, 16, true), null, null),
                null, -1, 2, 0, true, new double[] {}, 0, false), 2));
        SHEETS.put("kiln_done_cold", c -> KilnScene.paint(c, new KilnScene.View(320, false, false, 0, 1, .2, 0, 1.25, 1,
                Arrays.asList(new KilnScene.Ware(KilnScene.Look.fired(KilnScene.Shape.JAR), null, 0, 2, false), new KilnScene.Ware(brick, null, 0, 16, false),
                        new KilnScene.Ware(KilnScene.Look.fired(KilnScene.Shape.MOLD_INGOT), null, 0, 16, false), new KilnScene.Ware(KilnScene.Look.fired(KilnScene.Shape.CRUCIBLE), null, 0, 1, false)),
                null, -1, -1, 0, true, new double[] {}, 1300, false), 2));
    }

    /** 物品贴图的 16×16 像素，和客户端从图集里取到的一样。 */
    private static int[] picture(String item) {
        try {
            BufferedImage image = ImageIO.read(Path.of("src/main/resources/assets/trtr/textures/item", item + ".png").toFile());
            return image.getRGB(0, 0, 16, 16, null, 0, 16);
        } catch (IOException error) {
            throw new java.io.UncheckedIOException(error);
        }
    }

    public static void main(String[] names) throws IOException {
        for (String name : names.length == 0 ? SHEETS.keySet().toArray(String[]::new) : names) {
            SceneCanvas canvas = new SceneCanvas();
            SHEETS.get(name).accept(canvas);
            int zoom = 3;
            BufferedImage image = new BufferedImage(canvas.width * zoom, canvas.height * zoom, BufferedImage.TYPE_INT_RGB);
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, canvas.pixels[y / zoom * canvas.width + x / zoom]);
            Path file = Files.createDirectories(Path.of("build", "scenes")).resolve(name + ".png");
            ImageIO.write(image, "png", file.toFile());
            System.out.println(file.toAbsolutePath());
        }
    }

    private SceneSheets() {}
}
