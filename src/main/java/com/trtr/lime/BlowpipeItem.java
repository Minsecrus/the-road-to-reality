package com.trtr.lime;

import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.process.GlassRules;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * 吹管（docs/013 玻璃）：对着澄清好的玻璃窑右键挑料；潜行右键换器形；
 * 挑着料时按住右键吹，松开定形。按住的时间决定壁厚，壁厚只影响耐用次数。
 */
public class BlowpipeItem extends Item {
    public static final int MAX_USE_TICKS = 72000;

    public BlowpipeItem(Properties properties) {
        super(properties);
    }

    public static boolean hasGather(ItemStack stack) {
        return stack.get(LimeModule.GATHER.get()) != null;
    }

    public static void setGather(ItemStack stack, Mixture glass) {
        stack.set(LimeModule.GATHER.get(), Composition.of(glass));
    }

    public static Glassware.Shape shape(ItemStack stack) {
        Glassware.Shape[] shapes = Glassware.Shape.values();
        return shapes[Math.floorMod(stack.getOrDefault(LimeModule.GLASS_SHAPE.get(), 0), shapes.length)];
    }

    public static void setShape(ItemStack stack, Glassware.Shape shape) {
        stack.set(LimeModule.GLASS_SHAPE.get(), shape.ordinal());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pipe = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (!level.isClientSide()) {
                Glassware.Shape next = shape(pipe).next();
                setShape(pipe, next);
                player.displayClientMessage(Component.translatable("message.trtr.blowpipe_shape",
                        Component.translatable("glass.trtr.shape." + next.key())), true);
            }
            return InteractionResultHolder.sidedSuccess(pipe, level.isClientSide());
        }
        if (!hasGather(pipe)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.trtr.blowpipe_empty"), true);
            }
            return InteractionResultHolder.pass(pipe);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(pipe);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.TOOT_HORN;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return MAX_USE_TICKS;
    }

    @Override
    public void releaseUsing(ItemStack pipe, Level level, LivingEntity entity, int timeLeft) {
        Composition gather = pipe.get(LimeModule.GATHER.get());
        if (level.isClientSide() || gather == null || !(entity instanceof Player player)) {
            return;
        }
        GlassRules.Wall wall = GlassRules.wall(getUseDuration(pipe, entity) - timeLeft);
        ItemStack made = Glassware.blown(shape(pipe), gather.toMixture(), wall);
        pipe.remove(LimeModule.GATHER.get());
        if (!player.getInventory().add(made)) {
            player.drop(made, false);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_FILL, SoundSource.PLAYERS, 0.7F, 0.7F);
        player.displayClientMessage(Component.translatable("message.trtr.blown",
                Component.translatable("glass.trtr.wall." + wall.key())), true);
    }
}
