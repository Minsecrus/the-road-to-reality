package com.trtr.mineworks;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.trtr.civ.CivModule;
import com.trtr.life.LifeModule;
import com.trtr.process.MineAir;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 照明（docs/019「照明」）：火把燃尽、缺氧熄灭、帽上蜡烛。
 * <ul>
 * <li>火把燃尽（规则 trtrTorchBurnout，默认关）：放下火把时记一个时间戳，不逐刻运行；每秒只看已加载的那些，
 * 过了 20 分钟的换成燃尽的火把。规则开启之前放的、世界生成的火把没有时间戳，不会燃尽。</li>
 * <li>帽上蜡烛：戴着时在头的位置放一格看不见的光源方块（亮度 8），人走开就收回；每秒耗 1 点耐久，20 分钟烧完剩下草帽。</li>
 * </ul>
 */
public final class MineLighting {
    /** 火把烧 20 分钟。 */
    public static final int TORCH_TICKS = 24000;
    /** 一支蜡烛 20 分钟。 */
    public static final int CANDLE_SECONDS = 1200;
    public static final int CANDLE_LIGHT = 8;
    private static final int MAX_TRACKED = 8192;

    private static final Map<UUID, GlobalPos> LIGHTS = new HashMap<>();

    // ---- 火把

    public static boolean burnoutEnabled(ServerLevel level) {
        return CivModule.torchBurnoutRule() != null && level.getGameRules().getBoolean(CivModule.torchBurnoutRule());
    }

    public static boolean isTorch(BlockState state) {
        return state.is(MineWorksModule.TORCHES);
    }

    /** 记下一支火把是什么时候点的。 */
    public static void track(ServerLevel level, BlockPos pos, long litAt) {
        Long2LongMap torches = MineData.get(level).torches();
        if (torches.size() >= MAX_TRACKED) torches.remove(torches.keySet().iterator().nextLong());
        torches.put(pos.asLong(), litAt);
        MineData.get(level).setDirty();
    }

    public static boolean isTracked(ServerLevel level, BlockPos pos) {
        return MineData.get(level).torches().containsKey(pos.asLong());
    }

    /** 把到点的火把换成燃尽的火把；只看已加载的。返回燃尽的支数。 */
    public static int burnOut(ServerLevel level, long now) {
        MineData data = MineData.get(level);
        if (data.torches().isEmpty()) return 0;
        LongArrayList done = new LongArrayList();
        int burnt = 0;
        for (Long2LongMap.Entry entry : data.torches().long2LongEntrySet()) {
            BlockPos pos = BlockPos.of(entry.getLongKey());
            if (!level.isLoaded(pos)) continue;
            if (!isTorch(level.getBlockState(pos))) {
                done.add(entry.getLongKey());
            } else if (now - entry.getLongValue() >= TORCH_TICKS) {
                done.add(entry.getLongKey());
                extinguish(level, pos);
                burnt++;
            }
        }
        for (long key : done) data.torches().remove(key);
        if (!done.isEmpty()) data.setDirty();
        return burnt;
    }

