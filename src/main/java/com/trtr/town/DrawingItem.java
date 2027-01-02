package com.trtr.town;

import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Rotation;

/**
 * 测绘图：点两个对角，把中间造好的东西一格一格量下来（{@link Drawing}）。画好了再点地面，就是把它放样到那里；对空潜行右键转个方向。
 * 拿去右键工程牌（{@link WorksBoardBlockEntity}），就成了一期工程：原地的是照样养护，别处的是照样再造一座。
 */
public class DrawingItem extends Item {
    /**
     * 纸上写的：id 为 0 是空白；corner 是点过的头一个角；at、turns 是放样在哪里、转了几个直角。
     */
    public record Sheet(int id, Optional<BlockPos> corner, BlockPos at, int turns, int count, int wide, int tall, int deep) {
        static final Sheet BLANK = new Sheet(0, Optional.empty(), BlockPos.ZERO, 0, 0, 0, 0, 0);
        public static final Codec<Sheet> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.INT.fieldOf("id").forGetter(Sheet::id),
                BlockPos.CODEC.optionalFieldOf("corner").forGetter(Sheet::corner), BlockPos.CODEC.fieldOf("at").forGetter(Sheet::at), Codec.INT.fieldOf("turns").forGetter(Sheet::turns),
                Codec.INT.fieldOf("count").forGetter(Sheet::count), Codec.INT.fieldOf("wide").forGetter(Sheet::wide), Codec.INT.fieldOf("tall").forGetter(Sheet::tall),
                Codec.INT.fieldOf("deep").forGetter(Sheet::deep)).apply(instance, Sheet::new));
        public static final StreamCodec<ByteBuf, Sheet> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

        Rotation rotation() {
            return Rotation.values()[Math.floorMod(turns, 4)];
        }

        /** 写着这张图的一张纸，图角放在 at，转 turns 个直角。 */
        public ItemStack on(BlockPos at, int turns) {
            ItemStack paper = new ItemStack(TownModule.DRAWING.get());
            paper.set(TownModule.SHEET.get(), placed(at, turns));
            return paper;
        }

        /** 同一张图，图角放到 at，转 turns 个直角。 */
        public Sheet placed(BlockPos at, int turns) {
            return new Sheet(id, Optional.empty(), at, turns, count, wide, tall, deep);
        }
    }

    public DrawingItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static Sheet sheet(ItemStack stack) {
        return stack.getOrDefault(TownModule.SHEET.get(), Sheet.BLANK);
    }

    private static void say(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.trtr.drawing." + key, args), true);
    }

    /** 画一张：a、b 是对角。成了返回写好的纸。 */
    public static ItemStack draw(ServerLevel level, BlockPos a, BlockPos b) {
        Drawing drawing = Drawings.get(level.getServer()).draw(level, a, b);
        if (drawing == null) return ItemStack.EMPTY;
        ItemStack stack = new ItemStack(TownModule.DRAWING.get());
        Vec3i size = drawing.size();
        stack.set(TownModule.SHEET.get(), new Sheet(drawing.id(), Optional.empty(), BlockPos.min(a, b), 0, drawing.cells().size(), size.getX(), size.getY(), size.getZ()));
        return stack;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) return InteractionResult.SUCCESS;
        ItemStack stack = context.getItemInHand();
        Player player = context.getPlayer();
        Sheet sheet = sheet(stack);
        BlockPos clicked = context.getClickedPos();
        if (sheet.id() != 0) { // laid out on the ground where he points: the corner of the drawing goes there
            BlockPos at = clicked.relative(context.getClickedFace()).immutable();
            stack.set(TownModule.SHEET.get(), sheet.placed(at, sheet.turns()));
            say(player, "placed", at.getX(), at.getY(), at.getZ());
            outline(level, stack);
        } else if (sheet.corner().isEmpty()) {
            stack.set(TownModule.SHEET.get(), new Sheet(0, Optional.of(clicked.immutable()), BlockPos.ZERO, 0, 0, 0, 0, 0));
            say(player, "corner");
        } else if (!level.hasChunksAt(sheet.corner().get(), clicked)) {
            say(player, "too_far");
        } else {
            ItemStack drawn = draw(level, sheet.corner().get(), clicked);
            stack.remove(TownModule.SHEET.get());
            if (drawn.isEmpty()) {
                say(player, "nothing");
            } else {
                Sheet done = sheet(drawn);
                stack.set(TownModule.SHEET.get(), done);
                say(player, "done", done.wide(), done.tall(), done.deep(), done.count());
                outline(level, stack);
            }
        }
        return InteractionResult.CONSUME;
    }

    /** 放样的框：八个角和十二条边上亮一下。 */
    private static void outline(ServerLevel level, ItemStack stack) {
        Sheet sheet = sheet(stack);
        BlockPos far = sheet.at().offset(new BlockPos(sheet.wide() - 1, sheet.tall() - 1, sheet.deep() - 1).rotate(sheet.rotation()));
        double x0 = Math.min(sheet.at().getX(), far.getX()), x1 = Math.max(sheet.at().getX(), far.getX()) + 1, z0 = Math.min(sheet.at().getZ(), far.getZ()), z1 = Math.max(sheet.at().getZ(), far.getZ()) + 1;
        double y0 = sheet.at().getY(), y1 = y0 + sheet.tall();
        for (double y : new double[] {y0, y1}) {
            for (double x = x0; x <= x1; x += 0.5) for (double z : new double[] {z0, z1}) spark(level, x, y, z);
            for (double z = z0; z <= z1; z += 0.5) for (double x : new double[] {x0, x1}) spark(level, x, y, z);
        }
        for (double y = y0; y <= y1; y += 0.5) for (double x : new double[] {x0, x1}) for (double z : new double[] {z0, z1}) spark(level, x, y, z);
    }

    private static void spark(ServerLevel level, double x, double y, double z) {
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD, x, y, z, 1, 0, 0, 0, 0);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Sheet sheet = sheet(stack);
        if (!player.isShiftKeyDown() || sheet.id() == 0) return InteractionResultHolder.pass(stack);
        if (level instanceof ServerLevel server) {
            stack.set(TownModule.SHEET.get(), sheet.placed(sheet.at(), sheet.turns() + 1 & 3));
            say(player, "turned", 90 * (sheet.turns() + 1 & 3));
            outline(server, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        Sheet sheet = sheet(stack);
        lines.add((sheet.id() == 0 ? Component.translatable(sheet.corner().isPresent() ? "tooltip.trtr.drawing.half" : "tooltip.trtr.drawing.blank")
                : Component.translatable("tooltip.trtr.drawing", sheet.wide(), sheet.tall(), sheet.deep(), sheet.count(), sheet.at().getX(), sheet.at().getY(), sheet.at().getZ()))
                .withStyle(ChatFormatting.GRAY));
    }
}
