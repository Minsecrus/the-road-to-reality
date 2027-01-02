package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.GasReceiver;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.AmmoniaLoop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 压缩机（docs/014、018：15 kW，全厂耗能大头）。机械负载；吸进常压气体，朝出口那一面的合成塔里打，
 * 满功率每秒 0.75 mol，到 200 atm 打不进为止。没有对着合成塔、或者没有气，就不吃功率。
 */
public class CompressorBlockEntity extends MechanicalBlockEntity implements GasReceiver {
    /** 压缩机能往里打气的高压设备：合成塔是头一个，聚合釜（docs/046）是第二个。 */
    public interface Target {
        /** 压力上限之内还装得下多少 mol。 */
        double roomMol();

        /** 打进去，装不下的退回来。 */
        Mixture inject(Mixture gas);
    }

    private Mixture buffer = Mixture.empty(Heat.AMBIENT_K);
    private double delivered;

    public CompressorBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.COMPRESSOR_ENTITY.get(), pos, state);
    }

    public Mixture intake() {
        return buffer;
    }

    /** 累计打进合成塔的 mol。 */
    public double delivered() {
        return delivered;
    }

    private Target target() {
        BlockPos pos = worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof Target converter
                ? converter : null;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        if (GasRouting.busy(this)) {
            return gas;
        }
        Mixture[] result = SynthesisBlockEntity.accept(buffer, gas, SynthesisBlockEntity.BUFFER_MOL);
        buffer = result[0];
        setChanged();
        return result[1];
    }

    @Override
    public double demandWatts() {
        Target target = target();
        return target == null || buffer.isEmpty() || target.roomMol() <= 1e-6
                ? 0 : AmmoniaLoop.COMPRESSOR_WATTS;
    }

    /** 分四级压上去，级间冷却，每一级压三四倍；越往后缸越小、压力越高，漏的差不多，按头一级算。 */
    private static final com.trtr.process.Packing.Duty PISTON = new com.trtr.process.Packing.Duty(com.trtr.process.Packing.airFlux(3, 420), AmmoniaLoop.compressorMol(1), 420, 0, com.trtr.process.Packing.RINGS);

    /** 压缩机一会儿压、一会儿吸，都自带一只飞轮，不然一转里忽快忽慢；大小照蒸汽机的比例。 */
    @Override
    public double inertia() {
        return com.trtr.process.Shafting.rotor(AmmoniaLoop.COMPRESSOR_WATTS, ratedSpeed(), 0.5);
    }

    @Override
    protected com.trtr.process.Packing.Duty piston() {
        return PISTON;
    }

    @Override
    public double[] pulses() {
        return com.trtr.process.Torsion.DOUBLE_ACTING;
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        Target target = target();
        if (ratio <= 0 || target == null || buffer.isEmpty()) {
            return;
        }
        Mixture[] parts = SynthesisBlockEntity.split(buffer, AmmoniaLoop.compressorMol(ratio));
        Mixture back = target.inject(parts[0]);
        delivered += parts[0].totalMoles() - back.totalMoles();
        buffer = parts[1].plusAll(back);
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.gas_compressor",
                String.format(java.util.Locale.ROOT, "%.1f", buffer.totalMoles()),
                String.format(java.util.Locale.ROOT, "%.1f", delivered)).append(" · ").append(status()), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("buffer", MixtureNbt.write(buffer));
        tag.putDouble("delivered", delivered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        buffer = MixtureNbt.read(tag.getCompound("buffer"));
        delivered = tag.getDouble("delivered");
    }
}
