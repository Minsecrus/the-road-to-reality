package com.trtr.circuit;

import java.util.List;

import com.trtr.circuit.solve.Solver;
import com.trtr.circuit.solve.Transient;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * 控制柜：左、后、右三面各收一路信号，红石强弱或者那一面设备的比较器读数，折成电压加在输入 1、2、3 上；
 * 输出两端之间接着一只线圈，里面每毫安电流合一格红石，从正面、上面和下面送出去。电磁开关贴着这几面放就听它的。
 *
 * <p>板子上有电容、有继电器，就有了先后：定时、锁存、闪光。信号变了或者板子还没静下来，就往前算五秒，
 * 按算出来的时刻拨输出；静下来以后什么也不算。
 */
public class CabinetBlockEntity extends BoardMachineBlockEntity {
    /** 一次往前算这么多刻。 */
    private static final int AHEAD = 100;
    /** 每一格红石的电流，A。 */
    private static final double PER_LEVEL = 1e-3;

    private final int[] inputs = new int[3];
    private Component fault;
    /** 算好的这一段：从哪一刻起，每一刻的输出、电容和线圈的状态、哪些继电器吸着。 */
    private long from;
    private int[] outputs = {};
    private double[][] memories = {};
    private boolean[][] relays = {};
    private boolean settled = true;
    private double[] memory = {};
    private boolean[] pulled = {};
    private int output;
    private double watts;
    /** 输出是被一个信号叫起来的。 */
    private boolean woken;

    public CabinetBlockEntity(BlockPos pos, BlockState state) {
        super(CircuitModule.CABINET_ENTITY.get(), pos, state);
    }

    @Override
    protected boolean takesFitting(ItemStack stack) {
        return false;
    }

    // ---- the three inputs

    /** 第 k 路输入在哪一面：人站在正面看，左手边、背后、右手边。 */
    public static Direction side(BlockState state, int k) {
        Direction front = state.getValue(CircuitBlock.FACING);
        return k == 0 ? front.getClockWise() : k == 1 ? front.getOpposite() : front.getCounterClockWise();
    }

    private int read(int k) {
        Direction side = side(getBlockState(), k);
        BlockPos next = worldPosition.relative(side);
        if (!level.isLoaded(next)) return 0;
        BlockState state = level.getBlockState(next);
        int signal = level.getSignal(next, side);
        return state.hasAnalogOutputSignal() ? Math.max(signal, state.getAnalogOutputSignal(level, next)) : signal;
    }

    private boolean signalled() {
        return inputs[0] + inputs[1] + inputs[2] > 0;
    }

