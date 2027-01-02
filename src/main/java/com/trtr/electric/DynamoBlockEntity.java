package com.trtr.electric;

import java.util.ArrayList;
import java.util.List;
import com.trtr.network.Unspent;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.network.NetworkType;
import com.trtr.network.PowerSettlement;
import com.trtr.network.TorqueCurve;
import com.trtr.process.ElectricSources;
import com.trtr.process.Shafting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 直流发电机（docs/014 M4c 电源）：机械网络上的负载，电网上的电源，电功率 = 轴功率 × 效率
 * （电解铜绕组 85%，见 {@link com.trtr.process.MachineLosses}）。
 *
 * 它只取电网用得上的那么多轴功率（需求 + 线损 + 蓄电池充电）。磁场靠自己发的电撑着，转得慢了就撑不住：
 * 一只水轮带不动满负荷的电解车间时，轴慢下来两三成，磁场弱了，发电机自己就卸掉一部分负荷，不会把轴拖停。
 *
 * 没人用的电从来没有发出来过：线上用得少，转子就少受力，轴上少取功。一秒里收下没送完的留在转子里（{@link Unspent}），下一秒先用。
 */
public class DynamoBlockEntity extends WoundMachineBlockEntity implements ElectricEndpoint, com.trtr.measure.Wired {
    /** 转到额定转速的这个比例以下，自己撑不起磁场，不发电（自励发电机的临界转速，大多在额定的六到八成）。 */
    public static final double BUILDS_UP = 0.7;
    /** 空载也转着、有电压：转子里留着这一点，J。 */
    private static final double IDLE_JOULES = 100;

    protected class Node implements ElectricNode.Generator, ElectricNetwork.GridAware, Insulated {
        @Override
        public DeviceInsulation skin() {
            return skin;
        }

        @Override
        public ElectricSupply supply() {
            return skin.sound() && magnetised ? output() : null;
        }

        @Override
        public double shaftWatts() {
            return shaftWatts;
        }

        /** 一步一秒，转子里有多少焦耳就送得出多少瓦。 */
        @Override
        public double generationWatts() {
            return skin.sound() && magnetised ? rotor.joules() : 0;
        }

        @Override
        public void supplied(double watts) {
            sending = watts;
            rotor.give(watts);
        }

        @Override
        public void gridWants(double watts) {
            wanted = watts;
        }

        @Override
        public double capacityWatts() {
            return DynamoBlockEntity.this.capacityWatts();
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            electric = result;
            // A battery floating on the same bars gives the field its start by itself.
            if (!magnetised && result.live() && !result.supply().alternating()) magnetised = true;
            sent = sending;
            sending = 0;
            skin.settled(level, worldPosition, result, shaftWatts / ElectricSources.DYNAMO_SHAFT_WATTS);
            if (shaftWatts > 0 && result.demand() > 0) {
                com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/induction");
            }
        }
    }

    private final Node node = createNode();
    private final ElectricPort port = new ElectricPort(this, node);
    private ElectricSettlement.Result electric = new ElectricSettlement.Result(0, 0, 0, 0, 0);
    private final Unspent rotor = new Unspent();
    private double shaftWatts;
    private double sending, sent;
    private double wanted;
    /**
     * 铁芯里留着的一点剩磁。自励的机器靠它起头：转起来先发一丁点电，这点电再把磁场撑大（西门子，1866）。
     * 真的机器停久了、震了、带着故障停下来，都可能把它丢掉；这里只取一种看得见原因的：挨了一次没人切断的短路，
     * 反过来的磁场把它洗掉。再转也没有电，要从外面给一下直流（起励，电厂拿蓄电池做）。
     */
    private boolean magnetised = true;

    public DynamoBlockEntity(BlockPos pos, BlockState state) {
        this(ElectricModule.DYNAMO_ENTITY.get(), pos, state);
    }

    protected DynamoBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    protected Node createNode() {
        return new Node();
    }

    /** 发的是什么电；没转起来返回 null。直流发电机总是报直流，还没负载时也一样。 */
    protected ElectricSupply output() {
        return ElectricSupply.DC;
    }

    /** 上一秒从轴上得到的功率，W。 */
    public double shaftWatts() {
        return shaftWatts;
    }

    @Override
    protected double handled() {
        return shaftWatts;
    }

    /** 上一秒真正送上线的电，W。 */
    public double sentWatts() {
        return sent;
    }

    public ElectricSettlement.Result electricResult() {
        return electric;
    }

    // ---- mechanical side

