package com.trtr.electric;

import com.trtr.TRTRComponents;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.Conductors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 导线、母线、开关、熔断器、电流表、电压表（docs/018 电）。
 * 导线和母线的电阻取自造它的金属（docs/017 电阻率）；它们是裸线，带电时碰到会被电击；
 * 电流超过载流上限就烧毁，旁边有木头会着火——除非线路上有熔断器先断开。
 */
public class ConductorBlockEntity extends ElectricBlockEntity implements ElectricNetwork.Protective, com.trtr.signal.SignalLines.Listener {
    public enum Kind { WIRE, BUSBAR, SWITCH, FUSE, AMMETER, VOLTMETER, RELAY, CONTACTOR, LEAKAGE, ENERGY }

    /** 电流继电器的设定档，A（docs/018 自动化：电网过载、阳极效应）。 */
    public static final double[] RELAY_STEPS = {10, 30, 60, 100, 300, 600};
    /**
     * 漏电继电器的设定档，A。两根线一起穿过铁芯，来去的电流一样大，磁就抵消；有一份从地里回去了，才剩下磁来。
     * 三十毫安是护人的（再大心脏会乱），一百、三百毫安护设备、防火，再往上给总闸用，和下面的分出级来。
     */
    public static final double[] LEAK_STEPS = {0.03, 0.1, 0.3, 1, 3};

    private Composition composition = Composition.EMPTY;
    private double relative = MaterialProperties.UNKNOWN_RESISTANCE;
    /** 开关拉开，或熔断器烧断。 */
    private boolean open;
    /** 继电器的设定档下标。 */
    private int relayStep;
    /** 继电器此刻输出的红石。 */
    private boolean tripped;
    /** 熔断器里装着多粗的熔丝，{@link Conductors#FUSE_STEPS} 的下标。 */
    private int link;
    /** 往下漏到地里去的，A；和这张网的接地电阻。 */
    private double leaking, earthOhms = Double.POSITIVE_INFINITY;
    /** 电度表：一共走过多少，J；见过的最大功率，W；断着、不够的时候一共多少秒。 */
    private double joules, peak;
    private int dark;
    /** 上一回动作留下的牌子。 */
    private Faults.Flag flag;

