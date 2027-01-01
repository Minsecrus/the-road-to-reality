package com.trtr.power;

import com.trtr.chem.Solution;
import com.trtr.process.MechanicalPower;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 链泵（docs/018 负载）：每 8 格扬程 200 W，满速每秒 100 mB。
 * 从泵的正下方往下找水面（中间只能是空气、链条之类不挡路的东西），边提边从出水口（FACING 一侧）放出去：
 * 取和放都走 {@link Waters}，所以井抽得干，围着的水池灌得满，灌满了泵就停。
 */
public class ChainPumpBlockEntity extends MechanicalBlockEntity {
    public static final int MAX_DEPTH = 64;

    /** 上一秒真的提上了水。 */
    private boolean lifting;

    public ChainPumpBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.CHAIN_PUMP_ENTITY.get(), pos, state);
    }

    @Override
    public boolean connects(net.minecraft.core.Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    /** 下方最近的水；被挡住或太深返回 null。 */
    public BlockPos intake() {
        return intake(level, worldPosition, MAX_DEPTH);
    }

    /** 从 pump 往下最多 reach 格，链子、泵杆碰到的第一格水。 */
    public static BlockPos intake(net.minecraft.world.level.Level level, BlockPos pump, int reach) {
        if (level == null) return null;
        BlockPos.MutableBlockPos cursor = pump.mutable();
        for (int depth = 1; depth <= reach; depth++) {
            cursor.move(0, -1, 0);
            if (!level.isLoaded(cursor)) return null;
            if (level.getFluidState(cursor).is(FluidTags.WATER)) return cursor.immutable();
            if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return null;
        }
        return null;
    }

    /** 扬程：泵到水面的格数。 */
    public int head() {
        BlockPos intake = intake();
        return intake == null ? 0 : worldPosition.getY() - intake.getY();
    }

    private BlockPos outlet() {
        return worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
    }

    /** 链轮慢慢转，快了水都甩在半路。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return canLift(level, worldPosition, intake(), outlet()) ? MechanicalPower.pump(head()) : 0;
    }

    /** 提得了水：井里有水、没冻，出水口没堵也没灌满。 */
    public static boolean canLift(net.minecraft.world.level.Level level, BlockPos pump, BlockPos intake, BlockPos outlet) {
        return level instanceof ServerLevel server && intake != null && !Waters.frozen(level, intake)
                && Waters.has(server, intake) && Waters.room(server, outlet) > 1;
    }

    /** 为什么提不上水；提得了返回 null。 */
    public static Component trouble(net.minecraft.world.level.Level level, BlockPos pump, BlockPos intake, BlockPos outlet) {
        if (intake == null) return Component.translatable("message.trtr.pump_no_water");
        if (canLift(level, pump, intake, outlet)) return null;
        return Component.translatable(Waters.frozen(level, intake) ? "message.trtr.pump_frozen"
                : level instanceof ServerLevel server && Waters.room(server, outlet) <= 1 ? "message.trtr.pump_outlet_full" : "message.trtr.pump_no_water");
    }

    /** 提一秒水，最多 milliBuckets。出水口看得见水，返回提了多少。 */
    public static double lift(ServerLevel level, BlockPos pump, BlockPos intake, BlockPos outlet, double milliBuckets) {
        Solution water = Waters.draw(level, intake, Math.min(milliBuckets, Waters.room(level, outlet)), pump);
        if (water.isEmpty()) return 0;
        Waters.release(level, outlet, water, pump);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, outlet.getX() + 0.5, outlet.getY() + 0.3, outlet.getZ() + 0.5,
                8, 0.2, 0.1, 0.2, 0.05);
        if (level.getGameTime() % 80 == 0) level.playSound(null, pump, SoundEvents.WATER_AMBIENT, SoundSource.BLOCKS, 0.4F, 1.2F);
        return water.waterMb();
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        BlockPos intake = ratio <= 0 ? null : intake();
        lifting = canLift(level, worldPosition, intake, outlet())
                && lift((ServerLevel) level, worldPosition, intake, outlet(), MechanicalPower.PUMP_MB_PER_SECOND * ratio) > 0;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return lifting;
    }

    @Override
    public void useEmpty(Player player) {
        int head = head();
        Component trouble = trouble(level, worldPosition, intake(), outlet());
        player.displayClientMessage(trouble != null ? trouble
                : Component.translatable("message.trtr.pump_status", head, watts(MechanicalPower.pump(head)), status()), true);
    }
}