    /** 灭掉 pos 处的火：火把成燃尽的火把，带 lit 状态的熄灭，火焰方块消失。 */
    public static boolean extinguish(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        if (isTorch(state)) {
            BlockState spent = state.hasProperty(WallTorchBlock.FACING)
                    ? MineWorksModule.SPENT_WALL_TORCH.get().defaultBlockState().setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING))
                    : MineWorksModule.SPENT_TORCH.get().defaultBlockState();
            level.setBlock(pos, spent, 3);
        } else if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) {
            level.setBlock(pos, state.setValue(BlockStateProperties.LIT, false), 3);
        } else if (state.is(BlockTags.FIRE)) {
            level.removeBlock(pos, false);
        } else {
            return false;
        }
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3F, 1.6F);
        return true;
    }

    /** 氧气不到 17%：火把变暗（亮度 7，只冒烟）。 */
    public static void dim(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.TORCH)) {
            level.setBlock(pos, MineGearModule.DIM_TORCH.get().defaultBlockState(), 2);
        } else if (state.is(Blocks.WALL_TORCH)) {
            level.setBlock(pos, MineGearModule.DIM_WALL_TORCH.get().defaultBlockState()
                    .setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING)), 2);
        }
    }

    /** 空气回来了：变暗的火把重新亮起来。 */
    public static void brighten(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return;
        BlockState state = level.getBlockState(pos);
        if (state.is(MineGearModule.DIM_TORCH.get())) {
            level.setBlock(pos, Blocks.TORCH.defaultBlockState(), 2);
        } else if (state.is(MineGearModule.DIM_WALL_TORCH.get())) {
            level.setBlock(pos, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING)), 2);
        }
    }

    /** 把燃尽的火把重新点着；氧气不够点不着。 */
    public static boolean relight(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (MineAtmosphere.oxygenAt(level, pos) < MineAir.DIM_OXYGEN) return false;
        if (state.is(MineWorksModule.SPENT_WALL_TORCH.get())) {
            level.setBlock(pos, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, state.getValue(WallTorchBlock.FACING)), 3);
        } else if (state.is(MineWorksModule.SPENT_TORCH.get())) {
            level.setBlock(pos, Blocks.TORCH.defaultBlockState(), 3);
        } else {
            return false;
        }
        if (burnoutEnabled(level)) track(level, pos, level.getGameTime());
        level.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.6F, 1.0F);
        return true;
    }

    // ---- 帽上蜡烛

    public static boolean wearsCap(ServerPlayer player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(MineWorksModule.CANDLE_CAP.get());
    }

    /** 戴着帽上蜡烛，而且那里的氧气够它烧。 */
    public static boolean candleLit(ServerPlayer player) {
        return wearsCap(player) && !player.isUnderWater()
                && MineAtmosphere.canBurn(player.serverLevel(), BlockPos.containing(player.getEyePosition()));
    }

    /** 每秒：蜡烛烧掉一点；烧完剩下草帽。 */
    public static void burnCandle(ServerPlayer player) {
        if (!candleLit(player) || player.isCreative()) return;
        ItemStack cap = player.getItemBySlot(EquipmentSlot.HEAD);
        cap.setDamageValue(cap.getDamageValue() + 1);
        if (cap.getDamageValue() >= cap.getMaxDamage()) {
            player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(LifeModule.STRAW_HAT.get()));
            player.level().playSound(null, player.blockPosition(), SoundEvents.CANDLE_EXTINGUISH, SoundSource.PLAYERS, 0.8F, 1.0F);
        }
    }

    /** 每几刻：让光源跟着头走。 */
    public static void carryLight(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos head = BlockPos.containing(player.getEyePosition());
        GlobalPos old = LIGHTS.get(player.getUUID());
        if (!candleLit(player)) {
            if (old != null) dropLight(player);
            return;
        }
        if (old != null && old.dimension() == level.dimension() && old.pos().equals(head) && isOurLight(level.getBlockState(head))) return;
        BlockPos spot = level.getBlockState(head).isAir() ? head : level.getBlockState(head.above()).isAir() ? head.above() : null;
        if (old != null && (spot == null || !old.pos().equals(spot) || old.dimension() != level.dimension())) dropLight(player);
        if (spot != null && level.getBlockState(spot).isAir()) {
            level.setBlock(spot, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, CANDLE_LIGHT), 3);
            LIGHTS.put(player.getUUID(), GlobalPos.of(level.dimension(), spot.immutable()));
        }
    }

    /** 收回这个玩家留下的光源（摘帽、下线、换维度）。 */
    public static void dropLight(ServerPlayer player) {
        GlobalPos old = LIGHTS.remove(player.getUUID());
        if (old == null) return;
        ServerLevel level = player.server.getLevel(old.dimension());
        if (level != null && level.isLoaded(old.pos()) && isOurLight(level.getBlockState(old.pos()))) {
            level.removeBlock(old.pos(), false);
        }
    }

    /** 这个玩家的蜡烛光源现在在哪；没有返回 null。 */
    public static BlockPos lightOf(ServerPlayer player) {
        GlobalPos pos = LIGHTS.get(player.getUUID());
        return pos == null ? null : pos.pos();
    }

    private static boolean isOurLight(BlockState state) {
        return state.is(Blocks.LIGHT) && state.getValue(LightBlock.LEVEL) == CANDLE_LIGHT;
    }

    private MineLighting() {}
}
