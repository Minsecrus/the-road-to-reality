package com.trtr.power;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.TRTR;
import com.trtr.network.NetworkGraph;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 服务端 → 客户端：几根轴的转速变了，以及此刻转到哪儿。客户端从这里起自己往下转，转速不变就不再来往。
 */
public record ShaftMotion(long at, List<Turn> turns) implements CustomPacketPayload {
    /** 一个部件：从 angle 起按 speed 转，来回哆嗦 swing 弧度。 */
    public record Turn(BlockPos pos, float speed, float angle, float swing) {
        static final StreamCodec<FriendlyByteBuf, Turn> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Turn::pos,
                ByteBufCodecs.FLOAT, Turn::speed, ByteBufCodecs.FLOAT, Turn::angle, ByteBufCodecs.FLOAT, Turn::swing, Turn::new);
    }

    public static final Type<ShaftMotion> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "shaft_motion"));
    public static final StreamCodec<FriendlyByteBuf, ShaftMotion> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG, ShaftMotion::at,
            Turn.STREAM_CODEC.apply(ByteBufCodecs.list()), ShaftMotion::turns, ShaftMotion::new);

    @Override
    public Type<ShaftMotion> type() {
        return TYPE;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, (payload, context) -> {
            for (Turn turn : payload.turns) {
                if (context.player().level().getBlockEntity(turn.pos) instanceof MechanicalBlockEntity part) {
                    part.turning(turn.speed, turn.angle, payload.at);
                    part.swinging(turn.swing);
                }
            }
        });
    }

    /** 结算完一个网络：转速变了的部件，告诉看得见它们的人。 */
    static void send(ServerLevel level, NetworkGraph<BlockPos, MechanicalBlockEntity, MechLink> graph, NetworkGraph.Component<BlockPos> component) {
        Map<ChunkPos, List<Turn>> news = new HashMap<>();
        for (BlockPos pos : component.nodes()) {
            MechanicalBlockEntity part = graph.node(pos); // work done this second may have taken parts out
            Turn turn = part == null ? null : part.news();
            if (turn != null) news.computeIfAbsent(new ChunkPos(pos), chunk -> new ArrayList<>()).add(turn);
        }
        news.forEach((chunk, turns) -> PacketDistributor.sendToPlayersTrackingChunk(level, chunk, new ShaftMotion(level.getGameTime(), turns)));
    }
}
