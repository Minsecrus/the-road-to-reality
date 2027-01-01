package com.trtr.control;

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

/** 仪表面板的两个包：服务端把表盘此刻的样子发过去，客户端把拧旋钮、改程序发回来。只在面板开着时来往。 */
public final class ControlPayloads {
    /** 面板上的动作。 */
    public static final int REFRESH = 0, SWITCH = 1, SETPOINT = 2, BAND = 3, RESET = 4, CYCLE = 5, ACTION = 6, MEASURE = 7,
            STEP_ADD = 8, STEP_REMOVE = 9, STEP_TEST = 10, STEP_VALUE = 11, STEP_OUTPUT = 12, STEP_NEXT = 13, REWIND = 14, RANGE = 15, TEAR = 16, FEED = 17, PACE = 18;

    /** 服务端 → 客户端：一台仪表此刻的面板。 */
    public record Panel(BlockPos pos, CompoundTag data) implements CustomPacketPayload {
        public static final Type<Panel> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "control_panel"));
        public static final StreamCodec<FriendlyByteBuf, Panel> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Panel::pos, ByteBufCodecs.TRUSTED_COMPOUND_TAG, Panel::data, Panel::new);

        @Override
        public Type<Panel> type() {
            return TYPE;
        }
    }

    /** 客户端 → 服务端：面板上做了一件事。 */
    public record Action(BlockPos pos, int what, int index, int value) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "control_action"));
        public static final StreamCodec<FriendlyByteBuf, Action> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Action::pos, ByteBufCodecs.VAR_INT, Action::what, ByteBufCodecs.VAR_INT, Action::index,
                ByteBufCodecs.VAR_INT, Action::value, Action::new);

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
                (payload, context) -> com.trtr.control.client.ControlClient.panel(payload.pos(), payload.data()));
    }

    private static void act(ServerPlayer player, Action action) {
        if (!player.level().isLoaded(action.pos()) || !player.canInteractWithBlock(action.pos(), 4)) return;
        if (player.level().getBlockEntity(action.pos()) instanceof Panelled device) {
            if (action.what() != REFRESH) device.act(player, action);
            show(player, action.pos(), device.panel(player.registryAccess()), false);
        }
    }

    /** 有面板的仪表：柜子、变送器、发讯器、执行机构。 */
    public interface Panelled {
        BlockPos getBlockPos();

        /** 面板要的全部东西。 */
        CompoundTag panel(HolderLookup.Provider registries);

        /** 面板上做了一件事。 */
        void act(ServerPlayer player, Action action);
    }

    public static void open(ServerPlayer player, Panelled device) {
        show(player, device.getBlockPos(), device.panel(player.registryAccess()), true);
    }

    /** 一只旋钮：按下去做什么，叫什么，此刻停在哪里。没有专门界面的仪表把旋钮列给客户端照着排。 */
    record Knob(int what, String name, Component value) {
        static ListTag list(HolderLookup.Provider registries, List<Knob> knobs) {
            ListTag list = new ListTag();
            for (Knob knob : knobs) {
                CompoundTag tag = new CompoundTag();
                tag.putInt("what", knob.what);
                tag.putString("name", knob.name);
                tag.putString("value", Component.Serializer.toJson(knob.value, registries));
                list.add(tag);
            }
            return list;
        }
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

    private ControlPayloads() {}
}
