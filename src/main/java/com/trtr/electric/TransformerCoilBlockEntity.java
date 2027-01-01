package com.trtr.electric;

import com.trtr.chem.MaterialProperties;
import com.trtr.component.Composition;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.network.Unspent;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 变压器线圈：两只面对面放，铁芯对上，就是一台变压器（1885）。两边不通电，只靠铁芯里的磁场来回变传过去，
 * 所以两边是两张网，电压比等于圈数比，功率两边一样。直流的磁场不变，传不过去。
 *
 * <p>哪边是一次侧由哪边有电决定。一次侧像用电器一样取电，二次侧像发电机一样送电；和发电机一样，下一秒照对面这一秒的要数取。
 * 两张网各结算各的，先后差着一拍；已经过了铁芯、对面还没用的那一点记在二次侧（{@link Unspent}），下一秒就少取这么多。
 */
public class TransformerCoilBlockEntity extends ElectricBlockEntity implements ElectricNetwork.GridAware, Synchronism.Machine, Insulated {
    /** 一段导线绕几圈。 */
    public static final int TURNS_PER_WIRE = 10;
    public static final int MAX_WIRES = 64;
    /**
     * 每圈最多扛得住的电压，V，50 Hz 时：4.44 × 频率 × 磁通密度 × 铁芯截面，1.2 T、0.04 m²。
     * 圈数太少，铁芯磁饱和，电流只剩导线的电阻挡着，变不了压。频率低了，这个数跟着低。
     */
    public static final double VOLTS_PER_TURN = 4.44 * Synchronism.RATED_HERTZ * 1.2 * 0.04;
    public static final double MAX_WATTS = 100_000;
    /** 满载时绕组损耗和铁损，电解铜绕组。 */
    private static final double COPPER_LOSS = 0.012, IRON_LOSS = 0.008;

    public enum Role { IDLE, PRIMARY, SECONDARY }

    protected Role role = Role.IDLE;
    private int wires;
    private Composition winding = Composition.EMPTY;
    /** 铁芯的铁损，软铁片是 1；硅钢片减半（和发电机的铁芯一样）。 */
    private double coreLoss = 1;
    /** 这一侧的网要对面送来多少，W；连同它的无功。 */
    private double wanted;
    private double wantedVars;
    /** 一次侧上一秒收到的，W；二次侧上一秒送出去的，W。 */
    private double received;
    /** 这一次结算里要了多少，W。 */
    private double drawn;
    private double sending, sent;
    private final Unspent coupled = new Unspent();
    private final DeviceInsulation skin = new DeviceInsulation(com.trtr.process.Insulation.Kind.WINDING);
    /** 一次侧：这张网还余得出多少给它，W。 */
    private double spared;

    public TransformerCoilBlockEntity(BlockPos pos, BlockState state) {
        this(ElectricModule.TRANSFORMER_ENTITY.get(), pos, state);
    }

    protected TransformerCoilBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public int turns() {
        return wires * TURNS_PER_WIRE;
    }

    public Role role() {
        return role;
    }

    /** 这么多圈以上画成密密的细线，少了画成几匝粗线。 */
    private static final int MANY_TURNS = 80;

