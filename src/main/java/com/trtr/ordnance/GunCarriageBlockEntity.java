package com.trtr.ordnance;

import java.util.UUID;

import com.trtr.component.Compositions;
import com.trtr.haulage.Carried;
import com.trtr.process.Gunnery;
import com.trtr.rockbreak.DrillHoleBlock;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 炮架上的炮：前装滑膛。先架炮管，再装药（最多 4 份）、装弹，火门里可以插引线；火把或火镰点火。
 * 插了引线，每根烧 3 秒；没插就当场响，人还站在旁边。炸不炸膛见 {@link Gunnery}。
 */
public class GunCarriageBlockEntity extends BlockEntity {
    /** 三档仰角，度。 */
    public static final double[] ELEVATIONS = {0, 22.5, 45};
    public static final int MAX_FUSE = 3;
    public static final int FUSE_TICKS = 60;
    public static final float BURST_POWER = 3.0F;

    private ItemStack barrel = ItemStack.EMPTY;
    private ItemStack ball = ItemStack.EMPTY;
    private int powder;
    private int fuse;
    private boolean lit;
    private UUID gunner;

    public GunCarriageBlockEntity(BlockPos pos, BlockState state) {
        super(OrdnanceModule.GUN_ENTITY.get(), pos, state);
    }

    public boolean isLit() {
        return lit;
    }

    public static boolean wants(ItemStack held) {
        return held.is(OrdnanceModule.CANNON_BARREL.get()) || held.is(RockBreakModule.BLACK_POWDER.get()) || held.is(OrdnanceModule.CANNON_BALL.get())
                || held.is(RockBreakModule.FUSE.get()) || DrillHoleBlock.isIgniter(held);
    }

    public void use(ServerLevel server, Player player, InteractionHand hand, ItemStack held) {
        if (lit) return;
        String trouble = null;
        if (held.is(OrdnanceModule.CANNON_BARREL.get())) {
            if (barrel.isEmpty()) {
                barrel = held.copyWithCount(1);
                held.consume(1, player);
                show(1);
                sound(SoundEvents.ANVIL_PLACE, 0.7F);
            }
        } else if (barrel.isEmpty()) {
            trouble = "no_barrel";
        } else if (held.is(RockBreakModule.BLACK_POWDER.get())) {
            if (!ball.isEmpty() || powder >= Gunnery.MAX_POWDER) {
                trouble = ball.isEmpty() ? "full" : "ball_in";
            } else {
                powder++;
                held.consume(1, player);
                sound(SoundEvents.SAND_PLACE, 1.2F);
            }
        } else if (held.is(OrdnanceModule.CANNON_BALL.get())) {
            if (powder == 0 || !ball.isEmpty()) {
                trouble = powder == 0 ? "powder_first" : "ball_in";
            } else {
                ball = held.copyWithCount(1);
                held.consume(1, player);
                sound(SoundEvents.ANVIL_LAND, 1.8F);
            }
        } else if (held.is(RockBreakModule.FUSE.get())) {
            if (fuse < MAX_FUSE) {
                fuse++;
                held.consume(1, player);
                sound(SoundEvents.WOOL_PLACE, 1.4F);
            }
        } else if (powder == 0) {
            trouble = "powder_first";
        } else {
            if (held.isDamageableItem()) held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            gunner = player.getUUID();
            if (fuse == 0) {
                fire(server, player);
                return;
            }
            lit = true;
            server.scheduleTick(worldPosition, getBlockState().getBlock(), fuse * FUSE_TICKS);
            sound(SoundEvents.TNT_PRIMED, 1.2F);
        }
        setChanged();
        player.displayClientMessage(trouble == null ? status() : Component.translatable("message.trtr.gun." + trouble), true);
    }

    /** 空手：抬高一档；潜行空手：退弹、退药，都退完了就卸下炮管。 */
    public void useEmpty(Player player) {
        if (!lit && player.isShiftKeyDown()) {
            if (ball.isEmpty() && powder == 0 && fuse == 0) {
                give(player, barrel);
                barrel = ItemStack.EMPTY;
                show(0);
            } else {
                unload(player);
            }
            setChanged();
        } else if (!lit && !barrel.isEmpty()) {
            int elevation = getBlockState().getValue(GunCarriageBlock.BARREL);
            show(elevation % ELEVATIONS.length + 1);
            sound(SoundEvents.WOOD_PLACE, 0.8F);
        }
        player.displayClientMessage(status(), true);
    }

