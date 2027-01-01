package com.trtr.electric;

import com.trtr.network.ElectricSupply;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.Paced;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 交流发电机：没有换向器，磁极转到哪边电流就朝哪边，频率就是转速。轴转慢了，频率跟着掉。
 * 蹲下空手右键微调调速器，差百分之几赫兹，好在并网时等那一拍（{@link Synchronism}）。
 */
public class AlternatorBlockEntity extends DynamoBlockEntity {
    /** 调速器的几档微调，Hz。 */
    private static final double[] TRIMS = {0, 0.05, 0.1, -0.1, -0.05};
    /** 甩出来以后，几秒内不再送电。 */
    private static final int THROWN_SECONDS = 10;

    private final class Rotor extends Node implements Synchronism.Machine {
        @Override
        public BlockPos pos() {
            return worldPosition;
        }

        @Override
        public boolean turning() {
            return output() != null;
        }

        @Override
        public double hertz() {
            return AlternatorBlockEntity.this.hertz();
        }

        @Override
        public double phase() {
            double cycles = phase + hertz() * (level.getGameTime() - phaseTick) / 20.0;
            return cycles - Math.floor(cycles);
        }

        @Override
        public BlockPos leader() {
            return leader;
        }

        @Override
        public void follow(Synchronism.Machine other) {
            if (other != this) {
                phase = other.phase();
                phaseTick = level.getGameTime();
                pulled = other.hertz();
            } else {
                pulled = 0;
            }
            if (!other.pos().equals(leader)) {
                leader = other.pos();
                setChanged();
            }
        }

        @Override
        public boolean sameShaft(Synchronism.Machine other) {
            return level.getBlockEntity(other.pos()) instanceof MechanicalBlockEntity machine && machine.networkComponent() == networkComponent();
        }

        @Override
        public void thrownOut() {
            thrown = THROWN_SECONDS;
            leader = null;
            level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0F, 0.5F);
            setChanged();
        }
    }

    /** 自己的拍子：phaseTick 那一刻走到哪里。 */
    private double phase;
    private long phaseTick;
    private int trim;
    /** 跟着别人走时的频率；自己当首领是 0。 */
    private double pulled;
    private BlockPos leader;
    private int thrown;
    private double pace = 1;

    public AlternatorBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.ALTERNATOR_ENTITY.get(), pos, state);
        phase = Math.floorMod(pos.hashCode(), 97) / 97.0;
    }

    @Override
    protected Node createNode() {
        return new Rotor();
    }

    /** 把转子拨到一周的某处（测试和展览用）。 */
    public void setPhase(double cycles) {
        phase = cycles;
        phaseTick = level.getGameTime();
    }

    public boolean thrown() {
        return thrown > 0;
    }

    public double hertz() {
        return pulled > 0 ? pulled : Synchronism.RATED_HERTZ * Math.max(0, ratio()) * pace + TRIMS[trim];
    }

    /** 带着这根轴的机器转得比额定快多少慢多少：没装调速器的蒸汽机、内燃机随负荷漂，频率跟着漂。水轮一类不管转速的按 1。 */
    private double shaftPace() {
        var component = networkComponent();
        if (component == null) return 1;
        List<BlockPos> drivers = component.cached("trtr:paced", () -> component.nodes().stream()
                .filter(pos -> level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Paced).toList());
        double fastest = 0;
        for (BlockPos pos : drivers) if (level.getBlockEntity(pos) instanceof Paced paced) fastest = Math.max(fastest, paced.pace());
        return fastest > 0 ? fastest : 1;
    }

    @Override
    public double measuredHertz() {
        return output() == null ? 0 : hertz();
    }

    @Override
    protected ElectricSupply output() {
        return level == null || ratio() <= 0 || thrown > 0 ? null : new ElectricSupply(ElectricSupply.LOW_VOLTS, hertz());
    }

    @Override
    public double demandWatts() {
        return thrown > 0 ? 0 : super.demandWatts();
    }

    @Override
    protected void work(double ratio) {
        phase = ((Rotor) electricNode()).phase();
        phaseTick = level.getGameTime();
        pace = shaftPace();
        super.work(ratio);
        if (thrown > 0) thrown--;
        if (ratio <= 0) {
            leader = null; // stopped: it has to be brought into step again
            pulled = 0;
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            double before = ((Rotor) electricNode()).phase();
            trim = (trim + 1) % TRIMS.length;
            phase = before;
            phaseTick = level.getGameTime();
            setChanged();
        }
        super.useEmpty(player);
        if (thrown > 0) player.displayClientMessage(Component.translatable("message.trtr.alternator.thrown"), true);
        else player.displayClientMessage(Component.translatable("message.trtr.alternator", String.format(java.util.Locale.ROOT, "%.2f", hertz())).append(" · ")
                .append(labour()).append(" · ").append(ElectricBlockEntity.gridStatus(this, electricResult())), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("trim", trim);
        tag.putDouble("phase", phase);
        tag.putLong("phase_tick", phaseTick);
        if (leader != null) tag.putLong("leader", leader.asLong());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        trim = Math.floorMod(tag.getInt("trim"), TRIMS.length);
        if (tag.contains("phase")) phase = tag.getDouble("phase");
        phaseTick = tag.getLong("phase_tick");
        leader = tag.contains("leader") ? BlockPos.of(tag.getLong("leader")) : null;
    }
}
