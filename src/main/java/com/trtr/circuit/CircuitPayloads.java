package com.trtr.circuit;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 机器面板的两个包：服务端把机器的样子发过去，客户端把拧旋钮、按电键、打的字发回来。只在面板开着时来往。 */
public final class CircuitPayloads {
    public static final int KNOB = 0, SWITCH = 1, TEXT = 2, KEY = 3, REFRESH = 4;
    /** 一次最多收这么长的字。 */
    private static final int TEXT_LIMIT = 256;

    /** 服务端 → 客户端：一台机器此刻的面板。 */
    public record Panel(BlockPos pos, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "circuit_panel"));
        public static final StreamCodec<FriendlyByteBuf, Panel> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Panel::pos, ByteBufCodecs.TRUSTED_COMPOUND_TAG, Panel::data, Panel::new);

        @Override
        public Type<Panel> type() {
            return TYPE;
        }
    }

    /** 客户端 → 服务端：面板上做了一件事。 */
    public record Action(BlockPos pos, int what, int index, float value, String text) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "circuit_action"));
        public static final StreamCodec<FriendlyByteBuf, Action> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Action::pos, ByteBufCodecs.VAR_INT, Action::what, ByteBufCodecs.VAR_INT, Action::index,
                ByteBufCodecs.FLOAT, Action::value, ByteBufCodecs.stringUtf8(TEXT_LIMIT), Action::text, Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(Action.TYPE, Action.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) act(player, payload);
        });
        // Only ever run on a client; the client class is not touched on a dedicated server.
        registrar.playToClient(Panel.TYPE, Panel.STREAM_CODEC,
                (payload, context) -> com.trtr.circuit.client.CircuitClient.panel(payload.pos(), payload.data()));
    }

    private static void act(ServerPlayer player, Action action) {
        if (!player.level().isLoaded(action.pos()) || !player.canInteractWithBlock(action.pos(), 4) || !Float.isFinite(action.value())) return;
        if (player.level().getBlockEntity(action.pos()) instanceof BoardMachineBlockEntity machine) {
            if (action.what() != REFRESH) machine.act(player, action);
            show(player, action.pos(), machine.panel(player.registryAccess()), false);
        } else if (player.level().getBlockEntity(action.pos()) instanceof ScopeBlockEntity scope) {
            show(player, action.pos(), scope.panel(player.registryAccess()), false);
        }
    }

    public static void open(ServerPlayer player, BoardMachineBlockEntity machine) {
        show(player, machine.getBlockPos(), machine.panel(player.registryAccess()), true);
    }

    /** opening：打开面板；否则只给开着的面板换上新数。 */
    public static void show(ServerPlayer player, BlockPos pos, CompoundTag data, boolean opening) {
        data.putBoolean("opening", opening);
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) PacketDistributor.sendToPlayer(player, new Panel(pos, data));
    }

    static ListTag texts(List<Component> lines, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Component line : lines) list.add(StringTag.valueOf(Component.Serializer.toJson(line, registries)));
        return list;
    }

    public static List<Component> texts(CompoundTag tag, HolderLookup.Provider registries) {
        List<Component> lines = new ArrayList<>();
        for (var entry : tag.getList("lines", 8)) {
            Component line = Component.Serializer.fromJson(entry.getAsString(), registries);
            if (line != null) lines.add(line);
        }
        return lines;
    }

    private CircuitPayloads() {}
}
