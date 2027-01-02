package com.trtr.yard.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.life.FacingBlock;
import com.trtr.town.TownModule;
import com.trtr.upkeep.UpkeepModule;
import com.trtr.yard.CraneBlockEntity;
import com.trtr.yard.Notice;
import com.trtr.yard.YardModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** 换装站和维修班的画法（仅客户端）：牌面上的字，吊车甩向上一吊的臂。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class YardClient {
    private static final ModelResourceLocation BOOM = ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/derrick_boom"));

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(BOOM);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(YardModule.BOARD_ENTITY.get(), context -> new NoticeRenderer<>(context.getFont(), 15.2F, 15.2F, 1.55F));
        event.registerBlockEntityRenderer(UpkeepModule.BOARD_ENTITY.get(), context -> new NoticeRenderer<>(context.getFont(), 13.8F, 13.6F, -6.95F));
        event.registerBlockEntityRenderer(TownModule.TOWN_BOARD_ENTITY.get(), context -> new NoticeRenderer<>(context.getFont(), 31F, 15.2F, 1.55F));
        event.registerBlockEntityRenderer(TownModule.WORKS_BOARD_ENTITY.get(), context -> new NoticeRenderer<>(context.getFont(), 15.2F, 15.2F, 1.55F));
        event.registerBlockEntityRenderer(YardModule.CRANE_ENTITY.get(), context -> new CraneRenderer());
    }

    /** 牌面上的几行字：头两行按情形上色，其余是粉笔的白。写不下的行折过去。top、width、front 都按十六分之一格。 */
    private record NoticeRenderer<T extends BlockEntity & Notice>(Font font, float top, float width, float front) implements BlockEntityRenderer<T> {
        private static final float TEXT = 1 / 128F;

        /** 高过一格的牌子，只看得见上半截时字也要在。 */
        @Override
        public net.minecraft.world.phys.AABB getRenderBoundingBox(T board) {
            return new net.minecraft.world.phys.AABB(board.getBlockPos()).expandTowards(0, Math.max(0, top / 16 - 1), 0);
        }

        @Override
        public void render(T board, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            pose.pushPose();
            pose.translate(0.5, top / 16, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(-board.getBlockState().getValue(FacingBlock.FACING).toYRot()));
            pose.translate(0, 0, front / 16);
            pose.scale(TEXT, -TEXT, TEXT);
            int wide = (int) (width * 8), down = 0, index = 0;
            for (Component line : board.lines()) {
                int colour = board.colour(index++);
                for (FormattedCharSequence part : font.split(line, wide)) {
                    font.drawInBatch(part, -font.width(part) / 2F, down, colour, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
                    down += font.lineHeight + 1;
                }
            }
            pose.popPose();
        }
    }

    private static final class CraneRenderer implements BlockEntityRenderer<CraneBlockEntity> {
        @Override
        public void render(CraneBlockEntity crane, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            BlockPos at = crane.getBlockPos(), to = crane.swung();
            float target = to.equals(BlockPos.ZERO) ? 0 : (float) Math.toDegrees(Mth.atan2(at.getX() - to.getX(), at.getZ() - to.getZ()));
            pose.pushPose();
            pose.translate(0.5, 1, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(crane.swing(target, crane.getLevel().getGameTime() + partial)));
            pose.translate(-0.5, 0, -0.5);
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                    minecraft.getModelManager().getModel(BOOM), 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        @Override
        public AABB getRenderBoundingBox(CraneBlockEntity crane) {
            return new AABB(crane.getBlockPos()).inflate(2, 3, 2);
        }
    }

    private YardClient() {}
}
