package com.trtr.storage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.settler.Store;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 开着界面的时候告诉客户端两件事：台子四周还有什么料用得上，这只箱子里的东西有哪些是谁留着的。开着就一秒看一遍，变了才发。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class StockNotes {
    /** 一样东西留了几件，留给谁、或者为什么。 */
    public record Held(ItemStack sample, int count, Component why) {
        static final StreamCodec<RegistryFriendlyByteBuf, Held> CODEC = StreamCodec.composite(ItemStack.STREAM_CODEC, Held::sample,
                ByteBufCodecs.VAR_INT, Held::count, ComponentSerialization.STREAM_CODEC, Held::why, Held::new);

        boolean same(Held other) {
            return count == other.count && why.equals(other.why) && ItemStack.matches(sample, other.sample);
        }
    }

    /** 服务端 → 客户端：{@code menu} 这个界面开着时旁边的料，和箱子里留着的。 */
    public record Notes(int menu, List<ItemStack> materials, List<Held> held) implements CustomPacketPayload {
        public static final Type<Notes> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "stock_notes"));
        static final StreamCodec<RegistryFriendlyByteBuf, Notes> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Notes::menu,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list()), Notes::materials, Held.CODEC.apply(ByteBufCodecs.list()), Notes::held, Notes::new);

        @Override
        public Type<Notes> type() {
            return TYPE;
        }

        boolean same(Notes other) {
            if (other == null || menu != other.menu || materials.size() != other.materials.size() || held.size() != other.held.size()) return false;
            for (int i = 0; i < materials.size(); i++) if (!ItemStack.matches(materials.get(i), other.materials.get(i))) return false;
            for (int i = 0; i < held.size(); i++) if (!held.get(i).same(other.held.get(i))) return false;
            return true;
        }
    }

    /** 服务端 → 客户端：刚从哪儿拿了什么。 */
    public record Taken(Component text) implements CustomPacketPayload {
        public static final Type<Taken> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "stock_taken"));
        static final StreamCodec<RegistryFriendlyByteBuf, Taken> CODEC = ComponentSerialization.STREAM_CODEC.map(Taken::new, Taken::text);

        @Override
        public Type<Taken> type() {
            return TYPE;
        }
    }

    /** 客户端最近收到的。这里不碰客户端的类，两端都能加载。 */
    public static final class Seen {
        private static volatile Notes notes = new Notes(-1, List.of(), List.of());
        private static volatile Component taken = Component.empty();
        private static volatile long takenAt;

        public static Notes notes() {
            return notes;
        }

        /** 台子四周的料，只能看。 */
        static Container materials() {
            return new SimpleContainer(notes.materials().stream().map(ItemStack::copy).toArray(ItemStack[]::new));
        }

        public static Component taken() {
            return System.currentTimeMillis() - takenAt < 4000 ? taken : Component.empty();
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToClient(Notes.TYPE, Notes.CODEC, (payload, context) -> {
            Seen.notes = payload;
            context.player().getInventory().setChanged(); // the recipe book counts again what can be made
        });
        registrar.playToClient(Taken.TYPE, Taken.CODEC, (payload, context) -> {
            Seen.taken = payload.text();
            Seen.takenAt = System.currentTimeMillis();
            context.player().displayClientMessage(payload.text(), true);
        });
    }

    // ---- 服务端

    /** 刚点过的方块：箱子的界面自己不说它是哪一只。 */
    private static final Map<ServerPlayer, BlockPos> CLICKED = new WeakHashMap<>();
    private static final Map<ServerPlayer, Notes> SENT = new WeakHashMap<>();

    @SubscribeEvent
    public static void onClick(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player) CLICKED.put(player, event.getPos().immutable());
    }

    @SubscribeEvent
    public static void onOpen(PlayerContainerEvent.Open event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player, event.getContainer());
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0 && player.containerMenu != player.inventoryMenu) send(player, player.containerMenu);
    }

    private static void send(ServerPlayer player, AbstractContainerMenu menu) {
        if (player.connection == null || !player.connection.hasChannel(Notes.TYPE)) return;
        Notes notes = notes(player, menu);
        Notes last = SENT.get(player);
        if (notes.same(last) || last == null && notes.materials().isEmpty() && notes.held().isEmpty()) return;
        SENT.put(player, notes);
        PacketDistributor.sendToPlayer(player, notes);
    }

    public static Notes notes(ServerPlayer player, AbstractContainerMenu menu) {
        BlockPos bench = Nearby.benchOf(menu);
        List<ItemStack> materials = new ArrayList<>();
        if (bench != null) {
            for (Store.Free free : Nearby.around(player.serverLevel(), player, bench)) {
                ItemStack there = free.stack();
                ItemStack known = materials.stream().filter(each -> ItemStack.isSameItemSameComponents(each, there)).findFirst().orElse(null);
                if (known == null) materials.add(there.copyWithCount(free.count()));
                else known.grow(free.count());
            }
        }
        BlockPos clicked = CLICKED.get(player);
        return new Notes(menu.containerId, materials, bench != null || clicked == null ? List.of() : Store.held(player.serverLevel(), clicked));
    }

    private StockNotes() {}
}
