package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.MaterialProperties;
import com.trtr.component.Compositions;
import com.trtr.haulage.Carried;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 在电工台上现做的元件：玩家拨匝数、线圈粗细、箔片大小，欧姆、亨利、法拉由尺寸算出来。每种元件有一到三个旋钮，
 * 每个旋钮只停在一串现成的值上，所以一张图纸上的元件别人照样做得出来。
 */
public enum Making implements StringRepresentable {
    /** 炭粉和黏土搓成的小棒，两头缠线；炭多阻值小。 */
    RESISTOR(4, new Axis("ohms", preferred(1, 2.2e7))),
    /** 滑动触点的可变电阻。 */
    RHEOSTAT(1, new Axis("ohms", 10, 30, 100, 300, 1e3, 3e3, 1e4, 3e4, 1e5, 3e5, 1e6, 3e6)),
    /** 纱包线绕在纸筒上；套上铁芯，匝数不多也有大电感，挨着的两只共用铁芯就是变压器。 */
    COIL(1, new Axis("turns", turns(5, 12000)), new Axis("former", 3, 5, 8), new Axis("core", 0, 1)),
    /** 滑动触点沿着线圈走，用到多少匝随手调：最早的调谐办法。 */
    SLIDER_COIL(1, new Axis("turns", turns(20, 600)), new Axis("former", 5, 8)),
    /** 两条锡箔夹着蜡纸卷起来。 */
    CAPACITOR(1, new Axis("area", geometric(1, 1e5, 1.5)), new Axis("gap", 0.05, 0.1, 0.2, 0.5, 1, 2)),
    /** 一叠半圆的黄铜片转进另一叠里。 */
    VARIABLE_CAPACITOR(1, new Axis("plates", 3, 5, 7, 9, 13, 17, 23, 29, 43)),
    /** 细线绕满的电磁铁拨一副触点；匝数越多，越小的电流就吸得动。 */
    RELAY(1, new Axis("turns", 1000, 2000, 3000, 5000, 7000, 10000, 15000, 20000));

    /** 一个旋钮：停得住的那些值。 */
    public record Axis(String key, double... values) {
        public double at(int index) {
            return values[Math.clamp(index, 0, values.length - 1)];
        }
    }