    private void unload(Player player) {
        give(player, ball);
        if (powder > 0) give(player, new ItemStack(RockBreakModule.BLACK_POWDER.get(), powder));
        if (fuse > 0) give(player, new ItemStack(RockBreakModule.FUSE.get(), fuse));
        ball = ItemStack.EMPTY;
        powder = 0;
        fuse = 0;
    }

    private static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty()) Carried.give(player, stack);
    }

    /** 开火。炸膛的话炮管、炮架和装的弹都没了。 */
    public void fire(ServerLevel server, Player by) {
        int charge = powder;
        ItemStack shot = ball;
        BlockState state = getBlockState();
        powder = 0;
        fuse = 0;
        ball = ItemStack.EMPTY;
        lit = false;
        setChanged();
        int raised = state.getValue(GunCarriageBlock.BARREL);
        if (charge == 0 || raised == 0) return;
        Direction facing = state.getValue(GunCarriageBlock.FACING);
        double angle = Math.toRadians(ELEVATIONS[raised - 1]);
        Vec3 aim = new Vec3(facing.getStepX() * Math.cos(angle), Math.sin(angle), facing.getStepZ() * Math.cos(angle));
        Vec3 muzzle = Vec3.atLowerCornerOf(worldPosition).add(0.5, 0.75, 0.5).add(aim.scale(0.75));
        Player owner = by != null ? by : gunner == null ? null : server.getPlayerByUUID(gunner);
        if (server.random.nextDouble() < Gunnery.burstChance(charge, Gunnery.weakness(Compositions.of(barrel), com.trtr.ironworks.Castings.flaw(barrel).voids()))) {
            barrel = ItemStack.EMPTY;
            server.removeBlock(worldPosition, false);
            server.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.7, worldPosition.getZ() + 0.5, BURST_POWER, Level.ExplosionInteraction.BLOCK);
            if (owner != null) owner.displayClientMessage(Component.translatable("message.trtr.gun.burst"), true);
            return;
        }
        if (!shot.isEmpty()) {
            CannonBall flying = new CannonBall(server, muzzle, aim.scale(Gunnery.muzzleSpeed(charge)), charge * Gunnery.ENERGY_PER_POWDER, shot);
            flying.setOwner(owner);
            server.addFreshEntity(flying);
        }
        server.playSound(null, worldPosition, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 3.0F, 1.1F);
        server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, muzzle.x + aim.x, muzzle.y + aim.y, muzzle.z + aim.z, 12 * charge, 0.4, 0.3, 0.4, 0.02);
        server.sendParticles(ParticleTypes.FLAME, muzzle.x + aim.x * 0.5, muzzle.y + aim.y * 0.5, muzzle.z + aim.z * 0.5, 8, 0.1, 0.1, 0.1, 0.05);
    }

    private void show(int value) {
        if (level != null) level.setBlock(worldPosition, getBlockState().setValue(GunCarriageBlock.BARREL, value), 3);
    }

    private void sound(net.minecraft.sounds.SoundEvent event, float pitch) {
        if (level != null) level.playSound(null, worldPosition, event, SoundSource.BLOCKS, 0.7F, pitch);
    }

    public Component status() {
        if (barrel.isEmpty()) return Component.translatable("message.trtr.gun.no_barrel");
        int elevation = Math.max(0, getBlockState().getValue(GunCarriageBlock.BARREL) - 1);
        return Component.translatable("message.trtr.gun.status", powder, Component.translatable(ball.isEmpty() ? "message.trtr.gun.empty" : "message.trtr.gun.loaded"),
                fuse, String.valueOf(Math.round(ELEVATIONS[elevation])));
    }

    public void dropContents() {
        if (level == null) return;
        for (ItemStack stack : new ItemStack[] {barrel, ball, new ItemStack(RockBreakModule.BLACK_POWDER.get(), powder), new ItemStack(RockBreakModule.FUSE.get(), fuse)}) {
            if (!stack.isEmpty()) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
        barrel = ItemStack.EMPTY;
        ball = ItemStack.EMPTY;
        powder = 0;
        fuse = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!barrel.isEmpty()) tag.put("barrel", barrel.save(registries));
        if (!ball.isEmpty()) tag.put("ball", ball.save(registries));
        tag.putInt("powder", powder);
        tag.putInt("fuse", fuse);
        tag.putBoolean("lit", lit);
        if (gunner != null) tag.putUUID("gunner", gunner);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        barrel = ItemStack.parseOptional(registries, tag.getCompound("barrel"));
        ball = ItemStack.parseOptional(registries, tag.getCompound("ball"));
        powder = tag.getInt("powder");
        fuse = tag.getInt("fuse");
        lit = tag.getBoolean("lit");
        gunner = tag.hasUUID("gunner") ? tag.getUUID("gunner") : null;
    }
}
