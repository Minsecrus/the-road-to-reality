package com.trtr.power;

import java.util.List;
import com.trtr.item.HammerItem;
import com.trtr.network.TorqueCurve;
import com.trtr.process.Cam;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 水力锻锤（docs/013 水力）：接在凸轮轴侧面，凸块把一百公斤的锤头顶起来，松开让它砸下去。顶足三十厘米，一锤抵手锤两锤；
 * 一圈几锤、落多高看凸轮轴怎么刻（{@link Cam}）。轴太快，锤头没落到底又被顶起来，就白白晃着。
 * 正下方的方块实体若是 {@link HammerTarget}（砧）就锤它；否则把锤头下面躺着的矿块敲成碎矿，
 * 成分原样保留（与石锤同一条规则）。没有东西可锤时空转，不占功率。
 */
public class TripHammerBlockEntity extends MechanicalBlockEntity {
    private double progress;

    public TripHammerBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.TRIP_HAMMER_ENTITY.get(), pos, state);
    }

    @Override
    public boolean isReciprocating() {
        return true;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return other.isCamshaft();
    }

    private HammerTarget anvil() {
        BlockPos below = worldPosition.below();
        return level != null && level.isLoaded(below) && level.getBlockEntity(below) instanceof HammerTarget target
                ? target : null;
    }

    /** 锤头下面的矿块：躺在下方方块顶面上的掉落物。 */
    private List<ItemEntity> oreBeneath() {
        AABB area = new AABB(worldPosition).expandTowards(0, -0.25, 0);
        return level.getEntitiesOfClass(ItemEntity.class, area,
                entity -> entity.isAlive() && HammerItem.isOreChunk(entity.getItem()));
    }

    private boolean hasWork() {
        HammerTarget anvil = anvil();
        return anvil != null ? anvil.wantsBlows() : !oreBeneath().isEmpty();
    }

    /** 凸轮轴一圈拨两下锤尾，一秒一锤正好是每分钟三十转。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public TorqueCurve resistance() {
        return level != null && hasWork() ? pushedBy().torque(MechanicalPower.TRIP_HAMMER_KG * MechanicalPower.GRAVITY, MechanicalPower.GRAVITY) : null;
    }

    @Override
    public double demandWatts() {
        TorqueCurve pull = resistance();
        return pull == null ? 0 : pull.at(ratedSpeed()) * ratedSpeed();
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !hasWork()) {
            progress = 0;
            return;
        }
        int lifts = lifted(ratio);
        if (lifts > 0 && !pushedBy().lands(speed(), MechanicalPower.GRAVITY)) {
            level.playSound(null, worldPosition, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.5F, 0.6F); // the next cam catches the tail in the air
            return;
        }
        for (int i = 0; i < lifts; i++) strike(pushedBy().height() / Cam.FULL_LIFT);
        setChanged();
    }

    /** 砸一锤；part 是落下来的高度占足升程的几成。低的几锤合起来才碎得了一块矿。 */
    private void strike(double part) {
        HammerTarget anvil = anvil();
        if (anvil != null) {
            if (anvil.wantsBlows()) anvil.strike(MechanicalPower.TRIP_HAMMER_FORCE * part);
        } else {
            List<ItemEntity> ores = oreBeneath();
            if (ores.isEmpty()) return;
            progress += part;
            if (progress < 1 - 1e-9) return;
            progress = 0;
            ItemEntity ore = ores.getFirst();
            ItemStack stack = ore.getItem().copy();
            ItemStack crushed = PowerRecipes.crush(stack.split(1));
            Vec3 at = ore.position();
            if (stack.isEmpty()) ore.discard(); else ore.setItem(stack);
            lay(crushed, at);
        }
        level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.3F, 0.7F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.CRIT, worldPosition.getX() + 0.5, worldPosition.getY() + 0.1,
                    worldPosition.getZ() + 0.5, 4, 0.2, 0.05, 0.2, 0.05);
        }
    }

    private void lay(ItemStack stack, Vec3 at) {
        ItemEntity entity = new ItemEntity(level, at.x, at.y, at.z, stack);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.setDefaultPickUpDelay();
        level.addFreshEntity(entity);
    }

    @Override
    public boolean wants(ItemStack held) {
        return HammerItem.isOreChunk(held);
    }

    /** 把手里的矿块摆到锤头下面。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        placeOre(held.split(held.getCount()));
    }

    public void placeOre(ItemStack stack) {
        lay(stack, new Vec3(worldPosition.getX() + 0.5, worldPosition.getY() + 0.02, worldPosition.getZ() + 0.5));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        progress = tag.getDouble("progress");
    }
}
