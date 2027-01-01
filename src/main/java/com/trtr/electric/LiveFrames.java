package com.trtr.electric;

import com.trtr.TRTR;
import com.trtr.integration.MachineHazards;
import com.trtr.life.Protection;
import com.trtr.process.Insulation;
import com.trtr.process.PolymerRules;
import com.trtr.process.ProtectionRules.Hazard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** 绝缘坏了、外壳又没接好地的机器，手一碰就麻：电从外壳经过人回到地里去。电流多大、多要紧见 {@link Insulation#touch}。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LiveFrames {
    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        touch(event.getEntity(), event.getLevel(), event.getPos());
    }

    @SubscribeEvent
    public static void onHit(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) touch(event.getEntity(), event.getLevel(), event.getPos());
    }

    /** 手碰到这台机器。 */
    public static void touch(Player player, Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server) || player.isCreative() || player.isSpectator() || !MachineHazards.enabled(server)) return;
        if (!(level.getBlockEntity(pos) instanceof ElectricEndpoint endpoint) || !(endpoint.electricNode() instanceof Insulated device)) return;
        double amperes = device.skin().touch();
        if (!Insulation.felt(amperes)) return;
        if (device.skin().volts() <= PolymerRules.GLOVES_MAX_VOLTS && Protection.reduces(player, Hazard.SHOCK) >= 1) {
            if (player instanceof ServerPlayer worker) Protection.wear(worker, Hazard.SHOCK);
            return;
        }
        float hurt = Insulation.hurt(amperes);
        if (hurt > 0) player.hurt(level.damageSources().lightningBolt(), hurt);
        server.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1, player.getZ(), 6, 0.2, 0.3, 0.2, 0.05);
        player.displayClientMessage(Component.translatable(hurt > 0 ? "message.trtr.insulation.shock" : "message.trtr.insulation.tingle"), true);
    }

    private LiveFrames() {}
}
