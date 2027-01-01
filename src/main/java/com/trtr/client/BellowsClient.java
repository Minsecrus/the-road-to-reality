package com.trtr.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.block.Bellows;
import com.trtr.block.BellowsBlock;
import com.trtr.block.FacingShapes;
import com.trtr.power.PowerModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

/**
 * 客户端：风箱装得上的地方显轮廓（docs/022、055 就地试装），移开或转开就没有。
 * 拿着风箱，风嘴会接进炉壁才显；拿着踏板、摇梁看着放好的风箱，显它装上去的位置；空手潜行看着风箱，显转过去以后的样子。
 * 只经过编译，没有在客户端里跑过。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class BellowsClient {
    /** 风嘴抹进炉壁的那一圈泥，贴在炉子的面上。 */
    private static final FacingShapes SEAT = FacingShapes.of(Block.box(5, 1, -0.2, 11, 5, 0));
    private static final FacingShapes TREADLE = FacingShapes.of(Block.box(0.5, 6, 7, 15.5, 7, 11));
    private static final FacingShapes BEAM = FacingShapes.of(Shapes.or(Block.box(0, 0, 8, 2, 14, 10), Block.box(14, 0, 8, 16, 14, 10),
            Block.box(0, 14, 7.5, 16, 16, 10.5), Block.box(7, 12, 3, 9, 14, 16)));

    @SubscribeEvent
    public static void onHighlight(RenderHighlightEvent.Block event) {
        Minecraft minecraft = Minecraft.getInstance();
        Player player = minecraft.player;
        Level level = minecraft.level;
        if (player == null || level == null || player.isSpectator()) return;
        BlockHitResult hit = event.getTarget();
        BlockPos at = hit.getBlockPos();
        BlockState state = level.getBlockState(at);
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.getItem() instanceof BlockItem item && item.getBlock() instanceof Bellows) {
                placing(event, level, player, hand, held, item.getBlock(), hit, state);
                return;
            }
            if (state.getBlock() instanceof Bellows && !held.isEmpty()) {
                boolean treadle = held.is(TRTRItems.BELLOWS_TREADLE.get()) && !(state.hasProperty(BellowsBlock.TREADLE) && state.getValue(BellowsBlock.TREADLE));
                boolean beam = held.is(PowerModule.BELLOWS_BEAM.get()) && !state.is(PowerModule.POWERED_BELLOWS.get());
                if (treadle || beam) {
                    outline(event, at, (treadle ? TREADLE : BEAM).get(state.getValue(Bellows.FACING)));
                    return;
                }
            }
        }
        if (state.getBlock() instanceof Bellows bellows && player.isSecondaryUseActive() && player.getMainHandItem().isEmpty()
                && player.getOffhandItem().isEmpty()) {
            fitted(event, level, player, at, bellows.turned(state, level, at));
        }
    }

    /** 风箱放下去会在哪里、朝哪边；风嘴接不上、这一格放不下、点下去是开炉子而不是放风箱，都不显。 */
    private static void placing(RenderHighlightEvent.Block event, Level level, Player player, InteractionHand hand, ItemStack held,
            Block block, BlockHitResult hit, BlockState clicked) {
        boolean wall = hit.getDirection().getAxis().isHorizontal() && Bellows.takes(level, hit.getBlockPos());
        if (!wall && clicked.getBlock() instanceof EntityBlock && !player.isSecondaryUseActive()) return;
        BlockPlaceContext context = new BlockPlaceContext(player, hand, held, hit);
        if (!context.canPlace()) return;
        BlockPos pos = context.getClickedPos();
        BlockState placed = block.getStateForPlacement(context);
        if (placed != null && level.isUnobstructed(placed, pos, CollisionContext.of(player))) fitted(event, level, player, pos, placed);
    }

    private static void fitted(RenderHighlightEvent.Block event, Level level, Player player, BlockPos pos, BlockState state) {
        if (state.getValue(Bellows.JOINED)) {
            outline(event, pos, Shapes.or(state.getShape(level, pos, CollisionContext.of(player)), SEAT.get(state.getValue(Bellows.FACING))));
        }
    }

    private static void outline(RenderHighlightEvent.Block event, BlockPos pos, VoxelShape shape) {
        PoseStack.Pose pose = event.getPoseStack().last();
        VertexConsumer lines = event.getMultiBufferSource().getBuffer(RenderType.lines());
        Vec3 origin = Vec3.atLowerCornerOf(pos).subtract(event.getCamera().getPosition());
        shape.forAllEdges((x0, y0, z0, x1, y1, z1) -> {
            Vec3 along = new Vec3(x1 - x0, y1 - y0, z1 - z0).normalize();
            corner(lines, pose, origin.add(x0, y0, z0), along);
            corner(lines, pose, origin.add(x1, y1, z1), along);
        });
    }

    private static void corner(VertexConsumer lines, PoseStack.Pose pose, Vec3 at, Vec3 along) {
        lines.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(1, 0.95F, 0.8F, 0.9F)
                .setNormal(pose, (float) along.x, (float) along.y, (float) along.z);
    }

    private BellowsClient() {}
}
