package com.trtr.control;

import java.util.List;

import com.trtr.crafting.KnappingMenu;
import com.trtr.measure.Quantity;
import com.trtr.process.ControlRules;
import com.trtr.process.Registers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 可编程控制器（Modicon 084，1969）：插一张程序卡，照卡上的步序表一步一步走。
 * 背后读设备的数，左右两面收信号，正面、上面、下面各送一路输出。
 *
 * <p>一秒钟看一遍（扫描），所以每一步至少占一秒：这是它的扫描周期，和真机一样是写程序时要算进去的。
 * 停电以后回到第一步重新开始——没有后备电池，停电就冷启动，所以产线得设计成从头来也不出事。
 *
 * <p>插上存储板（{@link Memory}）就有了寄存器，能数件数、记读数；板上有电池，来电以后从停下的那一步接着走。
 * 接着走省得从头来，可是炉子凉了、槽子空了，它不知道。电池走空了，数就全忘了，又从头来。
 */
public class SequencerBlockEntity extends ControllerBlockEntity {
    /** 一台装着集成电路的控制器耗的功率，W。 */
    public static final double WATTS = 40;

    private ItemStack card = ItemStack.EMPTY;
    private int at;
    private int seconds;
    private int outputs;
    private double reading = Double.NaN;
    private final Channel channel = new Channel();
    private final int[] inputs = new int[Program.INPUTS];
    /** 走完一整圈的次数：看得出它真在跑。 */
    private int rounds;
    private final Memory memory = new Memory();

