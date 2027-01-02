package com.trtr.electric;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.fluid.Atmosphere;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.Insulation;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 一台设备的绝缘在世界里的那一面：隔几秒看一眼天，把过去的这段时间算给 {@link Insulation}，记着自己此刻带着多高的电压。
 * 没人看着的时候不走，回来以后一次补上；补的时候按此刻的天气算。
 */
public final class DeviceInsulation {
    /** 隔这么多刻看一眼天，几台机器错开。 */
    private static final int LOOK_TICKS = 100;
    /** 出了事，多少格以内的玩家看到提示。 */
    private static final double HEARD = 48;

    /** 随物品走的那几样：拆下来的电机还是那台受了潮、烧过的电机。 */
    public record State(double damp, double aged, int damage) {
        public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("damp", 0.0).forGetter(State::damp),
                Codec.DOUBLE.optionalFieldOf("aged", 0.0).forGetter(State::aged),
                Codec.INT.optionalFieldOf("damage", 0).forGetter(State::damage)).apply(instance, State::new));
        public static final StreamCodec<ByteBuf, State> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

        public Insulation.Damage kind() {
            return Insulation.Damage.values()[Math.clamp(damage, 0, Insulation.Damage.values().length - 1)];
        }
    }

    private final Insulation rules;
    private Insulation.Air air;
    private long lookedAt = Long.MIN_VALUE, since = -1;
    private double volts, earthOhms = Double.POSITIVE_INFINITY;
    private boolean warned;

    public DeviceInsulation(Insulation.Kind kind) {
        rules = new Insulation(kind);
    }

    public Insulation rules() {
        return rules;
    }

    public double ohms() {
        return rules.ohms();
    }

    /** 端子上此刻的电压，V。 */
    public double volts() {
        return volts;
    }

    /** 这台设备还干得了活。 */
    public boolean sound() {
        return rules.sound();
    }

    /** 每次结算叫一次：线上多高的电压，绕组里的电流是额定的几倍。 */
    public void settled(Level level, BlockPos pos, ElectricSettlement.Result result, double load) {
        volts = result.live() ? result.supply().volts() * (result.demand() > 0 ? result.ratio() : 1) : 0;
        pass(level, pos, load);
    }

    /** 接地电阻是多少，由 {@link com.trtr.network.ElectricNode#leaking} 告诉它。 */
    public void earthed(double ohms) {
        earthOhms = ohms;
    }

    public void pass(Level level, BlockPos pos, double load) {
        long now = level.getGameTime();
        // A sheath changes over weeks: one look in five seconds is plenty for a thousand lengths of cable.
        if (rules.kind() != Insulation.Kind.WINDING && since >= 0 && now >= since && now - since < LOOK_TICKS) return;
        if (air == null || now - lookedAt >= LOOK_TICKS || now < lookedAt) {
            air = look(level, pos);
            lookedAt = now + Math.floorMod(pos.hashCode(), LOOK_TICKS / 5);
        }
        double seconds = since < 0 || now <= since ? 1 : (now - since) / 20.0;
        since = now;
        rules.pass(seconds, load, air);
        warn(level, pos);
    }

    private static Insulation.Air look(Level level, BlockPos pos) {
        boolean open = level.canSeeSky(pos.above()), wet = open && level.isRainingAt(pos.above());
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            wet |= level.isLoaded(next) && side != Direction.DOWN && level.getFluidState(next).is(FluidTags.WATER);
        }
        return new Insulation.Air(wet, Atmosphere.humidity(level, pos), open);
    }

    // ---- 撑不住

    /** 快撑不住了会先噼啪作响：还有时间拉闸、搭棚。 */
    private void warn(Level level, BlockPos pos) {
        boolean strained = volts > 0 && rules.sound() && rules.holds(volts) && !holdsWith(0.8);
        if (strained && level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 1.02, pos.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.02);
            if (!warned) tell(server, pos, Component.translatable("message.trtr.insulation.crackling", name(level, pos)));
        }
        warned = strained;
    }

    private boolean holdsWith(double margin) {
        return rules.holds(volts / margin);
    }

    boolean breaksDown() {
        return volts > 0 && !rules.holds(volts);
    }

    /** 击穿：对外壳短了路。最近的保护切得断，就只烧穿一点；切不断，整只绕组烧掉。 */
    void breakDown(Level level, BlockPos pos) {
        boolean again = !rules.sound();
        boolean cleared = Faults.shortCircuit(level, pos);
        rules.breakDown(cleared);
        volts = 0;
        level.playSound(null, pos, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.7F, 1.6F);
        if (!(level instanceof ServerLevel server)) return;
        server.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.getX() + 0.5, pos.getY() + 0.8, pos.getZ() + 0.5, 30, 0.4, 0.4, 0.4, 0.2);
        server.sendParticles(cleared ? ParticleTypes.SMOKE : ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, cleared ? 8 : 40, 0.3, 0.3, 0.3, 0.02);
        if (!again || !cleared) tell(server, pos, Component.translatable(cleared ? "message.trtr.insulation.punctured" : "message.trtr.insulation.burnt", name(level, pos)));
        if (level.getBlockEntity(pos) != null) level.getBlockEntity(pos).setChanged();
    }

    private static Component name(Level level, BlockPos pos) {
        return level.getBlockState(pos).getBlock().getName();
    }

    private static void tell(ServerLevel level, BlockPos pos, Component message) {
        for (ServerPlayer player : level.players()) if (player.blockPosition().closerThan(pos, HEARD)) player.displayClientMessage(message, true);
    }

    // ---- 手摸上去

    /** 此刻摸着外壳，流过人的电流，A。 */
    public double touch() {
        return volts <= 0 ? 0 : Insulation.touch(volts, rules.ohms(), earthOhms);
    }

    /** 不用仪器也看得出来的接在一句话前头：挂着水珠、发黄发脆、烧穿的黑点。好好的就只有那句话。 */
    public MutableComponent before(Component rest) {
        String key = switch (rules.damage()) {
            case PUNCTURED -> "punctured";
            case BURNT -> "burnt";
            default -> rules.damp() > 0.5 ? "wet" : rules.aged() > 0.5 ? "brittle" : null;
        };
        return key == null ? Component.empty().append(rest) : Component.translatable("sense.trtr.insulation." + key).append(" · ").append(rest);
    }

    // ---- 存，和随物品走

    public void save(CompoundTag tag) {
        CompoundTag skin = new CompoundTag();
        skin.putDouble("damp", rules.damp());
        skin.putDouble("aged", rules.aged());
        skin.putDouble("warmth", rules.warmth());
        skin.putInt("damage", rules.damage().ordinal());
        if (since >= 0) skin.putLong("since", since);
        tag.put("insulation_state", skin);
    }

    /** 没记过的是老存档里的机器，当它干着、新着。 */
    public void load(CompoundTag tag) {
        CompoundTag skin = tag.getCompound("insulation_state");
        rules.restore(skin.getDouble("damp"), skin.getDouble("aged"), skin.getDouble("warmth"), new State(0, 0, skin.getInt("damage")).kind());
        since = skin.contains("since") ? skin.getLong("since") : -1;
    }

    /** 里头烧坏了的，拿导线就地重绕：穿了一点用一段，烧成炭的用两段。这一下用得上返回 true。 */
    public boolean rewound(Level level, BlockPos pos, Player player, ItemStack held) {
        if (rules.sound() || !held.is(ElectricModule.OVERHEAD_WIRE.asItem())) return false;
        int lengths = lengths();
        if (held.getCount() < lengths && !player.hasInfiniteMaterials()) {
            player.displayClientMessage(needsWire(), true);
            return true;
        }
        held.consume(lengths, player);
        rules.rewind();
        level.blockEntityChanged(pos);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.WOOL_PLACE, net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 1.2F);
        player.displayClientMessage(Component.translatable("message.trtr.insulation.rewound"), true);
        return true;
    }

    /**
     * 该修什么（{@link com.trtr.upkeep.Serviced}）：好坏就是上面那几样，这里只把它说成一张条子。烧穿了的要重绕；噼啪响的还有救，
     * 拉闸、搭棚、烘干，是主人的事。
     *
     * @param inPlace 拿导线右键就能重绕；不能的要拆下来上工作台
     */
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due(net.minecraft.world.level.block.entity.BlockEntity machine, boolean inPlace) {
        if (rules.sound()) {
            return !warned ? null : com.trtr.upkeep.Fault.of(machine, "winding.crackling", "dry", com.trtr.upkeep.Fault.Urgency.BAD, com.trtr.upkeep.Fault.First.NOTHING, 0, java.util.List.of(), null);
        }
        var wire = com.trtr.upkeep.Upkeep.just(ElectricModule.OVERHEAD_WIRE.asItem(), lengths());
        return com.trtr.upkeep.Fault.of(machine, rules.damage() == Insulation.Damage.BURNT ? "winding.burnt" : "winding.punctured", inPlace ? "rewind" : "rewind_bench", com.trtr.upkeep.Fault.Urgency.STOPPED,
                com.trtr.upkeep.Fault.First.NOTHING, 1000, inPlace ? java.util.List.of(wire) : java.util.List.of(), !inPlace ? null : who -> who.click(machine.getBlockPos(), wire.part()));
    }

    private int lengths() {
        return rules.damage() == Insulation.Damage.BURNT ? 2 : 1;
    }

    /** 坏成什么样，要几段导线。 */
    public Component needsWire() {
        return before(Component.translatable("message.trtr.insulation.needs_wire", lengths()));
    }

    /** 坏了的绕组跟着掉下来的物品走。 */
    public void drop(java.util.List<ItemStack> drops, net.minecraft.world.level.block.Block block) {
        carried().ifPresent(state -> drops.stream().filter(stack -> stack.is(block.asItem())).forEach(stack -> stack.set(ElectricModule.INSULATION_STATE.get(), state)));
    }

    /** 新的、干的不写：拆下来的新机器照样叠得起来。记到一成为止，用旧了的也叠得起来。 */
    public Optional<State> carried() {
        State state = new State(Math.rint(rules.damp() * 10) / 10, Math.floor(rules.aged() * 10) / 10, rules.damage().ordinal());
        return state.damp() == 0 && state.aged() == 0 && state.damage() == 0 ? Optional.empty() : Optional.of(state);
    }

    public void placed(State state) {
        if (state != null) rules.restore(state.damp(), state.aged(), 0, state.kind());
    }
}
