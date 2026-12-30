package com.trtr.rockbreak;

import com.trtr.process.Blasting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 炮眼的装药状态和原来的岩石。爆破规则在 process.Blasting。 */
public class DrillHoleBlockEntity extends BlockEntity {
    private BlockState original = Blocks.STONE.defaultBlockState();
    private int charge;
    private int fuse;
    private boolean tamped;
    /** 哑炮发生的时刻；−1 表示没有。 */
    private long misfiredAt = -1;

    public DrillHoleBlockEntity(BlockPos pos, BlockState state) {
        super(RockBreakModule.DRILL_HOLE_ENTITY.get(), pos, state);
    }

    public BlockState original() {
        return original;
    }

    public void setOriginal(BlockState state) {
        original = state;
        setChanged();
    }

    public int charge() {
        return charge;
    }

    public int fuse() {
        return fuse;
    }

    public boolean tamped() {
        return tamped;
    }

    public boolean isDud() {
        return misfiredAt >= 0;
    }

    public boolean dudIsLive(ServerLevel level) {
        return misfiredAt >= 0 && Blasting.dudIsLive(level.getGameTime(), misfiredAt);
    }

    public boolean addCharge() {
        if (tamped || charge >= Blasting.MAX_CHARGE) return false;
        charge++;
        setChanged();
        return true;
    }

    public boolean tamp() {
        if (tamped || charge <= 0) return false;
        tamped = true;
        setChanged();
        syncState();
        return true;
    }

    public boolean addFuse() {
        if (charge <= 0 || fuse >= Blasting.MAX_FUSE) return false;
        fuse++;
        setChanged();
        return true;
    }

    /** 点燃引线；每根引线烧一秒。 */
    public boolean light(ServerLevel level) {
        if (charge <= 0 || fuse <= 0 || getBlockState().getValue(DrillHoleBlock.LIT)) return false;
        level.setBlock(worldPosition, getBlockState().setValue(DrillHoleBlock.LIT, true), 3);
        level.scheduleTick(worldPosition, getBlockState().getBlock(), Blasting.fuseTicks(fuse));
        return true;
    }

    /** 引线烧到头。roll 是 [0,1) 的随机数：10% 哑炮。 */
    public void detonate(ServerLevel level, double roll) {
        if (charge <= 0) return;
        if (Blasting.misfires(roll)) {
            misfiredAt = level.getGameTime();
            fuse = 0;
            setChanged();
            level.setBlock(worldPosition, getBlockState().setValue(DrillHoleBlock.LIT, false), 3);
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 1.6F);
            level.sendParticles(ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, 6, 0.4, 0.4, 0.4, 0.01);
            return;
        }
        explode(level);
    }

    /** 起爆：对周围岩石按 药量 × 120 ÷ (1 + 距离²) 施加作用，没塞炮泥只有五分之一。 */
    public void explode(ServerLevel level) {
        int blast = charge;
        boolean confined = tamped;
        BlockPos center = worldPosition;
        if (blast > 0) {
            com.trtr.integration.ReactionWatch.near(level, center, com.trtr.chem.ChemWorksReactions.BLACK_POWDER);
        }
        charge = 0;
        fuse = 0;
        tamped = false;
        misfiredAt = -1;
        setChanged();
        if (blast <= 0) return;
        double reach = Blasting.reach(blast, confined);
        int radius = (int) Math.ceil(reach);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (distance > reach) continue;
                    cursor.setWithOffset(center, dx, dy, dz);
                    RockBreak.damage(level, cursor, Blasting.strength(blast, distance, confined), RockBreak.Cause.BLAST);
                }
            }
        }
        // The charge's own block last: this block entity is gone afterwards.
        if (!RockBreak.damage(level, center, Blasting.strength(blast, 0, confined), RockBreak.Cause.BLAST)) {
            level.setBlock(center, getBlockState().setValue(DrillHoleBlock.LIT, false).setValue(DrillHoleBlock.TAMPED, false), 3);
        }
        level.explode(null, center.getX() + 0.5, center.getY() + 0.5, center.getZ() + 0.5,
                (confined ? 1.0F : 2.0F) + blast * 0.5F, Level.ExplosionInteraction.NONE);
    }

    /** 泼水报废：药和引线都作废。 */
    public boolean soak(ServerLevel level) {
        if (charge <= 0 && fuse <= 0 && misfiredAt < 0) return false;
        charge = 0;
        fuse = 0;
        tamped = false;
        misfiredAt = -1;
        setChanged();
        level.setBlock(worldPosition, getBlockState().setValue(DrillHoleBlock.LIT, false).setValue(DrillHoleBlock.TAMPED, false), 3);
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
        return true;
    }

    private void syncState() {
        if (level != null && getBlockState().getValue(DrillHoleBlock.TAMPED) != tamped) {
            level.setBlock(worldPosition, getBlockState().setValue(DrillHoleBlock.TAMPED, tamped), 3);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("original", NbtUtils.writeBlockState(original));
        tag.putInt("charge", charge);
        tag.putInt("fuse", fuse);
        tag.putBoolean("tamped", tamped);
        tag.putLong("misfired_at", misfiredAt);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("original")) {
            original = NbtUtils.readBlockState(registries.lookupOrThrow(Registries.BLOCK), tag.getCompound("original"));
        }
        charge = tag.getInt("charge");
        fuse = tag.getInt("fuse");
        tamped = tag.getBoolean("tamped");
        misfiredAt = tag.contains("misfired_at") ? tag.getLong("misfired_at") : -1;
    }
}
