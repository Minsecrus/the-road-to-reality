package com.trtr.circuit;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Solver;
import com.trtr.circuit.solve.Spark;
import com.trtr.circuit.solve.Transmitter;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 发射机。火花机：感应圈打火，一按键就是一串衰减振荡，铺得很宽，谁都听得见，谁都被它盖住。电子管机：板子自己振荡，
 * 发出一个干净的载波；插电键拍电报（载波上加了一个 1 kHz 的音，矿石机也听得见，当年船上就这样发），插话筒说话。
 *
 * <p>三种按键的办法：面板上打字，机器替你一点一划拍出去；按住面板上的电键；贴着它的红石信号。
 */
public class TransmitterBlockEntity extends BoardMachineBlockEntity implements Ether.Station {
    /** 感应圈吃多少功率：干电池推得动的小号，接上电网换大号，W。 */
    private static final double CELL_COIL_WATTS = 30, MAINS_COIL_WATTS = 100;
    /** 说话：每这么多刻送出几个字，合每秒四五个。 */
    private static final int VOICE_TICKS = 8, VOICE_LETTERS = 2;
    public static final int LONGEST = 120;
    /** 调制浅于这么多，话音听不清。 */
    private static final double SHALLOW = 0.1;

    /** 按下或松开多久；done：这一拍开始时，前一个字已经拍完。 */
    private record Beat(boolean down, int ticks, String done) {}

    /** 求解的结果：送出去什么，为什么送不出去。input：板子从电源取的功率。 */
    private record Solved(Ether.Signal signal, double input, double amperes, boolean stops, Component fault) {}

    private static final Solved NOTHING = new Solved(null, 0, 0, true, null);

    private Solved solved = NOTHING;
    private CompletableFuture<Solved> solving;
    private final ArrayDeque<Beat> tape = new ArrayDeque<>();
    private boolean keyed;
    private boolean powered = true;
    /** 手拍：这一组点划，按下、松开的时刻。 */
    private final StringBuilder code = new StringBuilder();
    private long pressed, released;
    private boolean spaced = true, finished = true;
    private boolean redstone, held;