    public SequencerBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.SEQUENCER_ENTITY.get(), pos, state);
    }

    @Override
    public net.minecraft.world.inventory.MenuType<ControlMenu> menu() {
        return ControlModule.SEQUENCER_MENU.get();
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    public Program program() {
        return Program.of(card);
    }

    public ItemStack cardStack() {
        return card;
    }

    public int at() {
        return at;
    }

    public int rounds() {
        return rounds;
    }

    public Quantity quantity() {
        return channel.quantity();
    }

    /** 摆鸡架和游戏测试用：插一张写好的卡。 */
    public void load(ItemStack card) {
        this.card = card.copyWithCount(1);
        at = 0;
        seconds = 0;
        rounds = 0;
        setChanged();
    }

    public void setQuantity(Quantity quantity) {
        channel.set(quantity);
        setChanged();
    }

    /** 放下去的时候看一眼背后是什么。 */
    @Override
    public void pickMeasure() {
        if (pick(channel)) setChanged();
    }

    @Override
    protected void second(boolean powered) {
        reading = wired() ? channel.received(level, milliamps()) : channel.now(level, measuredPos(), measuredSide());
        for (int k = 0; k < inputs.length; k++) inputs[k] = readInput(k);
        Program program = program();
        boolean remembered = memory.second(powered);
        if (!powered || program.isEmpty()) {
            // 停电：输出全落下来；没有电池记着走到哪里的，下次来电从第一步重新开始。
            if (!remembered || program.isEmpty()) {
                at = 0;
                seconds = 0;
            }
            hold(0);
            return;
        }
        if (at >= program.steps().size()) at = 0;
        Program.Step step = program.step(at);
        hold(step.outputs());
        seconds++;
        if (step.remembers() && !memory.fitted()) return; // it has nothing to count on: stands here, and says so
        if (!ControlRules.satisfied(step.test(), step.value(), reading, inputs, seconds)) return;
        boolean reached = step.test() != ControlRules.Test.REACHED || memory.registers.get(step.register()) >= step.value();
        if (reached) memory.registers.apply(step.op(), step.register(), reading);
        int wanted = reached ? step.next() : at + 1, next = wanted >= 0 && wanted < program.steps().size() ? wanted : 0;
        if (next <= at) rounds++;
        at = next;
        seconds = 0;
        setChanged();
    }

    private void hold(int now) {
        if (now == outputs) return;
        outputs = now;
        flipped(true);
    }

    @Override
    protected void note(ServerPlayer player) {
        channel.note(player, level, subject(), reading, "programmable_controller");
    }

    /** 哪一面是第几路输出：正面出 1，上面出 2，右面出 3。左面收信号，背面贴着设备，底下进线。 */
    private int outputIndex(Direction side) {
        if (side == facing()) return 0;
        if (side == Direction.UP) return 1;
        if (side == side(1)) return 2;
        return -1;
    }

    @Override
    public int signalOn(Direction side) {
        int index = outputIndex(side);
        return index >= 0 && (outputs & 1 << index) != 0 ? 15 : 0;
    }

    @Override
    public int signal() {
        return outputs != 0 ? 15 : 0;
    }

    /** 比较器读的是走到第几步。 */
    @Override
    public int analogSignal() {
        return program().isEmpty() ? 0 : Math.min(15, at + 1);
    }

    @Override
    protected void report(List<Component> lines) {
        Program program = program();
        if (card.isEmpty()) {
            lines.add(Component.translatable("message.trtr.control.no_card"));
            return;
        }
        if (program.isEmpty()) {
            lines.add(Component.translatable("message.trtr.control.empty_card"));
            return;
        }
        Program.Step step = program.step(Math.min(at, program.steps().size() - 1));
        lines.add(Component.translatable("message.trtr.control.at_step", at + 1, program.steps().size(),
                ControlModule.describe(step, channel), seconds));
        if (step.remembers() && !memory.fitted()) lines.addFirst(Component.translatable("message.trtr.control.no_memory"));
        if (memory.lost()) lines.addFirst(Component.translatable("message.trtr.control.forgot"));
        if (memory.fitted() && !memory.keeps()) lines.add(Component.translatable("message.trtr.control.no_cell"));
        else if (memory.fitted() && memory.percent() < Memory.LOW) lines.add(Component.translatable("message.trtr.control.low_cell", memory.percent()));
        if (!isOn()) lines.add(Component.translatable("message.trtr.control.switched_off"));
        if (wired() && Double.isNaN(reading)) lines.add(silence(channel));
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = common(registries);
        tag.put("card", card.saveOptional(registries));
        channel.panel(tag);
        Panel.put(tag, "reading", reading);
        tag.putInt("at", at);
        tag.putInt("seconds", seconds);
        tag.putInt("outputs", outputs);
        tag.putInt("rounds", rounds);
        tag.putIntArray("inputs", inputs.clone());
        memory.panel(tag);
        return tag;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        Program program = program();
        Program.Step step = program.step(action.index());
        Program changed = switch (action.what()) {
            case Panel.STEP_ADD -> program.added();
            case Panel.STEP_REMOVE -> program.removed(action.index());
            case Panel.STEP_TEST -> step == null ? program : program.with(action.index(), step.with(test(step.test(), action.value())));
            case Panel.STEP_VALUE -> step == null ? program : program.with(action.index(), step.with(dialled(step, action.value())));
            case Panel.STEP_OP -> step == null || !memory.fitted() ? program : program.with(action.index(), step.doing(
                    Registers.Op.values()[Math.floorMod(step.op().ordinal() + action.value(), Registers.Op.values().length)], step.register()));
            case Panel.STEP_REGISTER -> step == null || !memory.fitted() ? program : program.with(action.index(), step.doing(step.op(), Math.floorMod(step.register() + action.value(), Registers.COUNT)));
            case Panel.STEP_OUTPUT -> step == null ? program : program.with(action.index(), step.toggle(Math.clamp(action.value(), 0, Program.OUTPUTS - 1)));
            case Panel.STEP_NEXT -> step == null ? program : program.with(action.index(), step.to(Math.floorMod(step.next() + action.value(), Math.max(1, program.steps().size()))));
            default -> null;
        };
        if (changed != null) {
            if (card.isEmpty()) return;
            changed.on(card);
            at = 0;
            seconds = 0;
            setChanged();
            return;
        }
        switch (action.what()) {
            case Panel.SWITCH -> switchOn(action.value() > 0);
            case Panel.EJECT -> eject(player);
            case Panel.MEMORY -> memory.eject(player);
            case Panel.SEEN -> memory.seen();
            case Panel.REWIND -> {
                at = 0;
                seconds = 0;
                rounds = 0;
            }
            case Panel.MEASURE -> {
                fit();
                channel.next(level, measuredPos(), measuredSide());
            }
            case Panel.RANGE -> {
                fit();
                channel.nextRange();
            }
            default -> {
                return;
            }
        }
        setChanged();
    }

    /** 换一种条件；没有存储板的柜子里没有“数够了”这一种。 */
    private ControlRules.Test test(ControlRules.Test now, int by) {
        ControlRules.Test[] all = ControlRules.Test.values();
        int next = Math.floorMod(now.ordinal() + by, all.length);
        if (all[next] == ControlRules.Test.REACHED && !memory.fitted()) next = Math.floorMod(next + Integer.signum(by), all.length);
        return all[next];
    }

    /** 各个寄存器里的数。 */
    public Registers registers() {
        return memory.registers;
    }

    /** 摆展架和游戏测试用：插上存储板和电池，电池可以是空的。 */
    public void remember(ItemStack board, ItemStack cell) {
        memory.fit(board, cell);
        setChanged();
    }

    /** 把这一步的那个数拨几下：秒数和红石强度一下走 1，读数一下走表盘的一小格，不出量程。 */
    private double dialled(Program.Step step, int clicks) {
        return switch (step.test()) {
            case ABOVE, BELOW -> Math.clamp(step.value() + clicks * channel.knob(), channel.dial().low(), channel.dial().high());
            default -> Math.max(0, step.value() + clicks);
        };
    }

    // ---- 手

    @Override
    public boolean wants(ItemStack held) {
        return held.getItem() instanceof ProgramCardItem || Memory.takes(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (Memory.takes(held)) {
            if (memory.use(player, held)) level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.2F);
            else player.displayClientMessage(Component.translatable("message.trtr.control.memory_in"), true);
            setChanged();
            return;
        }
        ItemStack old = card;
        card = held.copyWithCount(1);
        held.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        at = 0;
        seconds = 0;
        rounds = 0;
        setChanged();
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.4F);
        player.displayClientMessage(status(), true);
    }

    /** 蹲下空手右键：把卡抽出来。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !card.isEmpty()) eject(player);
        else super.useEmpty(player);
    }

    private void eject(Player player) {
        if (card.isEmpty()) return;
        KnappingMenu.give(player, card);
        card = ItemStack.EMPTY;
        hold(0);
        setChanged();
    }

    @Override
    public void dropContents() {
        if (level != null && !card.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), card);
        }
        card = ItemStack.EMPTY;
        if (level != null) memory.drop(level, worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("card", card.saveOptional(registries));
        channel.save(tag);
        tag.putInt("at", at);
        tag.putInt("seconds", seconds);
        tag.putInt("outputs", outputs);
        tag.putInt("rounds", rounds);
        memory.save(tag, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        card = ItemStack.parseOptional(registries, tag.getCompound("card"));
        channel.load(tag);
        at = tag.getInt("at");
        seconds = tag.getInt("seconds");
        outputs = tag.getInt("outputs");
        rounds = tag.getInt("rounds");
        memory.load(tag, registries);
    }
}
