package com.trtr.power;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.Bellows;
import com.trtr.block.BellowsBlock;
import com.trtr.network.TorqueCurve;
import com.trtr.process.Cam;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 水力风箱（docs/013 水力）：接在凸轮轴侧面，风嘴对着炉子。凸块顶一次压下一程，松开以后配重把皮囊拉开；
 * 压足三十厘米，送出的风和人手压一下一样多，费的功也一样多（{@link MechanicalPower#BELLOWS_STROKE_JOULES}）。
 * 凸块矮，一程送得少；轴太快，皮囊没张开又被压下去，也送得少。一圈顶几次、和旁边那只错开多少，看凸轮轴怎么刻（{@link Cam}）。
 */
public class PoweredBellowsBlockEntity extends MechanicalBlockEntity {
    /** 皮囊里攒着的风，压足一程算一。 */
    private double wind;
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

    /** 风嘴前面有没有接风的炉子。 */
    private boolean blows() {
        return level != null && Bellows.takes(level, worldPosition.relative(getBlockState().getValue(MachineBlock.FACING)));
    }

    /** 做过的冲程数。 */
    public int strokes() {
        return strokes;
    }

    /** 凸轮轴带着摇梁慢慢压。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public TorqueCurve resistance() {
        return blows() ? pushedBy().torque(MechanicalPower.BELLOWS_STROKE_JOULES / Cam.FULL_LIFT, MechanicalPower.BELLOWS_RETURN) : null;
    }

    @Override
    public double demandWatts() {
        TorqueCurve pull = resistance();
        return pull == null ? 0 : pull.at(ratedSpeed()) * ratedSpeed();
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !(level instanceof ServerLevel server) || !blows()) return;
        int lifts = lifted(ratio);
        if (lifts == 0) return;
        wind = Math.min(wind + lifts * pushedBy().drop(speed(), MechanicalPower.BELLOWS_RETURN) / Cam.FULL_LIFT, 2); // what the fire cannot take blows past it
        if (wind >= 1 - 1e-9) {
            wind--;
            Bellows.stroke(server, worldPosition, null, 0);
            strokes++;
        }
        setChanged();
    }

    /** 轴带着它时看供需；轴没转，或者风嘴没接着炉子，就用手压，和皮风箱一样。 */
    @Override
    public void useEmpty(Player player) {
        if (ratio() > 0 && blows()) {
            super.useEmpty(player);
        } else if (level instanceof ServerLevel server) {
            Bellows.stroke(server, worldPosition, player, MechanicalPower.BELLOWS_HAND_EXHAUSTION);
        }
    }

    /** 换回踏板：摇梁拆下来还给玩家。 */
    @Override
    public boolean wants(ItemStack held) {
        return held.is(TRTRItems.BELLOWS_TREADLE.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        Bellows.refit(level, worldPosition, getBlockState(), TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.TREADLE, true),
                player, held, new ItemStack(PowerModule.BELLOWS_BEAM.get()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("wind", wind);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wind = tag.getDouble("wind");
    }
}
