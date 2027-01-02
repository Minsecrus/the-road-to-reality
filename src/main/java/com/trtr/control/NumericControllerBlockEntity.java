package com.trtr.control;

import java.util.List;

import com.trtr.crafting.KnappingMenu;
import com.trtr.fit.FitModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.process.MachineTools;
import com.trtr.process.Numeric;
import com.trtr.process.Size;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 数控柜：背后贴着一台机床，照纸带上写的一段一段做（docs/052）。左面来信号就开始，右面在切着的时候有信号，上面干完了或者出了毛病有信号。
 *
 * <p>没有存储板的是六十年代的数控（NC）：纸带做一件读一遍，读多了就烂；断了电不知道刀在哪里，要人来回零。
 * 插了存储板就是后来的计算机数控（CNC）：纸带只读一遍，刀钝了自己补，丝杠的误差量过一遍也补；代价是全靠板上那节电池，
 * 电池走空再停一回电，程序、刀补、零点一起忘。尺寸怎么跑见 {@link Numeric}。
 */
public class NumericControllerBlockEntity extends ControllerBlockEntity implements MachineToolBlockEntity.Guide {
    /** 一柜子晶体管电路加两三台伺服电机，W。 */
    public static final double WATTS = 800;

    /** 停在这里的缘故。 */
    public enum Fault {
        NONE, MISREAD, CRASH;

        String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private ItemStack tape = ItemStack.EMPTY;
    /** 读进存储板的那一份。 */
    private Tape stored = Tape.BLANK;
    private final Memory memory = new Memory();
    private final Numeric numeric = new Numeric();
    private int at, done;
    private boolean running, finished;
    private Fault fault = Fault.NONE;
    /** 机床上的刀换过几回：和这里记的不一样，就是有人换过刀。 */
    private int tools = -1;
    private int signals;