    /** 看一遍输入；变了就从此刻重新往前算。 */
    private void sense() {
        boolean changed = false;
        for (int k = 0; k < 3; k++) {
            int now = read(k);
            changed |= now != inputs[k];
            inputs[k] = now;
        }
        if (changed && !dirty) {
            remember();
            ahead();
        }
    }

    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (level != null && !level.isClientSide()) sense();
    }

    // ---- the board

    @Override
    protected void solve() {
        fault = null;
        Board it = board();
        if (it == null) fault = Component.translatable("message.trtr.circuit.no_board");
        else if (available() <= 0) fault = Component.translatable("message.trtr.circuit.no_power");
        if (fault != null) {
            memory = new double[0];
            pulled = new boolean[0];
            outputs = new int[0];
            settled = true;
            show(0);
            return;
        }
        for (int k = 0; k < 3; k++) inputs[k] = read(k);
        remember();
        ahead();
    }

    /** 换了板子，电容里的电也跟着旧板子走了。 */
    @Override
    public void setBoard(ItemStack stack) {
        super.setBoard(stack);
        memory = new double[0];
        pulled = new boolean[0];
        outputs = new int[0];
    }

    private Hookup hookup() {
        double volts = volts();
        return Hookup.control(board(), volts, new double[] {inputs[0] * volts / 15, inputs[1] * volts / 15, inputs[2] * volts / 15});
    }

    /** 把算好的那一段里此刻的状态留下来，下一段从这里接着。 */
    private void remember() {
        int at = (int) (level.getGameTime() - from) - 1;
        if (outputs.length == 0 || at < 0) return;
        at = Math.min(at, memories.length - 1);
        memory = memories[at];
        pulled = relays[at];
    }

    /** 从此刻往前算一段。 */
    private void ahead() {
        Hookup hookup = hookup();
        if (hookup.net.tooBig()) {
            fault = Component.translatable("message.trtr.circuit.too_big");
            return;
        }
        for (int k = 0; k < Math.min(pulled.length, hookup.net.relays()); k++) hookup.net.setPulled(k, pulled[k]);
        Transient run = new Transient(hookup.net, null, 0.05, 1);
        run.restore(memory);
        outputs = new int[AHEAD];
        memories = new double[AHEAD][];
        relays = new boolean[AHEAD][];
        double drawn = 0;
        int still = 0;
        for (int k = 0; k < AHEAD; k++) {
            if (!run.step()) {
                fault = Component.translatable("message.trtr.circuit.no_answer");
                outputs = new int[0];
                settled = true;
                show(0);
                return;
            }
            outputs[k] = (int) Math.min(15, Math.abs(run.coilCurrent(hookup.output)) / PER_LEVEL);
            memories[k] = run.memory();
            relays[k] = new boolean[hookup.net.relays()];
            for (int j = 0; j < relays[k].length; j++) relays[k][j] = hookup.net.pulled(j);
            drawn += Math.max(0, run.sourceCurrent(hookup.supply)) * volts();
            boolean same = k > 0 && outputs[k] == outputs[k - 1] && java.util.Arrays.equals(relays[k], relays[k - 1]);
            for (int j = 0; same && j < memories[k].length; j++) same = Math.abs(memories[k][j] - memories[k - 1][j]) < 1e-5 * (Math.abs(memories[k][j]) + 1e-3);
            still = same ? still + 1 : 0;
        }
        watts = drawn / AHEAD + board().filamentWatts();
        from = level.getGameTime();
        settled = still > AHEAD / 2;
        fault = null;
        // A steady board is looked over for parts that would burn; one that keeps moving gets the benefit of the doubt.
        if (settled) {
            Hookup rest = hookup();
            Solver solver = new Solver(rest.net);
            Hookup.Overload over = solver.operate() ? rest.overload(solver, 1) : null;
            if (over != null) {
                fault = fault(board(), over);
                outputs = new int[0];
                show(0);
                return;
            }
        }
        wake(1);
    }

    /** 排下一刻。原来排着的作废：同一格同时只许排一次，信号半路变了，旧的那次可能还在好几秒以后。 */
    private void wake(int ticks) {
        if (level instanceof ServerLevel server) server.getBlockTicks().clearArea(new BoundingBox(worldPosition));
        level.scheduleTick(worldPosition, getBlockState().getBlock(), ticks);
    }

    /** 排定的一刻：按算好的那一段拨输出，再排下一次有变化的时刻。 */
    void beat() {
        if (outputs.length == 0) return;
        int at = (int) (level.getGameTime() - from) - 1;
        if (at >= outputs.length) {
            remember();
            if (settled) {
                show(outputs[outputs.length - 1]);
                return;
            }
            ahead();
            return;
        }
        at = Math.max(at, 0);
        show(outputs[at]);
        int next = at + 1;
        while (next < outputs.length && outputs[next] == outputs[at]) next++;
        if (next < outputs.length || !settled) wake(next - at);
    }

    private void show(int now) {
        if (now == output || level == null) return;
        boolean flipped = now == 0 || output == 0;
        output = now;
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        setChanged();
        if (flipped) level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, now > 0 ? 1.7F : 1.4F);
        woken = now > 0 && (woken || signalled());
        proven();
    }

    @Override
    protected double wantsWatts() {
        return watts;
    }

    @Override
    protected void second(boolean powered) {
        running(powered && fault == null);
        if (!powered) show(0);
        sense();
        // It still holds although every input is gone: a memory, not a wire.
        if (woken && !signalled()) com.trtr.integration.ProgressLinks.near(level, worldPosition, "radio/memory");
    }

    @Override
    public int signal() {
        return output;
    }

    @Override
    public int analogSignal() {
        return output;
    }

    @Override
    protected void report(List<Component> lines) {
        if (fault != null) lines.add(fault);
        lines.add(Component.translatable("message.trtr.circuit.levels", inputs[0], inputs[1], inputs[2], output));
        if (fault == null) lines.add(Component.translatable("message.trtr.circuit.draws", Parts.si(watts, "W")));
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = super.panel(registries);
        tag.putIntArray("inputs", inputs.clone());
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (level != null && !dirty) remember();
        ListTag values = new ListTag();
        for (double value : memory) values.add(DoubleTag.valueOf(value));
        tag.put("memory", values);
        byte[] bits = new byte[pulled.length];
        for (int k = 0; k < bits.length; k++) bits[k] = (byte) (pulled[k] ? 1 : 0);
        tag.putByteArray("pulled", bits);
        tag.putInt("output", output);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ListTag values = tag.getList("memory", 6);
        memory = new double[values.size()];
        for (int k = 0; k < memory.length; k++) memory[k] = values.getDouble(k);
        byte[] bits = tag.getByteArray("pulled");
        pulled = new boolean[bits.length];
        for (int k = 0; k < bits.length; k++) pulled[k] = bits[k] != 0;
        output = tag.getInt("output");
    }
}