    public ConductorBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.CONDUCTOR_ENTITY.get(), pos, state);
    }

    /** 给别的模块的导线派生用（聚合物模块的绝缘电缆）。 */
    protected ConductorBlockEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ElectricBlock block ? block.kind() : Kind.WIRE;
    }

    /** 造这段导线的金属；客户端按它染色。 */
    public Mixture metal() {
        return composition.toMixture();
    }

    /** 造这段导线的金属的相对电阻（纯铜 = 1）。 */
    public double relativeResistance() {
        return relative;
    }

    public boolean isOpen() {
        return open;
    }

    public void setComposition(Composition composition) {
        this.composition = composition == null ? Composition.EMPTY : composition;
        this.relative = MaterialProperties.relativeResistance(this.composition.toMixture());
        setChanged();
    }

    @Override
    public boolean conducts() {
        return !open;
    }

    /** 导线什么电都走，多高的电压也行。 */
    @Override
    public boolean accepts(com.trtr.network.ElectricSupply supply) {
        return true;
    }

    @Override
    public double resistanceOhm() {
        return switch (kind()) {
            case WIRE -> Conductors.wireOhm(relative);
            case BUSBAR -> Conductors.busbarOhm(relative);
            default -> 0;
        };
    }

    /** 淋湿了的瓷瓶，一只几兆欧：低压看不出来，几千伏的裸线摆在雨里就白白漏掉一截。 */
    private static final double WET_KNOB_OHMS = 1e6;
    private static final int LOOK_TICKS = 200;

    private boolean rained;
    private long lookedAt = Long.MIN_VALUE / 2; // halved: a difference from it must not run over

    @Override
    public double leakOhms() {
        if (level == null || !level.isRaining() || kind() != Kind.WIRE && kind() != Kind.BUSBAR) return Double.POSITIVE_INFINITY;
        long now = level.getGameTime();
        if (now - lookedAt >= LOOK_TICKS || now < lookedAt) {
            lookedAt = now;
            rained = level.isRainingAt(worldPosition.above());
        }
        return rained ? WET_KNOB_OHMS : Double.POSITIVE_INFINITY;
    }

    // ---- overload

    @Override
    public boolean isFuse() {
        return kind() == Kind.FUSE;
    }

    @Override
    public boolean overCurrent() {
        return heat >= holds();
    }

    private double holds() {
        return kind() == Kind.FUSE ? Conductors.FUSE_HEAT : Conductors.WIRE_HEAT;
    }

    @Override
    public double opensAt() {
        return Conductors.opensAt(heat, amperes(), rated(), holds());
    }

    @Override
    public double letsThrough() {
        return Conductors.letsThrough(rated(), holds());
    }

    /** 载得住多大的电流，A；仪表和开关不发热，按无穷大。 */
    public double rated() {
        return switch (kind()) {
            case WIRE -> Conductors.WIRE_AMPACITY;
            case BUSBAR -> Conductors.BUSBAR_AMPACITY;
            case FUSE -> Conductors.FUSE_STEPS[link];
            default -> Double.POSITIVE_INFINITY;
        };
    }

    /** 换一根额定这么多安的熔丝（测试和展览用）。 */
    public void fit(double amperes) {
        for (int k = 0; k < Conductors.FUSE_STEPS.length; k++) if (Conductors.FUSE_STEPS[k] == amperes) link = k;
        setChanged();
    }

    /** 上一回动作留下的牌子；没动过是 null。 */
    public Faults.Flag flag() {
        return flag;
    }

    @Override
    public void leaking(double amperes, double earthOhms) {
        super.leaking(amperes, earthOhms);
        leaking = amperes;
        this.earthOhms = earthOhms;
    }

    @Override
    public double measuredLeakage() {
        return kind() == Kind.LEAKAGE ? leaking * 1000 : Double.NaN;
    }

    /** 这一段往下漏到地里去的电流，A。 */
    public double leakage() {
        return leaking;
    }

    /** 过载攒下的热，见 {@link Conductors#heat}。 */
    private double heat;

    private void warm(double amperes) {
        heat = Conductors.heat(heat, amperes, rated());
        if (heat > 0 && level instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6,
                    worldPosition.getZ() + 0.5, 3, 0.2, 0.1, 0.2, 0.01);
        }
    }

    @Override
    public void trip(Faults.Cause cause) {
        if (level == null || open) return;
        if (kind() == Kind.FUSE) {
            flag = new Faults.Flag(cause, amperes(), level.getDayTime());
            setOpen(true);
            level.playSound(null, worldPosition, SoundEvents.REDSTONE_TORCH_BURNOUT, SoundSource.BLOCKS, 1.0F, 1.2F);
            return;
        }
        // The wire melts; anything that burns next to it catches fire.
        BlockPos pos = worldPosition;
        boolean kindling = false;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next) && level.getBlockState(next).isFlammable(level, next, side.getOpposite())) kindling = true;
        }
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 0.6F);
        level.removeBlock(pos, false);
        if (kindling) level.setBlockAndUpdate(pos, BaseFireBlock.getState(level, pos));
    }

    /** 扳一下闸刀（测试和居民用）。 */
    public void toggle() {
        if (kind() == Kind.SWITCH) setOpen(!open);
    }

    private void setOpen(boolean value) {
        if (open == value) return;
        open = value;
        heat = 0;
        setChanged();
        rejoinNetwork();
        showOpen();
        tell();
        // Tell the neighbours: their links to this block changed.
        if (level != null) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    /** 方块状态跟上通断。每次结算也对一遍：加这个状态之前存下的开关，存档里没有它。 */
    private void showOpen() {
        BlockState state = getBlockState();
        if (level != null && state.hasProperty(SwitchBlock.OPEN) && state.getValue(SwitchBlock.OPEN) != open) {
            level.setBlock(worldPosition, state.setValue(SwitchBlock.OPEN, open), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        showOpen();
        warm(amperes);
        if (kind() == Kind.RELAY || kind() == Kind.LEAKAGE) {
            boolean over = (kind() == Kind.RELAY ? amperes : leaking) > steps()[relayStep];
            if (over != tripped) {
                tripped = over;
                if (over && level != null) flag = new Faults.Flag(kind() == Kind.RELAY ? Faults.Cause.OVERLOAD : Faults.Cause.LEAKAGE, kind() == Kind.RELAY ? amperes : leaking, level.getDayTime());
                setChanged();
                tell();
                if (level != null) level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
            }
        }
        tell();
        if (kind() == Kind.CONTACTOR) pull();
        if (kind() == Kind.ENERGY) {
            double watts = measuredWatts();
            joules += watts;
            peak = Math.max(peak, watts);
            if (!result.live() || result.demand() > 0 && result.ratio() < SHORT) dark++;
            setChanged();
        }
    }

    /** 顶上的辅助触点：熔断器断了、继电器动作了合上；接触器合着就合着。 */
    private void tell() {
        switch (kind()) {
            case FUSE -> com.trtr.signal.Contacts.tell(level, worldPosition, open);
            case CONTACTOR -> com.trtr.signal.Contacts.tell(level, worldPosition, !open);
            case RELAY, LEAKAGE -> com.trtr.signal.Contacts.tell(level, worldPosition, tripped);
            default -> { }
        }
    }

    /** 接触器的线圈：有红石，或者哪一面的仪表线那头有触点合着，就吸上。 */
    private void pull() {
        if (level == null || level.isClientSide()) return;
        boolean powered = level.hasNeighborSignal(worldPosition) | com.trtr.signal.Contacts.told(level, worldPosition);
        if (powered == open) setOpen(!powered);
    }

    @Override
    public void contact(Direction side, boolean closed, long time) {
        if (kind() == Kind.CONTACTOR && side != Direction.UP) pull();
    }

    /** 给不到九成就算没供上：灯暗了，电动机出不了力。 */
    private static final double SHORT = 0.9;

    @Override
    public double measuredJoules() {
        return kind() == Kind.ENERGY ? joules : Double.NaN;
    }

    private double[] steps() {
        return kind() == Kind.LEAKAGE ? LEAK_STEPS : RELAY_STEPS;
    }

    /** 整定在多少安动作（测试和展览用）。 */
    public void set(double amperes) {
        for (int k = 0; k < steps().length; k++) if (steps()[k] == amperes) relayStep = k;
        setChanged();
    }

    // ---- shock

    /** 裸线带电：碰到就被电一下。橡胶手套（聚合物模块）在 1000 V 以下挡住它。 */
    public void shock(Entity entity) {
        Kind kind = kind();
        if ((kind != Kind.WIRE && kind != Kind.BUSBAR) || !energised() || !(entity instanceof LivingEntity living)) return;
        if (lineVolts() <= com.trtr.process.PolymerRules.GLOVES_MAX_VOLTS
                && com.trtr.life.Protection.reduces(living, com.trtr.process.ProtectionRules.Hazard.SHOCK) >= 1) {
            if (living instanceof net.minecraft.server.level.ServerPlayer player) {
                com.trtr.life.Protection.wear(player, com.trtr.process.ProtectionRules.Hazard.SHOCK);
            }
            return;
        }
        living.hurt(level.damageSources().lightningBolt(), Conductors.shock(lineVolts(), amperes()));
    }

    // ---- interaction

    @Override
    public boolean wants(ItemStack held) {
        return kind() == Kind.FUSE && open && held.is(ElectricModule.FUSE_LINK.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        held.consume(1, player);
        setOpen(false);
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.2F);
        player.displayClientMessage(Component.translatable("message.trtr.fuse_replaced"), true);
    }

    @Override
    public void useEmpty(Player player) {
        switch (kind()) {
            case SWITCH -> {
                if (player.isShiftKeyDown()) {
                    player.displayClientMessage(status(), true);
                    return;
                }
                setOpen(!open);
                level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, open ? 0.5F : 0.7F);
                player.displayClientMessage(Component.translatable(open ? "message.trtr.switch_open" : "message.trtr.switch_closed"), true);
            }
            case RELAY, LEAKAGE -> {
                if (player.isShiftKeyDown()) {
                    relayStep = (relayStep + 1) % steps().length;
                    setChanged();
                }
                boolean leak = kind() == Kind.LEAKAGE;
                var text = Component.translatable(leak ? "message.trtr.leakage_relay" : "message.trtr.current_relay", leak ? milliamps(steps()[relayStep]) : number(steps()[relayStep]));
                if (leak) text.append(" · ").append(Double.isInfinite(earthOhms) ? Component.translatable("message.trtr.leakage_relay.unearthed") : Component.translatable("message.trtr.leakage_relay.now", milliamps(leaking)));
                player.displayClientMessage(flagged(text.append(" · ").append(Component.translatable(tripped ? "message.trtr.current_relay.over" : "message.trtr.current_relay.under"))), true);
            }
            case CONTACTOR -> player.displayClientMessage(Component.translatable(
                    open ? "message.trtr.switch_open" : "message.trtr.switch_closed"), true);
            case FUSE -> {
                if (player.isShiftKeyDown()) {
                    link = (link + 1) % Conductors.FUSE_STEPS.length;
                    heat = 0;
                    setChanged();
                }
                player.displayClientMessage(open ? flagged(Component.translatable("message.trtr.fuse_blown", number(rated()))) : Component.translatable("message.trtr.fuse_ok", number(rated())).append(" · ").append(wire()), true);
            }
            case AMMETER -> {
                String amperes = face(com.trtr.measure.Quantity.CURRENT, amperes(), amperes());
                player.displayClientMessage(Component.translatable("message.trtr.ammeter", amperes), true);
                note(player, "message.trtr.ammeter", amperes);
            }
            case ENERGY -> {
                String used = String.format(java.util.Locale.ROOT, joules < 1e7 ? "%.2f" : "%.0f", joules / 1e6);
                if (player.isShiftKeyDown()) {
                    joules = peak = 0;
                    dark = 0;
                    setChanged();
                    player.displayClientMessage(Component.translatable("message.trtr.energy_meter.zeroed", used), true);
                    return;
                }
                player.displayClientMessage(Component.translatable("message.trtr.energy_meter", used, number(peak), String.format(java.util.Locale.ROOT, "%.1f", dark / 60.0)), true);
                note(player, "message.trtr.energy_meter.noted", used);
            }
            case VOLTMETER -> {
                player.displayClientMessage(voltage(), true);
                note(player, "message.trtr.voltmeter", face(com.trtr.measure.Quantity.VOLTAGE, volts(), lineVolts()));
            }
            default -> player.displayClientMessage(wire(), true);
        }
    }

    /** 后面挂上那块牌子：上一回什么时候、为什么动作。 */
    private Component flagged(net.minecraft.network.chat.MutableComponent text) {
        return flag == null ? text : text.append(" · ").append(flag.text());
    }

    private static String milliamps(double amperes) {
        return amperes < 1 ? number(Math.rint(amperes * 1000)) + " mA" : number(amperes) + " A";
    }

    /** 看了表就记一笔。 */
    private void note(Player player, String key, String reading) {
        if (player instanceof net.minecraft.server.level.ServerPlayer server) {
            com.trtr.knowledge.Notebook.reading(server, com.trtr.measure.Stamps.at(level, worldPosition), kind().name().toLowerCase(java.util.Locale.ROOT), key, reading);
        }
    }

    /** 一段线：摸着凉还是烫，带着电表的人还读得到电流、电压。没电的时候才敢摸，烫不烫平常看漆色和热气。 */
    private Component wire() {
        double load = amperes() / switch (kind()) {
            case BUSBAR -> Conductors.BUSBAR_AMPACITY;
            default -> Conductors.WIRE_AMPACITY;
        };
        var text = Component.translatable("sense.trtr.wire." + (heat > 0 ? "smoking" : load < 0.3 ? "cool" : load < 0.8 ? "warm" : "hot"));
        Component current = com.trtr.knowledge.Senses.current(this, amperes(), volts());
        if (!current.getString().isEmpty()) text.append(" · ").append(current);
        return text.append(" · ").append(status());
    }

    /** 表盘上的读数：配电盘上的表按量程分格，不是无限细。 */
    private String face(com.trtr.measure.Quantity quantity, double truth, double rated) {
        return com.trtr.knowledge.Senses.dial(this, quantity, truth, rated).getString().replaceAll(" .*", "");
    }

    /** 电压表：直流只有电压；交流还看得到频率和功率因数。 */
    private Component voltage() {
        ElectricSettlement.Result result = lastResult();
        if (result.fault()) return Component.translatable("message.trtr.supply_clash");
        if (!result.supply().alternating()) return Component.translatable("message.trtr.voltmeter", face(com.trtr.measure.Quantity.VOLTAGE, volts(), lineVolts()));
        return Component.translatable("message.trtr.voltmeter_ac", face(com.trtr.measure.Quantity.VOLTAGE, volts(), lineVolts()),
                String.format(java.util.Locale.ROOT, "%.2f", result.supply().hertz()), number(result.powerFactor()));
    }

    /** 母线电压：供电不足时按比例下垂。 */
    public double volts() {
        return measuredVolts();
    }

    private double lineVolts() {
        return lastResult().supply().volts();
    }

    @Override
    public int analogSignal() {
        return switch (kind()) {
            case AMMETER -> (int) Math.min(15, Math.ceil(amperes() * 15 / Conductors.WIRE_AMPACITY));
            case VOLTMETER -> (int) Math.round(15 * volts() / lineVolts());
            default -> 0;
        };
    }

    /** 继电器：过了设定档就输出满格红石。 */
    @Override
    public int signal() {
        return (kind() == Kind.RELAY || kind() == Kind.LEAKAGE) && tripped ? 15 : 0;
    }

    /** 接触器要立刻跟上红石：邻居变了就看一眼信号。 */
    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        if (kind() == Kind.CONTACTOR) pull();
    }

    // ---- persistence; the metal travels with the item

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag metal = new CompoundTag();
        composition.amounts().forEach(metal::putDouble);
        tag.put("metal", metal);
        tag.putBoolean("open", open);
        tag.putInt("relay_step", relayStep);
        tag.putBoolean("tripped", tripped);
        if (kind() == Kind.FUSE) tag.putDouble("rated", rated());
        if (kind() == Kind.ENERGY) {
            tag.putDouble("joules", joules);
            tag.putDouble("peak", peak);
            tag.putInt("dark", dark);
        }
        if (flag != null) flag.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag metal = tag.getCompound("metal");
        java.util.Map<String, Double> amounts = new java.util.HashMap<>();
        for (String key : metal.getAllKeys()) amounts.put(key, metal.getDouble(key));
        composition = new Composition(amounts);
        relative = MaterialProperties.relativeResistance(composition.toMixture());
        open = tag.getBoolean("open");
        relayStep = Math.min(steps().length - 1, Math.max(0, tag.getInt("relay_step")));
        link = 0;
        for (int k = 0; k < Conductors.FUSE_STEPS.length; k++) if (Conductors.FUSE_STEPS[k] == tag.getDouble("rated")) link = k;
        joules = tag.getDouble("joules");
        peak = tag.getDouble("peak");
        dark = tag.getInt("dark");
        flag = Faults.Flag.load(tag);
        tripped = tag.getBoolean("tripped");
    }

    // The client needs the metal to colour the wire.

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        Composition metal = input.get(TRTRComponents.COMPOSITION.get());
        if (metal != null) setComposition(metal);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (!composition.isEmpty()) builder.set(TRTRComponents.COMPOSITION.get(), composition);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("metal");
    }
}
