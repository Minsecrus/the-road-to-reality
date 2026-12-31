package com.trtr.semiconductor;

import com.trtr.environment.Pollution;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 滤风机：装在洁净室的墙或顶棚上，风机把外面的空气压过一叠折起来的滤纸。滤纸慢慢堵上，外面越脏堵得越快，换下来的扔掉。
 * 高效滤纸是 1940 年代为原子能工厂做的；整面墙出风的洁净室是 Whitfield 1962 年的主意。
 */
public class AirFilterBlockEntity extends LabBlockEntity {
    public static final double WATTS = 300;
    /** 一叠滤纸在干净空气里顶多少秒：两个游戏日。真的能用一两年，这个数是为玩法取的。 */
    public static final double PACK_SECONDS = 2400;

    private double left;
    private int clock;

    public AirFilterBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.AIR_FILTER_ENTITY.get(), pos, state);
    }

    public boolean blowing() {
        return left > 0 && ratio >= 0.5;
    }

    @Override
    protected double watts() {
        return left > 0 ? WATTS : 0;
    }

    @Override
    protected boolean fitted() {
        return left > 0;
    }

    @Override
    protected boolean showsRunning() {
        return blowing();
    }

    @Override
    public void stepSecond() {
        if (!blowing()) return;
        double dust = 9 * com.trtr.process.PollutionRules.dustSeverity(Pollution.at(level, worldPosition));
        left = Math.max(0, left - 1 - dust);
        if (level instanceof net.minecraft.server.level.ServerLevel server && ++clock % 4 == 0) {
            var out = facing().getOpposite();
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.WHITE_ASH, worldPosition.getX() + 0.5 + out.getStepX() * 0.6,
                    worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5 + out.getStepZ() * 0.6, 2, 0.2, 0.2, 0.2, 0.01);
        }
    }

    @Override
    protected boolean takes(ItemStack held) {
        return held.is(SemiconductorModule.FILTER_PACK.get());
    }

    /** 堵到一成以下才换，免得糟蹋。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!takes(one) || left > 0.1 * PACK_SECONDS) return false;
        if (!simulate) {
            left = PACK_SECONDS;
            setChanged();
        }
        return true;
    }

    @Override
    public Component status() {
        double here = CleanAir.particles(level, worldPosition.relative(facing().getOpposite()));
        return Component.translatable("message.trtr.air_filter", Math.round(100 * left / PACK_SECONDS), CleanAir.feetClass(here));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("left", left);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        left = tag.getDouble("left");
    }
}
