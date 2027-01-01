package com.trtr.life.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.TRTR;
import com.trtr.life.FieldLooks;
import com.trtr.life.FieldLooks.Crust;
import com.trtr.life.FieldLooks.Leaf;
import com.trtr.life.FieldLooks.Look;
import com.trtr.life.LifeModule;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 田里的样子怎么画（{@link FieldLooks}）：缺什么，叶子就是什么颜色；地有肥瘦，土色有深浅；盐和化不开的肥在土面上结一层霜。
 * 模型照原来的用，只在烘好的模型外面套一层：没有染色的面让它能染，耕地的顶面再盖一张霜。所以别的模组的庄稼、材质包都照样画得上。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class FieldPaint {
    private static final int TINT = 37;
    /** 看得见的区块里的田。收到一份换一份，画区块的线程直接读。 */
    private static final Map<Long, Long2ByteOpenHashMap> FIELDS = new ConcurrentHashMap<>();
    private static final ModelProperty<Look> LOOK = new ModelProperty<>();

    /** 叶子的颜色，乘在贴图上。 */
    private static int colour(Leaf leaf) {
        return switch (leaf) {
            case GREEN -> 0xFFFFFF;
            case YELLOW -> 0xFFE878;
            case PURPLE -> 0xB98BC4;
            case SCORCHED -> 0xD9A066;
            case STUNTED -> 0x9DB08A;
            case VEINED -> 0xF4F08C;
            case SALTED -> 0xE8DCC0;
            case SPARSE -> 0xB5A58A;
            case DROWNED -> 0xA8A070;
            case CHILLED -> 0xA98A9E;
            case MOULDY -> 0xB4B8AC;
            case WILTED -> 0xC6C27A;
        };
    }

    private static int colour(FieldLooks.Tilth tilth) {
        return switch (tilth) {
            case BLACK -> 0xB4A8A0;
            case BROWN -> 0xFFFFFF; // the ground as the texture has it; plots without an entry look like this too
            case PALE -> 0xDCE8FF; // brown with the red taken out of it: grey
        };
    }

    @Nullable
    private static Look look(BlockPos farmland) {
        Long2ByteOpenHashMap plots = FIELDS.get(ChunkPos.asLong(farmland));
        return plots == null || !plots.containsKey(farmland.asLong()) ? null : Look.of(plots.get(farmland.asLong()));
    }

    /** 服务端送来一个区块的田：换上，那几层重新画。 */
    private static void received(ChunkPos chunk, Long2ByteOpenHashMap plots) {
        Long2ByteOpenHashMap before = plots.isEmpty() ? FIELDS.remove(chunk.toLong()) : FIELDS.put(chunk.toLong(), plots);
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.levelRenderer == null || minecraft.level == null) return;
            java.util.Set<Integer> sections = new java.util.HashSet<>();
            for (Long2ByteOpenHashMap each : new Long2ByteOpenHashMap[] {before, plots}) {
                if (each == null) continue;
                each.keySet().forEach((long at) -> {
                    sections.add(SectionPos.blockToSectionCoord(BlockPos.getY(at)));
                    sections.add(SectionPos.blockToSectionCoord(BlockPos.getY(at) + 1));
                });
            }
            for (int section : sections) minecraft.levelRenderer.setSectionDirty(chunk.x, section, chunk.z);
        });
    }

    @SubscribeEvent
    public static void onSetup(FMLClientSetupEvent event) {
        FieldLooks.painter = FieldPaint::received;
    }

    /** 离开这片地方、换了一个世界，手里的就是旧账了。 */
    @SubscribeEvent
    public static void onForget(ChunkEvent.Unload event) {
        if (event.getLevel().isClientSide()) FIELDS.remove(event.getChunk().getPos().toLong());
    }

    @SubscribeEvent
    public static void onLeave(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) FIELDS.clear();
    }

    /** 瘦牲口画得瘦一圈。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBeast(RenderLivingEvent.Pre<?, ?> event) {
        float width = girth(event.getEntity());
        event.getPoseStack().pushPose();
        event.getPoseStack().scale(width, 1, width);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBeastDrawn(RenderLivingEvent.Post<?, ?> event) {
        event.getPoseStack().popPose();
    }

    private static float girth(LivingEntity entity) {
        return entity instanceof Animal animal && animal.hasData(LifeModule.FLESHINESS.get()) ? 0.8F + 0.2F * animal.getData(LifeModule.FLESHINESS.get()) : 1;
    }

    /** 放在最后：别的模组给自己的庄稼定过颜色的，不动。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        Block[] crops = BuiltInRegistries.BLOCK.stream().filter(block -> block instanceof CropBlock
                && event.getBlockColors().getColor(block.defaultBlockState(), null, null, 0) == -1).toArray(Block[]::new);
        event.register((state, level, pos, index) -> {
            Look look = index == TINT && pos != null ? look(pos.below()) : null;
            return look == null ? -1 : 0xFF000000 | colour(look.leaf());
        }, crops);
        event.register((state, level, pos, index) -> {
            Look look = index == TINT && pos != null ? look(pos) : null;
            return look == null ? -1 : 0xFF000000 | colour(look.tilth());
        }, Blocks.FARMLAND);
    }

    @SubscribeEvent
    public static void onModels(ModelEvent.ModifyBakingResult event) {
        for (Block block : BuiltInRegistries.BLOCK) {
            // Stems have colours of their own, green to orange with age: they are left alone.
            if (!(block instanceof CropBlock) && block != Blocks.FARMLAND) continue;
            for (BlockState state : block.getStateDefinition().getPossibleStates()) {
                ModelResourceLocation id = BlockModelShaper.stateToModelLocation(state);
                BakedModel model = event.getModels().get(id);
                if (model == null || model instanceof Tintable) continue;
                event.getModels().put(id, block != Blocks.FARMLAND ? new Tintable(model)
                        : new Ground(model, sprite(event, "salt"), sprite(event, "fertiliser")));
            }
        }
    }

    private static TextureAtlasSprite sprite(ModelEvent.ModifyBakingResult event, String crust) {
        return event.getTextureGetter().apply(new Material(TextureAtlas.LOCATION_BLOCKS,
                ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/look/crust_" + crust)));
    }

    /** 原来没有染色的面都认 {@link #TINT} 这一号颜色。 */
    private static class Tintable extends BakedModelWrapper<BakedModel> {
        private final Map<BakedQuad, BakedQuad> painted = new ConcurrentHashMap<>();

        Tintable(BakedModel model) {
            super(model);
        }

        private BakedQuad tintable(BakedQuad quad) {
            return quad.isTinted() ? quad : painted.computeIfAbsent(quad, plain -> new BakedQuad(plain.getVertices(), TINT, plain.getDirection(),
                    plain.getSprite(), plain.isShade(), plain.hasAmbientOcclusion()));
        }

        List<BakedQuad> tintable(List<BakedQuad> quads) {
            List<BakedQuad> out = new ArrayList<>(quads.size());
            for (BakedQuad quad : quads) out.add(tintable(quad));
            return out;
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return tintable(super.getQuads(state, side, rand));
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
            return tintable(super.getQuads(state, side, rand, data, type));
        }
    }

    /** 耕地：土色，再加顶面上的那层霜。 */
    private static final class Ground extends Tintable {
        private final TextureAtlasSprite salt, fertiliser;
        private final Map<BakedQuad, BakedQuad> salted = new ConcurrentHashMap<>(), dunged = new ConcurrentHashMap<>();

        Ground(BakedModel model, TextureAtlasSprite salt, TextureAtlasSprite fertiliser) {
            super(model);
            this.salt = salt;
            this.fertiliser = fertiliser;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
            ModelData own = super.getModelData(level, pos, state, data);
            Look look = look(pos);
            return look == null || look.crust() == Crust.NONE ? own : own.derive().with(LOOK, look).build();
        }

        private static Crust crust(ModelData data) {
            Look look = data.get(LOOK);
            return look == null ? Crust.NONE : look.crust();
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
            ChunkRenderTypeSet own = super.getRenderTypes(state, rand, data);
            return crust(data) == Crust.NONE ? own : ChunkRenderTypeSet.union(own, ChunkRenderTypeSet.of(RenderType.cutout()));
        }

        @Override
        public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand, ModelData data, @Nullable RenderType type) {
            Crust crust = crust(data);
            boolean mine = state == null || type == null || originalModel.getRenderTypes(state, rand, data).contains(type);
            List<BakedQuad> out = new ArrayList<>(mine ? super.getQuads(state, side, rand, data, type) : List.of());
            if (crust == Crust.NONE || type != null && type != RenderType.cutout()) return out;
            for (BakedQuad quad : originalModel.getQuads(state, side, rand, data, null)) {
                if (quad.getDirection() == Direction.UP) {
                    out.add((crust == Crust.SALT ? salted : dunged).computeIfAbsent(quad, plain -> frosted(plain, crust == Crust.SALT ? salt : fertiliser)));
                }
            }
            return out;
        }

        /** 顶面那一张抬高一丝，换上霜的贴图，同样的位置。 */
        private static BakedQuad frosted(BakedQuad quad, TextureAtlasSprite frost) {
            int[] vertices = quad.getVertices().clone();
            TextureAtlasSprite ground = quad.getSprite();
            for (int corner = 0; corner < 4; corner++) {
                int at = corner * IQuadTransformer.STRIDE;
                int y = at + IQuadTransformer.POSITION + 1, u = at + IQuadTransformer.UV0, v = u + 1;
                vertices[y] = Float.floatToRawIntBits(Float.intBitsToFloat(vertices[y]) + 0.002F);
                vertices[u] = Float.floatToRawIntBits(move(Float.intBitsToFloat(vertices[u]), ground.getU0(), ground.getU1(), frost.getU0(), frost.getU1()));
                vertices[v] = Float.floatToRawIntBits(move(Float.intBitsToFloat(vertices[v]), ground.getV0(), ground.getV1(), frost.getV0(), frost.getV1()));
            }
            return new BakedQuad(vertices, -1, quad.getDirection(), frost, quad.isShade(), quad.hasAmbientOcclusion());
        }

        private static float move(float value, float from0, float from1, float to0, float to1) {
            return to0 + (value - from0) / (from1 - from0) * (to1 - to0);
        }
    }

    private FieldPaint() {}
}
