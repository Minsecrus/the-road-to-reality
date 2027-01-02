package com.trtr.steel;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.Set;

import javax.imageio.ImageIO;

import com.trtr.process.Residuals.Sign;
import com.trtr.process.Residuals.Stream;

/** 不开客户端看火花：三格外的人看见的那么大，一行一种，存成 build/scenes/sparks.png。 */
public final class SparkSheets {
    /** 一格合多少像素：三格外、竖着七十度的视野、七百二十行。 */
    private static final double SCALE = 170;

    public static void main(String[] args) throws IOException {
        Object[][] rows = {{Stream.SMOOTH, Set.of()}, {Stream.FORKED, Set.of()}, {Stream.BURSTING, Set.of()}, {Stream.CAST, Set.of()}, {Stream.BURSTING, Set.of(Sign.TUNGSTEN)},
                {Stream.FORKED, Set.of(Sign.CHROMIUM, Sign.NICKEL)}, {Stream.BURSTING, Set.of(Sign.MANGANESE)}, {Stream.FORKED, Set.of(Sign.MOLYBDENUM)}, {Stream.SMOOTH, Set.of(Sign.SILICON)}};
        int high = 150, wide = 420;
        BufferedImage sheet = new BufferedImage(3 * wide, 3 * high, BufferedImage.TYPE_INT_RGB);
        Graphics2D pen = sheet.createGraphics();
        pen.setColor(new Color(0x787468));
        pen.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        for (int row = 0; row < rows.length; row++) {
            int left = row % 3 * wide, top = row / 3 * high, now = 20;
            pen.setColor(Color.BLACK);
            pen.drawString(rows[row][0] + " " + rows[row][1], left + 6, top + 14);
            @SuppressWarnings("unchecked") Set<Sign> signs = (Set<Sign>) rows[row][1];
            Random random = new Random(7);
            for (int tick = 0; tick <= now; tick++) {
                for (int i = 0; i < SparkPicture.perTick(signs); i++) {
                    for (SparkPicture.Dot dot : SparkPicture.streak((Stream) rows[row][0], signs, random)) {
                        int age = now - tick;
                        if (age < dot.after() || age >= dot.after() + dot.lasts()) continue;
                        int size = (int) Math.max(1, Math.round(dot.size() * SCALE));
                        pen.setColor(new Color(dot.color()));
                        pen.fillRect((int) (left + 20 + dot.along() * SCALE), (int) (top + high / 2.0 - dot.up() * SCALE), size, size);
                    }
                }
            }
        }
        Path out = Path.of("build/scenes/sparks.png");
        Files.createDirectories(out.getParent());
        ImageIO.write(sheet, "png", out.toFile());
    }

    private SparkSheets() {}
}
