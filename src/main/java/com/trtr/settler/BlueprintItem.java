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

        /** 墙占的格子，自下而上一层层排好（砌墙的顺序）。两角不在一条线上就是围圈：砌矩形的四面墙。 */
        public List<BlockPos> cells() {
            List<BlockPos> cells = new ArrayList<>();
            if (!complete) return cells;
            int dx = Integer.signum(to.getX() - from.getX());
            int dz = Integer.signum(to.getZ() - from.getZ());
            if (dx != 0 && dz != 0) {
                // 围圈（docs/021"石匠只砌直的料石墙"已放宽）：沿矩形周边一圈，自下而上。
                int x0 = Math.min(from.getX(), to.getX()), x1 = Math.max(from.getX(), to.getX());
                int z0 = Math.min(from.getZ(), to.getZ()), z1 = Math.max(from.getZ(), to.getZ());
                for (int y = 0; y < height; y++) {
                    for (int x = x0; x <= x1; x++) {
                        cells.add(new BlockPos(x, from.getY() + y, z0));
                        if (z1 != z0) cells.add(new BlockPos(x, from.getY() + y, z1));
                    }
                    for (int z = z0 + 1; z < z1; z++) {
                        cells.add(new BlockPos(x0, from.getY() + y, z));
                        if (x1 != x0) cells.add(new BlockPos(x1, from.getY() + y, z));
                    }
                }
                return cells;
            }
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

    /** 两端能不能连成图样：同高、不超长。同一条线是直墙；两角斜对是围圈（矩形的四面墙）。 */
    public static boolean straight(BlockPos from, BlockPos to) {
        return from.getY() == to.getY() && Math.abs(to.getX() - from.getX()) < MAX_LENGTH
                && Math.abs(to.getZ() - from.getZ()) < MAX_LENGTH;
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
