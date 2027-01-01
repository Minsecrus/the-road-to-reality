package com.trtr.heat;

import com.trtr.TRTRBlocks;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.WoodDrying;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 湿柴垛里还有多少水。风吹着自己干，快慢看天气和露着几面；挨着窑、烟囱就拿它们的余热把水烧成汽，快得多。
 * 按经过的时间算，人走远了也在干。
 */
public class GreenStackBlockEntity extends BlockEntity implements WasteHeat.Taker {
    private static final int LOOK_TICKS = 200;

    private double waterKg = WoodDrying.STACK_WATER_KG;
    private long since = -1;

    public GreenStackBlockEntity(BlockPos pos, BlockState state) {
        super(HeatModule.GREEN_STACK_ENTITY.get(), pos, state);
    }

    public double waterKg() {
        return waterKg;
    }

    static void serverTick(Level level, BlockPos pos, GreenStackBlockEntity stack) {
        long now = level.getGameTime();
        if (stack.since < 0) stack.since = now;
        if (now - stack.since < LOOK_TICKS) return;
        long seconds = (now - stack.since) / 20;
        stack.since = now;
        stack.air(seconds);
    }

    /** 在这里的风里晾了这么多秒。淋着雨干不了。 */
    public void air(long seconds) {
        if (!(level instanceof ServerLevel server) || DryingRackBlock.wet(server, worldPosition)) return;
        lose(WoodDrying.airedKg(seconds, Atmosphere.dryingPower(server, worldPosition), FirewoodStackBlock.openFaces(server, worldPosition)));
    }

    @Override
    public double takeHeat(double joules, double kelvin) {
        double taken = Math.min(joules, Fires.SIDE_W_PER_K * Math.max(0, kelvin - com.trtr.process.Solutions.BOILING_K));
        taken = Math.min(taken, waterKg * WoodDrying.BOIL_J_PER_KG);
        if (taken <= 0) return 0;
        if (level instanceof ServerLevel server && server.random.nextInt(3) == 0) {
            server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1, worldPosition.getZ() + 0.5, 1, 0.3, 0.05, 0.3, 0.005);
        }
        lose(taken / WoodDrying.BOIL_J_PER_KG);
        return taken;
    }

    private void lose(double kg) {
        waterKg -= kg;
        setChanged();
        if (level == null) return;
        BlockState state = getBlockState();
        if (waterKg <= 1e-9) {
            level.setBlock(worldPosition, TRTRBlocks.FIREWOOD_STACK.get().defaultBlockState().setValue(FirewoodStackBlock.AXIS, state.getValue(GreenStackBlock.AXIS)), 3);
        } else if (waterKg < WoodDrying.STACK_WATER_KG / 2 && !state.getValue(GreenStackBlock.HALF)) {
            level.setBlock(worldPosition, state.setValue(GreenStackBlock.HALF, true), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", waterKg);
        tag.putLong("since", since);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        waterKg = tag.contains("water") ? tag.getDouble("water") : WoodDrying.STACK_WATER_KG;
        since = tag.contains("since") ? tag.getLong("since") : -1;
    }
}