    /** 外观：0 光架子，1 粗粗几匝，2 密密的细线。 */
    int windingLook() {
        return wires == 0 ? 0 : turns() < MANY_TURNS ? 1 : 2;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    private Direction core() {
        return getBlockState().getValue(ElectricBlock.FACING).getOpposite();
    }

    /** 铁芯对着的那只线圈；没有对上返回 null。 */
    protected TransformerCoilBlockEntity partner() {
        if (level == null) return null;
        BlockPos next = worldPosition.relative(core());
        return level.isLoaded(next) && level.getBlockEntity(next) instanceof TransformerCoilBlockEntity other
                && other.core() == core().getOpposite() ? other : null;
    }

    /** 二次侧的电是从铁芯那边哪一格来的；不在送电返回 null。 */
    BlockPos farSide() {
        TransformerCoilBlockEntity partner = role == Role.SECONDARY ? partner() : null;
        return partner == null ? null : partner.worldPosition;
    }

    @Override
    public DeviceInsulation skin() {
        return skin;
    }

    /** 光架子上没有线，也就没有什么可漏的。 */
    @Override
    public double leakOhms() {
        return wires == 0 ? Double.POSITIVE_INFINITY : skin.ohms();
    }

    @Override
    public void leaking(double amperes, double earthOhms) {
        skin.earthed(earthOhms);
    }

    private double efficiency() {
        return Math.max(0.1, 1 - COPPER_LOSS * MaterialProperties.relativeResistance(winding.toMixture()) - IRON_LOSS * coreLoss);
    }

    // ---- electric side

    @Override
    public boolean connects(Direction side) {
        return side != core();
    }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return supply.alternating(); // direct current makes no changing field: nothing gets across, nothing is drawn
    }

    /** 铁芯吃不吃得消这个电压。 */
    private boolean saturated(ElectricSupply supply) {
        return turns() <= 0 || supply.volts() / turns() > VOLTS_PER_TURN * supply.hertz() / Synchronism.RATED_HERTZ;
    }

    /** 传到对面去的电；传不过去返回 null。 */
    private ElectricSupply passedOn(TransformerCoilBlockEntity to) {
        ElectricSupply mine = lastResult().supply();
        if (!skin.sound() || !to.skin.sound() || role != Role.PRIMARY || !mine.alternating() || lastResult().fault() || saturated(mine) || to.turns() <= 0) return null;
        return to.shaped(new ElectricSupply(mine.volts() * to.turns() / turns(), mine.hertz()));
    }

    /** 从铁芯接过来的电，送出去之前还怎么变。整流器在这里把它变成直流。 */
    protected ElectricSupply shaped(ElectricSupply coupled) {
        return coupled;
    }

    protected boolean takesPrimary() {
        return true;
    }

    @Override
    public ElectricSupply supply() {
        TransformerCoilBlockEntity partner = role == Role.SECONDARY ? partner() : null;
        return partner == null ? null : partner.passedOn(this);
    }

    /** 铁芯送过来的，到线上还剩几成：整流器在这里扣掉电弧、二极管上的压降。 */
    protected double passes() {
        return 1;
    }

    @Override
    public double generationWatts() {
        return supply() == null ? 0 : Math.min(MAX_WATTS, coupled.joules()) * passes();
    }

    @Override
    public void supplied(double watts) {
        sending = watts;
        coupled.give(watts / passes());
    }

    @Override
    public double demandWatts() {
        TransformerCoilBlockEntity partner = role == Role.PRIMARY ? partner() : null;
        drawn = partner == null || passedOn(partner) == null ? 0
                : Math.min(MAX_WATTS, partner.coupled.lacking(partner.wanted / partner.passes(), 0) / (partner.efficiency() * efficiency()));
        return drawn;
    }

    /** 二次侧上一秒真正送出去的，W。 */
    public double sentWatts() {
        return sent;
    }

    /** 对面那张网余得出多少，过了两只线圈还剩多少。 */
    @Override
    public double capacityWatts() {
        TransformerCoilBlockEntity partner = role == Role.SECONDARY ? partner() : null;
        return partner == null || supply() == null ? 0 : Math.min(MAX_WATTS, partner.spared) * partner.efficiency() * efficiency() * passes();
    }

    @Override
    public void gridSpares(double watts) {
        spared = role == Role.PRIMARY ? watts + received : 0;
    }

    @Override
    public double reactiveVars() {
        TransformerCoilBlockEntity partner = role == Role.PRIMARY ? partner() : null;
        return partner == null || passedOn(partner) == null ? 0 : partner.wantedVars;
    }

    @Override
    public boolean generating() {
        return role == Role.SECONDARY;
    }

    @Override
    public boolean fromMachine() {
        return supply() != null && coupled.joules() > 0;
    }

