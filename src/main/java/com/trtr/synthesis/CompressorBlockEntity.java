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

    private AmmoniaConverterBlockEntity target() {
        BlockPos pos = worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
        return level != null && level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AmmoniaConverterBlockEntity converter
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
        AmmoniaConverterBlockEntity target = target();
        return target == null || buffer.isEmpty() || AmmoniaLoop.room(target.loop(), target.temperatureK()) <= 1e-6
                ? 0 : AmmoniaLoop.COMPRESSOR_WATTS;
    }

    @Override
    protected void work(double ratio) {
        AmmoniaConverterBlockEntity target = target();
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
