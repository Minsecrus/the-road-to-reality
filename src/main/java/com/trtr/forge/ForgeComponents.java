package com.trtr.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.Forging.State;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 锻造用的数据组件（docs/023）。值都是不可变记录，写入前取整，保证同一路线出来的物品可以堆叠。
 */
public final class ForgeComponents {
    /**
     * 热工件温度：起始温度、写入时的游戏刻和那里的气温，读取时按冷却律算出当前值（惰性求值）。
     * 气温记成整度；以前的存档没有这一项，按 293 K。
     */
    public record Temperature(float startK, long startTick, float ambientK) {
        public static final Codec<Temperature> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.FLOAT.fieldOf("kelvin").forGetter(Temperature::startK),
                Codec.LONG.fieldOf("tick").forGetter(Temperature::startTick),
                Codec.FLOAT.optionalFieldOf("ambient", (float) com.trtr.chem.Heat.AMBIENT_K).forGetter(Temperature::ambientK))
                .apply(instance, Temperature::new));
        public static final StreamCodec<ByteBuf, Temperature> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Temperature::startK, ByteBufCodecs.VAR_LONG, Temperature::startTick,
                ByteBufCodecs.FLOAT, Temperature::ambientK, Temperature::new);

        public double at(long gameTime) {
            return com.trtr.process.ForgeHeat.cooled(startK, ambientK, gameTime - startTick);
        }
    }

    /** 坯料：几条熟铁条叠在一起；loose 表示只是码成一摞，还没有锻合。 */
    public record Stock(int bars, boolean loose) {
        public static final Stock SINGLE = new Stock(1, false);
        public static final Codec<Stock> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(1, 64).fieldOf("bars").forGetter(Stock::bars),
                Codec.BOOL.optionalFieldOf("loose", false).forGetter(Stock::loose)).apply(instance, Stock::new));
        public static final StreamCodec<ByteBuf, Stock> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Stock::bars, ByteBufCodecs.BOOL, Stock::loose, Stock::new);
    }

    /** 渗碳盒的保温进度：已在 1200 K 以上保温的秒数，是否加了骨粉。 */
    public record BoxState(int seconds, boolean catalyst, int leaked) {
        public static final Codec<BoxState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, 1_000_000).fieldOf("seconds").forGetter(BoxState::seconds),
                Codec.BOOL.optionalFieldOf("catalyst", false).forGetter(BoxState::catalyst),
                Codec.intRange(0, 1_000_000).optionalFieldOf("leaked", 0).forGetter(BoxState::leaked))
                .apply(instance, BoxState::new));
        public static final StreamCodec<ByteBuf, BoxState> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, BoxState::seconds, ByteBufCodecs.BOOL, BoxState::catalyst,
                ByteBufCodecs.VAR_INT, BoxState::leaked, BoxState::new);

        /** 泥封完好的盒子。leaked：泥封裂开后又在窑里待了多少秒（0 = 没漏）。 */
        public BoxState(int seconds, boolean catalyst) {
            this(seconds, catalyst, 0);
        }
    }

    private static final Codec<State> STATE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("length").forGetter(State::length),
            Codec.INT.fieldOf("section").forGetter(State::section),
            Codec.INT.fieldOf("bend").forGetter(State::bend),
            Codec.INT.fieldOf("holes").forGetter(State::holes)).apply(instance, State::new));
    private static final StreamCodec<ByteBuf, State> STATE_STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, State::length, ByteBufCodecs.INT, State::section,
            ByteBufCodecs.INT, State::bend, ByteBufCodecs.INT, State::holes, State::new);

    private static final Codec<Profile> PROFILE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("surface").forGetter(Profile::surface),
            Codec.DOUBLE.fieldOf("core").forGetter(Profile::core),
            Codec.BOOL.optionalFieldOf("blister", false).forGetter(Profile::blister)).apply(instance, Profile::new));
    private static final StreamCodec<ByteBuf, Profile> PROFILE_STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, Profile::surface, ByteBufCodecs.DOUBLE, Profile::core,
            ByteBufCodecs.BOOL, Profile::blister, Profile::new);

    private static final Codec<Quench> QUENCH_CODEC = Codec.STRING.xmap(ForgeComponents::quench, Quench::key);
    private static final Codec<Treatment> TREATMENT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            QUENCH_CODEC.fieldOf("quench").forGetter(Treatment::quench),
            Codec.INT.optionalFieldOf("temper_k", 0).forGetter(Treatment::temperK),
            Codec.BOOL.optionalFieldOf("coarse", false).forGetter(Treatment::coarse)).apply(instance, Treatment::new));
    private static final StreamCodec<ByteBuf, Treatment> TREATMENT_STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.map(ForgeComponents::quench, Quench::key), Treatment::quench,
            ByteBufCodecs.VAR_INT, Treatment::temperK, ByteBufCodecs.BOOL, Treatment::coarse, Treatment::new);

    /** 未知的介质名（新版本存档）按空冷处理。 */
    private static Quench quench(String key) {
        for (Quench quench : Quench.values()) {
            if (quench.key().equals(key)) return quench;
        }
        return Quench.AIR;
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Temperature>> TEMPERATURE =
            TRTRComponents.COMPONENTS.registerComponentType("temperature",
                    builder -> builder.persistent(Temperature.CODEC).networkSynchronized(Temperature.STREAM_CODEC));
    /** 锻打状态：（长度、截面、弯曲、孔）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<State>> FORGE_STATE =
            TRTRComponents.COMPONENTS.registerComponentType("forge_state",
                    builder -> builder.persistent(STATE_CODEC).networkSynchronized(STATE_STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Stock>> STOCK =
            TRTRComponents.COMPONENTS.registerComponentType("forge_stock",
                    builder -> builder.persistent(Stock.CODEC).networkSynchronized(Stock.STREAM_CODEC));
    /** 含渣量，质量百分数，取整到 0.01。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> SLAG =
            TRTRComponents.COMPONENTS.registerComponentType("slag",
                    builder -> builder.persistent(Codec.floatRange(0, 100)).networkSynchronized(ByteBufCodecs.FLOAT));
    /** 含碳分布：表面、芯部。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Profile>> CARBON =
            TRTRComponents.COMPONENTS.registerComponentType("carbon_profile",
                    builder -> builder.persistent(PROFILE_CODEC).networkSynchronized(PROFILE_STREAM_CODEC));
    /** 热处理状态：淬火介质、回火到过的最高温度、晶粒粗了没有。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Treatment>> TREATMENT =
            TRTRComponents.COMPONENTS.registerComponentType("treatment",
                    builder -> builder.persistent(TREATMENT_CODEC).networkSynchronized(TREATMENT_STREAM_CODEC));
    /** 折叠锻打过几次（进度树"百炼"），记到 {@link #MAX_FOLDS} 为止；改锻成别的物品时不带走。 */
    public static final int MAX_FOLDS = 8;
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FOLDS =
            TRTRComponents.COMPONENTS.registerComponentType("folds",
                    builder -> builder.persistent(Codec.intRange(0, MAX_FOLDS)).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<BoxState>> CARBURISING =
            TRTRComponents.COMPONENTS.registerComponentType("carburising",
                    builder -> builder.persistent(BoxState.CODEC).networkSynchronized(BoxState.STREAM_CODEC));

    /** 拆下来的旧工具头、旧甲片用掉了几成寿命；烧红了重锻一锤就补平。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Float>> WEAR =
            TRTRComponents.COMPONENTS.registerComponentType("wear",
                    builder -> builder.persistent(Codec.floatRange(0, 1)).networkSynchronized(ByteBufCodecs.FLOAT));

    static void bootstrap() {}

    private ForgeComponents() {}
}