    @Override
    public void gridWants(double watts) {
        wanted = watts;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        // Another source on this side makes it the primary, unless the far side is feeding it already.
        int others = result.sources() - (supply() != null ? 1 : 0);
        TransformerCoilBlockEntity partner = partner();
        if (partner == null) {
            role = Role.IDLE;
        } else if (partner.role == Role.PRIMARY) {
            role = Role.SECONDARY;
        } else {
            role = others > 0 && takesPrimary() ? Role.PRIMARY : Role.IDLE;
        }
        received = drawn * ratio;
        drawn = 0;
        if (wires > 0) skin.settled(level, worldPosition, result, Math.max(received, sending) / MAX_WATTS);
        if (received > 0 && partner != null) partner.coupled.take(received * partner.efficiency() * efficiency());
        sent = sending;
        sending = 0;
        wantedVars = role == Role.SECONDARY ? result.reactive() * result.ratio() : 0; // a dead line draws none
        if (role != Role.SECONDARY) wanted = 0;
        ElectricSupply out = supply();
        if (out != null && out.volts() > 2 * ElectricSupply.LOW_VOLTS && sent > 0) {
            com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/high_voltage");
        }
    }

    // ---- in step: the secondary stands for the machine that drives the far side

    private BlockPos leader;

    private Synchronism.Machine source(int depth) {
        TransformerCoilBlockEntity partner = role == Role.SECONDARY && depth > 0 ? partner() : null;
        if (partner == null || partner.networkComponent() == null) return null;
        var graph = ElectricNetwork.TYPE.graph(level);
        for (BlockPos key : partner.networkComponent().nodes()) {
            if (graph.node(key) instanceof TransformerCoilBlockEntity coil) {
                Synchronism.Machine far = coil == partner ? null : coil.source(depth - 1);
                if (far != null) return far;
            } else if (graph.node(key) instanceof Synchronism.Machine machine && machine.turning()) {
                return machine;
            }
        }
        return null;
    }

    /** 串着的变压器最多往回找这么多级。 */
    private static final int CHAIN = 6;

    @Override
    public BlockPos pos() {
        return worldPosition;
    }

    @Override
    public boolean turning() {
        ElectricSupply supply = supply();
        return supply != null && supply.alternating() && source(CHAIN) != null;
    }

    @Override
    public Synchronism.Machine root() {
        Synchronism.Machine source = source(CHAIN);
        return source == null ? this : source;
    }

    @Override
    public double hertz() {
        Synchronism.Machine source = source(CHAIN);
        return source == null ? 0 : source.hertz();
    }

    @Override
    public double phase() {
        Synchronism.Machine source = source(CHAIN);
        return source == null ? 0 : source.phase();
    }

    @Override
    public BlockPos leader() {
        return leader;
    }

    @Override
    public void follow(Synchronism.Machine other) {
        leader = other.pos();
        Synchronism.Machine source = source(CHAIN);
        if (source != null && other != this && !other.root().pos().equals(source.pos())) source.follow(other.root());
    }

    @Override
    public boolean sameShaft(Synchronism.Machine other) {
        return false; // asked of the machines themselves, see root()
    }

    @Override
    public void thrownOut() {
        leader = null;
        Synchronism.Machine source = source(CHAIN);
        if (source != null) source.thrownOut();
    }

    /** 自己这只线圈里的功率，不是线上别人的。 */
    @Override
    public double measuredWatts() {
        return role == Role.PRIMARY ? received : sent;
    }

    @Override
    public double measuredAmperes() {
        return ElectricSettlement.amperes(measuredWatts(), role == Role.PRIMARY ? reactiveVars() : wantedVars, lastResult().supply().volts());
    }

    // ---- winding

    @Override
    public boolean wants(ItemStack held) {
        return held.is(ElectricModule.OVERHEAD_WIRE.asItem());
    }

