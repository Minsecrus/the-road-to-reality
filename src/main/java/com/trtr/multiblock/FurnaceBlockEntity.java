package com.trtr.multiblock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.component.MixtureNbt;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 以通用炉窑模型（{@link FurnaceModel}）为内核的方块实体基类（docs/025）：保存模型状态、每秒一步、
 * 燃料物品与模型燃料的对应、LIT 方块状态同步。方块必须带 {@link BlockStateProperties#LIT}。
 * 单方块设备直接继承它；自由砌筑设备继承 {@link MultiblockCoreBlockEntity}。
 */
public abstract class FurnaceBlockEntity extends BlockEntity implements com.trtr.forge.BlastTarget {
    public static final int STEP_TICKS = 20;

    private static final List<Function<ItemStack, FurnaceFuel>> FUEL_RULES = new CopyOnWriteArrayList<>();
    private static final Map<String, Supplier<? extends Item>> FUEL_ITEMS = new ConcurrentHashMap<>();

    static {
        FUEL_ITEMS.put(FurnaceFuel.FIREWOOD.id(), TRTRItems.FIREWOOD);
        FUEL_ITEMS.put(FurnaceFuel.CHARCOAL.id(), () -> Items.CHARCOAL);
    }

    /** 扩展点：登记一种新燃料对应的物品（焦炭、煤）。 */
    public static void registerFuel(FurnaceFuel fuel, Supplier<? extends Item> item) {
        FUEL_ITEMS.put(fuel.id(), item);
        FUEL_RULES.add(stack -> stack.is(item.get()) ? fuel : null);
    }

    public static FurnaceFuel fuelOf(ItemStack stack) {
        for (var rule : FUEL_RULES) {
            FurnaceFuel fuel = rule.apply(stack);
            if (fuel != null) return fuel;
        }
        return com.trtr.block.entity.SmallFurnaceBlockEntity.smallFuelOf(stack);
    }

    protected final FurnaceModel furnace = new FurnaceModel();
    /** 炉温有来历：读过存档，或者已经按当地气温定过初温。 */
    private boolean settled;

    protected FurnaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static <T extends FurnaceBlockEntity> void serverTick(Level level, BlockPos pos, BlockState state, T entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
            com.trtr.integration.ReactionWatch.step(entity, entity::stepSecond);
            com.trtr.block.FireGlow.refresh(level, entity, entity.temperature());
        }
    }

    /** 炉子周围此刻的气温；站在冷库里就是库温。 */
    public double ambientK() {
        return com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        settle();
    }

    /** 新砌的冷炉从当地气温起步。测试和样机放下就设了炉温的，不动它。 */
    private void settle() {
        if (settled || level == null || level.isClientSide()) return;
        settled = true;
        if (furnace.temperature() == Heat.AMBIENT_K) furnace.startAt(ambientK());
    }

    /** 当前参数，不含当地气温（那一项由 {@link #stepSecond} 填）。固定设备返回常量；自由砌筑设备由扫描结果导出。 */
    public abstract FurnaceParams params();

    /** 风门放进来的风量：没装是 1，装了几扇以关得最小的为准。 */
    public double air() {
        if (level == null) return 1;
        double air = Double.NaN;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            air = narrower(air, worldPosition.relative(side));
        }
        BlockPos flue = worldPosition.above();
        for (int cell = 0; cell < Heat.MAX_CHIMNEY + 1 && level.getBlockState(flue).is(com.trtr.block.entity.KilnBlockEntity.CHIMNEY); cell++) {
            air = narrower(air, flue);
            flue = flue.above();
        }
        return Double.isNaN(air) ? 1 : air;
    }

    /** 这一格是风门的话，取它和 air 中较小的。 */
    protected double narrower(double air, BlockPos pos) {
        double here = level.isLoaded(pos) ? com.trtr.furnacegear.DamperBlock.air(level.getBlockState(pos)) : Double.NaN;
        return Double.isNaN(air) ? here : Double.isNaN(here) ? air : Math.min(air, here);
    }

    /** 火着着，风门关得太小：炉子闷着烧，冒黑烟，炉料见不到氧。 */
    public boolean smothered() {
        return isLit() && air() < FurnaceParams.SMOTHER_BELOW;
    }

    /** 炉门或炉盖是否开着（决定进入炉料的空气）。 */
    protected boolean isOpen() {
        return true;
    }

    /** 能否运转；自由砌筑设备在结构无效时返回 false，炉子自行熄灭冷却。 */
    protected boolean canRun() {
        return true;
    }

    /** 模型步进之后处理物品。 */
    protected abstract void process();

    public FurnaceModel furnace() {
        return furnace;
    }

    public double temperature() {
        return furnace.temperature();
    }

    public boolean isLit() {
        return furnace.isLit();
    }

    public int fuelCount() {
        return furnace.fuelCount();
    }

    public boolean addFuel(FurnaceFuel fuel) {
        boolean added = furnace.addFuel(fuel, params());
        if (added) setChanged();
        return added;
    }

    public boolean ignite() {
        if (!canRun() || !furnace.ignite()) {
            return false;
        }
        heatNumber++;
        syncLit();
        setChanged();
        return true;
    }

    private int heatNumber;

    /** 这座炉子点过几次火，也就是现在（或者刚灭的）是第几炉；写料签用。 */
    public int heatNumber() {
        return heatNumber;
    }

    /** 皮风箱对着炉子压一次（forge.BlastTarget）。 */
    @Override
    public boolean blast() {
        return pump();
    }

    /** 参数里不许鼓风的炉子（退火窑、焦炉、电炉……）没有地方接风嘴。 */
    @Override
    public boolean takesBlast() {
        return params().blastAllowed();
    }

    /** 炉况；设备自己有 status() 的（FurnaceStation）覆盖这里。 */
    @Override
    public Component status() {
        return fireColorText();
    }

    /** 风箱压一次。设备不接受鼓风时返回 false。 */
    public boolean pump() {
        if (!params().blastAllowed()) {
            return false;
        }
        furnace.pump();
        setChanged();
        return true;
    }

    /** 一步 = 一秒。测试直接调用它，不必等真实时间。 */
    public void stepSecond() {
        if (!canRun() && furnace.isLit()) {
            furnace.extinguish();
        }
        settle();
        double air = air();
        FurnaceParams here = params().withAmbient(ambientK());
        furnace.step(air == 1 ? here : here.toBuilder().damper(air).build(), isOpen());
        process();
        syncLit();
        setChanged();
    }

    protected void syncLit() {
        if (level != null && getBlockState().hasProperty(BlockStateProperties.LIT)
                && getBlockState().getValue(BlockStateProperties.LIT) != furnace.isLit()) {
            level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, furnace.isLit()), 3);
        }
    }

    public Component fireColorText() {
        return Component.translatable("fire.trtr." + Heat.FireColor.of(furnace.temperature()).key());
    }

    public void dropFuel() {
        furnace.fuelBed().forEach((fuel, count) -> {
            Supplier<? extends Item> item = FUEL_ITEMS.get(fuel.id());
            if (item != null) drop(new ItemStack(item.get(), count));
        });
        for (FurnaceFuel fuel : List.copyOf(furnace.fuelBed().keySet())) {
            furnace.setFuel(fuel, 0);
        }
    }

    protected void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("heat_number", heatNumber);
        CompoundTag model = new CompoundTag();
        model.putDouble("temperature", furnace.temperature());
        model.putInt("burn_left", furnace.burnLeft());
        model.putBoolean("lit", furnace.isLit());
        model.putInt("blast", furnace.blastSeconds());
        model.putDouble("lining_wear", furnace.liningWear());
        if (furnace.burning() != null) {
            model.putString("burning", furnace.burning().id());
        }
        CompoundTag bed = new CompoundTag();
        furnace.fuelBed().forEach((fuel, count) -> bed.putInt(fuel.id(), count));
        model.put("fuel", bed);
        CompoundTag burnt = new CompoundTag();
        furnace.burntCounts().forEach((fuel, count) -> burnt.putInt(fuel.id(), count));
        model.put("burnt", burnt);
        model.put("contents", MixtureNbt.write(furnace.contents()));
        tag.put("furnace", model);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heatNumber = tag.getInt("heat_number");
        CompoundTag model = tag.getCompound("furnace");
        settled = model.contains("temperature") || tag.contains("temperature");
        // An unknown fuel from a newer version is treated as burnt out.
        FurnaceFuel burning = model.contains("burning") ? FurnaceFuel.byId(model.getString("burning")) : null;
        furnace.restore(model.contains("temperature") ? model.getDouble("temperature") : Heat.AMBIENT_K, burning,
                burning == null ? 0 : model.getInt("burn_left"), model.getBoolean("lit"), model.getInt("blast"),
                model.getDouble("lining_wear"));
        for (FurnaceFuel fuel : List.copyOf(furnace.fuelBed().keySet())) {
            furnace.setFuel(fuel, 0);
        }
        CompoundTag bed = model.getCompound("fuel");
        for (String id : bed.getAllKeys()) {
            FurnaceFuel fuel = FurnaceFuel.byId(id);
            if (fuel != null) furnace.setFuel(fuel, bed.getInt(id));
        }
        CompoundTag burnt = model.getCompound("burnt");
        for (String id : burnt.getAllKeys()) {
            FurnaceFuel fuel = FurnaceFuel.byId(id);
            if (fuel != null) furnace.setBurnt(fuel, burnt.getInt(id));
        }
        furnace.setContents(MixtureNbt.read(model.getCompound("contents")));
    }
}