    @Override
    public double demandWatts() {
        return uncoupled() || !skin.sound() || brushesSpent() || !magnetised ? 0 : Math.max(0, Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, rotor.lacking(wanted, IDLE_JOULES) / efficiency(Math.max(wanted, shaftWatts))));
    }

    /** 额定转速以上，调压器压着磁场，要多少发多少；以下磁场越来越弱，到临界转速全没了。 */
    @Override
    public TorqueCurve resistance() {
        double torque = demandWatts() / ratedSpeed(), rated = ratedSpeed();
        return torque <= 0 ? null : speed -> {
            double s = speed / rated;
            return torque * (s >= 1 ? 1 / s : Math.max(0, (s - BUILDS_UP) / (1 - BUILDS_UP)));
        };
    }

    /** 满载的转子转起来很重；这一块从几百瓦用到一百多千瓦，取十分之一秒的额定功。 */
    @Override
    public double inertia() {
        return Shafting.rotor(ElectricSources.DYNAMO_SHAFT_WATTS, ratedSpeed(), 0.1);
    }

    /** 被甩出来、还没重新并上的时候不从轴上取力。 */
    protected boolean uncoupled() {
        return false;
    }

    @Override
    protected boolean commutated() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        wearBrushes();
        shaftWatts = lastResult().watts();
        rotor.take(shaftWatts * efficiency());
        if (ratio < BUILDS_UP) rotor.stop(); // too slow to hold its field: what was still in it is heat
    }

    /** 短路没切断，剩磁洗掉了。 */
    void demagnetise() {
        magnetised = false;
        setChanged();
    }

    public boolean magnetised() {
        return magnetised;
    }

    /** 拿一节干电池碰一下磁场绕组。 */
    @Override
    public boolean wants(net.minecraft.world.item.ItemStack held) {
        return held.is(ElectricModule.DRY_CELL.get()) || super.wants(held);
    }

    @Override
    public void use(Player player, net.minecraft.world.InteractionHand hand, net.minecraft.world.item.ItemStack held) {
        if (!held.is(ElectricModule.DRY_CELL.get())) {
            super.use(player, hand, held);
            return;
        }
        if (!magnetised) {
            magnetised = true;
            if (held.getDamageValue() + 1 >= DryCells.STEPS) player.setItemInHand(hand, DryCells.spent()); else held.setDamageValue(held.getDamageValue() + 1);
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.LEVER_CLICK, net.minecraft.sounds.SoundSource.BLOCKS, 0.5F, 1.6F);
            setChanged();
            player.displayClientMessage(Component.translatable("message.trtr.dynamo.flashed"), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.dynamo.has_field"), true);
        }
    }

    /** 同一根轴上的发电机。 */
    private List<DynamoBlockEntity> onThisShaft() {
        var component = networkComponent();
        if (component == null) return List.of(this);
        PowerSettlement.Line shaft = lastResult().line();
        List<BlockPos> places = component.cached("trtr:dynamos", () -> component.nodes().stream()
                .filter(pos -> level.isLoaded(pos) && level.getBlockEntity(pos) instanceof DynamoBlockEntity).toList());
        List<DynamoBlockEntity> machines = new ArrayList<>();
        for (BlockPos pos : places) {
            if (NetworkType.awake(level, pos) && level.getBlockEntity(pos) instanceof DynamoBlockEntity machine
                    && machine.lastResult().line() == shaft) machines.add(machine);
        }
        return machines.isEmpty() ? List.of(this) : machines;
    }

    // ---- electric side

    @Override
    public ElectricNode electricNode() {
        return node;
    }

    @Override
    public boolean ensureElectricJoined() {
        return port.join();
    }

    @Override
    public void refreshElectricLinks() {
        port.refresh();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        port.join();
    }

    @Override
    public void setRemoved() {
        port.leave();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        port.leave();
        super.onChunkUnloaded();
    }

    @Override
    public void useEmpty(Player player) {
        port.refresh();
        var text = skin.before(labour());
        if (shaftWatts > 0 && !com.trtr.knowledge.Senses.current(this, measuredAmperes(), measuredVolts()).getString().isEmpty()) text.append(" · ").append(efficiencyNote());
        player.displayClientMessage(text.append(" · ").append(ElectricBlockEntity.gridStatus(this, electric)).append(" · ").append(status()), true);
    }

    /** 机器出多大力听得出来：空转嗡嗡响，带重了声音发沉。带着两只电表的人还知道送出多少。 */
    protected Component labour() {
        double most = Math.max(capacityWatts(), sent);
        String key = ratio() <= 0 ? "still" : ratio() < BUILDS_UP ? "dead" : !magnetised ? "unmagnetised" : sent < 1 ? "idle" : sent < 0.5 * most ? "easy" : sent < 0.95 * most ? "working" : "straining";
        var text = Component.translatable("sense.trtr.machine." + key);
        Component current = com.trtr.knowledge.Senses.current(this, measuredAmperes(), measuredVolts());
        return current.getString().isEmpty() ? text : text.append(" · ").append(current);
    }

    /** 开口要的话拿得出多少，W：轴上的动力源最多给得出的，减去别的机器和摩擦吃掉的；几台发电机在一根轴上就几台分，谁也不把全部当成自己的。 */
    private double capacityWatts() {
        if (ratio() < BUILDS_UP || uncoupled() || !skin.sound() || brushesSpent() || !magnetised) return 0;
        PowerSettlement.Line shaft = lastResult().line();
        double theirs = 0;
        int machines = 0;
        for (DynamoBlockEntity machine : onThisShaft()) {
            theirs += machine.shaftWatts;
            machines++;
        }
        double left = Math.max(0, shaft.potentialWatts() - shaft.lossWatts() - Math.max(0, shaft.loadWatts() - theirs));
        double mine = left >= theirs || theirs <= 0 ? shaftWatts + (left - theirs) / machines : shaftWatts * left / theirs;
        return Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, mine) * efficiency(Math.min(ElectricSources.DYNAMO_SHAFT_WATTS, mine));
    }

    // ---- 测点：出线的端子

    @Override
    public double measuredVolts() {
        return ratio() < BUILDS_UP ? 0 : ElectricBlockEntity.volts(electric);
    }

    @Override
    public double measuredAmperes() {
        return ElectricSettlement.amperes(sent, 0, electric.supply().volts());
    }

    @Override
    public double measuredHertz() {
        return 0;
    }

    @Override
    public double measuredWatts() {
        return sent;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (rotor.joules() > 0) tag.putDouble("rotor", rotor.joules());
        if (!magnetised) tag.putBoolean("no_field", true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        rotor.restore(tag.getDouble("rotor"));
        magnetised = !tag.getBoolean("no_field");
    }
}
