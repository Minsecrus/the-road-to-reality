package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/**
 * 一块电路板：格子上装着元件，点与点之间连着线。不可变，挂在物品上；每改一下得到一块新的。
 *
 * <p>点有两种：板上的接线柱（格子的交点，从左上角逐行编号），和边上接机器的端子（排在接线柱后面）。
 * 两只脚落在同一个点上就是接通了，不用再连线。
 */
public record Board(Kind kind, float volts, List<Placed> parts, List<Wire> wires) {
    public enum Kind implements StringRepresentable {
        /** 木板拧螺丝：地方大，装得少。 */
        WOODEN(9, 6, 12),
        /** 铁皮底盘，管座铆在上面。 */
        CHASSIS(13, 8, 24),
        /** 覆铜板：先画线，蚀出来以前装不了元件。 */
        COPPER_CLAD(17, 11, 0),
        /** 蚀好的印刷板：线改不了了。 */
        PRINTED(17, 11, 48);

        public final int columns, rows, most;

        Kind(int columns, int rows, int most) {
            this.columns = columns;
            this.rows = rows;
            this.most = most;
        }

        public int grid() {
            return columns * rows;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /**
     * 边上的端子，两边各一排。机器只给端子，不管里面怎么接：
     * 输入三个（电键、话筒、火花间隙接在 1 和 2 之间；控制柜把三路信号的电压加在上面），输出两个（听筒、继电器接在中间）。
     */
    public enum Terminal {
        AERIAL(true, 0), INPUT_1(true, 0.25F), INPUT_2(true, 0.5F), INPUT_3(true, 0.75F), EARTH(true, 1),
        PLUS(false, 0), OUTPUT_1(false, 0.33F), OUTPUT_2(false, 0.67F), GROUND(false, 1);

        public final boolean left;
        /** 从上往下几分之几处。 */
        public final float height;

        Terminal(boolean left, float height) {
            this.left = left;
            this.height = height;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 一个装上去的元件。(x, y) 是它身子的位置，turn 顺时针转了几个直角，setting 是旋钮拧到几分之几。 */
    public record Placed(ItemStack stack, int x, int y, int turn, float setting) {
        static final Codec<Placed> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                ItemStack.CODEC.fieldOf("stack").forGetter(Placed::stack), Codec.INT.fieldOf("x").forGetter(Placed::x),
                Codec.INT.fieldOf("y").forGetter(Placed::y), Codec.INT.optionalFieldOf("turn", 0).forGetter(Placed::turn),
                Codec.FLOAT.optionalFieldOf("setting", 0.5F).forGetter(Placed::setting)).apply(instance, Placed::new));

        public Part part() {
            return Parts.effective(stack, setting);
        }

        /** 第 pin 只脚的位置。 */
        public int[] pin(int pin) {
            return at(offset(Parts.of(stack).kind(), pin));
        }

        private int[] at(int[] offset) {
            int dx = offset[0], dy = offset[1];
            for (int k = 0; k < (turn & 3); k++) {
                int was = dx;
                dx = -dy;
                dy = was;
            }
            return new int[] {x + dx, y + dy};
        }

        /** 没转过的时候，各脚离身子多远。 */
        private static int[] offset(Part.Kind kind, int pin) {
            return switch (kind) {
                case TRIODE, TRANSISTOR -> new int[][] {{0, -1}, {-1, 0}, {0, 1}}[pin];
                case CHIP -> new int[][] {{-1, -1}, {-1, 0}, {-1, 1}, {-1, 2}, {1, -1}, {1, 0}, {1, 1}, {1, 2}}[pin];
                case RELAY -> new int[][] {{-1, -1}, {-1, 1}, {1, 0}, {1, -1}, {1, 1}}[pin];
                default -> new int[] {pin == 0 ? -1 : 1, 0};
            };
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Placed it && it.x == x && it.y == y && it.turn == turn && it.setting == setting && ItemStack.matches(it.stack, stack);
        }

        @Override
        public int hashCode() {
            return Objects.hash(ItemStack.hashItemAndComponents(stack), x, y, turn, setting);
        }
    }

    /** 两个点之间的一根线；a < b。 */
    public record Wire(int a, int b) {
        static final Codec<Wire> CODEC = Codec.INT.xmap(bits -> new Wire(bits & 0xfff, bits >> 12), wire -> wire.a | wire.b << 12);

        public Wire {
            if (a > b) {
                int swap = a;
                a = b;
                b = swap;
            }
        }
    }

    /** 电源抽头：电池盒里一节一节串着，想要多少伏就夹在哪一节；一百伏以上要接电网。 */
    public static final float[] TAPS = {1.5F, 4.5F, 9, 22.5F, 45, 90, 110, 250, 500};
    public static final float DEFAULT_VOLTS = 45;
    private static final int MOST_WIRES = 160;
    /** 集成电路的八只脚各是里面那块板子的哪个端子。 */
    static final Terminal[] CHIP_PINS = {Terminal.AERIAL, Terminal.INPUT_1, Terminal.INPUT_2, Terminal.INPUT_3, Terminal.PLUS, Terminal.OUTPUT_1,
            Terminal.OUTPUT_2, Terminal.EARTH};

    public static final Codec<Board> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(Board::kind),
            Codec.FLOAT.optionalFieldOf("volts", DEFAULT_VOLTS).forGetter(Board::volts),
            Placed.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(Board::parts),
            Wire.CODEC.listOf().optionalFieldOf("wires", List.of()).forGetter(Board::wires)).apply(instance, Board::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, Board> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

    public Board {
        parts = List.copyOf(parts);
        wires = List.copyOf(wires);
    }

    public static Board empty(Kind kind) {
        return new Board(kind, DEFAULT_VOLTS, List.of(), List.of());
    }

    public static Board of(ItemStack stack) {
        return stack.getItem() instanceof BoardItem item ? stack.getOrDefault(CircuitModule.BOARD.get(), empty(item.kind())) : null;
    }

    // ---- points

    public int point(int x, int y) {
        return y * kind.columns + x;
    }

    public int point(Terminal terminal) {
        return kind.grid() + terminal.ordinal();
    }

    public int points() {
        return kind.grid() + Terminal.values().length;
    }

    /** 这个点是哪个端子；是板上的接线柱时返回 null。 */
    public Terminal terminal(int point) {
        return point < kind.grid() ? null : Terminal.values()[point - kind.grid()];
    }

    private boolean inside(int[] at) {
        return at[0] >= 0 && at[1] >= 0 && at[0] < kind.columns && at[1] < kind.rows;
    }

    // ---- changes

    /** 这个元件放在这里行不行：脚都在板上，身子不压着别人的身子和脚。 */
    public boolean fits(Placed placed) {
        Part part = Parts.of(placed.stack);
        if (part == null || parts.size() >= kind.most) return false;
        int[] body = {placed.x, placed.y};
        if (!inside(body)) return false;
        for (int pin = 0; pin < part.kind().pins; pin++) if (!inside(placed.pin(pin))) return false;
        for (Placed other : parts) {
            if (other.x == placed.x && other.y == placed.y) return false;
            for (int pin = 0; pin < Parts.of(other.stack).kind().pins; pin++) {
                int[] at = other.pin(pin);
                if (at[0] == body[0] && at[1] == body[1]) return false;
            }
            for (int pin = 0; pin < part.kind().pins; pin++) {
                int[] at = placed.pin(pin);
                if (at[0] == other.x && at[1] == other.y) return false;
            }
        }
        return true;
    }

    public Board with(Placed placed) {
        List<Placed> next = new ArrayList<>(parts);
        next.add(placed);
        return new Board(kind, volts, next, wires);
    }

    public Board without(int part) {
        List<Placed> next = new ArrayList<>(parts);
        next.remove(part);
        return new Board(kind, volts, next, wires);
    }

    public Board set(int part, float setting) {
        List<Placed> next = new ArrayList<>(parts);
        Placed old = next.get(part);
        next.set(part, new Placed(old.stack, old.x, old.y, old.turn, Math.clamp(setting, 0, 1)));
        return new Board(kind, volts, next, wires);
    }

    public Board withVolts(float volts) {
        return new Board(kind, volts, parts, wires);
    }

    public Board withWire(int a, int b) {
        Wire wire = new Wire(a, b);
        if (a == b || a < 0 || b < 0 || a >= points() || b >= points() || wires.contains(wire) || wires.size() >= MOST_WIRES) return this;
        List<Wire> next = new ArrayList<>(wires);
        next.add(wire);
        return new Board(kind, volts, parts, next);
    }

    public Board withoutWire(int wire) {
        List<Wire> next = new ArrayList<>(wires);
        next.remove(wire);
        return new Board(kind, volts, parts, next);
    }

    /** 线能不能改：印刷板蚀好以后就定了。 */
    public boolean rewirable() {
        return kind != Kind.PRINTED;
    }

    /** 装着电子管或晶体管。 */
    public boolean amplifies() {
        for (Placed placed : parts) {
            Part.Kind part = Parts.of(placed.stack).kind();
            if (part == Part.Kind.TRIODE || part == Part.Kind.TRANSISTOR || part == Part.Kind.VACUUM_DIODE || part == Part.Kind.CHIP) return true;
        }
        return false;
    }

    /** 灯丝一共要多少功率，W。 */
    public double filamentWatts() {
        double watts = 0;
        for (Placed placed : parts) {
            Part part = Parts.of(placed.stack);
            if (part.kind() == Part.Kind.TRIODE || part.kind() == Part.Kind.VACUUM_DIODE) watts += part.c();
        }
        return watts;
    }
}
