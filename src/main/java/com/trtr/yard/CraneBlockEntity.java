package com.trtr.yard;

import java.util.ArrayList;
import java.util.List;

import com.trtr.network.TorqueCurve;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.HaulageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 桅杆吊（docs/018 换装站）：替够得着的货场牌装卸。一吊要花的功是货重乘提起的高度，轴送来多少功率就快多少；散货用一只一吨的料斗，
 * 装满的周转箱整只吊，越重越合算。甩一次臂的工夫省不掉。它没有载重上限：劲不够就吊得慢。
 */
public class CraneBlockEntity extends MechanicalBlockEntity {
    /** 绞盘满速时吃的功率。绞盘有慢档，劲小就慢慢吊，不会吊到一半顿住。 */
    public static final double WATTS = 6000;
    /** 散货一斗一吨。 */
    private static final double SKIP_KG = 1000;
    /** 没活的时候隔这么久才再找一遍牌子。 */
    private static final int LOOK_TICKS = 40;
    private static final int SLEW_DEGREES = 60;

    private double joules;
    private double needed;
    private double slewing;
    private BlockPos board;
    private long lookAgain;
    /** 客户端画臂往哪边：上一吊从哪儿到哪儿。 */
    private BlockPos swung = BlockPos.ZERO;

    public CraneBlockEntity(BlockPos pos, BlockState state) {
        super(YardModule.CRANE_ENTITY.get(), pos, state);
    }

    private List<YardBoardBlockEntity> boards() {
        List<YardBoardBlockEntity> boards = new ArrayList<>();
        int reach = Berth.REACH;
        for (BlockPos pos : BlockPos.betweenClosed(worldPosition.offset(-reach, -reach, -reach), worldPosition.offset(reach, reach, reach))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof YardBoardBlockEntity found) boards.add(found);
        }
        return boards;
    }

    /** 下一吊：哪块牌子，多重。没活是 0。 */
    private double next() {
        if (board != null && level.getBlockEntity(board) instanceof YardBoardBlockEntity same) {
            double kg = same.move(SKIP_KG, true);
            if (kg > 0) return kg;
        }
        board = null;
        if (level.getGameTime() < lookAgain) return 0;
        for (YardBoardBlockEntity found : boards()) {
            double kg = found.move(SKIP_KG, true);
            if (kg <= 0) continue;
            board = found.getBlockPos();
            return kg;
        }
        lookAgain = level.getGameTime() + LOOK_TICKS;
        return 0;
    }

    @Override
    public TorqueCurve resistance() {
        if (!(level instanceof ServerLevel)) return null;
        double kg = slewing > 0 && needed > 0 ? 1 : next();
        needed = kg <= 0 ? 0 : HaulageRules.liftJoules(Math.max(kg, 1));
        return needed > 0 ? TorqueCurve.fan(WATTS / ratedSpeed(), ratedSpeed()) : null;
    }

    @Override
    public double demandWatts() {
        return needed > 0 ? WATTS : 0;
    }

    @Override
    protected void work(double ratio) {
        slewing = Math.max(0, slewing - 1);
        if (ratio <= 0 || needed <= 0 || board == null || !(level.getBlockEntity(board) instanceof YardBoardBlockEntity yard)) return;
        joules += WATTS * ratio * ratio * ratio;
        double kg = yard.move(SKIP_KG, true);
        if (slewing > 0 || kg <= 0 || joules < HaulageRules.liftJoules(kg)) {
            joules = Math.min(joules, kg <= 0 ? 0 : HaulageRules.liftJoules(kg));
            return;
        }
        swung = yard.workplace();
        kg = yard.move(SKIP_KG, false);
        joules = 0;
        slewing = HaulageRules.SLEW_SECONDS;
        level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8F, 0.6F);
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        setChanged();
    }

    public BlockPos swung() {
        return swung;
    }

    private float shownYaw;
    private double shownAt;

    /** 客户端：臂此刻转到哪儿，度；一秒转 {@value #SLEW_DEGREES} 度，慢慢转过去。 */
    public float swing(float target, double now) {
        float most = (float) Math.clamp(now - shownAt, 0, 20) * SLEW_DEGREES / 20;
        shownAt = now;
        return shownYaw += net.minecraft.util.Mth.clamp(net.minecraft.util.Mth.wrapDegrees(target - shownYaw), -most, most);
    }

    @Override
    public void useEmpty(Player player) {
        List<YardBoardBlockEntity> boards = boards();
        if (boards.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.crane.no_board"), true);
            return;
        }
        player.displayClientMessage(status(), false);
        for (YardBoardBlockEntity found : boards) player.displayClientMessage(Component.literal(" · ").append(found.lines().isEmpty() ? found.getBlockState().getBlock().getName() : found.lines().getFirst()), false);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("joules", joules);
        tag.putLong("swung", swung.asLong());
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        tag.putLong("swung", swung.asLong());
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        joules = tag.getDouble("joules");
        swung = BlockPos.of(tag.getLong("swung"));
    }
}
