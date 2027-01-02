package com.trtr.engine;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.fluid.Atmosphere;
import com.trtr.haulage.Locomotive;
import com.trtr.process.EngineRules.Model;
import com.trtr.process.EngineRules.Motor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 内燃机车：柴油机带的小机车，拖得动的和蒸汽机车一样多，不用提前烧汽，也没有明火，窄巷道里、站台上随停随走。
 * 坑道不通风照样不能久开，尾气散不出去。列车的事都在 {@link Locomotive}。
 */
public final class MotorLocomotive extends Locomotive implements com.trtr.upkeep.Serviced {
    private static final int LEFT_ALONE_SECONDS = 30;

    private final Motor motor = new Motor(Model.LOCOMOTIVE);
    private int alone;
    private long pulled;

    public MotorLocomotive(EntityType<? extends MotorLocomotive> type, Level level) {
        super(type, level);
        motor.setRadiator(true);
    }

    /** 摆在 pos 这格轨道上的一辆新机车，车头朝 yaw 那一头；还没加进世界。 */
    public static MotorLocomotive onRail(ServerLevel level, BlockPos pos, float yaw) {
        MotorLocomotive engine = new MotorLocomotive(EngineModule.MOTOR_LOCOMOTIVE.get(), level);
        engine.placeOn(level, pos, yaw);
        return engine;
    }

    public Motor motor() {
        return motor;
    }

    @Override
    protected boolean live() {
        return motor.running();
    }

    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        return Servicing.due(blockPosition(), getDisplayName(), motor, (who, part) -> who.click(this, part));
    }

    @Override
    protected boolean pulling() {
        return motor.running();
    }

    @Override
    protected double watts() {
        return motor.model.watts * motor.strength();
    }

    private void startItself() {
        if (motor.running() || !motor.canStartItself()) return;
        if (motor.electricStart()) playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 0.5F, 0.6F);
    }

    /** 推油门就起动，只要有起动机和电。 */
    @Override
    public void setRegulator(int position) {
        super.setRegulator(position);
        if (position != 0 && !level().isClientSide()) startItself();
    }

    @Override
    protected boolean serve(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(EngineModule.STARTING_HANDLE.get())) {
            if (!motor.running() && level().getGameTime() - pulled >= Servicing.PULL_TICKS) {
                pulled = level().getGameTime();
                player.causeFoodExhaustion(Servicing.PULL_EXHAUSTION);
                playSound(motor.crank(Servicing.PULL_JOULES) ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.PISTON_CONTRACT, 0.5F, 0.6F);
            }
        } else if (Servicing.wants(held)) {
            // what Servicing has to say is in the status line that follows
            Servicing.apply(motor, player, hand, held);
        } else {
            return false;
        }
        return true;
    }

    @Override
    public Component status() {
        String gear = regulator() > 0 ? "forward" : regulator() < 0 ? "reverse" : "shut";
        return Component.translatable("message.trtr.motor_locomotive.status", Servicing.status(motor), Component.translatable("message.trtr.locomotive." + gear));
    }

    @Override
    protected void second() {
        alone = getPassengers().isEmpty() && regulator() == 0 ? alone + 1 : 0;
        if (alone > LEFT_ALONE_SECONDS && motor.running()) motor.stop("switched_off");
        boolean turning = motor.running();
        Mixture gas = motor.step(workJoules / motor.model.watts, Atmosphere.ambientK(level(), blockPosition()));
        if (turning && workJoules > 0 && trainLength() > 0 && level() instanceof ServerLevel level) EngineModule.prove(level, blockPosition(), motor.model);
        workJoules = 0;
        if (turning && level() instanceof ServerLevel level) Atmosphere.releaseUp(level, blockPosition(), gas);
        if (motor.running()) playSound(SoundEvents.PISTON_EXTEND, motor.knocking() ? 0.6F : 0.3F, 0.55F);
    }

    @Override
    protected void smoke() {
        Vec3 pipe = position().add(front().scale(0.7));
        level().addParticle(regulator() == 0 ? ParticleTypes.SMOKE : ParticleTypes.LARGE_SMOKE, pipe.x, pipe.y + 1.5, pipe.z, 0, 0.05, 0);
    }

    @Override
    protected void puff() {}

    @Override
    protected Item getDropItem() {
        return EngineModule.MOTOR_LOCOMOTIVE_ITEM.get();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) {
            motor.setRadiator(false); // part of the locomotive itself
            Servicing.dropFittings(motor, level(), blockPosition());
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.put("Motor", MotorTag.write(motor));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        MotorTag.read(motor, tag.getCompound("Motor"));
        super.readAdditionalSaveData(tag);
    }
}
