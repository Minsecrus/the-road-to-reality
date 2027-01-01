package com.trtr.cold;

import java.util.Locale;

import com.trtr.block.RunningState;
import com.trtr.chem.Heat;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 冷藏柜：九格，界面借原版发射器的。柜里的温度每秒向盘管的温度趋近，停机就向外面的气温回去；
 * 里面的食物照柜温变（{@link com.trtr.life.Larder}），和冷库、冰窖、普通箱子同一条规则。
 */
public class RefrigeratorBlockEntity extends BaseContainerBlockEntity implements com.trtr.measure.Heated {
    public static final int SLOTS = 9;
    /** 柜子的热容 J/K：比一格库房小（为玩而定，几秒就凉透）。 */
    public static final double HEAT_CAPACITY = 4_000;
    /** 柜门关着也漏一点：一只柜子折合 2 m² 的保温壁。 */
    public static final double FACES = 2;

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    /** 柜温；新做的柜子是 NaN，第一步从外面的气温起步。 */
    private double insideK = Double.NaN;
    private double lastJoules;
    private static final int IDLE_TICKS = 40;
    private long stepped = Long.MIN_VALUE;
    private long fedAt = -IDLE_TICKS;
    private double coilK = Heat.AMBIENT_K;

    public RefrigeratorBlockEntity(BlockPos pos, BlockState state) {
        super(ColdModule.REFRIGERATOR_ENTITY.get(), pos, state);
    }

    public double insideK() {
        return Double.isNaN(insideK) ? Atmosphere.ambientK(level, worldPosition) : insideK;
    }

    /** 盘管给冷。 */
    public void addCold(double coldK, double joules) {
        coilK = coldK;
        lastJoules += joules;
        if (level != null) fedAt = level.getGameTime();
        setChanged();
    }

    public void stepSecond() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        double joules = lastJoules;
        lastJoules = 0;
        insideK = insideK();
        // 区块停过一阵：走的时候还通着冷就还是那么冷，早断了就按漏进来的热回暖这么久。
        long now = server.getGameTime();
        if (stepped != Long.MIN_VALUE && now - stepped > IDLE_TICKS && stepped > fedAt + IDLE_TICKS) {
            insideK = Refrigeration.warmedK(insideK, Atmosphere.ambientK(level, worldPosition), FACES, 0, HEAT_CAPACITY, (now - stepped) / 20.0);
        }
        stepped = now;
        double leak = Refrigeration.leakWatts(FACES, 0, insideK, Atmosphere.ambientK(level, worldPosition));
        insideK = Refrigeration.chilledStep(insideK, joules, leak, HEAT_CAPACITY, coilK);
        RunningState.show(this, insideK <= ColdRooms.COLD_STORE_MAX_K);
        setChanged();
    }

    public Component status() {
        return Component.translatable("message.trtr.refrigerator", com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, insideK(), 200),
                String.format(Locale.ROOT, "%.1f", Refrigeration.spoilageFactor(insideK())));
    }

    @Override protected Component getDefaultName() { return getBlockState().getBlock().getName(); }
    @Override protected NonNullList<ItemStack> getItems() { return items; }
    @Override protected void setItems(NonNullList<ItemStack> items) { this.items = items; }
    @Override public int getContainerSize() { return SLOTS; }

    @Override
    protected AbstractContainerMenu createMenu(int id, Inventory inventory) {
        return new DispenserMenu(id, inventory, this);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items, registries);
        insideK = tag.contains("inside") ? tag.getDouble("inside") : Double.NaN;
        stepped = tag.contains("stepped") ? tag.getLong("stepped") : Long.MIN_VALUE;
        fedAt = tag.contains("fed_at") ? tag.getLong("fed_at") : -IDLE_TICKS;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        if (!Double.isNaN(insideK)) tag.putDouble("inside", insideK);
        if (stepped != Long.MIN_VALUE) tag.putLong("stepped", stepped);
        tag.putLong("fed_at", fedAt);
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return insideK();
    }
}
