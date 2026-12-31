package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Receiver;
import com.trtr.vacuum.VacuumModule;
import com.trtr.vacuum.ValveBuild;
import com.trtr.vacuum.ValveRules;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 几块搭得通的板子：展览、测试、说明书里的都是这几块。游戏里不发给玩家，机器也不认它们——只认接出来的结果。 */
public final class Examples {
    /** 中间一档的氧化物阴极收信管：玩家头一只多半就是它。 */
    public static ItemStack receivingValve() {
        return valve(VacuumModule.TRIODE.get(), "soda_lime", "platinum", ValveRules.PLATINUM_EXPANSION, ValveRules.Cathode.OXIDE, ValveRules.Anode.NICKEL);
    }

    /** 敷钍钨丝、钼阳极的大功率管。 */
    public static ItemStack sendingValve() {
        return valve(VacuumModule.POWER_TRIODE.get(), "borosilicate", "tungsten", ValveRules.TUNGSTEN_EXPANSION, ValveRules.Cathode.THORIATED, ValveRules.Anode.MOLYBDENUM);
    }

    private static ItemStack valve(Item item, String glass, String lead, double expansion, ValveRules.Cathode cathode, ValveRules.Anode anode) {
        ValveBuild build = ValveBuild.stem(glass, lead, expansion, true).withCathode(cathode, 1).withPitch(2).withAnode(anode, 1);
        ItemStack stack = build.part(1).on(new ItemStack(item));
        stack.set(VacuumModule.BUILD.get(), build);
        return stack;
    }

    /** 一块板子的草稿：按格子坐标放元件，按坐标或端子连线。 */
    public static final class Draft {
        private final Board.Kind kind;
        private float volts = Board.DEFAULT_VOLTS;
        private final List<Board.Placed> parts = new ArrayList<>();
        private final List<Board.Wire> wires = new ArrayList<>();
        private final Board blank;

        public Draft(Board.Kind kind) {
            this.kind = kind;
            this.blank = Board.empty(kind);
        }

        public Draft volts(float volts) {
            this.volts = volts;
            return this;
        }

        public Draft part(ItemStack stack, int x, int y, int turn, double setting) {
            parts.add(new Board.Placed(stack, x, y, turn, (float) setting));
            return this;
        }

        public Draft part(ItemStack stack, int x, int y, int turn) {
            return part(stack, x, y, turn, 0.5);
        }

        private int point(Object at) {
            return at instanceof Board.Terminal terminal ? blank.point(terminal) : blank.point((Integer) at % 100, (Integer) at / 100);
        }

        /** 一串点依次相连。格子写成 行×100+列。 */
        public Draft wire(Object... points) {
            for (int k = 1; k < points.length; k++) wires.add(new Board.Wire(point(points[k - 1]), point(points[k])));
            return this;
        }

        public Board board() {
            Board made = blank.withVolts(volts);
            for (Board.Placed placed : parts) {
                if (!made.fits(placed)) throw new IllegalStateException("example part does not fit: " + placed.stack() + " at " + placed.x() + "," + placed.y());
                made = made.with(placed);
            }
            for (Board.Wire wire : wires) made = made.withWire(wire.a(), wire.b());
            return made;
        }
    }

    private static final Board.Terminal A = Board.Terminal.AERIAL, E = Board.Terminal.EARTH, G = Board.Terminal.GROUND, PLUS = Board.Terminal.PLUS,
            IN1 = Board.Terminal.INPUT_1, IN2 = Board.Terminal.INPUT_2, OUT1 = Board.Terminal.OUTPUT_1, OUT2 = Board.Terminal.OUTPUT_2;

