package com.trtr.power;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import com.trtr.network.NetworkNodeBlockEntity;
import com.trtr.network.NetworkType;
import com.trtr.network.PowerNode;
import com.trtr.network.PowerSettlement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 机械网络里的方块实体：轴、齿轮箱、动力源、负载都从这里派生。
 * 加入、退出网络由基类处理；子类给出损耗、功率、需求，并在 {@link #work} 里干一秒的活。
 */
public abstract class MechanicalBlockEntity extends NetworkNodeBlockEntity<MechanicalBlockEntity, MechLink>
        implements PowerNode {
    private PowerSettlement.Result last = PowerSettlement.Result.IDLE;
    /** 注过润滑油的轴承到这一刻为止损耗减半（石油模块的油壶；{@link com.trtr.process.PetroleumRules#OILED_LOSS_FACTOR}）。 */
    private long oiledUntil;

    protected MechanicalBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    protected NetworkType<MechanicalBlockEntity, MechLink> networkType() {
        return MechanicalNetwork.TYPE;
    }

    @Override
    protected MechanicalBlockEntity networkNode() {
        return this;
    }

    @Override
    protected Map<BlockPos, MechLink> networkLinks() {
        Map<BlockPos, MechLink> links = new HashMap<>();
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof MechanicalBlockEntity other
                    && connects(side, other) && other.connects(side.getOpposite(), this)) {
                links.put(next, MechLink.DIRECT);
            }
        }
        addRemoteLinks(links);
        return links;
    }

    /** 不相邻的连接（皮带）。 */
    protected void addRemoteLinks(Map<BlockPos, MechLink> links) {
    }

    /** 这一面能不能与 other 相接。两边都同意才连上。 */
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return getBlockState().getBlock() instanceof MechBlock block && block.connects(getBlockState(), side);
    }

    /** 凸轮轴：侧面只带往复式负载。 */
    public boolean isCamshaft() {
        return false;
    }

    /** 往复式负载（锤、风箱、捣杆）：只能接在凸轮轴上。 */
    public boolean isReciprocating() {
        return false;
    }

    @Override
    public double loss() {
        double loss = getBlockState().getBlock() instanceof MechBlock block ? block.loss() : 0;
        return oiled() ? loss * com.trtr.process.PetroleumRules.OILED_LOSS_FACTOR : loss;
    }

    /** 油还没干。 */
    public boolean oiled() {
        return level != null && level.getGameTime() < oiledUntil;
    }

    /** 注油（石油模块的油壶）：到 untilGameTime 为止损耗减半。 */
    public void oil(long untilGameTime) {
        oiledUntil = untilGameTime;
        rejoinNetwork(); // 路径效率是按拓扑缓存的：损耗变了要重算
        setChanged();
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (oiledUntil > 0) tag.putLong("oiled_until", oiledUntil);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        oiledUntil = tag.getLong("oiled_until");
    }

    @Override
    public final void settled(PowerSettlement.Result result) {
        last = result;
        if (level != null && !isRemoved()) {
            com.trtr.integration.ReactionWatch.step(this, () -> work(result.ratio()));
            com.trtr.block.RunningState.show(this, showsRunning(result.ratio()));
        }
    }

    /** 外观上算不算在转：默认网络转着就算。 */
    protected boolean showsRunning(double ratio) {
        return ratio > 0;
    }

    /** 干一秒的活。ratio 是可用比例：0（停转）或 0.3～1。 */
    protected void work(double ratio) {
    }

    public PowerSettlement.Result lastResult() {
        return last;
    }

    /** 动力源用：上次结算里，这个网络把供给的功率取走了几成（连飞轮存进去的）。水、汽按它用。 */
    protected double drawn() {
        if (last.supply() <= 0) return 0;
        return Math.min(1, (Math.min(last.supply(), last.grossDemand()) + Math.max(0, -last.bufferWatts())) / last.supply());
    }

    /** 上次结算的可用比例。 */
    public double ratio() {
        return last.ratio();
    }

    /** 这件物品右键上来有没有用。客户端也调用，不能改状态。空手总是有用（看状态、取货）。 */
    public boolean wants(ItemStack held) {
        return false;
    }

    /** 服务端：拿着 {@link #wants} 认可的物品右键。 */
    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    /** 服务端：空手右键。默认显示所在网络的供需。 */
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
    }

    public Component status() {
        if (networkRefused()) {
            return Component.translatable("message.trtr.network_too_large", com.trtr.network.NetworkGraph.MAX_NODES);
        }
        var component = networkComponent();
        return Component.translatable("message.trtr.network_status", watts(last.supply()), watts(last.grossDemand()),
                String.format(Locale.ROOT, "%.0f", last.ratio() * 100), component == null ? 0 : component.size());
    }

    protected static String watts(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    /** 方块被拆掉时掉出内容物。 */
    public void dropContents() {
    }

    protected void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }
}
