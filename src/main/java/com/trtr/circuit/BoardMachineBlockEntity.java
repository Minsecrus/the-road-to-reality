package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.RunningState;
import com.trtr.circuit.solve.Aerial;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.DryCells;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 里面装着一块板子的机器。板子右键插进去，蹲下空手拿出来；空手右键打开面板，拧板上的旋钮、看它此刻怎样。
 *
 * <p>电从电网来，或者盒里那节干电池：说是一节，其实是同样多的锌和二氧化锰分成六十小节串着，抽头给出 1.5 到 90 V。
 * 接交流电的机器自己带变压器和整流管，能给到 500 V。板子一换、旋钮一动才重新求解，平时不算。
 */
public abstract class BoardMachineBlockEntity extends ElectricBlockEntity implements DryCells.Holder, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.FITTING;
    }

    /**
     * 电网电压塌下去这么多秒才算断电。发电机跟着负载走，总慢一拍：电键一按，网上多出一百瓦，那一秒谁都不够吃。
     * 灯丝凉得慢，滤波电容里还有电，机器撑得过去；不然控制柜一眨眼就把记着的事全忘了。
     */
    private static final int CARRIES_OVER = 3;
    /** 电池盒的最高电压，和接直流、交流电网时的最高电压。 */
    public static final double CELL_VOLTS = 90, MAINS_VOLTS = 500;

    protected ItemStack board = ItemStack.EMPTY;
    /** 插在输出或输入上的东西：听筒、喇叭、继电器，或电键、话筒。 */
    protected ItemStack fitting = ItemStack.EMPTY;
    private ItemStack cell = ItemStack.EMPTY;
    private double owed;
    protected boolean on = true;
    protected boolean dirty = true;
    protected Aerial aerial = Aerial.NONE;
    private double available;
    /** 电网连着几秒供不上了。 */
    private int starved = CARRIES_OVER;

    protected BoardMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public CircuitBlock.Kind kind() {
        return ((CircuitBlock) getBlockState().getBlock()).kind();
    }

    public Board board() {
        return board.isEmpty() ? null : Board.of(board);
    }

    public ItemStack boardStack() {
        return board;
    }

    /** 能装在这台机器上的附件。 */
    protected abstract boolean takesFitting(ItemStack stack);

    /** 不要电也能用。 */
    protected boolean passive() {
        return false;
    }

    /** 板子、旋钮、天线或电源变了以后重新求解。 */
    protected abstract void solve();

    /** 这台机器此刻要多少功率，W；不包括待机。 */
    protected abstract double wantsWatts();

    /** 每秒一次，电已经付过。powered：电够不够。 */
    protected abstract void second(boolean powered);

    /** 面板上的几行字。 */
    protected abstract void report(List<Component> lines);

    // ---- power

    /** 接着能用的电网：有电，而且是 110 V。 */
    private boolean onGrid() {
        return starved < CARRIES_OVER;
    }

    /** 板子要的电压和电源给得出的，取小的。 */
    protected double volts() {
        Board it = board();
        return it == null ? 0 : Math.min(it.volts(), available);
    }

    protected double available() {
        return available;
    }

    private double supplyVolts() {
        if (passive()) return 0;
        if (onGrid()) return lastResult().supply().alternating() ? MAINS_VOLTS : ElectricSupply.LOW_VOLTS;
        return cell.is(ElectricModule.DRY_CELL.get()) ? CELL_VOLTS : 0;
    }

    @Override
    public double demandWatts() {
        // A watt for the pilot lamp keeps the settlement telling whether the line is alive.
        return passive() || board.isEmpty() && kind() != CircuitBlock.Kind.SPARK_TRANSMITTER ? 0 : 1 + (on ? wantsWatts() : 0);
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        starved = energised() && accepts(result.supply()) && ratio > 0.5 ? 0 : Math.min(starved + 1, CARRIES_OVER);
        double now = supplyVolts();
        if (now != available) {
            available = now;
            dirty = true;
        }
        if (level.getGameTime() % 100 < 20) {
            Aerial fresh = kind().aerial ? Aerials.measure(level, worldPosition) : Aerial.NONE;
            if (!fresh.equals(aerial)) {
                aerial = fresh;
                dirty = true;
            }
        }
        double wants = on ? wantsWatts() : 0;
        boolean powered = passive() || onGrid() || wants <= 0 && available > 0 || available > 0 && DryCells.draw(this, wants) > 0;
        if (dirty) refresh();
        second(powered && (passive() || on));
    }

    /** 立刻重新求解（交互、测试用；平时一秒最多一次）。 */
    public void refresh() {
        if (level == null || level.isClientSide()) return;
        if (kind().aerial) aerial = Aerials.measure(level, worldPosition);
        available = supplyVolts();
        dirty = false;
        solve();
    }

    protected void running(boolean running) {
        BlockState state = getBlockState();
        if (state.getValue(RunningState.RUNNING) != running) level.setBlock(worldPosition, state.setValue(RunningState.RUNNING, running), 3);
    }

    /** 装着电子管或晶体管的板子干成了活。 */
    protected void proven() {
        if (level instanceof ServerLevel server && board() != null && board().amplifies()) {
            Civilization.reach(server, Milestone.ELECTRONICS);
            com.trtr.integration.ProgressLinks.near(level, worldPosition, "radio/amplifier");
        }
    }

    // ---- hands

    @Override
    public ItemStack cell() {
        return cell;
    }

    @Override
    public void setCell(ItemStack cell) {
        this.cell = cell;
        setChanged();
    }

    @Override
    public double owed() {
        return owed;
    }

    @Override
    public void setOwed(double joules) {
        owed = joules;
        setChanged();
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.getItem() instanceof BoardItem || takesFitting(held) || !passive() && held.is(ElectricModule.DRY_CELL.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        ItemStack old;
        if (held.getItem() instanceof BoardItem item) {
            if (item.kind() == Board.Kind.COPPER_CLAD) {
                player.displayClientMessage(Component.translatable("message.trtr.circuit.not_etched"), true);
                return;
            }
            old = board;
            setBoard(held.copyWithCount(1));
        } else if (held.is(ElectricModule.DRY_CELL.get())) {
            old = cell;
            setCell(held.copyWithCount(1));
        } else {
            old = fitting;
            setFitting(held.copyWithCount(1));
        }
        held.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.4F);
        refresh();
        player.displayClientMessage(status(), true);
    }

    public void setBoard(ItemStack stack) {
        board = stack;
        changed();
    }

    public void setFitting(ItemStack stack) {
        fitting = stack;
        changed();
    }

    public ItemStack fitting() {
        return fitting;
    }

    protected void changed() {
        dirty = true;
        setChanged();
    }

    /** 拧第 part 个元件的旋钮。 */
    public void turnKnob(int part, float setting) {
        Board it = board();
        if (it == null || part < 0 || part >= it.parts().size() || !Parts.adjustable(it.parts().get(part).stack())) return;
        board.set(CircuitModule.BOARD.get(), it.set(part, setting));
        changed();
    }

    public void switchOn(boolean on) {
        this.on = on;
        changed();
    }

    public boolean isOn() {
        return on;
    }

    /** 空手右键开面板，蹲着拆：先拿板子，再拿附件和电池。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            ItemStack out = !board.isEmpty() ? board : !fitting.isEmpty() ? fitting : cell;
            if (!board.isEmpty()) board = ItemStack.EMPTY;
            else if (!fitting.isEmpty()) fitting = ItemStack.EMPTY;
            else cell = ItemStack.EMPTY;
            if (!out.isEmpty()) KnappingMenu.give(player, out);
            changed();
            refresh();
            return;
        }
        if (dirty) refresh();
        if (player instanceof ServerPlayer server) CircuitPayloads.open(server, this);
    }

    @Override
    public Component status() {
        List<Component> lines = new ArrayList<>();
        report(lines);
        return lines.isEmpty() ? Component.empty() : lines.getFirst();
    }

    /** 面板要的全部东西。 */
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("machine", kind().name());
        tag.put("board", board.saveOptional(registries));
        tag.put("fitting", fitting.saveOptional(registries));
        tag.put("cell", cell.saveOptional(registries));
        tag.putDouble("available", available);
        tag.putDouble("height", aerial.height());
        tag.putDouble("length", aerial.length());
        tag.putBoolean("on", on);
        List<Component> lines = new ArrayList<>();
        report(lines);
        tag.put("lines", CircuitPayloads.texts(lines, registries));
        return tag;
    }

    /** 面板上的动作。 */
    public void act(ServerPlayer player, CircuitPayloads.Action action) {
        switch (action.what()) {
            case CircuitPayloads.KNOB -> turnKnob(action.index(), action.value());
            case CircuitPayloads.SWITCH -> switchOn(action.value() > 0);
            default -> { }
        }
        if (dirty) refresh();
    }

    protected static Component fault(Board board, Hookup.Overload over) {
        return Component.translatable(over.volts() ? "message.trtr.circuit.punctured" : "message.trtr.circuit.burning",
                board.parts().get(over.part()).stack().getHoverName(), Parts.si(over.value(), over.volts() ? "V" : "W"),
                Parts.si(over.limit(), over.volts() ? "V" : "W"));
    }

    @Override
    public void dropContents() {
        drop(board);
        drop(fitting);
        drop(cell);
        board = fitting = cell = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("board", board.saveOptional(registries));
        tag.put("fitting", fitting.saveOptional(registries));
        tag.put("cell", cell.saveOptional(registries));
        tag.putDouble("owed", owed);
        tag.putBoolean("on", on);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        board = ItemStack.parseOptional(registries, tag.getCompound("board"));
        fitting = ItemStack.parseOptional(registries, tag.getCompound("fitting"));
        cell = ItemStack.parseOptional(registries, tag.getCompound("cell"));
        owed = tag.getDouble("owed");
        on = !tag.contains("on") || tag.getBoolean("on");
        dirty = true;
    }
}