    /** 矿石机：线圈、可变电容并在天线和地之间，矿石检波器通到听筒，一只小电容把高频漏掉。 */
    public static Board crystalSet(int turns) {
        ItemStack crystal = new ItemStack(CircuitModule.CRYSTAL_DETECTOR.get());
        crystal.set(CircuitModule.CRYSTAL.get(), 1);
        return new Draft(Board.Kind.WOODEN)
                .part(Making.COIL.stack(turns, 8), 2, 2, 1)
                .part(Making.VARIABLE_CAPACITOR.stack(13), 4, 2, 1, 0.25)
                .part(crystal, 6, 1, 0, bestSpot(1))
                .part(Making.CAPACITOR.stack(22, 0.05), 7, 3, 1)
                .wire(A, 102, 104, 105).wire(107, 207, OUT1).wire(E, 302, 304, 407, OUT2).board();
    }

    /** 收报机：调谐回路顶上直接接金属屑检波器，什么弯曲的元件都不用。 */
    public static Board cohererSet(int turns) {
        return new Draft(Board.Kind.WOODEN).part(Making.COIL.stack(turns, 8), 3, 2, 1).part(Making.VARIABLE_CAPACITOR.stack(13), 5, 2, 1, 0.25)
                .wire(A, 103, 105, OUT1).wire(E, 303, 305, OUT2).board();
    }

    /** 这块矿石最灵的一点。 */
    public static double bestSpot(int crystal) {
        double best = 0, at = 0;
        for (int k = 0; k <= 1000; k++) {
            double here = Parts.sensitive(crystal, k / 1000F);
            if (here > best) {
                best = here;
                at = k / 1000.0;
            }
        }
        return at;
    }

    /**
     * 再生式收音机（Armstrong 1914）：一只三极管又检波又放大，屏极电流绕回一只小线圈，把调谐回路里的损耗补上。
     * 可变电阻并在小线圈两端管再生的多少：拧过了头就啸叫。
     */
    public static Board reactionSet(double reaction) {
        return new Draft(Board.Kind.CHASSIS).volts(90)
                .part(Making.COIL.stack(20, 8), 2, 2, 1).part(Making.COIL.stack(50, 8), 3, 2, 1).part(Making.COIL.stack(10, 8), 5, 2, 3)
                .part(Making.VARIABLE_CAPACITOR.stack(13), 7, 2, 1, 0.45)
                .part(Making.CAPACITOR.stack(5, 0.05), 9, 1, 0).part(Making.RESISTOR.stack(2.2e6), 10, 3, 1)
                .part(receivingValve(), 11, 5, 0)
                .part(Making.RHEOSTAT.stack(300), 5, 5, 0, reaction)
                .part(Making.CAPACITOR.stack(10, 0.05), 8, 6, 1)
                .wire(A, 102).wire(E, 302, 303, 307, 410).wire(103, 107, 108).wire(110, 210).wire(210, 510)
                .wire(411, 504, 305).wire(105, 506).wire(506, 508).wire(506, OUT1).wire(OUT2, PLUS).wire(611, 708, G).board();
    }

    /**
     * 电子管发射机：线圈接在屏极和栅极之间，天线自己的电容和一只可变电容把它两头搭到地（Colpitts 1918）。电键断开阴极。
     */
    public static Board sender(ItemStack valve, float volts) {
        return new Draft(Board.Kind.CHASSIS).volts(volts)
                .part(Making.COIL.stack(300, 5), 10, 1, 0)
                .part(valve, 9, 4, 0)
                .part(Making.CAPACITOR.stack(100, 0.2), 6, 1, 0)
                .part(Making.COIL.stack(40, 8), 3, 2, 1)
                .part(Making.VARIABLE_CAPACITOR.stack(23), 3, 5, 1, 0.4)
                .part(Making.CAPACITOR.stack(10, 0.1), 6, 4, 0)
                .part(Making.RESISTOR.stack(10000), 7, 6, 1)
                .wire(PLUS, 111).wire(109, 309).wire(309, 107).wire(105, 103).wire(103, A).wire(303, 403, 405).wire(407, 408).wire(407, 507)
                .wire(509, IN1).wire(IN2, E).wire(603, E).wire(707, E).board();
    }

