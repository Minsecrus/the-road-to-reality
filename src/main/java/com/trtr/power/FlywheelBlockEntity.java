package com.trtr.power;

import java.util.Locale;
import com.trtr.knowledge.Senses;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 飞轮：一大块转动惯量。存的就是它自己的动能，按转速的平方涨，所以装在快轴上才顶用。 */
public class FlywheelBlockEntity extends MechanicalBlockEntity {
    public FlywheelBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.FLYWHEEL_ENTITY.get(), pos, state);
    }

    /** 存着的动能，J。 */
    public double joules() {
        return 0.5 * inertia() * speed() * speed();
    }

    @Override
    protected boolean turnsInView() {
        return true;
    }

    @Override
    protected boolean hasPace() {
        return false;
    }

    @Override
    public void useEmpty(Player player) {
        double turns = Shafting.rpm(Senses.rpm(this, measuredRpm())); // what it holds is reckoned from the speed one can read
        player.displayClientMessage(Double.isNaN(turns) ? status() : Component.translatable("message.trtr.flywheel_status",
                String.format(Locale.ROOT, "%.1f", 0.5 * inertia() * turns * turns / 1000), status()), true);
    }

    /** 转得太快，铸铁轮缘扯断，碎块满屋飞：齿轮箱套齿轮箱就到得了。先嗡嗡响一阵，来得及拉闸。 */
    @Override
    protected void work(double ratio) {
        if (speed() < Shafting.FLYWHEEL_HUMS || !(level instanceof ServerLevel server)) return;
        server.playSound(null, worldPosition, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 1.5F, (float) Math.min(2, 2 * speed() / Shafting.FLYWHEEL_BURSTS));
        for (Player near : server.players()) {
            if (near.distanceToSqr(worldPosition.getCenter()) < 144) near.displayClientMessage(Component.translatable("message.trtr.flywheel.hums"), true);
        }
        if (speed() < Shafting.FLYWHEEL_BURSTS) return;
        // Not in the middle of the settlement: the shaft is being reckoned piece by piece just now.
        server.getServer().tell(new TickTask(server.getServer().getTickCount(), () -> {
            if (isRemoved()) return;
            server.removeBlock(worldPosition, false);
            server.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5, BURST_POWER, Level.ExplosionInteraction.BLOCK);
        }));
    }

    /** 碎块的威力，和炸膛、小锅炉一档；为玩取的。 */
    private static final float BURST_POWER = 3;

    /** 旧存档里飞轮记的是焦耳，和转速无关：换成存着这么多功的转速。 */
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("stored") && speed() == 0) spin(Math.sqrt(2 * tag.getDouble("stored") / Shafting.FLYWHEEL_INERTIA), 0);
    }
}
