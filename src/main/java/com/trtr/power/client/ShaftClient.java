package com.trtr.power.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.block.RunningState;
import com.trtr.power.GearboxBlock;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.OvershotWheelBlock;
import com.trtr.power.PowerModule;
import com.trtr.power.PulleyBlock;
import com.trtr.power.PulleyBlockEntity;
import com.trtr.power.ShaftBlock;
import com.trtr.power.TransmissionBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.Cam;
import com.trtr.process.Shafting;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import org.joml.Quaternionf;

/**
 * 转动件的画法（仅客户端）：转着的轴、轮子、齿轮按真实转速一圈圈地画，停着的由方块模型画（方块状态 running=false）。
 * running=true 的方块模型只剩不动的架子，转的部分在 scripts/generate_m3c_power_data.py 里另出一份。
 * 转速只在变了的时候由 {@link com.trtr.power.ShaftMotion} 送来，中间由客户端自己往下转。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ShaftClient {
    /** 每种齿比画多大的轮：大齿轮、小齿轮的直径，1/16 格；和生成脚本里的 GEARS 一致。 */
    private static final int[][] GEARS = {{8, 8}, {10, 7}, {10, 5}, {12, 7}, {12, 6}, {12, 5}};
    private static final ModelResourceLocation PULLEY = part("pulley_rotor"), CRANK = part("hand_crank_rotor"),
            WHIM = part("animal_whim_rotor"), MILLSTONE = part("millstone_rotor"), LOBE = part("camshaft_lobe");
    /** 牲口推的长杠和绞盘之间有一级大齿轮，杠比轴慢这么多；磨盘上有一级升速，比轴快这么多。只管画。 */
    private static final float WHIM_GEAR = 1 / 8F, MILLSTONE_GEAR = 4;

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/" + name));
    }

    private static ModelResourceLocation wheel(int size) {
        return part("gearbox_wheels_" + size);
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        for (ModelResourceLocation model : List.of(PULLEY, CRANK, WHIM, MILLSTONE, LOBE)) event.register(model);
        for (int[] pair : GEARS) for (int size : pair) event.register(wheel(size));
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PowerModule.TRANSMISSION_ENTITY.get(), context -> new Renderer<>());
        event.registerBlockEntityRenderer(PowerModule.FLYWHEEL_ENTITY.get(), context -> new Renderer<>());
        event.registerBlockEntityRenderer(PowerModule.SOURCE_ENTITY.get(), context -> new Renderer<>());
        event.registerBlockEntityRenderer(PowerModule.PROCESSOR_ENTITY.get(), context -> new Renderer<>());
        event.registerBlockEntityRenderer(PowerModule.PULLEY_ENTITY.get(), context -> new PulleyRenderer());
    }

    private static class Renderer<T extends MechanicalBlockEntity> implements BlockEntityRenderer<T> {
        @Override
        public void render(T entity, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            BlockState state = entity.getBlockState();
            if (entity instanceof TransmissionBlockEntity shaft && shaft.isCamshaft()) lobes(shaft, partialTick, pose, buffers, light);
            if (!state.hasProperty(RunningState.RUNNING) || !state.getValue(RunningState.RUNNING)) return;
            Block block = state.getBlock();
            float angle = entity.shownAngle(partialTick);
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            if (block instanceof GearboxBlock) {
                int ratio = state.getValue(GearboxBlock.RATIO);
                for (Direction.Axis axis : Direction.Axis.values()) {
                    boolean slow = axis == state.getValue(GearboxBlock.AXIS);
                    pose.pushPose();
                    pose.mulPose(along(axis, false));
                    pose.mulPose(Axis.YP.rotation(slow ? angle : (float) Math.IEEEremainder(entity.shownTurn(partialTick) * ratio, 2 * Math.PI)));
                    draw(wheel(GEARS[ratio - 1][slow ? 0 : 1]), pose, buffers, light);
                    pose.popPose();
                }
            } else if (block instanceof PulleyBlock) {
                boolean flipped = state.getValue(PulleyBlock.FLIPPED);
                pose.mulPose(along(state.getValue(ShaftBlock.AXIS), flipped));
                pose.mulPose(Axis.YP.rotation(flipped ? -angle : angle));
                draw(PULLEY, pose, buffers, light);
            } else if (block == PowerModule.HAND_CRANK.get()) {
                Direction facing = state.getValue(MachineBlock.FACING);
                pose.mulPose(Axis.YP.rotationDegrees(-turn(facing)));
                pose.mulPose(Axis.ZP.rotation(facing == Direction.NORTH || facing == Direction.EAST ? -angle : angle));
                draw(CRANK, pose, buffers, light);
            } else if (block == PowerModule.ANIMAL_WHIM.get()) {
                pose.mulPose(Axis.YP.rotationDegrees(-turn(state.getValue(MachineBlock.FACING))));
                pose.mulPose(Axis.YP.rotation((float) Math.IEEEremainder(entity.shownTurn(partialTick) * WHIM_GEAR, 2 * Math.PI)));
                draw(WHIM, pose, buffers, light);
            } else if (block == PowerModule.MILLSTONE.get()) {
                pose.mulPose(Axis.YP.rotation((float) Math.IEEEremainder(entity.shownTurn(partialTick) * MILLSTONE_GEAR, 2 * Math.PI)));
                draw(MILLSTONE, pose, buffers, light);
            } else if (block instanceof ShaftBlock || block instanceof WheelBlock && !loops(state)) {
                // Turns as a whole: the model it shows at rest, turned about its own axis.
                Direction.Axis axis = block instanceof WheelBlock ? state.getValue(WheelBlock.AXIS) : state.getValue(ShaftBlock.AXIS);
                pose.mulPose(switch (axis) {
                    case X -> Axis.XP.rotation(angle);
                    case Y -> Axis.YP.rotation(angle);
                    case Z -> Axis.ZN.rotation(angle);
                });
                draw(Minecraft.getInstance().getBlockRenderer().getBlockModel(state.setValue(RunningState.RUNNING, false)), pose, buffers, light);
            }
            pose.popPose();
        }

        /** 一档升程的凸块露出来多高，格。 */
        private static final double STICKS_OUT = 1.1 / 16;

        /** 凸轮轴上的凸块：刻了几块、多高、楔在哪个方位，照实画；停着也看得见。 */
        private static void lobes(TransmissionBlockEntity shaft, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            Cam cam = shaft.cam();
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(along(shaft.getBlockState().getValue(ShaftBlock.AXIS), false));
            pose.mulPose(Axis.YP.rotation(shaft.shownAngle(partialTick) + (float) (cam.turn() * 2 * Math.PI / Cam.PLACES)));
            for (int i = 0; i < cam.lobes(); i++) {
                pose.pushPose();
                pose.mulPose(Axis.YP.rotation((float) (i * 2 * Math.PI / cam.lobes())));
                pose.translate(0, 0, (cam.lift() - Cam.LIFTS) * STICKS_OUT);
                draw(LOBE, pose, buffers, light);
                pose.popPose();
            }
            pose.popPose();
        }

        /** 叠起来的上击水轮画成一长圈水斗，转不成圆，仍旧是方块模型里模糊的一片。 */
        private static boolean loops(BlockState state) {
            return state.hasProperty(OvershotWheelBlock.UP) && (state.getValue(OvershotWheelBlock.UP) || state.getValue(OvershotWheelBlock.DOWN));
        }

        /** 水轮的桨叶、风车的帆、牲口推的长杠伸出方块外一两格。 */
        @Override
        public AABB getRenderBoundingBox(T entity) {
            return new AABB(entity.getBlockPos()).inflate(1.5);
        }

        /** 方块模型里没有转着的部分，走远了也得画。 */
        @Override
        public int getViewDistance() {
            return 256;
        }
    }

    /** 沿 Y 搭的模型转到 axis 上，和方块状态文件里的转法一样；flipped 是掉个头。 */
    private static Quaternionf along(Direction.Axis axis, boolean flipped) {
        int x = (axis == Direction.Axis.Y ? 0 : 90) + (flipped ? 180 : 0), y = axis == Direction.Axis.X ? 90 : 0;
        return new Quaternionf().rotateYXZ(-y * Mth.DEG_TO_RAD, -x * Mth.DEG_TO_RAD, 0);
    }

    /** 方块状态文件里各朝向的转角。 */
    private static float turn(Direction facing) {
        return (facing.toYRot() + 180) % 360;
    }

    private static void draw(ModelResourceLocation model, PoseStack pose, MultiBufferSource buffers, int light) {
        draw(Minecraft.getInstance().getModelManager().getModel(model), pose, buffers, light);
    }

    /** 以方块中心为原点画一份模型。 */
    private static void draw(BakedModel model, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.translate(-0.5, -0.5, -0.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                model, 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
    }

    /** 皮带轮，连同挂着的皮带：绕着两只塔轮的一圈，跟着快的那头走；松开时垂下来。 */
    private static final class PulleyRenderer extends Renderer<PulleyBlockEntity> {
        private static final ResourceLocation STRAP = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/mech_bellows_leather");
        private static final double HALF_WIDTH = 1.3 / 16, THICK = 0.01, SLACK = 0.3;

        @Override
        public void render(PulleyBlockEntity pulley, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            super.render(pulley, partialTick, pose, buffers, light, overlay);
            BlockPos partner = pulley.partner();
            Level level = pulley.getLevel();
            if (partner == null || level == null || pulley.getBlockPos().compareTo(partner) > 0) return; // one end draws it
            belt(level, pulley, partner, partialTick, pose, buffers);
        }

        private static void belt(Level level, PulleyBlockEntity near, BlockPos partner, float partialTick, PoseStack pose, MultiBufferSource buffers) {
            BlockState state = near.getBlockState();
            Direction.Axis axis = state.getValue(ShaftBlock.AXIS);
            Vec3 spin = axis == Direction.Axis.X ? new Vec3(1, 0, 0) : axis == Direction.Axis.Y ? new Vec3(0, 1, 0) : new Vec3(0, 0, -1);
            Vec3 span = Vec3.atLowerCornerOf(partner.subtract(near.getBlockPos()));
            double distance = span.length();
            if (distance < 1) return;
            Vec3 along = span.scale(1 / distance), across = spin.cross(along);
            int step = near.step();
            double a = Shafting.coneRadius(step) + THICK, b = Shafting.coneRadius(Shafting.facingStep(step)) + THICK;
            double place = (step - Shafting.MIDDLE_STEP) * 3 / 16.0 * (state.getValue(PulleyBlock.FLIPPED) ? -1 : 1);
            Vec3 centre = new Vec3(0.5, 0.5, 0.5).add(spin.scale(place));
            PulleyBlockEntity far = level.getBlockEntity(partner) instanceof PulleyBlockEntity other ? other : near;
            boolean led = far != near && far.shownSpeed() * b > near.shownSpeed() * a;
            double gone = led ? far.shownTurn(partialTick) * b : near.shownTurn(partialTick) * a;
            double slack = near.engaged() && far.engaged() ? 0 : SLACK;

            double lean = Math.asin((a - b) / distance), straight = Math.sqrt(distance * distance - (a - b) * (a - b));
            double length = 2 * straight + b * (Math.PI - 2 * lean) + a * (Math.PI + 2 * lean);
            int pieces = 4 * Mth.ceil(length);
            double piece = length / pieces, start = -(gone % (4 * piece));
            List<Vec3> points = new ArrayList<>(pieces + 1);
            for (int i = 0; i <= pieces; i++) {
                points.add(centre.add(at(Mth.positiveModulo(start + i * piece, length), a, b, distance, lean, straight, slack, along, across)));
            }
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STRAP);
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            int lightHere = LevelRenderer.getLightColor(level, near.getBlockPos()), lightThere = LevelRenderer.getLightColor(level, partner);
            Vec3 half = spin.scale(HALF_WIDTH);
            for (int i = 0; i < pieces; i++) {
                float shade = i % 4 == 0 ? 0.55F : 0.85F; // the laced joints, by which one sees it run
                Vec3 from = points.get(i), to = points.get(i + 1);
                int light = from.subtract(centre).dot(along) < distance / 2 ? lightHere : lightThere;
                corner(buffer, pose.last(), from.subtract(half), sprite.getU(0), sprite.getV(0), shade, light);
                corner(buffer, pose.last(), to.subtract(half), sprite.getU(0.25F), sprite.getV(0), shade, light);
                corner(buffer, pose.last(), to.add(half), sprite.getU(0.25F), sprite.getV(0.16F), shade, light);
                corner(buffer, pose.last(), from.add(half), sprite.getU(0), sprite.getV(0.16F), shade, light);
            }
        }

        /** 皮带上离上边切点 s 远的那一点：上边、绕远轮、下边、绕近轮。 */
        private static Vec3 at(double s, double a, double b, double distance, double lean, double straight, double slack, Vec3 along, Vec3 across) {
            double first = Math.PI / 2 - lean;
            if (s < straight) return strand(s / straight, 1, a, b, distance, lean, slack, along, across);
            s -= straight;
            double wrap = b * (Math.PI - 2 * lean);
            if (s < wrap) return round(distance, b, first - s / b, along, across);
            s -= wrap;
            if (s < straight) return strand(1 - s / straight, -1, a, b, distance, lean, slack, along, across);
            s -= straight;
            return round(0, a, 2 * Math.PI - first - s / a, along, across);
        }

        private static Vec3 strand(double part, int side, double a, double b, double distance, double lean, double slack, Vec3 along, Vec3 across) {
            double u = Mth.lerp(part, a * Math.sin(lean), distance + b * Math.sin(lean));
            double v = side * Mth.lerp(part, a, b) * Math.cos(lean);
            return along.scale(u).add(across.scale(v)).add(0, -4 * slack * part * (1 - part), 0);
        }

        private static Vec3 round(double centre, double radius, double angle, Vec3 along, Vec3 across) {
            return along.scale(centre + radius * Math.cos(angle)).add(across.scale(radius * Math.sin(angle)));
        }

        private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float u, float v, float shade, int light) {
            buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(shade, shade, shade, 1).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }

        @Override
        public AABB getRenderBoundingBox(PulleyBlockEntity pulley) {
            AABB box = new AABB(pulley.getBlockPos());
            return (pulley.partner() == null ? box : box.minmax(new AABB(pulley.partner()))).inflate(0.5);
        }

        @Override
        public boolean shouldRenderOffScreen(PulleyBlockEntity pulley) {
            return true; // the belt is seen when the pulley's own section is not
        }
    }

    private ShaftClient() {}
}
