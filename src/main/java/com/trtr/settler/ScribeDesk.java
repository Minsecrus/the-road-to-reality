package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.trtr.TRTR;
import com.trtr.process.ScribeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 在讲台上订书（docs/048）：空手右键聚落里的讲台，看写得出什么、别的还差什么、要多少纸墨、几天，订一本或撤一本。
 * 只在打开、订、撤和界面每两秒来问一次的时候发一次内容，平时不同步。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ScribeDesk {
    private static final double REACH = 8;

    /** 一种书：附魔，还没做成过的事（{@link ScribeBooks.Deed#text}），学堂里谁照着它学。 */
    public record Entry(ResourceLocation enchantment, List<String> missing, List<String> readBy) {
        static final StreamCodec<RegistryFriendlyByteBuf, Entry> CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC, Entry::enchantment, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Entry::missing,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), Entry::readBy, Entry::new);
    }

    public record Line(ResourceLocation enchantment, int level, boolean ordered) {
        static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(ResourceLocation.STREAM_CODEC, Line::enchantment,
                ByteBufCodecs.VAR_INT, Line::level, ByteBufCodecs.BOOL, Line::ordered, Line::new);

        static Line of(Desk.Copy copy) {
            return new Line(copy.enchantment(), copy.level(), copy.ordered());
        }
    }

    /** 仓库里的纸、墨、皮革。 */
    public record Stock(int sheets, int ink, int binding) {
        static final StreamCodec<RegistryFriendlyByteBuf, Stock> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Stock::sheets,
                ByteBufCodecs.VAR_INT, Stock::ink, ByteBufCodecs.VAR_INT, Stock::binding, Stock::new);
    }

    /** 正在抄的一本和写了几页。 */
    public record Progress(Line line, float pages) {
        static final StreamCodec<RegistryFriendlyByteBuf, Progress> CODEC = StreamCodec.composite(Line.CODEC, Progress::line,
                ByteBufCodecs.FLOAT, Progress::pages, Progress::new);
    }

    /** 派在这里的人和他此刻的产出率（{@link SettlerEntity#output}）。 */
    public record Hand(String name, float output) {
        static final StreamCodec<RegistryFriendlyByteBuf, Hand> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, Hand::name,
                ByteBufCodecs.FLOAT, Hand::output, Hand::new);
    }

    /** 服务端 → 客户端：讲台的全部内容。open 为假只是更新已经开着的界面。 */
    public record Contents(boolean open, BlockPos desk, int shelves, Stock stock, Optional<Hand> scribe, Optional<Progress> current,
            List<Line> orders, List<Entry> entries) implements CustomPacketPayload {
        public static final Type<Contents> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "scribe_desk"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Contents> STREAM_CODEC = StreamCodec.of((buffer, contents) -> {
            buffer.writeBoolean(contents.open);
            buffer.writeBlockPos(contents.desk);
            buffer.writeVarInt(contents.shelves);
            Stock.CODEC.encode(buffer, contents.stock);
            Hand.CODEC.apply(ByteBufCodecs::optional).encode(buffer, contents.scribe);
            Progress.CODEC.apply(ByteBufCodecs::optional).encode(buffer, contents.current);
            Line.CODEC.apply(ByteBufCodecs.list()).encode(buffer, contents.orders);
            Entry.CODEC.apply(ByteBufCodecs.list()).encode(buffer, contents.entries);
        }, buffer -> new Contents(buffer.readBoolean(), buffer.readBlockPos(), buffer.readVarInt(), Stock.CODEC.decode(buffer),
                Hand.CODEC.apply(ByteBufCodecs::optional).decode(buffer), Progress.CODEC.apply(ByteBufCodecs::optional).decode(buffer),
                Line.CODEC.apply(ByteBufCodecs.list()).decode(buffer), Entry.CODEC.apply(ByteBufCodecs.list()).decode(buffer)));

        @Override
        public Type<Contents> type() {
            return TYPE;
        }
    }

    /** 客户端 → 服务端：看一眼、订一本、撤一本。订和撤的 number 都是第几级，说的是哪一本书，不是单子上的第几行。 */
    public record Request(BlockPos desk, Act act, ResourceLocation enchantment, int number) implements CustomPacketPayload {
        public enum Act { LOOK, ORDER, CANCEL }

        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "scribe_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> STREAM_CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Request::desk,
                ByteBufCodecs.idMapper(index -> Act.values()[Math.floorMod(index, Act.values().length)], Act::ordinal), Request::act,
                ResourceLocation.STREAM_CODEC, Request::enchantment, ByteBufCodecs.VAR_INT, Request::number, Request::new);

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(Request.TYPE, Request.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) handle(player, payload);
        });
        // The handler only ever runs on a client; the client class is not touched on a dedicated server.
        registrar.playToClient(Contents.TYPE, Contents.STREAM_CODEC,
                (payload, context) -> com.trtr.settler.client.ScribeScreen.show(payload));
    }

    /** 这张讲台属于哪个聚落，而且这个玩家管得着、站得够近；否则 null。 */
    @Nullable
    private static Settlement managed(ServerPlayer player, BlockPos desk) {
        ServerLevel level = player.serverLevel();
        if (desk.distToCenterSqr(player.position()) > REACH * REACH || !level.getBlockState(desk).is(Blocks.LECTERN)) return null;
        Settlement settlement = SettlementData.get(level).at(desk);
        return settlement != null && settlement.canManage(player) ? settlement : null;
    }

    private static void handle(ServerPlayer player, Request request) {
        Settlement settlement = managed(player, request.desk());
        if (settlement == null) return;
        switch (request.act()) {
            case ORDER -> order(player.serverLevel(), settlement, request.desk(), request.enchantment(), request.number());
            case CANCEL -> cancel(settlement, request.desk(), request.enchantment(), request.number());
            case LOOK -> { }
        }
        PacketDistributor.sendToPlayer(player, contents(player.serverLevel(), settlement, request.desk(), false));
    }

    /** 撤一本：客户端说的是哪一本书（{@link Desk#cancel}），不是单子上的第几行。 */
    public static void cancel(Settlement settlement, BlockPos station, ResourceLocation enchantment, int level) {
        settlement.openDesk(station).cancel(enchantment, level);
        settlement.setDirty();
    }

    /** 订一本。写不出、单子满了返回 false。 */
    public static boolean order(ServerLevel level, Settlement settlement, BlockPos station, ResourceLocation enchantment, int number) {
        Desk desk = settlement.openDesk(station);
        Desk.Copy copy = new Desk.Copy(enchantment, number, true);
        if (number < 1 || desk.orders().size() >= ScribeRules.MAX_ORDERS
                || !ScribeJob.writable(level, settlement, copy, Library.around(level, station).shelves())) return false;
        desk.order(copy);
        settlement.setDirty();
        return true;
    }

    public static Contents contents(ServerLevel level, Settlement settlement, BlockPos station, boolean open) {
        Desk desk = settlement.openDesk(station);
        List<Store> stores = settlement.stores(level, station, station); // what the scribe can walk to from here
        List<Entry> entries = new ArrayList<>();
        for (ScribeBooks.Book book : ScribeBooks.books().values()) {
            Holder<Enchantment> enchantment = ScribeBooks.enchantment(level.registryAccess(), book.enchantment());
            if (enchantment == null) continue;
            entries.add(new Entry(book.enchantment(), ScribeBooks.missing(level, settlement, book).stream()
                    .map(deed -> ScribeBooks.deeds().containsKey(deed) ? ScribeBooks.deeds().get(deed).text() : deed).toList(), List.copyOf(book.readBy())));
        }
        Optional<Hand> scribe = Settlements.residents(level, settlement).stream().filter(settler -> station.equals(settler.workstation())).findFirst()
                .map(settler -> new Hand(settler.getName().getString(), (float) settler.output()));
        return new Contents(open, station, Library.around(level, station).shelves(),
                new Stock(stock(stores, ScribeJob.SHEETS), stock(stores, ScribeJob.INK), stock(stores, ScribeJob.BINDING)),
                scribe, Optional.ofNullable(desk.current()).map(copy -> new Progress(Line.of(copy), (float) desk.pages())),
                desk.orders().stream().map(Line::of).toList(), entries);
    }

    private static int stock(List<Store> stores, net.minecraft.tags.TagKey<net.minecraft.world.item.Item> what) {
        return stores.stream().mapToInt(store -> store.count(stack -> stack.is(what))).sum();
    }

    public static void open(ServerPlayer player, Settlement settlement, BlockPos station) {
        PacketDistributor.sendToPlayer(player, contents(player.serverLevel(), settlement, station, true));
    }

    // ---- 右键讲台

    /**
     * 空手右键聚落里空着的讲台，或者摊着抄书人稿子的讲台：开订书的界面。手里拿着书照原版放上去，自己放的书照原版翻看；
     * 拿着工牌是派人。不是聚落里的讲台不管。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)
                || event.getHand() != InteractionHand.MAIN_HAND || event.getItemStack().is(SettlerModule.WORK_TAG.get())) return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.LECTERN)) return;
        boolean draft = ScribeJob.draftOn(level, pos);
        if (!draft && (state.getValue(LecternBlock.HAS_BOOK) || !event.getItemStack().isEmpty() || player.isSecondaryUseActive())) return;
        Settlement settlement = SettlementData.get(level).at(pos);
        if (settlement == null) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!settlement.canManage(player)) {
            player.displayClientMessage(Component.translatable("message.trtr.station_not_yours"), true);
        } else if (Library.around(level, pos).shelves() == 0 && settlement.desk(pos) == null) {
            player.displayClientMessage(Component.translatable("message.trtr.scribe_no_shelves", ScribeRules.REACH), true);
        } else if (!(player instanceof FakePlayer)) {
            open(player, settlement, pos);
        }
    }

    /** 讲台拆了：抄到一半的稿子掉在地上，单子也没了。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level) || !event.getState().is(Blocks.LECTERN)) return;
        Settlement settlement = SettlementData.get(level).at(event.getPos());
        if (settlement != null) settlement.removeDesk(event.getPos());
    }

    private ScribeDesk() {}
}
