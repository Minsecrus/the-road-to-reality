package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * 图纸（docs/021 职业表"石匠：砌筑标记好的墙"）：一道直墙的两端和高度。
 * 右键一个方块的某一面标出墙的一端（那一面外侧的那一格），再右键另一处标出另一端——两端要在同一高度、
 * 同一条东西线或南北线上，最长 {@value #MAX_LENGTH} 格。对着空气潜行右键改墙高（1～{@value #MAX_HEIGHT}）。
 * 标好后交给石匠（右键居民）。
 */
public class BlueprintItem extends Item {
    public static final int MAX_LENGTH = 16;
    public static final int MAX_HEIGHT = 4;

    /** 一道墙。complete 为假表示只标了第一端。 */
    public record Wall(BlockPos from, BlockPos to, int height, boolean complete) {
        public static final Codec<Wall> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BlockPos.CODEC.fieldOf("from").forGetter(Wall::from), BlockPos.CODEC.fieldOf("to").forGetter(Wall::to),
                Codec.intRange(1, MAX_HEIGHT).fieldOf("height").forGetter(Wall::height),
                Codec.BOOL.fieldOf("complete").forGetter(Wall::complete)).apply(instance, Wall::new));
        public static final StreamCodec<ByteBuf, Wall> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

        /** 墙占的格子，自下而上一层层排好（砌墙的顺序）。 */
        public List<BlockPos> cells() {
            List<BlockPos> cells = new ArrayList<>();
            if (!complete) return cells;
            int dx = Integer.signum(to.getX() - from.getX());
            int dz = Integer.signum(to.getZ() - from.getZ());
            int length = Math.max(Math.abs(to.getX() - from.getX()), Math.abs(to.getZ() - from.getZ())) + 1;
            for (int y = 0; y < height; y++) {
                for (int i = 0; i < length; i++) {
                    cells.add(from.offset(dx * i, y, dz * i));
                }
            }
            return cells;
        }
    }

    public BlueprintItem(Properties properties) {
        super(properties);
    }

    /** 一张标好的图纸。 */
    public static ItemStack of(BlockPos from, BlockPos to, int height) {
        ItemStack stack = new ItemStack(SettlerModule.BLUEPRINT.get());
        stack.set(SettlerModule.WALL_PLAN.get(), new Wall(from.immutable(), to.immutable(), height, true));
        return stack;
    }

    /** 两端能不能连成一道墙：同高、同一条线、不超长。 */
    public static boolean straight(BlockPos from, BlockPos to) {
        return from.getY() == to.getY() && (from.getX() == to.getX() || from.getZ() == to.getZ())
                && from.distManhattan(to) < MAX_LENGTH;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getLevel().isClientSide() || context.getPlayer() == null) return InteractionResult.SUCCESS;
        ItemStack stack = context.getItemInHand();
        BlockPos cell = context.getClickedPos().relative(context.getClickedFace()).immutable();
        Wall plan = stack.get(SettlerModule.WALL_PLAN.get());
        Player player = context.getPlayer();
        if (plan == null || plan.complete()) {
            stack.set(SettlerModule.WALL_PLAN.get(), new Wall(cell, cell, plan == null ? 2 : plan.height(), false));
            player.displayClientMessage(Component.translatable("message.trtr.blueprint_start"), true);
        } else if (!straight(plan.from(), cell)) {
            player.displayClientMessage(Component.translatable("message.trtr.blueprint_crooked", MAX_LENGTH), true);
        } else {
            stack.set(SettlerModule.WALL_PLAN.get(), new Wall(plan.from(), cell, plan.height(), true));
            player.displayClientMessage(Component.translatable("message.trtr.blueprint_done",
                    plan.from().distManhattan(cell) + 1, plan.height()), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Wall plan = stack.get(SettlerModule.WALL_PLAN.get());
        if (!player.isShiftKeyDown() || plan == null) return InteractionResultHolder.pass(stack);
        if (!level.isClientSide()) {
            int height = plan.height() % MAX_HEIGHT + 1;
            stack.set(SettlerModule.WALL_PLAN.get(), new Wall(plan.from(), plan.to(), height, plan.complete()));
            player.displayClientMessage(Component.translatable("message.trtr.blueprint_height", height), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Wall plan = stack.get(SettlerModule.WALL_PLAN.get());
        lines.add((plan == null ? Component.translatable("tooltip.trtr.blueprint.blank")
                : !plan.complete() ? Component.translatable("tooltip.trtr.blueprint.half")
                : Component.translatable("tooltip.trtr.blueprint", plan.from().distManhattan(plan.to()) + 1, plan.height()))
                .withStyle(ChatFormatting.GRAY));
    }
}
