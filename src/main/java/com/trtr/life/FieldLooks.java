package com.trtr.life;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Needs;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.Strain;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import org.jetbrains.annotations.Nullable;

/**
 * 一块地看上去什么样：土色、土面上结没结霜、地里的庄稼叶子什么颜色（docs/022“物体如何表现状态”）。
 * 这是土壤账的一个粗略投影，只分得出样子，给不出数；服务端算好，随区块送给看得见它的人，画法在 {@code life.client.FieldPaint}。
 */
public final class FieldLooks {
    /** 叶子。只说最要命的那一样，和产量由它定是一回事。 */
    public enum Leaf {
        /** 空地，或者什么都不缺。 */
        GREEN,
        /** 缺氮，老叶发黄。 */ YELLOW,
        /** 缺磷，发暗泛紫。 */ PURPLE,
        /** 缺钾，叶边焦枯。 */ SCORCHED,
        /** 太酸，苗矮根短。 */ STUNTED,
        /** 太碱，叶脉间发黄。 */ VEINED,
        /** 盐重，叶尖焦白。 */ SALTED,
        /** 连作，长得稀，根是黑的。 */ SPARSE,
        /** 积水，根沤烂了，整株发灰黄。 */ DROWNED,
        /** 天冷，缩着不长，叶子发红发暗。 */ CHILLED,
        /** 玻璃房里闷得太潮，叶上起灰毛。 */ MOULDY,
        /** 玻璃房里晒得太热，叶子打蔫卷边。 */ WILTED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public enum Tilth { BROWN, BLACK, PALE }

    public enum Crust { NONE, FERTILISER, SALT }

    /** 叶子上看得出来的那条线：长不足九成五才显。 */
    private static final double SYMPTOM = 0.95;

    public record Look(Leaf leaf, Tilth tilth, Crust crust) {
        byte code() {
            return (byte) (leaf.ordinal() | crust.ordinal() << 4 | tilth.ordinal() << 6);
        }

        public static Look of(byte code) {
            return new Look(Leaf.values()[Math.min(Leaf.values().length - 1, code & 15)], Tilth.values()[Math.min(2, code >> 6 & 3)], Crust.values()[Math.min(2, code >> 4 & 3)]);
        }
    }

    /** 一个区块里的田。客户端每次收到的都是一份新的，画面线程可以放心读。 */
    public static final class Chunked {
        final Long2ByteOpenHashMap plots = new Long2ByteOpenHashMap();
    }

    /** 看一块地。 */
    public static Look look(ServerLevel level, BlockPos farmland) {
        return look(level, farmland, level.getBlockState(farmland.above()));
    }

    /** crop 是地里站着的，或者刚刚收下来的那一株。 */
    static Look look(ServerLevel level, BlockPos farmland, BlockState crop) {
        Soil soil = Soils.get(level, farmland);
        Tilth tilth = soil.fullN() > 0.65 ? Tilth.BLACK : soil.fullN() > 0.35 ? Tilth.BROWN : Tilth.PALE;
        Crust crust = soil.conductivity() > SoilRules.SALINE_DS ? Crust.SALT
                : soil.n() > SoilRules.HOLDS.n() || soil.p() > SoilRules.HOLDS.p() || soil.k() > SoilRules.HOLDS.k() ? Crust.FERTILISER : Crust.NONE;
        return new Look(SoilEvents.isCrop(crop) ? leaf(level, farmland, soil, crop) : Leaf.GREEN, tilth, crust);
    }

