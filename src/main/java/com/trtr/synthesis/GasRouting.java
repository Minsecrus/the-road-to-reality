package com.trtr.synthesis;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import com.trtr.chem.Mixture;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.process.SynGas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 本模块的设备往外送气：出口（朝向）那一面挨着的收气设备、储气柜、吸收塔直接收下；
 * 挨着气管、烟道就交给 {@link Atmosphere#release} 沿气路走；什么都没有，或者对方收不完，剩下的放空。
 * 水汽出设备就冷凝，不送。
 */
public final class GasRouting {
    private static final Set<BlockEntity> SENDING = Collections.newSetFromMap(new IdentityHashMap<>());

    /** 正在往外送气的设备不收自己送出去又绕回来的气。 */
    public static boolean busy(BlockEntity entity) {
        return SENDING.contains(entity);
    }

    public static void send(BlockEntity self, Direction facing, Mixture gas) {
        Level level = self.getLevel();
        if (level != null) {
            send(level, self.getBlockPos(), facing, gas, self);
        }
    }

    /** 从 from 这一格朝 facing 送气；self 是送气的设备（可以不在 from 上，例如合成塔经氨冷器出氨）。 */
    public static void send(Level level, BlockPos from, Direction facing, Mixture gas, BlockEntity self) {
        send(level, from, facing, gas, self, from);
    }

    /** 同上；没人收的气在 vent 这一格放空（发生炉的鼓风气从炉顶走，不去找侧面的水煤气管）。 */
    public static void send(Level level, BlockPos from, Direction facing, Mixture gas, BlockEntity self, BlockPos vent) {
        Mixture rest = SynGas.dried(gas);
        if (self instanceof ScrubberBlockEntity washer && !washer.solution().isEmpty() && !washer.solution().isConcentratedSulfuric()) {
            rest = com.trtr.fluid.WetChlorine.moist(rest); // 水洗过的氯是湿的
        }
        if (rest.isEmpty() || !(level instanceof ServerLevel server)) {
            return;
        }
        boolean added = SENDING.add(self);
        try {
            BlockPos target = from.relative(facing);
            BlockEntity entity = level.getBlockEntity(target);
            BlockState state = level.getBlockState(target);
            if (entity instanceof GasReceiver receiver && entity != self) {
                rest = receiver.receiveGas(rest);
            } else if (entity instanceof GasHolderBlockEntity holder && !holder.isDischarging()) {
                rest = holder.accept(rest);
            } else if (entity instanceof VesselBlockEntity vessel && vessel.kind().role() == VesselKind.Role.TOWER) {
                vessel.acceptGas(rest);
                return;
            } else if (state.is(FluidModule.GAS_PIPE.get()) || state.is(FluidModule.FLUE.get())) {
                Atmosphere.release(server, target, rest);
                return;
            }
            if (!rest.isEmpty()) {
                Atmosphere.release(server, vent, rest);
            }
        } finally {
            if (added) {
                SENDING.remove(self);
            }
        }
    }

    private GasRouting() {}
}
