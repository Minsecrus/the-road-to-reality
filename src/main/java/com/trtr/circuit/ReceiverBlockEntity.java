package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import com.trtr.circuit.solve.Aerial;
import com.trtr.circuit.solve.Airwave;
import com.trtr.circuit.solve.Receiver;
import com.trtr.integration.ProgressLinks;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 收音机：矿石机没有电源端子，靠电波自己的能量推听筒；电子管收音机供灯丝和屏压。收得到谁、多清楚，全看板子算出来的响应：
 * 要听的台在听筒里的电流，比别的台、天电杂音和耳朵的门限加起来大几倍。
 *
 * <p>输出上装听筒，站在旁边听；装喇叭，一屋子人听；装继电器，收到载波就吸合，四面输出红石信号。火花时代没有放大，
 * 继电器推不动，用的是金属屑检波器：高频电压一到零点几伏，管里的金属屑粘在一起导通，电池推动继电器，小锤再把它敲散。
 * 它连着纸带记录器，没人守着也抄得下报。
 */
public class ReceiverBlockEntity extends BoardMachineBlockEntity {
    /**
     * 两千欧耳机在 1 kHz 听得见的电流，A。当年量过的数在 10⁻⁹～10⁻⁷ 之间，看耳机也看耳朵；喇叭要推动一屋子空气，要一毫安上下。
     */
    public static final double HEARD_IN_PHONES = 1e-8, HEARD_FROM_HORN = 3e-4;
    /** 金属屑粘住要这么多伏：Marconi 用的镍银屑管在 0.1～1 V 之间。 */
    public static final double COHERES = 0.3;
    /** 比杂音大这么多倍才抄得全；一样大就全淹没了。 */
    private static final double CLEAR = 4;
    /** 耳机只有凑在跟前的人听得见，格。 */
    private static final double PHONES_REACH = 3;
    private static final int LOG = 8, LONGEST_LINE = 120;

    /** 一个台收到什么程度：听筒电流（A）和抄得下来的比例。 */
    public record Reception(double amperes, double clear) {}

    /** 求解的结果：能用的话 receiver 不为空；fault 是哪里不对；idleWatts 是没有信号时耗多少电。 */
    private record Solved(Receiver receiver, Receiver.Tuning tuning, Component fault, double idleWatts) {
        static Solved failed(Component why) {
            return new Solved(null, null, why, 0);
        }
    }

    private Solved solved = Solved.failed(null);
    private CompletableFuture<Solved> solving;
    private boolean lit;
    private final StringBuilder line = new StringBuilder();
    private Ether.Station heard;
    private final List<String> log = new ArrayList<>();
    private boolean pulled;

