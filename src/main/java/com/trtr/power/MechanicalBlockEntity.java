package com.trtr.power;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Turning;
import com.trtr.network.NetworkNodeBlockEntity;
import com.trtr.network.NetworkType;
import com.trtr.network.PowerNode;
import com.trtr.network.PowerSettlement;
import com.trtr.process.Cam;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 机械网络里的方块实体：轴、齿轮箱、动力源、负载都从这里派生。加入、退出网络和转速由基类管。
 * 机器给出 {@link #demandWatts}（手上这点活按额定转速干要多少功率）和 {@link #ratedSpeed}，在 {@link #work} 里干一秒的活；
 * 动力源给出 {@link #drive}。轴速、扭矩、功率三个测点人人都有（{@link Turning}）。
 */
public abstract class MechanicalBlockEntity extends NetworkNodeBlockEntity<MechanicalBlockEntity, MechLink>
        implements PowerNode, Turning {
    /** 转不动的时候，隔这么多秒吱嘎一声。 */
    private static final int STRAIN_SECONDS = 4;
    /** 转速变了这么多才告诉客户端、才记着要存盘。 */
    private static final double SHOWN_CHANGE = 0.01;

    private PowerSettlement.Result last = PowerSettlement.Result.IDLE;
    /** 自己这根轴此刻的转速，rad/s。动能就在这里。 */
    private double speed;
    private double angle;
    private double savedSpeed;
    /** 客户端知道的：turnedAt 那一刻转到 shownAngle，从那以后按 shownSpeed 转。 */
    private double shownSpeed;
    private double shownAngle;
    private long turnedAt;
    /** 轴承：磨损、油、找正。自己有油底壳的发动机没有这一副。 */
    private final Journal journal = hasJournal() ? new Journal(this) : null;
    private boolean parted;
    /** 齿轮的效率按拓扑缓存，是照这时候的摩擦算的。 */
    private double reckoned = 1;
    /** 没有经过网络、直接让它干活时（测试）自己记的转角。 */
    private double turned;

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
        if (apart()) return links;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof MechanicalBlockEntity other && !other.apart()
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

    /** 轴承。发动机没有单独的一副，返回 null。 */
    @Nullable
    public final Journal journal() {
        return journal;
    }

    /** 有没有单独上油、单独修的轴承。构造时就问，不能看字段。 */
    protected boolean hasJournal() {
        return true;
    }

    /** 轴承拆开着、磨穿了：轴不在座子里，这一截不传动。 */
    public final boolean apart() {
        return journal != null && journal.open();
    }

    /** 轴承浇了油、拆开或装好了：记着存盘，通断和齿轮的效率都要重算。 */
    final void journalChanged() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        boolean now = apart();
        if (now != parted || getBlockState().getBlock() instanceof MechBlock block && block.loss() > 0) rejoinNetwork();
        if (now != parted) {
            parted = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    /** 轴沿哪条线：轴和轮子看自己的朝向，机器看它接传动的那一面。 */
    Direction.Axis axle() {
        for (var property : getBlockState().getProperties()) {
            if (getBlockState().getValue(property) instanceof Direction.Axis axis) return axis;
        }
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof MechanicalBlockEntity other && connects(side, other)
                    && other.connects(side.getOpposite(), this)) return side.getAxis();
        }
        return Direction.Axis.Y;
    }

    /** 泵、风机、气缸：轴瓦松了，活塞和叶轮也跟着漏，同样转一圈送出去的少。 */
    protected boolean leaks() {
        return false;
    }

    /** 拧到多少牛米就断；拧不断的是无穷大。 */
    protected double breaksAt() {
        return Double.POSITIVE_INFINITY;
    }

    /** 拧过了头。结算完才调用，可以改方块、断连接。 */
    protected void snapped(double torque) {
    }

    /** 凸轮轴：侧面只带往复式负载。 */
    public boolean isCamshaft() {
        return false;
    }

    /** 往复式负载（锤、风箱、捣杆）：只能接在凸轮轴上。 */
    public boolean isReciprocating() {
        return false;
    }

    /** 这一面的转速是自己这根轴的几倍。齿轮箱的小齿轮那几面转得快。 */
    public double faceRatio(Direction side) {
        return 1;
    }

    @Override
    public double speed() {
        return speed;
    }

    @Override
    public double angle() {
        return angle;
    }

    @Override
    public void spin(double speed, double angle) {
        this.speed = speed;
        this.angle = angle;
    }

    @Override
    public double loss() {
        double loss = getBlockState().getBlock() instanceof MechBlock block ? block.loss() : 0;
        return loss > 0 && journal != null ? Math.min(0.5, loss * journal.friction()) : loss;
    }

    @Override
    public double drag() {
        double drag = getBlockState().getBlock() instanceof MechBlock block ? block.drag() : Shafting.MACHINE_DRAG;
        return journal != null ? drag * journal.friction() : drag;
    }

    @Override
    public double inertia() {
        return getBlockState().getBlock() instanceof MechBlock block ? block.inertia() : Shafting.MACHINE_INERTIA;
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (journal != null) journal.save(tag, registries);
        if (speed > 0) tag.putDouble("shaft_speed", speed);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (journal != null) {
            journal.load(tag, registries);
            parted = journal.open();
        }
        speed = savedSpeed = tag.getDouble("shaft_speed");
        if (tag.contains("turned_at")) turning((float) speed, (float) tag.getDouble("shaft_angle"), tag.getLong("turned_at"));
    }

    @Override
    public final void settled(PowerSettlement.Result result) {
        last = result;
        if (level != null && !isRemoved()) {
            if (moved(savedSpeed)) {
                savedSpeed = speed;
                level.blockEntityChanged(worldPosition); // the turning mass is part of the save
            }
            double ratio = Math.min(result.ratio(), Shafting.USEFUL_OVERSPEED), useful = leaks() && journal != null ? ratio * journal.tight() : ratio;
            com.trtr.integration.ReactionWatch.step(this, () -> work(useful));
            com.trtr.block.RunningState.show(this, showsRunning(ratio));
            if (result.stalled() && result.torque() > 0) strain();
            if (journal != null) {
                journal.second(result.torque() != 0);
                if (getBlockState().getBlock() instanceof MechBlock block && block.loss() > 0 && Math.abs(journal.friction() / reckoned - 1) > 0.2) {
                    reckoned = journal.friction();
                    rejoinNetwork();
                }
            }
            if (result.twist() > breaksAt()) snapped(result.twist());
        }
    }

    private boolean moved(double from) {
        return speed == 0 ? from != 0 : Math.abs(speed - from) > SHOWN_CHANGE * from;
    }

    /** 顶着劲却转不动：木头和铁吱嘎作响。 */
    private void strain() {
        if (level.getGameTime() / 20 % STRAIN_SECONDS != 0) return;
        level.playSound(null, worldPosition, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 0.5F, 0.5F);
    }

    // ---- 凸轮

    /** 顶着它的那截凸轮轴；没接着返回 null。 */
    @Nullable
    private TransmissionBlockEntity camshaft() {
        if (level == null) return null;
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof TransmissionBlockEntity shaft && shaft.isCamshaft() && !shaft.apart()
                    && connects(side, shaft) && shaft.connects(side.getOpposite(), this)) return shaft;
        }
        return null;
    }

    /** 顶着它的那圈凸块；没接在凸轮轴上时按木匠做出来的样子算。 */
    protected final Cam pushedBy() {
        TransmissionBlockEntity shaft = camshaft();
        return shaft == null ? Cam.PLAIN : shaft.cam();
    }

    /** 刚过去的这一秒被凸块顶起几次。同一截凸轮轴上，站在不同方位的先后不同。 */
    protected final int lifted(double ratio) {
        TransmissionBlockEntity shaft = camshaft();
        if (speed > 0 && shaft != null) return shaft.cam().lifts(angle - speed, angle, shaft.bearing(worldPosition));
        double from = turned;
        turned += ratio * ratedSpeed();
        return Cam.PLAIN.lifts(from, turned, 0);
    }

    /** 外观上算不算在转：默认轴转着就算。 */
    protected boolean showsRunning(double ratio) {
        return ratio > 0;
    }

    /**
     * 干一秒的活。ratio 是这一秒的转速比额定转速：0 是停着，慢了小于 1，快了大于 1，
     * 最多到 {@link Shafting#USEFUL_OVERSPEED}，轴再快活也不会更快。
     */
    protected void work(double ratio) {
    }

    // ---- 客户端的转动

    /** 客户端要不要看着它一圈圈地转（按转速画，见 power.client.ShaftClient）。 */
    protected boolean turnsInView() {
        return false;
    }

    /** 服务端：转速和客户端知道的差多了就返回要发的新读数，否则 null。 */
    final ShaftMotion.Turn news() {
        if (!turnsInView() || !moved(shownSpeed)) return null;
        turning((float) speed, (float) Math.IEEEremainder(angle - speed, 2 * Math.PI), level.getGameTime());
        return new ShaftMotion.Turn(worldPosition, (float) shownSpeed, (float) shownAngle);
    }

    /** 从 at 那一刻的 angle 起，按 speed 转下去。 */
    final void turning(float speed, float angle, long at) {
        shownSpeed = speed;
        shownAngle = angle;
        turnedAt = at;
    }

    /** 客户端：从上一次报数起一共转了多少，rad，不折回。 */
    public final double shownTurn(float partialTick) {
        return level == null ? 0 : shownAngle + shownSpeed * (level.getGameTime() - turnedAt + partialTick) / 20;
    }

    /** 客户端：此刻转到的角度，rad。 */
    public final float shownAngle(float partialTick) {
        return (float) Math.IEEEremainder(shownTurn(partialTick), 2 * Math.PI);
    }

    /** 客户端：此刻的转速，rad/s。 */
    public final float shownSpeed() {
        return (float) shownSpeed;
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.CompoundTag tag = super.getUpdateTag(registries);
        if (apart()) {
            net.minecraft.nbt.CompoundTag bearing = new net.minecraft.nbt.CompoundTag();
            bearing.putBoolean("open", true);
            tag.put("bearing", bearing);
        }
        if (turnsInView()) {
            tag.putDouble("shaft_speed", shownSpeed);
            tag.putDouble("shaft_angle", shownAngle);
            tag.putLong("turned_at", turnedAt);
        }
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- 测点。动力源、机器报自己的那份；只传动的部件报经过它的

    @Override
    public double measuredRpm() {
        return Shafting.toRpm(speed);
    }

    @Override
    public double measuredShaftWatts() {
        return last.torque() > 0 ? last.watts() : last.twist() * speed;
    }

    /** 停着时量到的是轴上拧着的劲。 */
    @Override
    public double measuredTorque() {
        return speed > 0 ? measuredShaftWatts() / speed : last.stalled() ? last.torque() > 0 ? Math.min(last.torque(), last.push()) : last.twist() : 0;
    }

    public PowerSettlement.Result lastResult() {
        return last;
    }

    /** 上次结算的转速比额定转速；停着是 0。 */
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

    /** 服务端：空手右键。默认显示所在的轴转得怎样。 */
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
    }

    /** 先写看得见的：转得多快，合不合它的脾气，转不动差多少；带着测功仪的人后面才有数（{@link Senses}）。 */
    public Component status() {
        if (networkRefused()) {
            return Component.translatable("message.trtr.network_too_large", com.trtr.network.NetworkGraph.MAX_NODES);
        }
        net.minecraft.network.chat.MutableComponent status = going().copy();
        if (journal != null) journal.complaints().forEach(word -> status.append(" · ").append(word));
        return status;
    }

    private Component going() {
        PowerSettlement.Line line = last.line();
        if (line.jammed()) return Component.translatable("message.trtr.shaft.jammed");
        if (speed > 0) {
            Component turns = Senses.turning(this, measuredRpm(), measuredTorque());
            return hasPace() ? Component.translatable("message.trtr.shaft.machine", turns, pace(), rpm(ratedSpeed()), line.parts())
                    : Component.translatable("message.trtr.shaft.turning", turns, line.parts());
        }
        return last.stalled() ? Component.translatable("message.trtr.shaft.stalled", Senses.straining(this, last.hold() / last.push(), measuredTorque()), line.parts())
                : Component.translatable("message.trtr.shaft.idle", line.parts());
    }

    /** 机器转得合不合适，看它干活的样子就知道。 */
    private Component pace() {
        double ratio = last.ratio();
        return Component.translatable("sense.trtr.pace." + (ratio < 0.5 ? "crawling" : ratio < 0.9 ? "slow" : ratio < 1.5 ? "right" : "fast"));
    }

    /** 有没有自己的额定转速：动力源和机器有，只传动的部件转多快都行。 */
    protected boolean hasPace() {
        return true;
    }

    private static String rpm(double speed) {
        return String.format(Locale.ROOT, "%.0f", Shafting.toRpm(speed));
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