    public TransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(CircuitModule.TRANSMITTER_ENTITY.get(), pos, state);
    }

    public boolean spark() {
        return kind() == CircuitBlock.Kind.SPARK_TRANSMITTER;
    }

    @Override
    protected boolean takesFitting(ItemStack stack) {
        return stack.is(CircuitModule.MORSE_KEY.get()) || !spark() && stack.is(CircuitModule.MICROPHONE.get());
    }

    public boolean voice() {
        return fitting.is(CircuitModule.MICROPHONE.get());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide()) Ether.of(level).join(this);
    }

    @Override
    public void setRemoved() {
        if (level != null && !level.isClientSide()) Ether.of(level).leave(this);
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null && !level.isClientSide()) Ether.of(level).leave(this);
        super.onChunkUnloaded();
    }

    // ---- the board

    private double coilWatts() {
        return available() > CELL_VOLTS ? MAINS_COIL_WATTS : CELL_COIL_WATTS;
    }

    @Override
    protected void solve() {
        Ether.of(level).join(this); // onLoad comes a tick late
        solving = null;
        Component missing = !spark() && board() == null ? Component.translatable("message.trtr.circuit.no_board")
                : available() <= 0 ? Component.translatable("message.trtr.circuit.no_power")
                : aerial.height() <= 0 ? Component.translatable(aerial.exists() ? "message.trtr.circuit.indoors" : "message.trtr.circuit.no_aerial") : null;
        if (missing != null) {
            solved = new Solved(null, 0, 0, true, missing);
            Ether.of(level).changed(this);
            return;
        }
        Board it = board();
        Aerial wire = aerial;
        double volts = volts(), coil = coilWatts();
        boolean voice = voice(), spark = spark();
        // Tens of milliseconds: off the server's thread, and picked up when it is done.
        solving = CompletableFuture.supplyAsync(() -> spark ? strike(it, wire, coil) : oscillate(it, wire, volts, voice), Util.backgroundExecutor());
    }

    private static Solved failed(String key) {
        return new Solved(null, 0, 0, true, Component.translatable("message.trtr.circuit." + key));
    }

    private static Solved strike(Board it, Aerial wire, double coil) {
        Hookup hookup = Hookup.spark(it, wire);
        if (hookup.net.tooBig()) return failed("too_big");
        Spark.Report report = hookup.strike(coil);
        if (report.radiatedWatts() <= 0) return failed("no_spark");
        Hookup.Overload over = it == null ? null : hookup.punctured(report.volts());
        if (over != null) return new Solved(null, 0, 0, true, fault(it, over));
        return new Solved(new Ether.Signal(report.hertz(), report.radiatedWatts(), report.halfWidth(), 1), coil,
                Math.sqrt(report.radiatedWatts() / wire.radiationOhms(report.hertz())), true, null);
    }

    private static Solved oscillate(Board it, Aerial wire, double volts, boolean voice) {
        Hookup hookup = Hookup.transmitter(it, volts, wire);
        if (hookup.net.tooBig()) return failed("too_big");
        Transmitter.Report report = hookup.send(voice);
        if (!report.settled()) return failed("no_answer");
        Transmitter.Swing swing = report.swing();
        Hookup still = Hookup.transmitter(it, volts, wire);
        Solver solver = new Solver(still.net);
        Hookup.Overload over = solver.operate() ? still.overload(solver, 2) : null;
        if (over != null && (over.volts() || !swing.alive())) return new Solved(null, 0, 0, true, fault(it, over));
        if (!swing.alive()) return failed("silent");
        double heat = swing.inputWatts() - swing.radiatedWatts(), limit = still.plateWatts();
        if (heat > limit) {
            return new Solved(null, 0, 0, true, Component.translatable("message.trtr.circuit.plates_red", Parts.si(heat, "W"), Parts.si(limit, "W")));
        }
        return new Solved(new Ether.Signal(swing.hertz(), swing.radiatedWatts(), 0, voice ? report.depth() : 1), swing.inputWatts() + it.filamentWatts(),
                swing.amperes(), report.stops(), null);
    }

    /** 收下算好的结果。wait 为真时等它算完（测试用）。 */
    public void collect(boolean wait) {
        if (dirty) refresh();
        if (solving == null || !wait && !solving.isDone()) return;
        solved = solving.join();
        solving = null;
        Ether.of(level).changed(this);
        setChanged();
    }

    // ---- what is in the air

    @Override
    public BlockPos at() {
        return worldPosition;
    }

    @Override
    public Ether.Signal carrier() {
        return on && powered ? solved.signal : null;
    }

    @Override
    public Ether.Signal onAir() {
        return voice() || !solved.stops || keyed ? carrier() : null;
    }

    @Override
    protected double wantsWatts() {
        boolean busy = voice() || keyed || held || redstone || !tape.isEmpty() || !solved.stops;
        return !busy ? board() == null ? 0 : board().filamentWatts() : solved.signal != null ? solved.input : 0;
    }

    @Override
    protected void second(boolean power) {
        collect(false);
        if (powered != power) {
            powered = power;
            Ether.of(level).changed(this);
        }
        if (!spark()) running(power && on && !board.isEmpty());
        if (onAir() != null) proven();
    }

    private void key(boolean down) {
        if (keyed == down) return;
        keyed = down;
        Ether.of(level).changed(this);
        if (onAir() != null) proven();
        if (spark()) {
            boolean firing = down && onAir() != null;
            BlockState state = getBlockState();
            if (state.getValue(com.trtr.block.RunningState.RUNNING) != firing) {
                level.setBlock(worldPosition, state.setValue(com.trtr.block.RunningState.RUNNING, firing), 2);
            }
            if (firing && level instanceof ServerLevel server) {
                level.playSound(null, worldPosition, SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.BLOCKS, 0.35F, 1.9F);
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05, worldPosition.getZ() + 0.5,
                        4, 0.08, 0.05, 0.08, 0.02);
            }
        } else {
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.2F, down ? 1.8F : 1.6F);
        }
    }

    // ---- sending text

    /** 发一段话。发不了返回为什么。 */
    public Component send(String text) {
        collect(false);
        String clean = text.strip();
        if (clean.isEmpty()) return null;
        if (clean.length() > LONGEST) clean = clean.substring(0, LONGEST);
        if (fitting.isEmpty()) return Component.translatable("message.trtr.circuit.no_key");
        if (!on) return Component.translatable("message.trtr.circuit.switched_off");
        if (solved.fault != null) return solved.fault;
        if (solving != null) return Component.translatable("message.trtr.circuit.warming");
        if (!tape.isEmpty()) return Component.translatable("message.trtr.circuit.busy");
        code.setLength(0);
        if (voice()) {
            if (solved.signal.depth() < SHALLOW) return Component.translatable("message.trtr.circuit.shallow", String.format(Locale.ROOT, "%.0f", 100 * solved.signal.depth()));
            for (int k = 0; k < clean.length(); k += VOICE_LETTERS) {
                tape.add(new Beat(false, VOICE_TICKS, clean.substring(k, Math.min(clean.length(), k + VOICE_LETTERS))));
            }
        } else {
            if (!solved.stops) return Component.translatable("message.trtr.circuit.stuck");
            for (char c : clean.toCharArray()) {
                String[] groups = Morse.groups(c);
                for (String group : groups) {
                    for (int k = 0; k < group.length(); k++) {
                        tape.add(new Beat(true, group.charAt(k) == '-' ? 3 * Morse.DIT : Morse.DIT, null));
                        if (k < group.length() - 1) tape.add(new Beat(false, Morse.DIT, null));
                    }
                    tape.add(new Beat(false, 3 * Morse.DIT, group == groups[groups.length - 1] ? String.valueOf(c) : null));
                }
                if (groups.length == 0) tape.add(new Beat(false, 4 * Morse.DIT, " "));
            }
        }
        level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        return null;
    }

    public boolean sending() {
        return !tape.isEmpty();
    }

    /** 排定的一刻：纸带走一格，或者看手拍的字拍完了没有。 */
    void beat() {
        if (!tape.isEmpty()) {
            Beat now = tape.poll();
            key(now.down);
            if (now.done != null) Ether.of(level).symbol(this, now.done);
            if (tape.isEmpty()) finished = false;
            released = level.getGameTime();
            spaced = true;
            level.scheduleTick(worldPosition, getBlockState().getBlock(), now.ticks);
            return;
        }
        if (keyed && !held && !redstone) key(false);
        if (finished || held || redstone) return;
        long quiet = level.getGameTime() - released;
        if (!code.isEmpty() && quiet >= 3 * Morse.DIT) {
            Ether.of(level).symbol(this, String.valueOf(Morse.read(code.toString())));
            code.setLength(0);
        }
        if (!spaced && quiet >= 7 * Morse.DIT) {
            Ether.of(level).symbol(this, " ");
            spaced = true;
        }
        if (quiet >= 30 * Morse.DIT) {
            Ether.of(level).finished(this);
            finished = true;
            return;
        }
        level.scheduleTick(worldPosition, getBlockState().getBlock(), Morse.DIT);
    }

    // ---- sending by hand

    /** 手里的键（面板或红石）按下、松开。 */
    private void press() {
        boolean down = held || redstone;
        if (!tape.isEmpty() || down == keyed) return;
        collect(false);
        long now = level.getGameTime();
        key(down);
        if (down) {
            pressed = now;
            return;
        }
        long length = now - pressed;
        released = now;
        spaced = false;
        finished = false;
        // Longer than any dash: a held carrier, a lever thrown for a relay at the far end; not a letter.
        if (length <= 12 * Morse.DIT) code.append(length <= 2 * Morse.DIT ? '.' : '-');
        level.scheduleTick(worldPosition, getBlockState().getBlock(), Morse.DIT);
    }

    public void hold(boolean down) {
        if (voice()) return;
        held = down;
        press();
    }

    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (level == null || level.isClientSide()) return;
        boolean now = level.hasNeighborSignal(worldPosition);
        if (now == redstone) return;
        redstone = now;
        if (!voice()) press();
    }

    @Override
    public void act(ServerPlayer player, CircuitPayloads.Action action) {
        super.act(player, action);
        if (action.what() == CircuitPayloads.TEXT) {
            Component why = send(action.text());
            if (why != null) player.displayClientMessage(why, true);
        } else if (action.what() == CircuitPayloads.KEY) {
            hold(action.value() > 0);
        }
    }

    // ---- panel

    @Override
    protected void report(List<Component> lines) {
        collect(false);
        if (solving != null) {
            lines.add(Component.translatable("message.trtr.circuit.warming"));
            return;
        }
        if (solved.fault != null) lines.add(solved.fault);
        if (solved.signal == null) return;
        Ether.Signal out = solved.signal;
        lines.add(Component.translatable("message.trtr.circuit.radiates", Parts.si(out.hertz(), "Hz"), Parts.si(out.watts(), "W"), Parts.si(solved.amperes, "A")));
        lines.add(Component.translatable("message.trtr.circuit.draws", Parts.si(solved.input, "W")));
        if (spark()) lines.add(Component.translatable("message.trtr.circuit.broad", Parts.si(2 * out.halfWidth(), "Hz")));
        if (voice()) lines.add(Component.translatable(out.depth() < SHALLOW ? "message.trtr.circuit.shallow" : "message.trtr.circuit.depth", String.format(Locale.ROOT, "%.0f", 100 * out.depth())));
        else if (!solved.stops) lines.add(Component.translatable("message.trtr.circuit.stuck"));
        if (!spark() && volts() < board().volts()) lines.add(Component.translatable("message.trtr.circuit.low_volts", Parts.si(volts(), "V")));
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = super.panel(registries);
        tag.putBoolean("sending", sending());
        return tag;
    }
}