    public ReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(CircuitModule.RECEIVER_ENTITY.get(), pos, state);
    }

    @Override
    protected boolean passive() {
        return kind() == CircuitBlock.Kind.CRYSTAL_RECEIVER;
    }

    @Override
    protected boolean takesFitting(ItemStack stack) {
        return stack.is(CircuitModule.HEADPHONES.get()) || stack.is(CircuitModule.LOUDSPEAKER.get()) || stack.is(CircuitModule.RELAY.get())
                || stack.is(CircuitModule.COHERER.get());
    }

    private boolean cohering() {
        return fitting.is(CircuitModule.COHERER.get());
    }

    /** 输出件是拨触点的，不是给人听的。 */
    private boolean switching() {
        return cohering() || fitting.is(CircuitModule.RELAY.get());
    }

    public static Hookup.Load load(ItemStack fitting) {
        Part relay = fitting.is(CircuitModule.RELAY.get()) ? Part.of(fitting) : null;
        return fitting.is(CircuitModule.COHERER.get()) ? Hookup.COHERER : relay == null ? Hookup.PHONES : new Hookup.Load(relay.b(), relay.c());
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

    @Override
    protected void solve() {
        Ether.of(level).join(this); // onLoad comes a tick late
        solving = null;
        Board it = board();
        String missing = it == null ? "no_board" : !passive() && available() <= 0 ? "no_power"
                : aerial.height() <= 0 ? aerial.exists() ? "indoors" : "no_aerial" : fitting.isEmpty() ? "no_phones" : null;
        if (missing != null) {
            take(Solved.failed(Component.translatable("message.trtr.circuit." + missing)));
            return;
        }
        Aerial wire = aerial;
        double volts = volts();
        ItemStack output = fitting.copy();
        // A big board takes a tenth of a second: off the server's thread.
        solving = CompletableFuture.supplyAsync(() -> listen(it, volts, wire, output), Util.backgroundExecutor());
    }

    private static Solved listen(Board it, double volts, Aerial wire, ItemStack output) {
        Hookup hookup = Hookup.receiver(it, volts, wire, load(output));
        if (hookup.net.tooBig()) return Solved.failed(Component.translatable("message.trtr.circuit.too_big"));
        Receiver made = output.is(CircuitModule.COHERER.get()) ? hookup.cohere() : hookup.listen(output.is(CircuitModule.RELAY.get()));
        if (!made.works()) return Solved.failed(Component.translatable("message.trtr.circuit.no_answer"));
        Hookup.Overload over = hookup.overload(made.solver(), 1);
        if (over != null) return Solved.failed(fault(it, over));
        double watts = it.filamentWatts() + (hookup.supply < 0 ? 0 : Math.max(0, volts * made.solver().sourceCurrent(hookup.supply)));
        return new Solved(made, made.tuning(), made.howl() == null ? null : Component.translatable("message.trtr.circuit.howl", Parts.si(made.howl().hertz(), "Hz")), watts);
    }

    private void take(Solved made) {
        solved = made;
        solving = null;
        if (made.receiver == null || made.receiver.howl() != null) pull(false);
        else carrier(null);
    }

    /** 收下算好的结果。wait 为真时等它算完。 */
    private void collect(boolean wait) {
        if (dirty) refresh();
        if (solving != null && (wait || solving.isDone())) take(solving.join());
    }

    /** 板子当收音机用算出来的样子；还在算就等它算完。 */
    public Receiver receiver() {
        collect(true);
        return solved.receiver;
    }

    @Override
    protected double wantsWatts() {
        return solved.idleWatts;
    }

    @Override
    protected void second(boolean powered) {
        collect(false);
        Receiver receiver = solved.receiver;
        lit = powered && receiver != null;
        running(lit && !passive() && on);
        if (!lit) pull(false);
        if (lit && receiver.howl() != null && level.getGameTime() % 80 < 20) {
            sound(SoundEvents.NOTE_BLOCK_FLUTE.value(), 0.25F, 2);
            ProgressLinks.near(level, worldPosition, "radio/howl");
        }
    }

    // ---- listening

    private double threshold() {
        if (switching()) return cohering() ? COHERES : Part.of(fitting).a();
        return fitting.is(CircuitModule.LOUDSPEAKER.get()) ? HEARD_FROM_HORN : HEARD_IN_PHONES;
    }

    /** 一个台单独来时听筒里的电流。火花铺得宽，只有落进收音机那一段里的能量算数。 */
    private double strength(Ether.Station station, Ether.Signal signal) {
        double emf = Math.sqrt(2) * aerial.height() * Ether.of(level).field(station, signal, worldPosition);
        double best = solved.receiver.current(signal.hertz(), emf * share(signal, signal.hertz()));
        if (signal.halfWidth() > 1000) best = Math.max(best, solved.receiver.current(solved.tuning.hertz(), emf * share(signal, solved.tuning.hertz())));
        return best * signal.depth();
    }

    private double share(Ether.Signal signal, double hertz) {
        if (signal.halfWidth() <= 1000) return 1;
        double off = (hertz - signal.hertz()) / signal.halfWidth();
        return Math.sqrt(Math.min(1, solved.tuning.width() / 2 / signal.halfWidth()) / (1 + off * off));
    }

    /** 此刻收不收得到这个台。 */
    public Reception reception(Ether.Station station) {
        return reception(station, station.onAir());
    }

    private Reception reception(Ether.Station station, Ether.Signal signal) {
        collect(false);
        Receiver receiver = solved.receiver;
        if (signal == null || receiver == null || receiver.howl() != null || !passive() && !(on && available() > 0)) return new Reception(0, 0);
        double wanted = strength(station, signal);
        if (wanted <= 0) return new Reception(0, 0);
        double noise = Airwave.noise(solved.tuning.hertz(), Ether.sun(level), level.isThundering());
        double against = solved.receiver.current(solved.tuning.hertz(), Math.sqrt(2) * aerial.height() * noise);
        for (Ether.Station other : Ether.of(level).stations()) {
            Ether.Signal its = other == station ? null : other.onAir();
            if (its != null) against += strength(other, its);
        }
        if (switching()) return new Reception(wanted, wanted < threshold() ? 0 : against < threshold() ? 1 : 0);
        against += threshold() / 2;
        return new Reception(wanted, Math.clamp((wanted / against - 1) / (CLEAR - 1), 0, 1));
    }

    /** 有台开始或停下。station 为空：谁也没动，是收音机自己变了。 */
    void carrier(Ether.Station station) {
        if (switching()) {
            double most = 0;
            for (Ether.Station any : Ether.of(level).stations()) most = Math.max(most, reception(any).amperes());
            pull(most >= threshold());
            return;
        }
        Ether.Signal signal = station == null ? null : station.onAir();
        if (signal == null) return;
        Reception now = reception(station);
        if (now.amperes() < threshold()) return;
        boolean spark = signal.halfWidth() > 1000;
        float volume = (float) Math.clamp(0.25 * Math.log10(now.amperes() / threshold()) + 0.15, 0.1, 1);
        sound(now.clear() > 0.3 ? SoundEvents.NOTE_BLOCK_BIT.value() : SoundEvents.NOTE_BLOCK_SNARE.value(), volume, spark ? 0.7F : 1.6F);
    }

    void symbol(Ether.Station station, String text) {
        // A bare relay only throws its contact; the coherer set has an inker behind it.
        if (switching() && !cohering()) return;
        // The letter is known when its last stroke is over and the key is up again.
        Reception now = reception(station, station.carrier());
        // Two sets of dots on one tape cannot be read, but the tape does not know that.
        double clear = cohering() ? now.amperes() < threshold() ? 0 : now.clear() > 0 ? 1 : 0.3 : now.clear();
        if (clear <= 0 || now.amperes() < threshold()) return;
        heard = station;
        for (int k = 0; k < text.length(); k++) {
            line.append(Character.isWhitespace(text.charAt(k)) || level.random.nextDouble() < clear ? text.charAt(k) : '·');
        }
        if (line.length() > LONGEST_LINE) line.delete(0, line.length() - LONGEST_LINE);
        String shown = line.length() > 40 ? "…" + line.substring(line.length() - 40) : line.toString();
        for (ServerPlayer player : listeners()) {
            player.displayClientMessage(Component.translatable("message.trtr.circuit.copying", shown).withStyle(ChatFormatting.AQUA), true);
        }
        ProgressLinks.near(level, worldPosition, "radio/first_words");
        ProgressLinks.near(level, station.at(), "radio/first_words");
        if (passive() && !cohering()) ProgressLinks.near(level, worldPosition, "radio/no_battery");
        if (clear < 0.5) ProgressLinks.near(level, worldPosition, "radio/two_at_once");
        proven();
    }

    void finished(Ether.Station station) {
        if (heard == station) close(station.carrier());
    }

    void silence(Ether.Station station) {
        if (heard == station) close(null);
        carrier(null);
    }

    /** 一份报抄完：记进簿子，念给旁边的人。 */
    private void close(Ether.Signal signal) {
        String text = line.toString().strip();
        line.setLength(0);
        heard = null;
        if (text.isEmpty()) return;
        String entry = String.format(Locale.ROOT, "%s  %s", signal == null ? "" : Parts.si(signal.hertz(), "Hz"), text).strip();
        log.add(0, entry);
        while (log.size() > LOG) log.removeLast();
        setChanged();
        for (ServerPlayer player : listeners()) player.sendSystemMessage(Component.translatable("message.trtr.circuit.received", entry));
    }

    public List<String> log() {
        return log;
    }

    private double reach() {
        return fitting.is(CircuitModule.LOUDSPEAKER.get()) ? 16 : PHONES_REACH;
    }

    private List<ServerPlayer> listeners() {
        List<ServerPlayer> near = new ArrayList<>();
        for (Player player : level.players()) {
            if (player instanceof ServerPlayer server && player.distanceToSqr(worldPosition.getCenter()) <= reach() * reach()) near.add(server);
        }
        return near;
    }

    /** 耳机里的声音只放给凑在跟前的人；喇叭放给周围。 */
    private void sound(SoundEvent sound, float volume, float pitch) {
        if (fitting.is(CircuitModule.LOUDSPEAKER.get())) level.playSound(null, worldPosition, sound, SoundSource.RECORDS, volume, pitch);
        else for (ServerPlayer player : listeners()) player.playNotifySound(sound, SoundSource.RECORDS, 0.6F * volume, pitch);
    }

    // ---- the relay

    private void pull(boolean now) {
        if (pulled == now || level == null) return;
        pulled = now;
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3F, now ? 1.7F : 1.4F);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        setChanged();
        if (now) proven();
    }

    @Override
    public int signal() {
        return pulled ? 15 : 0;
    }

    @Override
    public int analogSignal() {
        return signal();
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
        if (solved.receiver == null || solved.receiver.howl() != null) return;
        Receiver.Tuning now = solved.tuning;
        if (now.amperesPerSquareVolt() <= 0) {
            lines.add(Component.translatable("message.trtr.circuit.deaf"));
            return;
        }
        lines.add(Component.translatable("message.trtr.circuit.tuned", Parts.si(now.hertz(), "Hz"), Parts.si(now.width(), "Hz")));
        for (Ether.Station station : Ether.of(level).stations()) {
            Ether.Signal signal = station.onAir();
            if (signal == null) continue;
            Reception it = reception(station);
            if (it.amperes() > 0.1 * threshold()) {
                lines.add(Component.translatable("message.trtr.circuit.station", Parts.si(signal.hertz(), "Hz"), Parts.si(it.amperes(), cohering() ? "V" : "A"),
                        String.format(Locale.ROOT, "%.0f", 100 * it.clear())));
            }
        }
        if (volts() < board().volts() && !passive()) lines.add(Component.translatable("message.trtr.circuit.low_volts", Parts.si(volts(), "V")));
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = super.panel(registries);
        ListTag entries = new ListTag();
        log.forEach(entry -> entries.add(StringTag.valueOf(entry)));
        tag.put("log", entries);
        tag.putString("line", line.toString());
        return tag;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag entries = new ListTag();
        log.forEach(entry -> entries.add(StringTag.valueOf(entry)));
        tag.put("log", entries);
        tag.putBoolean("pulled", pulled);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        log.clear();
        for (var entry : tag.getList("log", 8)) log.add(entry.getAsString());
        pulled = tag.getBoolean("pulled");
    }
}
