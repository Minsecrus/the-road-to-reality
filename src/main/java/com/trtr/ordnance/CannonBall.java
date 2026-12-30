package com.trtr.ordnance;

import com.trtr.mining.RockHardness;
import com.trtr.process.Gunnery;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 飞着的铁弹。一刻里可能连着打穿几格，所以自己走碰撞；动能花完就落地，捡回来还能用。 */
public class CannonBall extends ThrowableItemProjectile {
    private static final double GRAVITY = 0.05;
    private static final double DRAG = 0.99;
    /** 每单位动能的伤害；打在一个活物身上花掉的动能。 */
    private static final double DAMAGE = 2;
    private static final double BODY_COST = 2;
    private static final int MOST_HITS_A_TICK = 24;

    private double energy;
    private final IntOpenHashSet struck = new IntOpenHashSet();

    public CannonBall(EntityType<? extends CannonBall> type, Level level) {
        super(type, level);
    }

    public CannonBall(Level level, Vec3 from, Vec3 motion, double energy, ItemStack ball) {
        super(OrdnanceModule.BALL_ENTITY.get(), from.x, from.y, from.z, level);
        setItem(ball);
        setDeltaMovement(motion);
        this.energy = energy;
    }

    @Override
    protected Item getDefaultItem() {
        return OrdnanceModule.CANNON_BALL.get();
    }

    @Override
    protected double getDefaultGravity() {
        return GRAVITY;
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return super.canHitEntity(target) && !struck.contains(target.getId());
    }

    @Override
    public void tick() {
        baseTick();
        if (!level().isClientSide()) {
            for (int hits = 0; hits < MOST_HITS_A_TICK; hits++) {
                HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
                if (hit.getType() == HitResult.Type.MISS) break;
                boolean through = hit instanceof BlockHitResult block ? smash(block.getBlockPos()) : hit instanceof EntityHitResult body && strike(body.getEntity());
                if (!through) {
                    rest(hit.getLocation());
                    return;
                }
            }
            if (tickCount > 600) discard();
        }
        Vec3 motion = getDeltaMovement();
        setPos(position().add(motion));
        updateRotation();
        setDeltaMovement(motion.scale(isInWater() ? 0.6 : DRAG));
        applyGravity();
    }

    /** 花掉一份动能；速度跟着慢下来。 */
    private void spend(double cost) {
        double left = Math.max(0, energy - cost);
        setDeltaMovement(getDeltaMovement().scale(Math.sqrt(left / energy)));
        energy = left;
    }

    /** 打穿这一格要多少动能；打不动返回无穷大。 */
    public static double cost(Level level, BlockPos pos, BlockState state) {
        double strength = state.getDestroySpeed(level, pos);
        if (strength < 0) return Double.POSITIVE_INFINITY;
        if (strength <= 0.35) return 0.3; // glass, leaves, plants
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) {
            double hardness = RockHardness.of(state, level, pos);
            return hardness > Gunnery.ROCK_LIMIT ? Double.POSITIVE_INFINITY : hardness;
        }
        return state.is(BlockTags.MINEABLE_WITH_AXE) ? Gunnery.WOOD_COST : 2; // earth and sand soak it up
    }

    private boolean smash(BlockPos pos) {
        BlockState state = level().getBlockState(pos);
        double cost = cost(level(), pos, state);
        if (cost >= energy || !level().getGameRules().getBoolean(GameRules.RULE_PROJECTILESCANBREAKBLOCKS)
                || getOwner() instanceof Player player && !level().mayInteract(player, pos)) {
            level().playSound(null, pos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0F, 0.6F);
            return false;
        }
        level().destroyBlock(pos, true, getOwner());
        spend(cost);
        return true;
    }

    private boolean strike(Entity body) {
        struck.add(body.getId());
        body.hurt(damageSources().thrown(this, getOwner()), (float) (energy * DAMAGE));
        if (energy <= BODY_COST) return false;
        spend(BODY_COST);
        return true;
    }

    private void rest(Vec3 where) {
        Vec3 back = where.subtract(getDeltaMovement().normalize().scale(0.3));
        setPos(back);
        spawnAtLocation(getItem());
        discard();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("energy", energy);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        energy = tag.getDouble("energy");
    }
}
