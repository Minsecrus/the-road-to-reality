package com.trtr.power;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.Bellows;
import com.trtr.block.BellowsBlock;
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
 * 水力风箱（docs/013 水力）：150 W，满速时等于连续手拉。接在凸轮轴侧面，风嘴对着炉子。
 * 每个冲程给炉子 5 秒风量；满速每 5 秒一个冲程，降速时冲程变稀，风就断断续续。
 */
public class PoweredBellowsBlockEntity extends MechanicalBlockEntity {
    /** 一个冲程顶多少秒的风，与手拉风箱一致。 */
    public static final int STROKE_SECONDS = com.trtr.process.FurnaceModel.BLAST_PER_PUMP;

    private double credit;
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
    public double demandWatts() {
        return blows() ? MechanicalPower.BELLOWS_WATTS : 0;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !(level instanceof ServerLevel server) || !blows()) return;
        if (credit <= 0) {
            Bellows.stroke(server, worldPosition, null, 0);
            strokes++;
            credit += STROKE_SECONDS;
        }
        credit -= ratio;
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
        tag.putDouble("credit", credit);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        credit = tag.getDouble("credit");
    }
}
