package com.trtr.bronze;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 陶罐（docs/012 第六节）：装四分之一桶水。对着水右键灌满，对着方块右键泼出去。
 * 泼水不放置水方块，只是泼湿那一格：灭掉明火，并通知登记过的监听者（火烧法的淬冷用）。
 */
public class JarItem extends Item {
    public static final int CAPACITY_MB = 250;
    private static final int WATER_COLOR = 0x3F76E4;

    /** 水泼到某个方块上时的回调。 */
    @FunctionalInterface
    public interface PourListener {
        void onPour(ServerLevel level, BlockPos pos, int milliBuckets);
    }

    private static final List<PourListener> LISTENERS = new CopyOnWriteArrayList<>();

    public JarItem(Properties properties) {
        super(properties);
    }

    /** 扩展点：别的模块登记"这一格被泼了水"之后要做的事。 */
    public static void registerPourListener(PourListener listener) {
        LISTENERS.add(listener);
    }

    /**
     * 往一个方块上泼水：水花、声音、灭掉这一格和它上面的明火，然后通知监听者。
     * 不放置水方块。别的模块（水桶、水槽）也可以直接调用它来产生同样的效果。
     */
    public static void pourWater(ServerLevel level, BlockPos pos, int milliBuckets) {
        level.sendParticles(ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                12, 0.25, 0.05, 0.25, 0.1);
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.3F);
        for (BlockPos target : List.of(pos, pos.above())) {
            if (level.getBlockState(target).is(BlockTags.FIRE)) {
                level.removeBlock(target, false);
                level.playSound(null, target, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
        }
        for (PourListener listener : LISTENERS) {
            listener.onPour(level, pos, milliBuckets);
        }
    }

    public static int water(ItemStack stack) {
        return stack.getOrDefault(BronzeModule.JAR_WATER.get(), 0);
    }

    /** 写入水量。有水的罐不能堆叠，空罐可以。 */
    public static void setWater(ItemStack stack, int milliBuckets) {
        int amount = Math.max(0, Math.min(CAPACITY_MB, milliBuckets));
        if (amount == 0) {
            stack.remove(BronzeModule.JAR_WATER.get());
            // Back to the item's own stack size; removing the component outright would leave none at all.
            stack.set(DataComponents.MAX_STACK_SIZE, stack.getItem().getDefaultMaxStackSize());
        } else {
            stack.set(BronzeModule.JAR_WATER.get(), amount);
            stack.set(DataComponents.MAX_STACK_SIZE, 1);
        }
    }

    /** 海、沙滩群系的水是海水。 */
    public static boolean seaWater(Level level, BlockPos pos) {
        var biome = level.getBiome(pos);
        return biome.is(net.minecraft.tags.BiomeTags.IS_OCEAN) || biome.is(net.minecraft.tags.BiomeTags.IS_BEACH);
    }

    public static ItemStack filled() {
        ItemStack jar = new ItemStack(BronzeModule.JAR.get());
        setWater(jar, CAPACITY_MB);
        return jar;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack jar = player.getItemInHand(hand);
        int water = water(jar);
        if (jar.has(com.trtr.fluid.FluidModule.FLUID.get())) {
            return InteractionResultHolder.pass(jar); // 装着盐水或别的溶液：不再灌，也不泼；放下来或倒进容器
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player,
                water < CAPACITY_MB ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(jar);
        }
        BlockPos pos = hit.getBlockPos();
        if (!level.mayInteract(player, pos)) {
            return InteractionResultHolder.fail(jar);
        }
        if (water < CAPACITY_MB && level.getFluidState(pos).is(FluidTags.WATER)) {
            if (level.isClientSide()) {
                return InteractionResultHolder.success(jar);
            }
            ItemStack full = jar.copyWithCount(1);
            if (seaWater(level, pos)) {
                // 储盐水（docs/012 陶罐）：对着海灌的是海水，成分按 016 的海水表，记在流体模块读的组件里。
                com.trtr.fluid.FluidItems.setContent(full, com.trtr.process.Brines.seaWater(CAPACITY_MB));
            } else {
                setWater(full, CAPACITY_MB);
            }
            level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 1.0F, 0.8F);
            return InteractionResultHolder.consume(ItemUtils.createFilledResult(jar, player, full));
        }
        if (water == 0) {
            return InteractionResultHolder.pass(jar);
        }
        if (level instanceof ServerLevel server) {
            pourWater(server, pos, water);
            if (!player.hasInfiniteMaterials()) {
                setWater(jar, 0);
            }
        }
        return InteractionResultHolder.sidedSuccess(jar, level.isClientSide());
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return water(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * water(stack) / CAPACITY_MB);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return WATER_COLOR;
    }
}
