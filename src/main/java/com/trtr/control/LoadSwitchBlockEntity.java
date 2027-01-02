package com.trtr.control;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.Faults;
import com.trtr.electric.SwitchBlock;
import com.trtr.measure.Wired;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.process.LoadShedding;
import com.trtr.process.LoadShedding.Grade;
import com.trtr.signal.Contacts;
import com.trtr.signal.SignalLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 减载开关：串在一路负载前头，自己看着电网。电不够了，按拨好的先后让出来；电够了，等够时间再回来（{@link LoadShedding}）。
 * 哪一路先让、哪一路死保，由放开关的人定：停一炉电炉损失一炉料，停了水泵锅炉要烧干，停了冷库肉要坏。
 *
 * <p>断着的时候它两头都不通，就看带着电的那一头。全网黑了它也断开，来电时各路按自己的时间一路一路合上来，
 * 黑启动不会一下子压上全部负荷。
 */
public class LoadSwitchBlockEntity extends ElectricBlockEntity implements Panel, SignalLines.Listener {
    /** 扳手的三档。 */
    public enum Lever { OFF, AUTO, BY_HAND }

    private final LoadShedding relay = new LoadShedding();
    private double dropHertz, pickHertz, dropVolts, pickVolts;
    private int patience, wait;
    private Lever lever = Lever.AUTO;
    /** 有人按着不让合。 */
    private boolean held;
    private double reading;
    private boolean alternating;
    private Faults.Flag flag;