    /** 做成的元件是怎么做的：种类和各旋钮的位置。挂在物品上，提示、图纸和共用铁芯都看它。 */
    public record Recipe(Making kind, int a, int b, int c) {
        public static final Codec<Recipe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                StringRepresentable.fromEnum(Making::values).fieldOf("kind").forGetter(Recipe::kind),
                Codec.INT.optionalFieldOf("a", 0).forGetter(Recipe::a), Codec.INT.optionalFieldOf("b", 0).forGetter(Recipe::b),
                Codec.INT.optionalFieldOf("c", 0).forGetter(Recipe::c)).apply(instance, Recipe::new));

        public int knob(int axis) {
            return axis == 0 ? a : axis == 1 ? b : c;
        }

        public Recipe with(int axis, int index) {
            return new Recipe(kind, axis == 0 ? index : a, axis == 1 ? index : b, axis == 2 ? index : c);
        }

        public double value(int axis) {
            return kind.axes[axis].at(knob(axis));
        }

        public boolean ironCore() {
            return kind == COIL && c > 0;
        }

        /** 装进一个按钮编号里：种类 3 位，旋钮 7、4、2 位。 */
        public int packed() {
            return kind.ordinal() | a << 3 | b << 10 | c << 14;
        }

        public static Recipe unpack(int bits) {
            Making kind = values()[Math.min(bits & 7, values().length - 1)];
            return kind.clamped(bits >> 3 & 127, bits >> 10 & 15, bits >> 14 & 3);
        }
    }

    /** 一样材料要几件。 */
    public record Cost(TagKey<Item> tag, int count) {}

    public static final TagKey<Item> WIRE = tag("circuit/magnet_wire"), FORMER = tag("circuit/former"), CORE = tag("circuit/iron_core"),
            FOIL = tag("circuit/foil"), PAPER = tag("circuit/paper"), PLATES = tag("circuit/plates"), CARBON = tag("materials/carbon_filler"),
            BINDER = tag("circuit/binder"), CONTACT = tag("circuit/contact");

    // Winding, cm unless said otherwise. One spool of magnet wire is 30 m of copper 0.3 mm thick, 0.4 mm with its cotton.
    public static final double METRES_PER_SPOOL = 30;
    private static final double PITCH_CM = 0.04;
    private static final double COPPER_OHM_CM = 1.68e-6, WIRE_CM2 = Math.PI * 0.015 * 0.015;
    /** 开口铁芯的有效磁导率：铁丝束，磁路里总有气隙。 */
    private static final double CORE_PERMEABILITY = 300;
    private static final double VACUUM_FARADS_PER_CM = 8.854e-14;
    /** 浸蜡的纸：介电常数 3，长期受得住每毫米一万伏。 */
    private static final double PAPER_PERMITTIVITY = 3, PAPER_VOLTS_PER_MM = 1e4;
    /** 可变电容：半圆片每片 25 cm²，相邻片隔 0.5 mm；空气每毫米三千伏打穿。 */
    private static final double PLATE_CM2 = 25, PLATE_GAP_CM = 0.05, AIR_VOLTS = 1500;
    /** 电磁铁吸动衔铁要的安匝数。 */
    private static final double PULL_AMPERE_TURNS = 15;

    public final int made;
    public final Axis[] axes;

    Making(int made, Axis... axes) {
        this.made = made;
        this.axes = axes;
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trtr", path));
    }

    /** 1、1.5、2.2、3.3、4.7、6.8 各乘十的幂：电阻厂的老规矩。 */
    private static double[] preferred(double from, double to) {
        double[] row = {1, 1.5, 2.2, 3.3, 4.7, 6.8};
        List<Double> all = new ArrayList<>();
        for (double decade = from; decade <= to; decade *= 10) {
            for (double value : row) if (decade * value <= to * 1.001) all.add(decade * value);
        }
        return all.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static double[] geometric(double from, double to, double ratio) {
        List<Double> all = new ArrayList<>();
        for (double value = from; value < to * 1.001; value *= ratio) {
            double unit = Math.pow(10, Math.floor(Math.log10(value)) - 1);
            all.add(Math.rint(value / unit) * unit);
        }
        return all.stream().mapToDouble(Double::doubleValue).toArray();
    }

    private static double[] turns(double from, double to) {
        List<Double> all = new ArrayList<>();
        for (double value = from; value < to * 1.001; value = Math.max(value + 1, value * 1.12)) {
            double unit = value < 100 ? 1 : Math.pow(10, Math.floor(Math.log10(value)) - 1);
            double rounded = Math.rint(value / unit) * unit;
            if (all.isEmpty() || all.getLast() < rounded) all.add(rounded);
        }
        return all.stream().mapToDouble(Double::doubleValue).toArray();
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Recipe clamped(int a, int b, int c) {
        return new Recipe(this, Math.clamp(a, 0, axes[0].values.length - 1), axes.length < 2 ? 0 : Math.clamp(b, 0, axes[1].values.length - 1),
                axes.length < 3 ? 0 : Math.clamp(c, 0, axes[2].values.length - 1));
    }

    /** 旋钮停在最接近这几个数的地方。 */
    public Recipe nearest(double... wanted) {
        int[] at = new int[3];
        for (int axis = 0; axis < axes.length && axis < wanted.length; axis++) {
            double best = Double.MAX_VALUE;
            for (int k = 0; k < axes[axis].values.length; k++) {
                double off = Math.abs(axes[axis].values[k] - wanted[axis]);
                if (off < best) {
                    best = off;
                    at[axis] = k;
                }
            }
        }
        return new Recipe(this, at[0], at[1], at[2]);
    }

    public Item item() {
        return switch (this) {
            case RESISTOR -> CircuitModule.RESISTOR.get();
            case RHEOSTAT -> CircuitModule.RHEOSTAT.get();
            case COIL -> CircuitModule.COIL.get();
            case SLIDER_COIL -> CircuitModule.SLIDER_COIL.get();
            case CAPACITOR -> CircuitModule.CAPACITOR.get();
            case VARIABLE_CAPACITOR -> CircuitModule.VARIABLE_CAPACITOR.get();
            case RELAY -> CircuitModule.RELAY.get();
        };
    }

    // ---- what the sizes come to

    /** 绕好以后多长、多厚：先平绕一层，长到和筒子一样粗就往上叠。 */
    private static double[] winding(double turns, double diameter) {
        double length = Math.min(turns * PITCH_CM, diameter);
        return new double[] {length, turns * PITCH_CM * PITCH_CM / length};
    }

    private static double wireMetres(double turns, double diameter) {
        return turns * Math.PI * (diameter + winding(turns, diameter)[1]) / 100;
    }

    /** 空心线圈，H：Wheeler 1928，准到百分之一。 */
    private static double airHenries(double turns, double diameter) {
        double[] size = winding(turns, diameter);
        double inch = 2.54, radius = (diameter + size[1]) / 2 / inch, length = size[0] / inch, depth = size[1] / inch;
        return 0.8 * radius * radius * turns * turns / (6 * radius + 9 * length + 10 * depth) * 1e-6;
    }

    /** resistance：所用线材的电阻是纯铜的几倍。 */
    public Part part(Recipe recipe, double resistance) {
        return switch (this) {
            case RESISTOR, RHEOSTAT -> new Part(Part.Kind.RESISTOR, recipe.value(0), 0, 0);
            case COIL, SLIDER_COIL -> {
                double turns = recipe.value(0), diameter = recipe.value(1);
                double henries = airHenries(turns, diameter);
                if (recipe.ironCore()) {
                    // The closed iron path: mu0 mu N^2 A / l, the core three quarters of the former, the path five diameters long.
                    double core = 0.75 * diameter, area = Math.PI * core * core / 4;
                    henries = Math.max(henries, 4e-9 * Math.PI * CORE_PERMEABILITY * turns * turns * area / (5 * diameter));
                }
                yield new Part(Part.Kind.INDUCTOR, henries, COPPER_OHM_CM * resistance * 100 * wireMetres(turns, diameter) / WIRE_CM2, 0);
            }
            case CAPACITOR -> new Part(Part.Kind.CAPACITOR, VACUUM_FARADS_PER_CM * PAPER_PERMITTIVITY * recipe.value(0) / (recipe.value(1) / 10),
                    PAPER_VOLTS_PER_MM * recipe.value(1), 0);
            case VARIABLE_CAPACITOR -> new Part(Part.Kind.CAPACITOR, VACUUM_FARADS_PER_CM * PLATE_CM2 * (recipe.value(0) - 1) / PLATE_GAP_CM, AIR_VOLTS, 0);
            case RELAY -> {
                double turns = recipe.value(0);
                // Wire of 0.1 mm on a core of 2 cm: nine times the resistance of a metre of the thick one.
                yield new Part(Part.Kind.RELAY, PULL_AMPERE_TURNS / turns, 9 * COPPER_OHM_CM * resistance * turns * Math.PI * 2.5 / WIRE_CM2, 2e-8 * turns * turns);
            }
        };
    }

    public List<Cost> cost(Recipe recipe) {
        List<Cost> all = new ArrayList<>();
        switch (this) {
            case RESISTOR -> {
                all.add(new Cost(CARBON, 1));
                all.add(new Cost(BINDER, 1));
            }
            case RHEOSTAT -> {
                all.add(new Cost(CARBON, 1));
                all.add(new Cost(BINDER, 1));
                all.add(new Cost(CONTACT, 1));
            }
            case COIL, SLIDER_COIL -> {
                all.add(new Cost(WIRE, (int) Math.ceil(wireMetres(recipe.value(0), recipe.value(1)) / METRES_PER_SPOOL)));
                all.add(new Cost(FORMER, 1));
                if (recipe.ironCore()) all.add(new Cost(CORE, 1));
                if (this == SLIDER_COIL) all.add(new Cost(CONTACT, 1));
            }
            case CAPACITOR -> {
                double square = recipe.value(0) / 1e4;
                all.add(new Cost(FOIL, (int) Math.ceil(2 * square / FOIL_M2)));
                all.add(new Cost(PAPER, (int) Math.ceil(square * recipe.value(1) / 0.05 / PAPER_M2)));
            }
            case VARIABLE_CAPACITOR -> {
                all.add(new Cost(PLATES, (int) Math.ceil(recipe.value(0) / 15)));
                all.add(new Cost(CONTACT, 1));
            }
            case RELAY -> {
                all.add(new Cost(WIRE, (int) Math.ceil(recipe.value(0) * Math.PI * 2.5 / 100 / 9 / METRES_PER_SPOOL)));
                all.add(new Cost(CORE, 1));
                all.add(new Cost(CONTACT, 1));
            }
        }
        return all;
    }

    /** 一张锡箔、一张纸有多大，m²。 */
    private static final double FOIL_M2 = 0.5, PAPER_M2 = 0.25;

    public ItemStack stack(Recipe recipe, double resistance) {
        ItemStack stack = part(recipe, resistance).on(new ItemStack(item(), made));
        stack.set(CircuitModule.MADE.get(), recipe);
        return stack;
    }

    /** 用纯铜线做的一件，展览、测试和图鉴用。 */
    public ItemStack stack(double... wanted) {
        return stack(nearest(wanted), 1).copyWithCount(1);
    }

    // ---- made out of what the player carries

    public static boolean affords(Player player, List<Cost> costs) {
        if (player.hasInfiniteMaterials()) return true;
        for (Cost cost : costs) if (count(player, cost.tag) < cost.count) return false;
        return true;
    }

    public static int count(Player player, TagKey<Item> tag) {
        int found = 0;
        Container carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) if (carried.getItem(slot).is(tag)) found += carried.getItem(slot).getCount();
        return found;
    }

    /** 做一次；材料不够返回空。线圈的电阻看真用掉的线是什么铜。 */
    public ItemStack make(Player player, Recipe recipe) {
        List<Cost> costs = cost(recipe);
        if (!affords(player, costs)) return ItemStack.EMPTY;
        double sum = 0;
        int spools = 0;
        Container carried = Carried.of(player);
        for (Cost cost : costs) {
            int left = player.hasInfiniteMaterials() ? 0 : cost.count;
            for (int slot = 0; slot < carried.getContainerSize() && left > 0; slot++) {
                ItemStack stack = carried.getItem(slot);
                if (!stack.is(cost.tag)) continue;
                int taken = Math.min(left, stack.getCount());
                if (cost.tag == WIRE) {
                    sum += taken * MaterialProperties.relativeResistance(Compositions.of(stack));
                    spools += taken;
                }
                stack.shrink(taken);
                left -= taken;
            }
        }
        carried.setChanged();
        return stack(recipe, spools == 0 ? 1 : sum / spools);
    }
}
