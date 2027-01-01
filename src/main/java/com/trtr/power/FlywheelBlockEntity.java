package com.trtr.power;

import java.util.Locale;
import com.trtr.knowledge.Senses;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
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

    /** 旧存档里飞轮记的是焦耳，和转速无关：换成存着这么多功的转速。 */
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("stored") && speed() == 0) spin(Math.sqrt(2 * tag.getDouble("stored") / Shafting.FLYWHEEL_INERTIA), 0);
    }
}
