package com.trtr.latechem;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.AirSeparation;
import com.trtr.synthesis.GasRouting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 液态空气分馏机（docs/014 M4e：压缩 + 节流膨胀 → 纯氧、纯氮）。机械负载 15 kW；
 * 吸环境空气，氧从正面（FACING）、氮从背面沿气路送出；出口没人收就放空（等于白吸）。
 */
public class AirLiquefierBlockEntity extends MechanicalBlockEntity {
    private double madeOxygen;
    private double madeNitrogen;

    public AirLiquefierBlockEntity(BlockPos pos, BlockState state) {
        super(LateChemModule.AIR_LIQUEFIER_ENTITY.get(), pos, state);
    }

    public double madeOxygen() {
        return madeOxygen;
    }

    public double madeNitrogen() {
        return madeNitrogen;
    }

    @Override
    public double demandWatts() {
        return AirSeparation.WATTS;
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || level == null) {
            return;
        }
        double oxygen = AirSeparation.oxygen(ratio);
        double nitrogen = AirSeparation.nitrogen(ratio);
        madeOxygen += oxygen;
        madeNitrogen += nitrogen;
        var facing = getBlockState().getValue(MachineBlock.FACING);
        GasRouting.send(this, facing, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.OXYGEN, oxygen));
        GasRouting.send(this, facing.getOpposite(), Mixture.of(Heat.AMBIENT_K, FluidSubstances.NITROGEN, nitrogen));
        // Argon is worth catching only where something stands on top to take it.
        var above = level.getBlockEntity(worldPosition.above());
        if (above instanceof com.trtr.fluid.GasReceiver || above instanceof com.trtr.fluid.GasHolderBlockEntity
                || level.getBlockState(worldPosition.above()).is(com.trtr.fluid.FluidModule.GAS_PIPE.get())) {
            GasRouting.send(this, net.minecraft.core.Direction.UP, Mixture.of(Heat.AMBIENT_K, com.trtr.vacuum.VacuumChemistry.ARGON, AirSeparation.argon(ratio)));
        }
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(Component.translatable("message.trtr.air_liquefier",
                String.format(java.util.Locale.ROOT, "%.1f", madeOxygen),
                String.format(java.util.Locale.ROOT, "%.1f", madeNitrogen)), true);
    }
}
