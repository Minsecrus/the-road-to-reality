package com.trtr.steel;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trtr.TRTR;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterParticleProvidersEvent;

/** 客户端：砂轮上的火花，照 {@link SparkPicture} 一根一根地迸，迸一秒多。自己发光，黑屋子里也看得清。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class SparkClient {
    private static final class Show {
        final SparkPayload what;
        int age;

        Show(SparkPayload what) {
            this.what = what;
        }
    }

    private static final List<Show> SHOWS = new ArrayList<>();
    private static final Random RANDOM = new Random();
    private static SpriteSet sprites;

    static void begin(SparkPayload payload) {
        SHOWS.add(new Show(payload));
    }

    @SubscribeEvent
    public static void providers(RegisterParticleProvidersEvent event) {
        event.registerSpriteSet(SteelModule.SPARK.get(), set -> {
            sprites = set;
            return (type, level, x, y, z, dx, dy, dz) -> new Spark(level, new Vec3(x, y, z), new SparkPicture.Dot(0, 0, 0, 0.03, 0xFFF0C0, 0, 6));
        });
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) SHOWS.clear();
        if (SHOWS.isEmpty() || minecraft.isPaused() || sprites == null) return;
        SHOWS.removeIf(show -> show.age++ >= SparkPicture.TICKS);
        for (Show show : SHOWS) {
            SparkPayload what = show.what;
            Vec3 along = new Vec3(Math.cos(what.yaw()), 0, Math.sin(what.yaw())), across = new Vec3(-along.z, 0, along.x);
            for (int i = 0; i < SparkPicture.perTick(what.shown()); i++) {
                for (SparkPicture.Dot dot : SparkPicture.streak(com.trtr.process.Residuals.Stream.values()[what.stream()], what.shown(), RANDOM)) {
                    minecraft.particleEngine.add(new Spark(minecraft.level, new Vec3(what.x(), what.y() + dot.up(), what.z()).add(along.scale(dot.along())).add(across.scale(dot.across())), dot));
                }
            }
        }
    }

    private static final class Spark extends TextureSheetParticle {
        private final int after;

        Spark(ClientLevel level, Vec3 at, SparkPicture.Dot dot) {
            super(level, at.x, at.y, at.z);
            after = dot.after();
            lifetime = dot.after() + dot.lasts();
            quadSize = (float) dot.size() / 2;
            hasPhysics = false;
            setColor((dot.color() >> 16 & 255) / 255F, (dot.color() >> 8 & 255) / 255F, (dot.color() & 255) / 255F);
            pickSprite(sprites);
        }

        @Override
        public void tick() {
            if (++age >= lifetime) remove();
        }

        @Override
        public void render(VertexConsumer buffer, Camera camera, float partial) {
            if (age >= after) super.render(buffer, camera, partial);
        }

        @Override
        protected int getLightColor(float partial) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_OPAQUE;
        }
    }

    private SparkClient() {}
}
