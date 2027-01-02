package com.trtr.forge;

import java.util.List;

import com.trtr.chem.IronProperties.Quench;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 火钳（docs/013）：热件只能用它夹。夹着的工件存在钳子的容器组件里，照常惰性冷却。
 * 对着锻炉、砧右键取放；对着水、水锅、油罐右键淬火；蹲下右键把凉了的工件收进背包。
 */
public class TongsItem extends Item {
    public TongsItem(Properties properties) {
        super(properties);
    }

    public static boolean isTongs(ItemStack stack) {
        return stack.getItem() instanceof TongsItem;
    }

    public static ItemStack held(ItemStack tongs) {
        return tongs.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
    }

    public static void setHeld(ItemStack tongs, ItemStack piece) {
        if (piece.isEmpty()) {
            tongs.remove(DataComponents.CONTAINER);
        } else {
            tongs.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(piece)));
        }
    }

    /**
     * 夹起一件。夹热件耗一点耐久；钳子就此烧坏则夹不起来，返回 false，工件留在原处。
     */
    public static boolean grab(ItemStack tongs, Player player, InteractionHand hand, ItemStack piece, long gameTime) {
        if (Workpieces.tooHotToTouch(Workpieces.temperature(piece, gameTime))) {
            tongs.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            if (tongs.isEmpty()) {
                return false;
            }
        }
        setHeld(tongs, piece);
        return true;
    }

    /** 准星对着的水是什么淬火介质：海水算盐水，其余算清水；没对着水返回 null。 */
    private static Quench aimedMedium(Level level, Player player) {
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            return null;
        }
        return mediumOfWater(level, hit.getBlockPos());
    }

    public static Quench mediumOfWater(Level level, BlockPos pos) {
        return com.trtr.water.Waters.salty(level, pos) ? Quench.BRINE : Quench.WATER;
    }

    /** 把钳子上的工件淬入介质。返回是否做了什么。 */
    public static boolean quench(Level level, Player player, ItemStack tongs, Quench medium, BlockPos at) {
        ItemStack piece = held(tongs);
        if (piece.isEmpty()) {
            return false;
        }
        boolean hot = Workpieces.tooHotToTouch(Workpieces.temperature(piece, level.getGameTime()));
        Workpieces.Quenched quenched = Workpieces.quench(piece, medium, level.getGameTime(), level.getRandom());
        setHeld(tongs, quenched.stack());
        if (hot) {
            level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 1.4F);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 1.0, at.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.02);
            }
        }
        String key = switch (quenched.result()) {
            case HARDENED -> "quench_" + medium.key();
            case CRACKED -> "quench_cracked";
            case TOO_COLD -> "quench_too_cold";
        };
        player.displayClientMessage(Component.translatable("message.trtr.forge." + key), true);
        return true;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack tongs = player.getItemInHand(hand);
        ItemStack piece = held(tongs);
        if (piece.isEmpty()) {
            return InteractionResultHolder.pass(tongs);
        }
        if (level.isClientSide()) {
            return InteractionResultHolder.success(tongs);
        }
        if (player.isSecondaryUseActive()) {
            if (Workpieces.tooHotToTouch(Workpieces.temperature(piece, level.getGameTime()))) {
                player.displayClientMessage(Component.translatable("message.trtr.forge.too_hot"), true);
            } else {
                piece.remove(ForgeComponents.TEMPERATURE.get());
                setHeld(tongs, ItemStack.EMPTY);
                KnappingMenu.give(player, piece);
            }
            return InteractionResultHolder.consume(tongs);
        }
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (piece.is(com.trtr.TRTRItems.CRUCIBLE.get()) && com.trtr.TRTRItems.CastShape.ofMold(other) != null) {
            if (com.trtr.item.CrucibleItem.tryPour(piece, other, player, otherHand, level)) {
                setHeld(tongs, piece);
                return InteractionResultHolder.consume(tongs);
            }
        }
        if (other.is(com.trtr.dressing.DressingModule.HAND_LODESTONE.get())) {
            // 拿磁石试火候：还吸就没到淬火的温度。
            boolean pulls = com.trtr.process.ForgeHeat.magnetic(Workpieces.temperature(piece, level.getGameTime()));
            player.displayClientMessage(Component.translatable(pulls ? "message.trtr.forge.magnet_pulls"
                    : "message.trtr.forge.magnet_dead"), true);
            return InteractionResultHolder.consume(tongs);
        }
        Quench medium = aimedMedium(level, player);
        if (medium == null) {
            return InteractionResultHolder.pass(tongs);
        }
        quench(level, player, tongs, medium, player.blockPosition());
        return InteractionResultHolder.consume(tongs);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        ItemStack tongs = context.getItemInHand();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (player == null || held(tongs).isEmpty()) {
            return InteractionResult.PASS;
        }
        Quench medium = null;
        if (state.is(Blocks.WATER_CAULDRON)) {
            medium = Quench.WATER;
        } else if (state.is(ForgeModule.QUENCH_OIL.get())) {
            medium = Quench.OIL;
        }
        if (medium == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        boolean hot = Workpieces.tooHotToTouch(Workpieces.temperature(held(tongs), level.getGameTime()));
        quench(level, player, tongs, medium, pos);
        if (hot && medium == Quench.WATER) {
            // A red-hot piece boils off one level of the cauldron.
            LayeredCauldronBlock.lowerFillLevel(state, level, pos);
        }
        return InteractionResult.CONSUME;
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
}
