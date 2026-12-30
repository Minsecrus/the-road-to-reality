package com.trtr.power;

import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水力风箱（docs/013 水力）：150 W，满速时等于连续手拉。接在凸轮轴侧面，风嘴对着炉子。
 * 每个冲程给炉子 5 秒风量；满速每 5 秒一个冲程，降速时冲程变稀，风就断断续续。
 */
public class PoweredBellowsBlockEntity extends MechanicalBlockEntity {
    /** 一个冲程顶多少秒的风，与手拉风箱一致。 */
    public static final int STROKE_SECONDS = CrucibleFurnaceBlockEntity.BLAST_PER_PUMP;

    private double credit;
    private int strokes;

    public PoweredBellowsBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.BELLOWS_ENTITY.get(), pos, state);
    }

    @Override
    public boolean isReciprocating() {
        return true;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return other.isCamshaft();
    }

    private BlockPos targetPos() {
        return worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
    }

    private BlockEntity target() {
        BlockPos pos = targetPos();
        if (level == null || !level.isLoaded(pos)) return null;
        BlockEntity entity = level.getBlockEntity(pos);
        // 追加：凡是皮风箱吹得动的设备（forge.BlastTarget：锻炉、灰吹炉、石灰窑、玻璃窑……）水力风箱也吹得动。
        return entity instanceof BlastReceiver || entity instanceof CrucibleFurnaceBlockEntity
                || entity instanceof com.trtr.forge.BlastTarget blown && blown.takesBlast() ? entity : null;
    }

    /** 做过的冲程数。 */
    public int strokes() {
        return strokes;
    }

    @Override
    public double demandWatts() {
        return target() == null ? 0 : MechanicalPower.BELLOWS_WATTS;
    }

    @Override
    protected void work(double ratio) {
        BlockEntity target = target();
        if (ratio <= 0 || target == null) return;
        if (credit <= 0) {
            if (target instanceof BlastReceiver receiver) {
                receiver.pump();
            } else if (target instanceof CrucibleFurnaceBlockEntity furnace) {
                furnace.pump();
            } else if (target instanceof com.trtr.forge.BlastTarget blown) {
                blown.blast();
            }
            strokes++;
            credit += STROKE_SECONDS;
            Direction facing = getBlockState().getValue(MachineBlock.FACING);
            level.playSound(null, worldPosition, SoundEvents.PHANTOM_FLAP, SoundSource.BLOCKS, 0.5F, 0.6F);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.POOF, worldPosition.getX() + 0.5 + facing.getStepX() * 0.55,
                        worldPosition.getY() + 0.3, worldPosition.getZ() + 0.5 + facing.getStepZ() * 0.55, 3, 0.05, 0.05, 0.05, 0.01);
            }
        }
        credit -= ratio;
        setChanged();
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(target() == null ? Component.translatable("message.trtr.powered_bellows_no_furnace")
                : status(), true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("credit", credit);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        credit = tag.getDouble("credit");
    }
}
