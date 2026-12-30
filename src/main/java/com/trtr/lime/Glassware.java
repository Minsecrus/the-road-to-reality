package com.trtr.lime;

import java.util.Locale;
import java.util.function.Supplier;

import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.process.GlassRules;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 玻璃制品（docs/013）：形状表，以及"刚吹成 → 退火"的物品变换。 */
public final class Glassware {
    public static final int PANES_PER_CYLINDER = 4;

    public enum Shape {
        BOTTLE(() -> Items.GLASS_BOTTLE),
        FLASK(() -> LimeModule.GLASS_FLASK.get()),
        RETORT(() -> LimeModule.GLASS_RETORT.get()),
        TUBE(() -> LimeModule.GLASS_TUBE.get()),
        LENS(() -> LimeModule.GLASS_LENS.get()),
        LAMP_CHIMNEY(() -> LimeModule.LAMP_CHIMNEY.get()),
        /** 圆筒：退火窑里摊平成窗玻璃。 */
        CYLINDER(() -> LimeModule.GLASS_CYLINDER.get());

        private final Supplier<Item> item;

        Shape(Supplier<Item> item) {
            this.item = item;
        }

        public Item item() {
            return item.get();
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public Shape next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** 刚吹成的制品：带玻璃成分、壁厚，未退火。 */
    public static ItemStack blown(Shape shape, Mixture glass, GlassRules.Wall wall) {
        ItemStack stack = Compositions.with(shape.item(), glass);
        stack.set(LimeModule.UNANNEALED.get(), true);
        stack.set(LimeModule.GLASS_WALL.get(), wall.key());
        return stack;
    }

    public static boolean unannealed(ItemStack stack) {
        return stack.getOrDefault(LimeModule.UNANNEALED.get(), false);
    }

    public static GlassRules.Wall wall(ItemStack stack) {
        String key = stack.get(LimeModule.GLASS_WALL.get());
        for (GlassRules.Wall wall : GlassRules.Wall.values()) {
            if (wall.key().equals(key)) return wall;
        }
        return null;
    }

    /** 带成分的玻璃制品的玻璃；不是玻璃制品返回 null。 */
    public static Mixture glassOf(ItemStack stack) {
        if (stack.get(LimeModule.GLASS_WALL.get()) == null) {
            return null;
        }
        Composition composition = stack.get(TRTRComponents.COMPOSITION.get());
        return composition == null ? null : composition.toMixture();
    }

    /** 退火后的物品。圆筒摊平成原版玻璃板，颜色随含铁量。 */
    public static ItemStack annealed(ItemStack stack) {
        if (stack.is(LimeModule.GLASS_CYLINDER.get())) {
            Mixture glass = Compositions.of(stack);
            Item pane = switch (GlassRules.color(glass)) {
                case GREEN -> Items.GREEN_STAINED_GLASS_PANE;
                case PALE_GREEN -> Items.LIME_STAINED_GLASS_PANE;
                case CLEAR -> Items.GLASS_PANE;
                case PURPLE -> Items.PURPLE_STAINED_GLASS_PANE;
                case RED -> Items.RED_STAINED_GLASS_PANE;
            };
            return new ItemStack(pane, Math.min(pane.getDefaultMaxStackSize(), stack.getCount() * PANES_PER_CYLINDER));
        }
        ItemStack done = stack.copy();
        done.remove(LimeModule.UNANNEALED.get());
        return done;
    }

    private Glassware() {}
}
