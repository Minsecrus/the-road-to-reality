package com.trtr.power;

import java.util.EnumSet;
import java.util.Set;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** 纯传动件：木轴、铁轴、齿轮箱、凸轮轴、离合器。没有自己的状态，几何、齿比和损耗都在方块上。 */
public class TransmissionBlockEntity extends MechanicalBlockEntity implements Measured {
    public TransmissionBlockEntity(BlockPos pos, BlockState state) {
        super(PowerModule.TRANSMISSION_ENTITY.get(), pos, state);
    }

    @Override
    public boolean isCamshaft() {
        return getBlockState().getBlock() instanceof ShaftBlock shaft && shaft.isCamshaft();
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        if (super.connects(side, other)) {
            // A camshaft's ends carry rotation onwards; a reciprocating load belongs on its side.
            return !other.isReciprocating();
        }
        return isCamshaft() && other.isReciprocating();
    }

    private boolean gearbox() {
        return getBlockState().getBlock() instanceof GearboxBlock;
    }

    @Override
    public double faceRatio(Direction side) {
        return gearbox() && side.getAxis() != getBlockState().getValue(GearboxBlock.AXIS) ? getBlockState().getValue(GearboxBlock.RATIO) : 1;
    }

    @Override
    protected boolean turnsInView() {
        return true;
    }

    @Override
    protected boolean hasPace() {
        return false;
    }

    /** 齿轮箱各面转得不一样快，要看量的是哪一面。别的传动件两头一样，由 {@link com.trtr.measure.Turning} 报。 */
    @Override
    public Set<Quantity> quantities(Direction side) {
        return gearbox() && side != null ? EnumSet.of(Quantity.SPEED, Quantity.TORQUE) : Set.of();
    }

    @Override
    public double measure(Quantity quantity, Direction side) {
        return quantity == Quantity.SPEED ? measuredRpm() * faceRatio(side) : quantity == Quantity.TORQUE ? measuredTorque() / faceRatio(side) : Double.NaN;
    }

    /** 换大齿轮；连着的轴从此按新的齿比转。 */
    public void setRatio(int ratio) {
        if (!gearbox() || getBlockState().getValue(GearboxBlock.RATIO) == ratio) return;
        leaveNetwork();
        level.setBlock(worldPosition, getBlockState().setValue(GearboxBlock.RATIO, ratio), 3);
        rejoinNetwork();
        setChanged();
    }

    /** 齿轮箱：潜行空手换一只大齿轮，一到六倍轮着来。转着的时候换不了，齿会崩。 */
    @Override
    public void useEmpty(Player player) {
        if (!gearbox()) {
            super.useEmpty(player);
            return;
        }
        if (player.isShiftKeyDown()) {
            if (speed() > 0) {
                player.displayClientMessage(Component.translatable("message.trtr.gearbox.turning"), true);
                return;
            }
            setRatio(getBlockState().getValue(GearboxBlock.RATIO) % Shafting.MAX_GEAR + 1);
            level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 0.7F);
        }
        int ratio = getBlockState().getValue(GearboxBlock.RATIO);
        player.displayClientMessage(Component.translatable("message.trtr.gearbox", Shafting.gearTeeth(ratio), Shafting.PINION_TEETH, ratio)
                .append(" · ").append(status()), true);
    }
}
