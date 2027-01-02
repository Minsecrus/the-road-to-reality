package com.trtr.electric;

import java.util.Locale;
import java.util.Map;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.NetworkNodeBlockEntity;
import com.trtr.network.NetworkType;
import com.trtr.process.Insulation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 纯电气方块实体的基类：导线、仪表、电池、电解槽、电灯、电报。加入和退出电网由 NetworkNodeBlockEntity 处理；
 * 电气方块不逐刻运行，每秒结算后在 {@link #work} 里干一秒的活。
 */
public abstract class ElectricBlockEntity extends NetworkNodeBlockEntity<ElectricNode, ElectricLink>
        implements ElectricNode, ElectricEndpoint, ElectricBlock.Handler, com.trtr.measure.Wired, com.trtr.upkeep.Serviced {
    private static final ElectricSettlement.Result IDLE = new ElectricSettlement.Result(0, 0, 0, 0, 0);

    private ElectricSettlement.Result last = IDLE;
    private double ratio;
    private double amperes;
    /** 有绝缘可言的设备各带一份；导线、仪表这些没有，是 null。 */
    protected DeviceInsulation skin;

    protected ElectricBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        if (this instanceof Insulated) skin = new DeviceInsulation(insulatedAs());
    }

    // ---- 绝缘：声明 {@link Insulated} 就都有了

    /** 里头是什么样的绝缘。默认是绕组：电动机、电磁铁、变压器。 */
    protected Insulation.Kind insulatedAs() {
        return Insulation.Kind.WINDING;
    }

    public DeviceInsulation skin() {
        return skin;
    }

    /** 里头的电流是额定的几倍。 */
    protected double strain(double ratio, double amperes) {
        return demandWatts() > 0 ? ratio : 0;
    }

    /** 拿导线重绕（{@link DeviceInsulation#rewound}）。变压器线圈自己有绕法。 */
    boolean rewind(Player player, ItemStack held) {
        return skin != null && !(this instanceof TransformerCoilBlockEntity) && skin.rewound(level, worldPosition, player, held);
    }

    /** 绕组的毛病。自己还有别的会坏的，覆写时拿 {@link com.trtr.upkeep.Serviced#worse} 和它比。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        return skin == null ? null : skin.due(this, !(this instanceof TransformerCoilBlockEntity));
    }

    /** 烧坏了的绕组拆下来还是坏的。变压器线圈拆下来是光架子，电缆各记各的皮。 */
    boolean carries() {
        return skin != null && insulatedAs().breaks() && !(this instanceof TransformerCoilBlockEntity);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        if (carries()) skin.placed(input.get(ElectricModule.INSULATION_STATE.get()));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (carries()) skin.carried().ifPresent(state -> builder.set(ElectricModule.INSULATION_STATE.get(), state));
    }

    @Override
    public boolean working() {
        return skin == null || skin.sound();
    }

    @Override
    public double leakOhms() {
        return skin == null ? Double.POSITIVE_INFINITY : skin.ohms();
    }

    @Override
    public void leaking(double amperes, double earthOhms) {
        if (skin != null) skin.earthed(earthOhms);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (skin != null) skin.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (skin != null) skin.load(tag);
    }

    @Override
    protected NetworkType<ElectricNode, ElectricLink> networkType() {
        return ElectricNetwork.TYPE;
    }

    @Override
    protected ElectricNode networkNode() {
        return this;
    }

    @Override
    protected Map<BlockPos, ElectricLink> networkLinks() {
        return conducts() ? ElectricNetwork.links(level, worldPosition, true) : Map.of();
    }

    @Override
    public ElectricNode electricNode() {
        return this;
    }

    @Override
    public boolean ensureElectricJoined() {
        return ensureJoined();
    }

    @Override
    public void refreshElectricLinks() {
        if (level == null || level.isClientSide() || isRemoved()) return;
        if (!ensureJoined() || !ElectricNetwork.sameLinks(level, worldPosition, networkLinks())) rejoinNetwork();
    }

    @Override
    public final void settled(ElectricSettlement.Result result, double ratio, double amperes) {
        this.last = result;
        this.ratio = ratio;
        this.amperes = amperes;
        if (level == null || isRemoved()) return;
        work(result, ratio, amperes);
        if (skin != null && leakOhms() < Double.POSITIVE_INFINITY) skin.settled(level, worldPosition, result, strain(ratio, amperes));
    }

    /** 干一秒的活。ratio 是可用比例 0～1，amperes 是流过这一段的电流。 */
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
    }

    public ElectricSettlement.Result lastResult() {
        return last;
    }

    /** 上次结算的可用比例。 */
    public double ratio() {
        return ratio;
    }

    /** 上次结算流过这一段的电流，A。 */
    public double amperes() {
        return amperes;
    }

    /** 网络上此刻有没有电压。 */
    public boolean energised() {
        return last.live();
    }

    /** 这件物品右键上来有没有用。客户端也调用，不能改状态。 */
    @Override
    public boolean wants(ItemStack held) {
        return false;
    }

    /** 服务端：拿着 {@link #wants} 认可的物品右键。 */
    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    /** 服务端：空手右键。默认显示所在电网的供需。 */
    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
    }

    // ---- 测点：这一段的端子

    /** 端子间的电压：供电不足时按比例下垂。 */
    @Override
    public double measuredVolts() {
        return volts(last);
    }

    @Override
    public double measuredAmperes() {
        return amperes;
    }

    @Override
    public double measuredHertz() {
        return last.live() ? last.supply().hertz() : 0;
    }

    @Override
    public double measuredWatts() {
        return measuredVolts() * amperes * last.powerFactor();
    }

    static double volts(ElectricSettlement.Result result) {
        return result.live() ? result.supply().volts() * (result.demand() > 0 ? result.ratio() : 1) : 0;
    }

    public Component status() {
        return gridStatus(this, last);
    }

    /** 线上的电怎么样：灯亮不亮看得出来；带着电压表的人读得到伏数。 */
    public static Component gridStatus(net.minecraft.world.level.block.entity.BlockEntity at, ElectricSettlement.Result result) {
        return com.trtr.knowledge.Senses.line(at, result.live(), result.demand() > 0 ? result.ratio() : 1, volts(result));
    }

    protected static String number(double value) {
        return String.format(Locale.ROOT, Math.abs(value) < 10 && value != Math.rint(value) ? "%.2f" : "%.0f", value);
    }

    /** 邻居变了。 */
    @Override
    public void neighbourChanged() {
        refreshElectricLinks();
    }

    /** 向四周输出的红石信号。 */
    @Override
    public int signal() {
        return 0;
    }

    /** 比较器读数。 */
    @Override
    public int analogSignal() {
        return 0;
    }

    /** 方块被拆掉时掉出内容物。 */
    @Override
    public void dropContents() {
    }

    protected void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }
}