    /** 火花机的板子：天线里串一只加感线圈，频率降下来，衰减慢了，铺得也窄了。 */
    public static Board loadedSpark(int turns) {
        return new Draft(Board.Kind.WOODEN).part(Making.COIL.stack(turns, 8), 4, 1, 0).wire(IN1, 103).wire(105, A).wire(IN2, E).board();
    }

    /**
     * 与：两只继电器的常开触点串在一起，两路输入都来电才通；第三只用常闭触点，第三路一来反而断开（非）。
     * 继电器逻辑就是这样搭的，1920 年代起的继电器盘整厂整厂地这么跑。
     */
    public static Board interlock() {
        return new Draft(Board.Kind.CHASSIS).volts(9)
                .part(Making.RELAY.stack(3000), 3, 2, 0).part(Making.RELAY.stack(3000), 7, 2, 0).part(Making.RELAY.stack(3000), 11, 2, 0)
                .wire(IN1, 102).wire(302, E)
                .wire(IN2, 106).wire(306, E)
                .wire(Board.Terminal.INPUT_3, 110).wire(310, E)
                .wire(PLUS, 204).wire(104, 208).wire(108, 212)
                .wire(312, OUT1).wire(OUT2, G).board();
    }

    /** 自锁：输入 1 一到就吸合，松了也不放；输入 2 一到才放开。三只继电器，电报局的老办法。 */
    public static Board latch() {
        return new Draft(Board.Kind.CHASSIS).volts(9)
                .part(Making.RELAY.stack(3000), 3, 2, 0).part(Making.RELAY.stack(3000), 7, 2, 0).part(Making.RELAY.stack(3000), 3, 5, 0)
                .wire(IN1, 102).wire(302, E).wire(PLUS, 204).wire(104, 106)
                .wire(IN2, 402).wire(602, E).wire(PLUS, 504).wire(604, 208).wire(108, 106).wire(306, G)
                .wire(106, OUT1).wire(OUT2, G).board();
    }

    /**
     * 一明一灭：电容经大电阻从电源充电，栅极慢慢抬起来，电子管导通，继电器一吸就改把电容往地上放；放到管子截止，又从头来。
     * 阴极靠分压抬高十来伏，栅极回到零时管子才关得死。第二只继电器管输出。
     */
    public static Board flasher() {
        return new Draft(Board.Kind.CHASSIS).volts(90)
                .part(receivingValve(), 5, 3, 0).part(Making.RELAY.stack(5000), 9, 3, 0).part(Making.RELAY.stack(5000), 9, 6, 0)
                .part(Making.RESISTOR.stack(3.3e6), 2, 3, 1).part(Making.CAPACITOR.stack(1e5, 0.2), 3, 5, 1)
                .part(Making.RESISTOR.stack(22000), 7, 6, 0).part(Making.RESISTOR.stack(3300), 5, 6, 1)
                .wire(PLUS, 208).wire(408, 508).wire(708, 205)
                .wire(310, 202).wire(402, 403, 304).wire(603, E).wire(410, PLUS).wire(210, G)
                .wire(405, 505, 606).wire(705, E).wire(608, PLUS)
                .wire(610, PLUS).wire(510, OUT1).wire(OUT2, G).board();
    }

    /** 把第 part 个元件的旋钮拧到最靠近 hertz 的地方。fitting 是输出上装的东西。 */
    public static Board tuned(Board board, int part, double hertz, double volts, Aerial aerial, ItemStack fitting) {
        double low = 0, high = 1;
        for (int k = 0; k < 24; k++) {
            double middle = (low + high) / 2;
            Hookup hookup = Hookup.receiver(board.set(part, (float) middle), volts, aerial, ReceiverBlockEntity.load(fitting));
            Receiver set = fitting.is(CircuitModule.COHERER.get()) ? hookup.cohere() : hookup.listen(false);
            if (set.tuning().hertz() > hertz) low = middle;
            else high = middle;
        }
        return board.set(part, (float) low);
    }

    private Examples() {}
}
