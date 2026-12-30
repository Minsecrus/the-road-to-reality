package com.trtr.rockbreak;

import com.trtr.process.RoofStability;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 木支护腐朽（docs/019 二）：潮湿巷道里的木支柱、木棚梁每 20 个游戏日有 5% 的概率烂掉，涂过煤焦油的不腐。
 * 走方块的随机刻，不存任何时间戳；失效的那一块直接没了，它撑着的顶板下一次判定时照常处理。
 */
public final class TimberRot {
    /** 涂过焦油。 */
    public static final BooleanProperty TARRED = BooleanProperty.create("tarred");
    /** 离水这么近的巷道算潮湿。 */
    private static final int DAMP_RANGE = 3;

    /** 潮湿：不见天，并且低于海平面或近旁有水。 */
    public static boolean damp(ServerLevel level, BlockPos pos) {
        if (level.canSeeSky(pos.above())) return false;
        if (pos.getY() < level.getSeaLevel()) return true;
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-DAMP_RANGE, -1, -DAMP_RANGE), pos.offset(DAMP_RANGE, 1, DAMP_RANGE))) {
            if (level.isLoaded(near) && level.getFluidState(near).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** 一次随机刻：掷中就烂掉。返回是否烂了。 */
    public static boolean randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(TARRED) || !damp(level, pos)) return false;
        int speed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        if (random.nextDouble() >= RoofStability.rotChancePerRandomTick(speed)) return false;
        rot(level, pos);
        return true;
    }

    /** 这块木支护烂掉：碎成木屑，周围的顶板重新判定。 */
    public static void rot(ServerLevel level, BlockPos pos) {
        level.destroyBlock(pos, false);
        level.playSound(null, pos, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 1.0F, 0.5F);
        if (RoofCollapse.enabled(level)) RoofCollapse.queueScan(level, pos);
    }

    /** 拿着焦油、沥青右键：涂上，从此不腐。 */
    public static ItemInteractionResult tar(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (state.getValue(TARRED) || !stack.is(RockBreakModule.TIMBER_PRESERVATIVES)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, state.setValue(TARRED, true), 3);
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.HONEYCOMB_WAX_ON, SoundSource.BLOCKS, 0.8F, 0.8F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    private TimberRot() {}
}