    /** 拿导线右键：绕上去，一段十圈，手里有多少绕多少；蹲着只绕一段。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!skin.sound()) {
            player.displayClientMessage(skin.before(Component.translatable("message.trtr.transformer.strip_first")), true);
            return;
        }
        int added = Math.min(player.isShiftKeyDown() ? 1 : held.getCount(), MAX_WIRES - wires);
        if (added > 0) {
            Mixture metal = winding.toMixture();
            for (var part : Compositions.of(held).asMap().entrySet()) metal = metal.plus(part.getKey(), part.getValue() * added);
            winding = Composition.of(metal);
            wires += added;
            held.consume(added, player);
            level.playSound(null, worldPosition, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.7F, 1.2F);
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    /** 空手看状态；蹲下拆下全部导线，重新绕。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && wires > 0) {
            ItemStack wire = unwind();
            if (!wire.isEmpty()) KnappingMenu.give(player, wire);
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    /** 拆下来的导线。烧穿的那一段不能要，烧成炭的只剩一半能用。拆空了重新绕，绝缘就是新的。 */
    private ItemStack unwind() {
        ItemStack wire = Compositions.with(ElectricModule.OVERHEAD_WIRE.asItem(), winding.toMixture().scaled(1.0 / wires));
        wire.setCount(switch (skin.rules().damage()) {
            case NONE -> wires;
            case PUNCTURED -> wires - 1;
            case BURNT -> wires / 2;
        });
        wires = 0;
        winding = Composition.EMPTY;
        skin.rules().rewind();
        return wire;
    }

    /** 装配好的线圈（展览和测试用）。 */
    public void wind(int count, Mixture metalPerWire) {
        wires = Math.min(MAX_WIRES, count);
        winding = Composition.of(metalPerWire.scaled(wires));
        setChanged();
    }

    @Override
    public Component status() {
        TransformerCoilBlockEntity partner = partner();
        var text = Component.translatable("message.trtr.transformer.turns", turns());
        if (!skin.sound()) return skin.before(text);
        if (partner == null) return text.append(" · ").append(Component.translatable("message.trtr.transformer.no_partner"));
        ElectricSupply mine = lastResult().supply();
        String state = turns() <= 0 || partner.turns() <= 0 ? "no_turns" : role == Role.PRIMARY && !mine.alternating() ? "direct_current"
                : role == Role.PRIMARY && saturated(mine) ? "saturated" : role == Role.IDLE ? "idle" : null;
        if (state != null) return text.append(" · ").append(Component.translatable("message.trtr.transformer." + state));
        text.append(" · ").append(Component.translatable(role == Role.PRIMARY ? "message.trtr.transformer.primary" : "message.trtr.transformer.secondary"));
        Component current = com.trtr.knowledge.Senses.current(this, measuredAmperes(), measuredVolts());
        if (!current.getString().isEmpty()) text.append(" · ").append(current);
        return skin.before(text).append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        if (wires > 0 && level != null) {
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), unwind());
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("wires", wires);
        tag.put("winding", com.trtr.component.MixtureNbt.write(winding.toMixture()));
        tag.putInt("role", role.ordinal());
        if (coupled.joules() > 0) tag.putDouble("coupled", coupled.joules());
        if (coreLoss != 1) tag.putDouble("core_loss", coreLoss);
        skin.save(tag);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        coreLoss = input.getOrDefault(ElectricModule.CORE_LOSS.get(), 1.0);
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (coreLoss != 1) builder.set(ElectricModule.CORE_LOSS.get(), coreLoss);
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("core_loss");
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wires = Math.min(MAX_WIRES, Math.max(0, tag.getInt("wires")));
        coreLoss = tag.contains("core_loss") ? tag.getDouble("core_loss") : 1;
        winding = Composition.of(com.trtr.component.MixtureNbt.read(tag.getCompound("winding")));
        role = Role.values()[Math.floorMod(tag.getInt("role"), Role.values().length)];
        coupled.restore(tag.getDouble("coupled"));
        skin.load(tag);
    }
}
