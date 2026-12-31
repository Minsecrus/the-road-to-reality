package com.trtr.circuit;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Network;
import com.trtr.circuit.solve.Receiver;
import com.trtr.circuit.solve.Solver;
import com.trtr.circuit.solve.Spark;
import com.trtr.circuit.solve.Transmitter;

/**
 * 板子插进机器以后的整张电路：机器在端子上接了什么——天线、电源、听筒、电键。机器和电工台上的试验用的是同一套接法，
 * 台上试得通，装进去就通。
 */
public final class Hookup {
    /** 装在输出两端的东西。 */
    public record Load(double ohms, double henries) {}

    /** 两千欧的耳机，1.5 H：一欧一欧地绕满细线，才配得上矿石和电子管的高内阻。号筒喇叭用的是同样的线圈。 */
    public static final Load PHONES = new Load(2000, 1.5);
    /** 金属屑检波器（Branly 1890）：没导通时十万欧上下。 */
    public static final Load COHERER = new Load(1e5, 1e-6);
    /** 控制柜的输出线圈。 */
    public static final Load COIL = new Load(2000, 1);
    /** 电源的内阻，Ω。 */
    private static final double SUPPLY_OHMS = 50;
    /** 控制柜输入信号的内阻，Ω。 */
    private static final double SIGNAL_OHMS = 100;

    public final Wiring wiring;
    public final Network net;
    public final Aerial aerial;
    public Aerial.Port port;
    /** 电源、输出线圈、电键触点在网络里的编号；没有的是 -1。 */
    public int supply = -1, output = -1, contact = -1;
    public final int[] inputs = {-1, -1, -1};

    private Hookup(Board board, Aerial aerial) {
        this.wiring = new Wiring(board);
        this.net = wiring.net;
        this.aerial = aerial;
    }

    private void power(double volts) {
        if (volts > 0) supply = net.source(wiring.node(Board.Terminal.PLUS), Network.GROUND, volts, SUPPLY_OHMS);
    }

    private void load(Load load) {
        output = net.coil(wiring.node(Board.Terminal.OUTPUT_1), wiring.node(Board.Terminal.OUTPUT_2), load.henries(), load.ohms());
    }

    /** 收音机：天线、听筒，有电的话接上电源。 */
    public static Hookup receiver(Board board, double volts, Aerial aerial, Load load) {
        Hookup it = new Hookup(board, aerial);
        it.port = aerial.attach(it.net, it.wiring.node(Board.Terminal.AERIAL));
        it.power(volts);
        it.load(load);
        return it;
    }

    public Receiver listen(boolean relay) {
        return new Receiver(net, aerial, port, output, relay ? Receiver.KEYING : Receiver.VOICE);
    }

    /** 输出上接的是金属屑检波器。 */
    public Receiver cohere() {
        return new Receiver(net, aerial, port, output, Receiver.KEYING, COHERER.ohms());
    }

    /** 电子管发射机：电键或话筒接在输入 1、2 之间。 */
    public static Hookup transmitter(Board board, double volts, Aerial aerial) {
        Hookup it = new Hookup(board, aerial);
        it.contact = it.net.resistor(it.wiring.node(Board.Terminal.INPUT_1), it.wiring.node(Board.Terminal.INPUT_2), Network.CLOSED);
        it.port = aerial.attach(it.net, it.wiring.node(Board.Terminal.AERIAL));
        it.power(Math.max(volts, 0.1));
        return it;
    }

    public Transmitter.Report send(boolean microphone) {
        return Transmitter.analyse(net, aerial, port, supply, contact, microphone);
    }

    /** 火花发射机：间隙接在输入 1、2 之间；没有板子就直接打在天线和地之间，像 1896 年那样。 */
    public static Hookup spark(Board board, Aerial aerial) {
        Board used = board;
        if (used == null) {
            Board bare = Board.empty(Board.Kind.WOODEN);
            used = bare.withWire(bare.point(Board.Terminal.AERIAL), bare.point(Board.Terminal.INPUT_1))
                    .withWire(bare.point(Board.Terminal.EARTH), bare.point(Board.Terminal.INPUT_2));
        }
        Hookup it = new Hookup(used, aerial);
        int p = it.wiring.node(Board.Terminal.INPUT_1), n = it.wiring.node(Board.Terminal.INPUT_2);
        it.contact = it.net.resistor(p, n, Network.OPEN);
        it.supply = it.net.source(p, n, 1, 1e6);
        it.port = aerial.attach(it.net, it.wiring.node(Board.Terminal.AERIAL));
        return it;
    }

    public Spark.Report strike(double coilWatts) {
        return Spark.analyse(net, aerial, port, contact, supply, coilWatts);
    }

    /** 控制柜：三路输入电压，一只输出线圈。 */
    public static Hookup control(Board board, double volts, double[] levels) {
        Hookup it = new Hookup(board, Aerial.NONE);
        it.power(volts);
        Board.Terminal[] terminals = {Board.Terminal.INPUT_1, Board.Terminal.INPUT_2, Board.Terminal.INPUT_3};
        for (int k = 0; k < 3; k++) it.inputs[k] = it.net.source(it.wiring.node(terminals[k]), Network.GROUND, levels[k], SIGNAL_OHMS);
        it.load(COIL);
        return it;
    }

    // ---- what would burn

    /** 第 part 个元件撑不住：volts 为真是打穿，否则是烧红。 */
    public record Overload(int part, boolean volts, double value, double limit) {}

    /** 静态工作点上谁先坏；都好返回 null。swing：工作时电压还要翻几倍（发射机的槽路大约两倍）。 */
    public Overload overload(Solver solver, double swing) {
        for (int k = 0; k < wiring.board.parts().size(); k++) {
            Part part = wiring.part(k);
            if (part.kind() == Part.Kind.CAPACITOR) {
                double volts = swing * wiring.across(solver, k);
                if (part.b() > 0 && volts > part.b()) return new Overload(k, true, volts, part.b());
                continue;
            }
            double watts = wiring.heat(solver, k), limit = Parts.ratedWatts(wiring.board.parts().get(k).stack(), part);
            if (watts > limit) return new Overload(k, false, watts, limit);
        }
        return null;
    }

    /** 火花打起来时电容顶不顶得住：各电容分到的电压按静止时分。 */
    public Overload punctured(double gapVolts) {
        net.setVolts(supply, 1);
        net.setSourceOhms(supply, 1e6);
        Solver still = new Solver(net);
        if (!still.operate()) return null;
        return overload(still, gapVolts);
    }

    /** 发射机里的管子一共散得掉多少热，W。 */
    public double plateWatts() {
        double sum = 0;
        for (int k = 0; k < wiring.board.parts().size(); k++) {
            Part part = wiring.part(k);
            if (part.kind() == Part.Kind.TRIODE || part.kind() == Part.Kind.TRANSISTOR) sum += Parts.ratedWatts(wiring.board.parts().get(k).stack(), part);
        }
        return sum;
    }
}