    public LoadSwitchBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.LOAD_SWITCH_ENTITY.get(), pos, state);
        grade(Grade.THIRD);
    }

    private Direction facing() {
        return getBlockState().getValue(LoadSwitchBlock.FACING);
    }

    /** 按哪一级整定。 */
    public void grade(Grade grade) {
        dropHertz = grade.dropHertz;
        pickHertz = grade.pickHertz;
        dropVolts = grade.dropVolts;
        pickVolts = grade.pickVolts;
        patience = grade.patience;
        wait = grade.wait;
        setChanged();
    }

    /** 正好是哪一级；自己拨过的是 null。 */
    public Grade grade() {
        for (Grade grade : Grade.values()) {
            if (grade.dropHertz == dropHertz && grade.pickHertz == pickHertz && grade.dropVolts == dropVolts && grade.pickVolts == pickVolts && grade.wait == wait) return grade;
        }
        return null;
    }

    public void lever(Lever lever) {
        this.lever = lever;
        if (lever == Lever.OFF && relay.closed()) move(false, Faults.Cause.HAND);
        setChanged();
    }

    public boolean closed() {
        return relay.closed();
    }

    public Faults.Flag flag() {
        return flag;
    }

    // ---- 电

    @Override
    public boolean conducts() {
        return relay.closed();
    }

    @Override
    public boolean connects(Direction side) {
        return side.getAxis() == facing().getClockWise().getAxis();
    }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return true;
    }

    /** 合着看自己，断着看两头里有电的那一头。 */
    private void look(ElectricSettlement.Result result) {
        double volts = 0, hertz = 0;
        if (relay.closed()) {
            volts = measuredVolts();
            hertz = measuredHertz();
        } else {
            for (Direction side : new Direction[] {facing().getClockWise(), facing().getCounterClockWise()}) {
                BlockPos next = worldPosition.relative(side);
                if (!level.isLoaded(next) || !(level.getBlockEntity(next) instanceof Wired line) || line.measuredVolts() <= volts) continue;
                volts = line.measuredVolts();
                hertz = line.measuredHertz();
            }
        }
        if (volts > 0) alternating = hertz > 0;
        reading = volts <= 0 ? 0 : alternating ? hertz : volts;
    }

    private double drop() {
        return alternating ? dropHertz : dropVolts;
    }

    private double pick() {
        return alternating ? pickHertz : pickVolts;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        look(result);
        boolean was = relay.closed();
        held = Contacts.told(level, worldPosition);
        if (was && held) {
            move(false, Faults.Cause.REMOTE);
        } else if (relay.second(reading, drop(), pick(), patience, wait, lever == Lever.AUTO && !held) && was != relay.closed()) {
            show(Faults.Cause.SHED);
        }
        Contacts.tell(level, worldPosition, !relay.closed());
    }

    @Override
    public void contact(Direction side, boolean closed, long time) {
        if (closed && side != Direction.UP && relay.closed() && Contacts.told(level, worldPosition)) move(false, Faults.Cause.REMOTE);
    }

    private void move(boolean closed, Faults.Cause cause) {
        if (relay.closed() == closed) return;
        if (closed) relay.close(); else relay.open();
        show(cause);
    }

    private void show(Faults.Cause cause) {
        boolean open = !relay.closed();
        if (open) flag = new Faults.Flag(cause, Double.NaN, level.getDayTime());
        setChanged();
        rejoinNetwork();
        level.playSound(null, worldPosition, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.6F, 1.1F);
        level.setBlock(worldPosition, getBlockState().setValue(SwitchBlock.OPEN, open), Block.UPDATE_CLIENTS);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        Contacts.tell(level, worldPosition, open);
    }

    // ---- 手

    /** 空手打开面板；蹲下空手直接扳：合着就拉开，断着就合上。 */
    @Override
    public void useEmpty(Player player) {
        if (!player.isShiftKeyDown() && player instanceof ServerPlayer server) {
            ControlMenu.open(server, this);
            return;
        }
        pull();
        player.displayClientMessage(status(), true);
    }

    /** 拉开就停在断开那一档；合上就回到自动。有人在远处按着，合不上。 */
    public void pull() {
        if (relay.closed()) {
            lever(Lever.OFF);
        } else if (!held) {
            if (lever == Lever.OFF) lever = Lever.AUTO;
            move(true, null);
        }
    }

    @Override
    public Component status() {
        List<Component> lines = lines();
        return lines.getFirst();
    }

    private List<Component> lines() {
        List<Component> lines = new ArrayList<>();
        String now = reading <= 0 ? "--" : String.format(Locale.ROOT, alternating ? "%.2f Hz" : "%.0f V", reading);
        lines.add(Component.translatable("message.trtr.load_switch." + (relay.closed() ? "closed" : held ? "held" : lever == Lever.OFF ? "off" : lever == Lever.BY_HAND ? "waits_for_hand"
                : relay.good() > 0 ? "counting" : "waiting"), now, Math.max(0, wait - relay.good())));
        if (!relay.closed() && flag != null) lines.add(flag.text());
        com.trtr.town.Stakes.Stake worst = behind();
        if (worst != null) lines.add(Component.translatable("message.trtr.load_switch.behind", worst.weight().title(), worst.why()));
        return lines;
    }

    /** 它后面那一路断了会怎样（{@link com.trtr.town.Stakes}）：先后由放开关的人定，这里只让他看清楚。后面什么也没有是 null。 */
    public com.trtr.town.Stakes.Stake behind() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return null;
        List<BlockPos> dark = Faults.beyond(level, worldPosition, List.of(worldPosition.relative(facing().getClockWise()), worldPosition.relative(facing().getCounterClockWise())));
        return dark.isEmpty() ? null : com.trtr.town.Stakes.worst(server, dark);
    }

    @Override
    public MenuType<ControlMenu> menu() {
        return ControlModule.LOAD_SWITCH_MENU.get();
    }

    @Override
    public boolean takes(ItemStack stack) {
        return false;
    }

    private double low() {
        return alternating ? LoadShedding.HERTZ_LOW : LoadShedding.VOLTS_LOW;
    }

    private double high() {
        return alternating ? LoadShedding.HERTZ_HIGH : LoadShedding.VOLTS_HIGH;
    }

    private double fraction(double value) {
        return (value - low()) / (high() - low());
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("low", low());
        tag.putDouble("high", high());
        tag.putBoolean("alternating", alternating);
        if (reading > 0) tag.putDouble("needle", Math.round(1000 * fraction(reading)) / 1000.0);
        tag.putDouble("drop", fraction(drop()));
        tag.putDouble("pick", fraction(pick()));
        tag.putInt("wait", wait);
        tag.putInt("good", relay.good());
        tag.putInt("lever", lever.ordinal());
        tag.putBoolean("closed", relay.closed());
        Grade grade = grade();
        tag.putString("grade", grade == null ? "own" : grade.name().toLowerCase(Locale.ROOT));
        tag.put("lines", Panel.texts(lines(), registries));
        return tag;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        switch (action.what()) {
            case Panel.LOW -> set(Math.min(at(action, drop()), pick()), pick());
            case Panel.HIGH -> set(drop(), Math.max(at(action, pick()), drop()));
            case Panel.CYCLE -> wait = action.index() == Panel.TO ? LoadShedding.wait(action.turned())
                    : Math.clamp(wait + action.value() * (wait + action.value() < 20 ? 1 : wait < 120 ? 5 : 30), LoadShedding.SHORTEST, LoadShedding.LONGEST);
            case Panel.ACTION -> lever(Lever.values()[action.stop(lever.ordinal(), Lever.values().length)]);
            case Panel.RANGE -> {
                Grade grade = grade();
                grade(Grade.values()[grade == null ? 0 : (grade.ordinal() + 1) % Grade.values().length]);
            }
            case Panel.SEEN -> {
                if (!relay.closed()) pull();
            }
            default -> {
                return;
            }
        }
        setChanged();
    }

    /** 拖到的地方是多少；交流拨到百分之一赫兹，直流拨到半伏。 */
    private double at(Panel.Action action, double now) {
        double step = alternating ? 0.01 : 0.5;
        double value = action.index() == Panel.TO ? low() + (high() - low()) * action.turned() : now + action.value() * step;
        return Math.clamp(Math.rint(value / step) * step, low(), high());
    }

    private void set(double drop, double pick) {
        if (alternating) {
            dropHertz = drop;
            pickHertz = pick;
        } else {
            dropVolts = drop;
            pickVolts = pick;
        }
    }

    /** 比较器：合着是 15。 */
    @Override
    public int analogSignal() {
        return relay.closed() ? 15 : 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("closed", relay.closed());
        tag.putInt("good", relay.good());
        tag.putDouble("drop_hertz", dropHertz);
        tag.putDouble("pick_hertz", pickHertz);
        tag.putDouble("drop_volts", dropVolts);
        tag.putDouble("pick_volts", pickVolts);
        tag.putInt("patience", patience);
        tag.putInt("wait", wait);
        tag.putString("lever", lever.name());
        tag.putBoolean("alternating", alternating);
        if (flag != null) flag.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        relay.restore(!tag.contains("closed") || tag.getBoolean("closed"), tag.getInt("good"));
        if (tag.contains("wait")) {
            dropHertz = tag.getDouble("drop_hertz");
            pickHertz = tag.getDouble("pick_hertz");
            dropVolts = tag.getDouble("drop_volts");
            pickVolts = tag.getDouble("pick_volts");
            patience = tag.getInt("patience");
            wait = tag.getInt("wait");
        }
        for (Lever option : Lever.values()) if (option.name().equals(tag.getString("lever"))) lever = option;
        alternating = tag.getBoolean("alternating");
        flag = Faults.Flag.load(tag);
    }
}
