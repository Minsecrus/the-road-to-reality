package com.trtr.scene;

import com.trtr.TRTR;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 机器界面的两种包：玩家动了哪个部件，机器现在什么样。 */
public final class ScenePayloads {
    /** 客户端 → 服务端。part 是部件号，button 0 左 1 右，arg 由部件自己解释，data 是一笔画出来的一串（刮泥）。 */
    public record Act(int containerId, int part, int button, boolean shift, int arg, byte[] data) implements CustomPacketPayload {
        public static final int MAX_DATA = 2048;
        public static final Type<Act> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "scene_act"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Act> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Act::containerId, ByteBufCodecs.VAR_INT, Act::part, ByteBufCodecs.VAR_INT, Act::button,
                ByteBufCodecs.BOOL, Act::shift, ByteBufCodecs.VAR_INT, Act::arg, ByteBufCodecs.byteArray(MAX_DATA), Act::data, Act::new);

        @Override
        public Type<Act> type() {
            return TYPE;
        }
    }

    /** 服务端 → 客户端：机器的状态。 */
    public record State(int containerId, CompoundTag state) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "scene_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, State::containerId, ByteBufCodecs.TRUSTED_COMPOUND_TAG, State::state, State::new);

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Act.TYPE, Act.STREAM_CODEC, (act, context) -> {
            if (context.player() instanceof ServerPlayer player && player.containerMenu instanceof SceneMenu menu
                    && menu.containerId == act.containerId() && !player.isSpectator() && menu.stillValid(player)) {
                menu.act(player, act);
                menu.broadcastChanges();
            }
        });
        registrar.playToClient(State.TYPE, State.STREAM_CODEC, (payload, context) -> {
            if (context.player().containerMenu instanceof SceneMenu menu && menu.containerId == payload.containerId()) menu.receive(payload.state());
        });
    }

    private ScenePayloads() {}
}