    public NumericControllerBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.NUMERIC_ENTITY.get(), pos, state);
        numeric.lost(0.7);
    }

    @Override
    public MenuType<ControlMenu> menu() {
        return ControlModule.NUMERIC_MENU.get();
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    @Override
    public void pickMeasure() {
        fit();
    }

    @Nullable
    public MachineToolBlockEntity machine() {
        return level != null && level.isLoaded(measuredPos()) && level.getBlockEntity(measuredPos()) instanceof MachineToolBlockEntity tool && !tool.tool().humanPowered() ? tool : null;
    }

    /** 此刻照着做的那一份。 */
    public Tape program() {
        return memory.fitted() ? stored : Tape.of(tape);
    }

    public Numeric numeric() {
        return numeric;
    }

    public boolean running() {
        return running;
    }

    public Fault fault() {
        return fault;
    }

    public int done() {
        return done;
    }

    @Override
    protected void second(boolean powered) {
        RandomSource random = level.getRandom();
        boolean remembered = memory.second(powered);
        if (!powered && !remembered) {
            if (numeric.homed()) numeric.lost(random.nextDouble() * 2 - 1);
            if (memory.fitted()) stored = Tape.BLANK;
            running = false;
        }
        MachineToolBlockEntity machine = machine();
        if (machine != null && machine.toolChanges() != tools) {
            if (tools >= 0 || !numeric.touched()) numeric.toolChanged(machine.dullness(), random.nextGaussian());
            tools = machine.toolChanges();
            setChanged();
        }
        if (powered) {
            load(random);
            if (!running && fault == Fault.NONE && readInput(0) > 0) start();
        }
        int now = (running && powered && machine != null && machine.hasWork() ? 1 : 0) | (powered && (finished || fault != Fault.NONE) ? 2 : 0);
        if (now != signals) {
            signals = now;
            flipped(true);
        }
    }

    /** 有存储板的把纸带读进去，读一遍就够。 */
    private void load(RandomSource random) {
        if (!memory.fitted() || tape.isEmpty() || Tape.of(tape).isEmpty() || Tape.of(tape).lines().equals(stored.lines())) return;
        if (!read(random)) return;
        stored = Tape.of(tape).fresh();
        rewind();
    }

    /** 纸带过一遍读带头。读错了停下来，亮灯。 */
    private boolean read(RandomSource random) {
        Tape now = Tape.of(tape);
        if (random.nextDouble() < Numeric.misreads(now.passes())) {
            fault = Fault.MISREAD;
            running = false;
        }
        now.read().on(tape);
        setChanged();
        return fault != Fault.MISREAD;
    }

    private void rewind() {
        at = done = 0;
        finished = false;
    }

    /** 按开始。没回过零也走得动：刀在哪里它不知道，只好照它以为的走。 */
    public void start() {
        if (program().isEmpty() || machine() == null) return;
        if (finished) rewind();
        fault = Fault.NONE;
        running = true;
        setChanged();
    }

    public void hold() {
        running = false;
        setChanged();
    }

    /** 回零：退到行程开关上再数。 */
    public void home() {
        numeric.home(level.getRandom().nextGaussian());
        level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.3F, 1.6F);
        setChanged();
    }

    /** 对刀：床边挂着千分尺用千分尺，没有就拿卡钳比。 */
    public void touch() {
        MachineToolBlockEntity machine = machine();
        if (machine == null) return;
        numeric.touch(reads(machine) ? MachineTools.Measuring.MICROMETER : MachineTools.Measuring.CALLIPERS, machine.dullness(), level.getRandom().nextGaussian());
        level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.4F, 1.6F);
        setChanged();
    }

    private static boolean reads(MachineToolBlockEntity machine) {
        return machine.measure().is(KnowledgeModule.MICROMETER.get()) || machine.measure().is(FitModule.LIMIT_GAUGE.get());
    }

    /** 把丝杠从头到尾量一遍，误差记进存储板；要有存储板，床边要挂着量具。 */
    public boolean survey() {
        MachineToolBlockEntity machine = machine();
        if (!memory.fitted() || machine == null || !reads(machine) || machine.screw().isEmpty()) return false;
        numeric.survey(machine.screwForm(), level.getRandom().nextGaussian());
        setChanged();
        return true;
    }

    /** 写程序：带子在就打在带子上，有存储板又没插带子就直接改存着的。 */
    public void write(Tape changed) {
        if (!tape.isEmpty()) changed.on(tape);
        else if (memory.fitted()) stored = changed.fresh();
        else return;
        if (!tape.isEmpty() && memory.fitted()) stored = changed.fresh();
        running = false;
        rewind();
        setChanged();
    }

    private Tape editable() {
        return tape.isEmpty() ? memory.fitted() ? stored : Tape.BLANK : Tape.of(tape);
    }

    /** 摆展架和游戏测试用。 */
    public void load(ItemStack tape) {
        this.tape = tape.copyWithCount(1);
        rewind();
        setChanged();
    }

    public void remember(ItemStack board, ItemStack cell) {
        memory.fit(board, cell);
        setChanged();
    }

    // ---- 机床来问的

    @Override
    public boolean guides(BlockPos machine) {
        return isOn() && machine.equals(measuredPos());
    }

    @Override
    @Nullable
    public Item part() {
        Tape.Line line = program().line(at);
        return line == null ? null : line.part();
    }

    @Override
    public boolean cutting() {
        return running && energised();
    }

    @Override
    public void second() {
        numeric.second();
    }

    @Override
    public MachineToolBlockEntity.Cut cut(MachineTools.Setup raw, double left) {
        RandomSource random = level.getRandom();
        if (!memory.fitted() && !read(random)) return MachineToolBlockEntity.Cut.NOTHING;
        if (numeric.crashes()) {
            fault = Fault.CRASH;
            running = false;
            numeric.lost(random.nextDouble() * 2 - 1);
            level.playSound(null, measuredPos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.8F, 0.7F);
            setChanged();
            return MachineToolBlockEntity.Cut.CRASHED;
        }
        MachineToolBlockEntity machine = machine();
        double form = new MachineTools.Setup(raw.tool(), numeric.screw(raw.screw()), raw.speed(), raw.play()).form();
        return new MachineToolBlockEntity.Cut(Size.of(Math.min(numeric.spare(machine == null ? 0 : machine.dullness(), memory.fitted(), random.nextGaussian()), left - form / 2), form), false);
    }

    @Override
    public void made() {
        Tape.Line line = program().line(at);
        if (line != null && ++done >= line.count()) {
            done = 0;
            if (++at >= program().lines().size()) {
                at = 0;
                running = false;
                finished = true;
            }
        }
        setChanged();
    }

    @Override
    public boolean needsHand() {
        return energised() && machine() != null && !machine().cutter().isEmpty() && !program().isEmpty() && !finished && !(running && numeric.homed() && numeric.touched());
    }

    /** 撞过刀、断过电的回零，换过刀的对刀，然后按开始。卡住它的是别的（没刀、没料、没带子），做不了什么。 */
    @Override
    public boolean attend() {
        if (!needsHand()) return false;
        if (!numeric.homed()) home();
        else if (!numeric.touched()) touch();
        else start();
        return true;
    }

    /** 量过一件，多留了 microns 就往回拨这么多。 */
    @Override
    public void correct(double microns) {
        numeric.dial(numeric.offset() - microns);
        setChanged();
    }

    @Override
    public double repeats() {
        return 3 * Numeric.REPEAT;
    }

    // ---- 信号

    /** 右面：正切着；上面：干完了，或者出了毛病，要人来。左面收“开始”。 */
    @Override
    public int signalOn(Direction side) {
        return side == side(1) && (signals & 1) != 0 || side == Direction.UP && (signals & 2) != 0 ? 15 : 0;
    }

    @Override
    public int analogSignal() {
        return running ? Math.min(15, at + 1) : 0;
    }

    // ---- 柜面

    @Override
    protected void report(List<Component> lines) {
        MachineToolBlockEntity machine = machine();
        if (machine == null) {
            lines.add(Component.translatable("message.trtr.numeric.no_machine"));
            return;
        }
        if (fault != Fault.NONE) lines.add(Component.translatable("message.trtr.numeric.fault." + fault.key()));
        if (memory.lost()) lines.add(Component.translatable("message.trtr.control.forgot"));
        if (machine.cutter().isEmpty()) lines.add(Component.translatable("message.trtr.numeric.no_cutter"));
        if (machine.screw().isEmpty()) lines.add(Component.translatable("message.trtr.numeric.no_screw"));
        if (!numeric.homed()) lines.add(Component.translatable("message.trtr.numeric.not_homed"));
        else if (!numeric.touched()) lines.add(Component.translatable("message.trtr.numeric.not_touched"));
        Tape.Line line = program().line(at);
        if (line == null) lines.add(Component.translatable(memory.fitted() && !tape.isEmpty() ? "message.trtr.numeric.blank" : "message.trtr.numeric.no_tape"));
        else if (running) lines.add(Component.translatable(machine.hasWork() ? "message.trtr.numeric.cutting" : "message.trtr.numeric.no_blank", line.part().getDescription(), done, line.count()));
        else lines.add(Component.translatable(finished ? "message.trtr.numeric.finished" : "message.trtr.numeric.ready", line.part().getDescription(), done, line.count()));
        if (memory.fitted() && !memory.keeps()) lines.add(Component.translatable("message.trtr.control.no_cell"));
    }

    @Override
    protected void note(ServerPlayer player) {
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = common(registries);
        MachineToolBlockEntity machine = machine();
        tag.put("tape", tape.saveOptional(registries));
        memory.panel(tag);
        ListTag lines = new ListTag();
        for (Tape.Line line : (running ? program() : editable()).lines()) {
            CompoundTag one = new CompoundTag();
            one.putString("part", BuiltInRegistries.ITEM.getKey(line.part()).toString());
            one.putInt("count", line.count());
            lines.add(one);
        }
        tag.put("program", lines);
        tag.putBoolean("writes", machine != null && (!tape.isEmpty() || memory.fitted()));
        tag.putInt("at", at);
        tag.putInt("done", done);
        tag.putBoolean("running", running);
        tag.putBoolean("finished", finished);
        tag.putString("fault", fault.key());
        tag.putDouble("offset", numeric.offset());
        tag.putBoolean("homed", numeric.homed());
        tag.putBoolean("touched", numeric.touched());
        tag.putBoolean("surveyed", numeric.surveyed());
        tag.putBoolean("cutter", machine != null && !machine.cutter().isEmpty());
        tag.putInt("passes", Tape.of(tape).passes());
        return tag;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        MachineToolBlockEntity machine = machine();
        Tape now = editable();
        Tape.Line line = now.line(action.index());
        switch (action.what()) {
            case Panel.SWITCH -> switchOn(action.value() > 0);
            case Panel.EJECT -> {
                if (!tape.isEmpty()) KnappingMenu.give(player, tape);
                tape = ItemStack.EMPTY;
                if (!memory.fitted()) running = false;
            }
            case Panel.MEMORY -> {
                memory.eject(player);
                if (!memory.fitted()) stored = Tape.BLANK;
            }
            case Panel.SETPOINT -> numeric.dial(action.index() == Panel.TO ? Numeric.WHEEL * (2 * action.turned() - 1) : numeric.offset() + 5 * action.value());
            case Panel.HOME -> home();
            case Panel.TOUCH -> touch();
            case Panel.SURVEY -> player.displayClientMessage(Component.translatable("message.trtr.numeric." + (survey() ? "surveyed" : memory.fitted() ? "survey_needs_gauge" : "survey_needs_memory")), true);
            case Panel.DRY_RUN -> dryRun(player);
            case Panel.START -> start();
            case Panel.HOLD -> hold();
            case Panel.SEEN -> memory.seen();
            case Panel.STEP_ADD -> {
                if (machine != null) write(now.added(IronworksModule.parts(machine.tool()).getFirst()));
            }
            case Panel.STEP_REMOVE -> write(now.removed(action.index()));
            case Panel.STEP_TEST -> {
                if (machine == null || line == null) return;
                List<Item> parts = IronworksModule.parts(machine.tool());
                write(now.with(action.index(), new Tape.Line(parts.get(Math.floorMod(parts.indexOf(line.part()) + action.value(), parts.size())), line.count())));
            }
            case Panel.STEP_VALUE -> {
                if (line != null) write(now.with(action.index(), new Tape.Line(line.part(), Math.clamp((long) line.count() + action.value(), 1, 9999))));
            }
            default -> {
                return;
            }
        }
        setChanged();
    }

    /** 空走一遍：刀不落到料上，看它走到哪里。 */
    private void dryRun(Player player) {
        level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.3F, 1.8F);
        player.displayClientMessage(Component.translatable("message.trtr.numeric.dry." + (numeric.crashes() ? "crash" : numeric.touched() ? "clear" : "close")), true);
    }

    // ---- 手

    @Override
    public boolean wants(ItemStack held) {
        return held.getItem() instanceof TapeItem || held.is(Items.PAPER) && tape.isEmpty() || Memory.takes(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (Memory.takes(held)) {
            if (!memory.use(player, held)) player.displayClientMessage(Component.translatable("message.trtr.control.memory_in"), true);
        } else if (held.is(Items.PAPER)) {
            held.consume(1, player);
            load(new ItemStack(ControlModule.PUNCHED_TAPE.get()));
        } else {
            ItemStack old = tape;
            load(held);
            held.consume(1, player);
            if (!old.isEmpty()) KnappingMenu.give(player, old);
        }
        setChanged();
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.4F);
    }

    @Override
    public void dropContents() {
        if (level != null && !tape.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), tape);
        tape = ItemStack.EMPTY;
        if (level != null) memory.drop(level, worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("tape", tape.saveOptional(registries));
        Tape.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, stored).result().ifPresent(saved -> tag.put("stored", saved));
        memory.save(tag, registries);
        ListTag axis = new ListTag();
        for (double value : numeric.save()) axis.add(net.minecraft.nbt.DoubleTag.valueOf(value));
        tag.put("axis", axis);
        tag.putInt("at", at);
        tag.putInt("done", done);
        tag.putBoolean("running", running);
        tag.putBoolean("finished", finished);
        tag.putString("fault", fault.name());
        tag.putInt("tools", tools);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tape = ItemStack.parseOptional(registries, tag.getCompound("tape"));
        stored = Tape.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("stored") == null ? new CompoundTag() : tag.get("stored")).result().orElse(Tape.BLANK);
        memory.load(tag, registries);
        ListTag axis = tag.getList("axis", net.minecraft.nbt.Tag.TAG_DOUBLE);
        double[] saved = new double[axis.size()];
        for (int k = 0; k < saved.length; k++) saved[k] = axis.getDouble(k);
        numeric.restore(saved);
        at = tag.getInt("at");
        done = tag.getInt("done");
        running = tag.getBoolean("running");
        finished = tag.getBoolean("finished");
        for (Fault option : Fault.values()) if (option.name().equals(tag.getString("fault"))) fault = option;
        tools = tag.contains("tools") ? tag.getInt("tools") : -1;
    }
}
