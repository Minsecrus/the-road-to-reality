package com.trtr.geology;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.joml.Vector3f;

/**
 * 水色（docs/015 铜：矿坑积水呈蓝绿色；docs/022 水和地的颜色）。挨着铜矿石的水面上飘蓝绿色的浮沫：
 * 只发粒子，不改方块，每个玩家每秒抽 6 个点。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class GeologySigns {
    /** 把水染成蓝绿色的矿石。 */
    public static final TagKey<Block> STAINS_BLUE_GREEN = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "stains_water/copper"));
    public static final int RANGE = 12;
    public static final int SAMPLES = 6;
    private static final DustParticleOptions COPPER_WATER = new DustParticleOptions(new Vector3f(0.20F, 0.72F, 0.66F), 1.2F);

    /** 这格水是否挨着（两格内）铜矿石。 */
    public static boolean copperWater(ServerLevel level, BlockPos water) {
        if (!level.isLoaded(water) || !level.getFluidState(water).is(FluidTags.WATER)) return false;
        for (BlockPos near : BlockPos.betweenClosed(water.offset(-2, -2, -2), water.offset(2, 1, 2))) {
            if (level.isLoaded(near) && level.getBlockState(near).is(STAINS_BLUE_GREEN)) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        ServerLevel level = player.serverLevel();
        RandomSource random = level.getRandom();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int sample = 0; sample < SAMPLES; sample++) {
            cursor.set(player.getBlockX() + random.nextInt(2 * RANGE + 1) - RANGE, player.getBlockY() + random.nextInt(9) - 4,
                    player.getBlockZ() + random.nextInt(2 * RANGE + 1) - RANGE);
            if (!level.isLoaded(cursor) || !level.getFluidState(cursor).is(FluidTags.WATER) || !level.getBlockState(cursor.above()).isAir()) continue;
            if (copperWater(level, cursor)) {
                level.sendParticles(player, COPPER_WATER, false, cursor.getX() + 0.5, cursor.getY() + 0.95, cursor.getZ() + 0.5,
                        4, 0.3, 0.02, 0.3, 0);
            }
        }
    }

    private GeologySigns() {}
}
