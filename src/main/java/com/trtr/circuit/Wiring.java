package com.trtr.circuit;

import java.util.Arrays;

import com.trtr.circuit.solve.Network;
import com.trtr.circuit.solve.Solver;

/** 把一块板子读成一张电路：连着的点并成一个节点，元件按脚的位置接上去，挨着的线圈互相耦合。 */
public final class Wiring {
    /** 两只线圈并排挨着、隔一格时的耦合系数。绕在同一根铁芯上几乎全耦合。 */
    public static final double BESIDE = 0.35, NEARBY = 0.1, SHARED_CORE = 0.95;

    public final Board board;
    public final Network net = new Network();
    private final int[] root;
    private final int[] node;
    private final Part[] parts;
    /** 每个元件在网络里排第几（看它是哪一类）。 */
    private final int[] element;

    public Wiring(Board board) {
        this.board = board;
        root = new int[board.points()];
        node = new int[root.length];
        Arrays.setAll(root, k -> k);
        Arrays.fill(node, -1);
        join(board.point(Board.Terminal.EARTH), board.point(Board.Terminal.GROUND));
        for (Board.Wire wire : board.wires()) if (wire.b() < root.length) join(wire.a(), wire.b());
        node[find(board.point(Board.Terminal.EARTH))] = Network.GROUND;
        parts = new Part[board.parts().size()];
        element = new int[parts.length];
        for (int k = 0; k < parts.length; k++) {
            Board.Placed placed = board.parts().get(k);
            parts[k] = placed.part();
            element[k] = add(parts[k], pins(k));
        }
        for (int k = 0; k < parts.length; k++) {
            for (int j = 0; j < k; j++) {
                double coupling = coupling(board.parts().get(j), board.parts().get(k));
                if (coupling != 0) net.couple(element[j], element[k], coupling);
            }
        }
    }

    private int find(int point) {
        while (root[point] != point) point = root[point] = root[root[point]];
        return point;
    }

    private void join(int a, int b) {
        root[find(a)] = find(b);
    }

    /** 一个点在网络里的节点号；还没有就开一个。 */
    public int node(int point) {
        int at = find(point);
        if (node[at] < 0) node[at] = net.node();
        return node[at];
    }

    public int node(Board.Terminal terminal) {
        return node(board.point(terminal));
    }

    /** 一个点此刻有没有节点号，不新开。没有返回 -1。 */
    public int known(int point) {
        return node[find(point)];
    }

    private int[] pins(int part) {
        Board.Placed placed = board.parts().get(part);
        int[] nodes = new int[parts[part].kind().pins];
        for (int pin = 0; pin < nodes.length; pin++) {
            int[] at = placed.pin(pin);
            nodes[pin] = node(board.point(at[0], at[1]));
        }
        return nodes;
    }

    private int add(Part part, int[] at) {
        return switch (part.kind()) {
            case RESISTOR -> net.resistor(at[0], at[1], part.a());
            case CAPACITOR -> net.capacitor(at[0], at[1], part.a());
            case INDUCTOR -> net.coil(at[0], at[1], part.a(), part.b());
            case DIODE -> net.junction(at[0], at[1], part.a(), part.b(), part.c());
            case VACUUM_DIODE -> net.vacuumDiode(at[0], at[1], part.a());
            case TRIODE -> net.triode(at[0], at[1], at[2], part.a(), part.b());
            case TRANSISTOR -> net.transistor(at[0], at[1], at[2], part.a(), part.b());
            case RELAY -> net.relay(at[0], at[1], at[2], at[3], at[4], part.a(), part.b(), part.c());
        };
    }

    /** 两只并排的线圈耦合多少；掉过头装的取负。不耦合是 0。 */
    public static double coupling(Board.Placed one, Board.Placed other) {
        Part a = Part.of(one.stack()), b = Part.of(other.stack());
        if (a.kind() != Part.Kind.INDUCTOR || b.kind() != Part.Kind.INDUCTOR || (one.turn() - other.turn()) % 2 != 0) return 0;
        boolean across = one.turn() % 2 == 0;
        int along = across ? one.x() - other.x() : one.y() - other.y(), beside = Math.abs(across ? one.y() - other.y() : one.x() - other.x());
        if (along != 0 || beside < 1 || beside > 2) return 0;
        boolean ironOne = iron(one), ironOther = iron(other);
        double k = ironOne && ironOther ? beside == 1 ? SHARED_CORE : 0 : ironOne || ironOther ? 0 : beside == 1 ? BESIDE : NEARBY;
        return (one.turn() & 3) == (other.turn() & 3) ? k : -k;
    }

    private static boolean iron(Board.Placed placed) {
        Making.Recipe recipe = placed.stack().get(CircuitModule.MADE.get());
        return recipe != null && recipe.ironCore();
    }

    public Part part(int index) {
        return parts[index];
    }

    /** 直流工作点上流过第 index 个元件的电流：电子管看屏极，晶体管看集电极，继电器看线圈。 */
    public double current(Solver solver, int index) {
        int[] at = pins(index);
        return switch (parts[index].kind()) {
            case RESISTOR -> (solver.volts(at[0]) - solver.volts(at[1])) / Math.max(parts[index].a(), 1e-3);
            case CAPACITOR -> 0;
            case INDUCTOR -> solver.coilCurrent(element[index]);
            case RELAY -> solver.coilCurrent(relayCoil(index));
            case DIODE, VACUUM_DIODE, TRIODE, TRANSISTOR -> solver.deviceCurrents(element[index])[0];
        };
    }

    /** 继电器的线圈在网络的线圈里排第几：前面每只线圈、每只继电器各占一个。 */
    private int relayCoil(int index) {
        int coil = 0;
        for (int k = 0; k < index; k++) if (parts[k].kind() == Part.Kind.INDUCTOR || parts[k].kind() == Part.Kind.RELAY) coil++;
        return coil;
    }

    public boolean pulled(int index) {
        return parts[index].kind() == Part.Kind.RELAY && net.pulled(element[index]);
    }

    /** 直流工作点上第 index 个元件发多少热，W。 */
    public double heat(Solver solver, int index) {
        int[] at = pins(index);
        double current = Math.abs(current(solver, index));
        return switch (parts[index].kind()) {
            case INDUCTOR, RELAY -> current * current * parts[index].b();
            case TRIODE, TRANSISTOR -> current * Math.abs(solver.volts(at[0]) - solver.volts(at[2]));
            default -> current * Math.abs(solver.volts(at[0]) - solver.volts(at[1]));
        };
    }

    /** 电容两端的直流电压。 */
    public double across(Solver solver, int index) {
        int[] at = pins(index);
        return Math.abs(solver.volts(at[0]) - solver.volts(at[1]));
    }
}