    private static Leaf leaf(ServerLevel level, BlockPos farmland, Soil soil, BlockState crop) {
        Needs needs = SoilEvents.needsOf(crop).of(Strain.parse(soil.strain()));
        double ph = Measures.truth(level, farmland, Quantity.ACIDITY, null);
        if (Double.isNaN(ph)) ph = soil.ph();
        double[] left = new double[Leaf.values().length];
        java.util.Arrays.fill(left, 1);
        left[Leaf.YELLOW.ordinal()] = SoilRules.satisfaction(soil.fullN(), needs.needN());
        left[Leaf.PURPLE.ordinal()] = SoilRules.satisfaction(soil.fullP(), needs.needP());
        left[Leaf.SCORCHED.ordinal()] = SoilRules.satisfaction(soil.fullK(), needs.needK());
        left[(ph < needs.phMin() ? Leaf.STUNTED : Leaf.VEINED).ordinal()] = SoilRules.phFactor(ph, needs.phMin(), needs.phMax());
        left[Leaf.SALTED.ordinal()] = SoilRules.saltFactor(soil, needs);
        left[Leaf.SPARSE.ordinal()] = SoilRules.healthFactor(soil, needs);
        left[Leaf.DROWNED.ordinal()] = SoilEvents.soddenFactor(level, farmland, crop);
        left[Leaf.CHILLED.ordinal()] = Math.min(1, SoilRules.warmthFactor(com.trtr.fluid.Atmosphere.dailyK(level, farmland.above()), needs) * 2);
        left[Leaf.MOULDY.ordinal()] = Greenhouses.mouldFactor(level, farmland.above());
        left[Leaf.WILTED.ordinal()] = Greenhouses.noonFactor(level, farmland.above());
        int worst = 0;
        for (int i = 1; i < left.length; i++) if (left[i] < Math.min(SYMPTOM, left[worst])) worst = i;
        return Leaf.values()[worst];
    }

    /** 变了样子的区块，攒到一起送一次。 */
    private static final Map<ServerLevel, Set<Long>> DIRTY = new WeakHashMap<>();

    /** 这块地动过了（浇、施、种、收、过了一天），重新看一眼；样子没变就不吭声。 */
    static void refresh(ServerLevel level, BlockPos farmland) {
        LevelChunk chunk = level.getChunkAt(farmland);
        boolean field = level.getBlockState(farmland).is(Blocks.FARMLAND);
        if (!field && !chunk.hasData(LifeModule.FIELD_LOOKS.get())) return;
        Chunked looks = chunk.getData(LifeModule.FIELD_LOOKS.get());
        byte code = field ? look(level, farmland).code() : 0;
        byte before = code == 0 ? looks.plots.remove(farmland.asLong()) : looks.plots.put(farmland.asLong(), code);
        if (before != code) DIRTY.computeIfAbsent(level, key -> new HashSet<>()).add(chunk.getPos().toLong());
    }

    /** 把攒着的送出去。 */
    static void send(ServerLevel level) {
        Set<Long> chunks = DIRTY.remove(level);
        if (chunks == null) return;
        for (long at : chunks) {
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at));
            if (chunk != null) chunk.syncData(LifeModule.FIELD_LOOKS.get());
        }
    }

    /**
     * 摆拍、测试：把这块地直接画成这个样子，不经过土壤那本账。只给 {@code ClientCheck} 和游戏测试用——
     * 玻璃房里的灰霉和打蔫要天时地利才凑得齐，摆一张照片不值当去凑。
     */
    public static void showAs(ServerLevel level, BlockPos farmland, Look look) {
        LevelChunk chunk = level.getChunkAt(farmland);
        chunk.getData(LifeModule.FIELD_LOOKS.get()).plots.put(farmland.asLong(), look.code());
        chunk.syncData(LifeModule.FIELD_LOOKS.get());
    }

    /** 测试、摆拍：马上看一眼这块地，立刻送给看得见的人，不等下一秒。 */
    public static void showNow(ServerLevel level, BlockPos farmland) {
        refresh(level, farmland);
        send(level);
    }

    /** 客户端收到一个区块的田以后告诉谁；由客户端那边装上。 */
    public static volatile BiConsumer<ChunkPos, Long2ByteOpenHashMap> painter = (chunk, plots) -> {};

    static final class Sync implements AttachmentSyncHandler<Chunked> {
        @Override
        public void write(RegistryFriendlyByteBuf buf, Chunked looks, boolean initialSync) {
            if (initialSync && looks.plots.isEmpty()) return;
            buf.writeVarInt(looks.plots.size());
            looks.plots.long2ByteEntrySet().forEach(plot -> {
                buf.writeLong(plot.getLongKey());
                buf.writeByte(plot.getByteValue());
            });
        }

        @Override
        @Nullable
        public Chunked read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf, @Nullable Chunked previous) {
            Chunked looks = new Chunked();
            for (int left = buf.readVarInt(); left > 0; left--) looks.plots.put(buf.readLong(), buf.readByte());
            if (holder instanceof LevelChunk chunk) painter.accept(chunk.getPos(), looks.plots);
            return looks;
        }
    }

    private FieldLooks() {}
}
