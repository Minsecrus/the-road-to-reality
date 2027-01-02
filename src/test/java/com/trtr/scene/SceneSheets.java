package com.trtr.scene;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javax.imageio.ImageIO;

import com.trtr.crafting.MoldClay;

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
        KilnSheets.register(SHEETS);
        PanelSheets.register(SHEETS);
        List<String> styles = List.of("ingot", "pickaxe", "axe", "shovel", "hoe", "knife", "sword", "plate");
        SHEETS.put("mold_empty", c -> MoldScene.paint(c, new MoldScene.View(styles, "ingot", null, null, false, 2)));
        SHEETS.put("mold_press", c -> MoldScene.paint(c, new MoldScene.View(styles, "ingot", new MoldClay(), "sword", false, 1)));
        for (String style : styles) {
            SHEETS.put("mold_fresh_" + style, c -> MoldScene.paint(c, new MoldScene.View(styles, style, new MoldClay(), null, false, 3)));
            MoldClay half = new MoldClay(), done = new MoldClay();
            MoldClayTest.sweep(half, MoldArt.outline(style), 0.5, false, MoldClayTest.GENEROUS);
            MoldClayTest.sweep(done, MoldArt.outline(style), 1, false, MoldClayTest.GENEROUS);
            MoldClayTest.sweep(done, MoldArt.outline(style), 1, true, 0);
            SHEETS.put("mold_half_" + style, c -> MoldScene.paint(c, new MoldScene.View(styles, style, half, null, true, 0)));
            SHEETS.put("mold_done_" + style, c -> MoldScene.paint(c, new MoldScene.View(styles, style, done, null, false, 0)));
        }
        CrucibleSheets.register(SHEETS);
        ShaftSheets.register(SHEETS);
        LimeSheets.register(SHEETS);
        BathSheets.register(SHEETS);
        CellSheets.register(SHEETS);
        PileSheets.register(SHEETS);
        RectifySheets.register(SHEETS);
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
