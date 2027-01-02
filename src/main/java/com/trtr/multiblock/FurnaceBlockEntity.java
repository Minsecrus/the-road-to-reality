package com.trtr.multiblock;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import java.util.function.Supplier;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.component.FurnaceNbt;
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
public abstract class FurnaceBlockEntity extends BlockEntity implements com.trtr.forge.BlastTarget, com.trtr.measure.Heated {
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

    /** 这种燃料是哪件物品；没有对应物品的返回空气。 */
    public static Item itemOf(FurnaceFuel fuel) {
        Supplier<? extends Item> item = FUEL_ITEMS.get(fuel.id());
        return item == null ? Items.AIR : item.get();
    }

    /** 炉排上按成分记着的一堆燃料，还分得出几件完整的；烧剩的零头不算。 */
    public static List<ItemStack> piecesIn(com.trtr.chem.Mixture grate) {
        List<ItemStack> out = new java.util.ArrayList<>();
        // Coal holds all that charcoal holds and more: take out the fuels of many substances first. Coke and charcoal are one
        // carbon in the grate, and what cannot be told apart is given back as charcoal.
        List<String> ids = FUEL_ITEMS.keySet().stream().filter(id -> FurnaceFuel.byId(id) != null && !FurnaceFuel.byId(id).made().isEmpty())
                .sorted(java.util.Comparator.comparingInt((String id) -> -FurnaceFuel.byId(id).made().asMap().size()).thenComparing(java.util.Comparator.naturalOrder())).toList();
        for (String id : ids) {
            FurnaceFuel fuel = FurnaceFuel.byId(id);
            double pieces = Double.MAX_VALUE;
            for (var part : fuel.made().asMap().entrySet()) pieces = Math.min(pieces, grate.amountOf(part.getKey()) / part.getValue());
            int whole = (int) Math.floor(pieces + 1e-6);
            if (whole <= 0) continue;
            grate = grate.minus(fuel.made().scaled(whole));
            ItemStack one = new ItemStack(FUEL_ITEMS.get(id).get());
            for (; whole > 0; whole -= one.getMaxStackSize()) out.add(one.copyWithCount(Math.min(whole, one.getMaxStackSize())));
        }
        return out;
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
    /** 读档以后认过炉里装着的东西了：那些本来就是热的，往后多出来的才是刚放进来的冷料。 */
    private boolean weighed;
    private final com.trtr.heat.Flue flue = new com.trtr.heat.Flue();
    /** 存盘那一刻的世界时间；−1 是一直有人在场。 */
    private long asleepSince = -1;
    private boolean alone;

    protected FurnaceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public static <T extends FurnaceBlockEntity> void serverTick(Level level, BlockPos pos, BlockState state, T entity) {
        entity.catchUp();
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

    /** 当前参数，不含当地气温和风门（那两项由 {@link #stepParams} 填）。固定设备返回常量；自由砌筑设备由扫描结果导出。 */
    public abstract FurnaceParams params();

    /** 风门放进来的风量：没装是 1，装了几扇以关得最小的为准。 */
    public double air() {
        if (level == null) return 1;
        double air = Double.NaN;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            air = narrower(air, worldPosition.relative(side));
        }
        BlockPos flue = worldPosition.above();
        while (level.getBlockState(flue).is(com.trtr.block.entity.KilnBlockEntity.CHIMNEY)) {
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

    /** 烟气从哪一格出去：上面接着烟囱、烟道、气管就进去，没有就散在旁边。 */
    protected BlockPos flueAt() {
        return worldPosition;
    }

    /** 炉里除了炉膛内容物还装着什么（坯、工件、另记的料）：它们跟着炉子一起热，要吃热。 */
    protected com.trtr.chem.Mixture ware(int tier) {
        return tier == 0 ? ware() : com.trtr.chem.Mixture.empty(Heat.AMBIENT_K);
    }

    /** 同上，火膛那一层；窑膛只有一层的炉子只管这一个。 */
    protected com.trtr.chem.Mixture ware() {
        return com.trtr.chem.Mixture.empty(Heat.AMBIENT_K);
    }

    /** 模型步进之后处理物品。 */
    protected abstract void process();

    public FurnaceModel furnace() {
        return furnace;
    }

    public double temperature() {
        return furnace.temperature();
    }

    /** 测点：炉膛的温度。 */
    @Override
    public double measuredK() {
        return temperature();
    }

    public boolean isLit() {
        return furnace.isLit();
    }

    /** 架在炉顶上的东西从这里取热：炉子有多热就是多热，取走多少炉子就少多少。凉炉子返回 null。 */
    @org.jetbrains.annotations.Nullable
    public com.trtr.process.Flame flame() {
        double around = ambientK();
        if (furnace.exhaustK() < around + 50) return null;
        return new com.trtr.process.Flame() {
            @Override
            public double kelvin() {
                return furnace.exhaustK();
            }

            @Override
            public double give(double joules) {
                return furnace.draw(furnace.tiers() - 1, joules, around);
            }
        };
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

    /** 风箱、鼓风机送风（forge.BlastTarget）。设备不接受鼓风时返回 false。 */
    @Override
    public boolean blow(double mol, double kelvin) {
        if (!params().blastAllowed()) {
            return false;
        }
        furnace.blow(mol, kelvin);
        setChanged();
        return true;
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
        return blast();
    }

    /** 这一秒真正用的参数，当地气温和风门都算进去了。试算（{@link com.trtr.process.FurnaceTrial}）也问它，所以和真烧的是同一份。 */
    public FurnaceParams stepParams() {
        settle();
        double air = air(), around = ambientK();
        FurnaceParams here = params().withAmbient(around);
        if (recuperator()) here = here.toBuilder().airAt(around + com.trtr.heat.HeatModule.RECUPERATED * Math.max(0, furnace.exhaustK() - around)).build();
        double bare = level == null ? 1 : bare();
        if (bare < 1) here = here.toBuilder().loss(here.lossWattsPerK() * bare).build();
        return air == 1 ? here : here.toBuilder().damper(air).build();
    }

    /** 炉壁散的热还剩几成：一格大的炉子外面贴着保温砖的那几面几乎不散（{@link com.trtr.heat.Lagging}）。砌的炉子墙厚，另按壁算。 */
    protected double bare() {
        return 1;
    }

    /** 放进来的东西本来就是热的（刚出窑、在别的炉子里烘过）：那份热一起进来，不用再烧一遍。 */
    protected void broughtIn(ItemStack stack) {
        if (level != null && !level.isClientSide()) furnace.heat(brought(stack, level.getGameTime(), ambientK()));
    }

    /** 这一叠带着多少热进来，J；凉的是 0。界面里拿着还没放的时候也问它。 */
    public static double brought(ItemStack stack, long gameTime, double aroundK) {
        if (!stack.has(com.trtr.forge.ForgeComponents.TEMPERATURE.get())) return 0;
        return com.trtr.component.HeatLoad.of(stack).heatCapacity() * Math.max(0, com.trtr.forge.Workpieces.temperature(stack, gameTime) - aroundK);
    }

    /** 炉里的东西自己变了样（坯烧成陶，石头烧成灰）：还是那么热，只是重量不同了，不当成新放进来的冷料。 */
    protected void transformed() {
        for (int tier = 0; tier < furnace.tiers(); tier++) furnace.recallWare(tier, ware(tier), furnace.temperature(tier));
    }

    private void weigh(double coldK) {
        for (int tier = 0; tier < furnace.tiers(); tier++) furnace.setWare(tier, ware(tier), coldK);
    }

    /** 炉顶、窑口上压着换热器：进炉的风先从里头过，吃回烟气的一半热。 */
    public boolean recuperator() {
        return level != null && level.getBlockState(flueAt().above()).is(com.trtr.heat.HeatModule.RECUPERATOR.get());
    }

    /**
     * 烟气带走的热，挨着炉子和烟囱的东西还用得上：烘干湿柴，温一缸水。换热器已经吃掉的那一份不再有。
     * 在它们那里凉到开水的温度为止，再凉酸和焦油就结在烟道里了。
     */
    private void spare(net.minecraft.server.level.ServerLevel server, FurnaceParams here) {
        com.trtr.chem.Mixture smoke = furnace.flueGas();
        double capacity = com.trtr.process.Combustion.gasJoulesPerK(smoke);
        if (capacity <= 0) return;
        double kelvin = smoke.temperatureK() - here.draughtMol() * com.trtr.process.Combustion.AIR_J_PER_K * (here.airK() - here.ambientK()) / capacity;
        double left = capacity * (kelvin - com.trtr.process.Solutions.BOILING_K);
        if (left > 0) left -= com.trtr.heat.WasteHeat.offer(server, worldPosition, left, kelvin);
        for (BlockPos at = flueAt().above(); left > 0 && server.getBlockState(at).is(com.trtr.block.entity.KilnBlockEntity.CHIMNEY); at = at.above()) {
            left -= com.trtr.heat.WasteHeat.offer(server, at, left, kelvin);
        }
    }

    /** 炉膛里剩下的东西低到这个温度就都凝住了、也不再起变化。 */
    private static final double QUIET_K = 500;

    /**
     * 走远了再回来：把没人看着的那段时间补上。火把剩下的燃料烧完，料照样烧成，然后按经过的时间凉下去，
     * 和一直守在旁边一样，也和放在炉子旁边的锻件一样。烟早散了，不补。电网、鼓风机也都停着：
     * 电炉断着电凉下去，高炉靠炉缸里存的热撑着。
     */
    public void catchUp() {
        if (asleepSince < 0 || level == null) return;
        long seconds = (level.getGameTime() - asleepSince) / STEP_TICKS;
        asleepSince = -1;
        if (seconds <= 1) return;
        alone = true;
        try {
            for (; seconds > 0 && (isLit() || temperature() > QUIET_K); seconds--) stepSecond();
            if (seconds > 0) furnace.cool(stepParams(), seconds);
        } finally {
            alone = false;
        }
        setChanged();
    }

    /** 取走、放进的当场过秤：刚掏出一炉热的又塞进一炉冷的，同一秒里也算得清。 */
    @Override
    public void setChanged() {
        super.setChanged();
        if (weighed && level != null && !level.isClientSide()) weigh(ambientK());
    }

    /** 一步 = 一秒。测试直接调用它，不必等真实时间。 */
    public void stepSecond() {
        if (!canRun() && furnace.isLit()) {
            furnace.extinguish();
        }
        FurnaceParams here = stepParams();
        if (weighed) {
            weigh(here.ambientK());
        } else {
            furnace.divide(here);
            for (int tier = 0; tier < furnace.tiers(); tier++) furnace.recallWare(tier, ware(tier), furnace.temperature(tier));
            weighed = true;
        }
        furnace.step(here, isOpen());
        if (!alone && level instanceof net.minecraft.server.level.ServerLevel server) {
            spare(server, here);
            flue.second(server, flueAt(), furnace.flueGas());
        }
        process();
        syncLit();
        setChanged();
    }

    protected void syncLit() {
        if (level != null && getBlockState().hasProperty(BlockStateProperties.LIT)
                && getBlockState().getValue(BlockStateProperties.LIT) != isLit()) {
            level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, isLit()), 3);
        }
    }

    public Component fireColorText() {
        return com.trtr.knowledge.Senses.heat(this, temperature());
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
        CompoundTag model = FurnaceNbt.write(furnace);
        if (!weighed) model.remove("ware"); // not looked at yet since an old save was read
        tag.put("furnace", model);
        if (level != null) tag.putLong("asleep", level.getGameTime());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        heatNumber = tag.getInt("heat_number");
        CompoundTag model = tag.getCompound("furnace");
        settled = model.contains("temperature") || tag.contains("temperature");
        FurnaceNbt.read(model, furnace);
        asleepSince = tag.contains("asleep") ? tag.getLong("asleep") : -1;
        weighed = model.contains("ware"); // an old save did not say what was in it: what is there then is as hot as the furnace
    }
}
