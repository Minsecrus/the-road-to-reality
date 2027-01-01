package com.trtr.lime;

import com.trtr.chem.Mixture;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.KilnRules;
import com.trtr.process.LimeRules;
import com.trtr.process.WareFiring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 窑膛：自由砌筑窑的核心（docs/013 石灰、耐火材料、釉）。砖砌的竖井或封闭窑室都可以，
 * 内膛越高抽风越强；石灰窑、烧耐火砖和炻器的大窑是同一个东西。
 * 每格内膛 3 个格位、每格位 16 件；石灰岩保温 60 秒成生石灰，其余物品走陶窑的规则（30 秒）。
 * <p>
 * 竖窑的连续作业（"一层石灰岩一层木炭装料，底部出灰"）：从窑口扔进去（或漏斗送进来）的石灰岩和木炭一份一份
 * 码成料柱。木炭落进火膛续火；石头在窑里从上往下走，先被烟气烘热，到了火边才分解，烧透了落到窑底，空手或漏斗取走，
 * 窑不必停火。烧透一块石头要的热是化学定的，炭少了、风小了，它就慢，不会夹生着掉下来。料柱盖住窑口，
 * 火光照不出去，所以比一窑一窑烧省得多。
 */
public class KilnHearthBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation, com.trtr.fluid.ItemPort.Device {
    public static final int MAX_SLOTS = 27;
    public static final int SLOTS_PER_CELL = 3;
    public static final int SLOT_LIMIT = 16;
    /** 方铅矿只在 900～1100 K 之间脱得掉硫，所以也要问一个不太热的窑温（{@link KilnRecipes#finished}）。 */
    private static final double[] PROBES_K = {1000, 1300, 1500, 1850};

    private final WareSlots ware = new WareSlots(MAX_SLOTS, SLOT_LIMIT);
    private int ash;
    /** 料柱，自下而上；每个元素是一件石头或一块木炭。 */
    private final java.util.List<ItemStack> column = new java.util.ArrayList<>();
    /** 落到窑底、等着取走的东西。 */
    private final java.util.List<ItemStack> drawn = new java.util.ArrayList<>();
    /** 料柱里每一件够热以后已经保温了几秒，和 column 一一对着。 */
    private double[] columnSoak = {};

    public static final int DRAWN_LIMIT = 64;

    public int columnSize() {
        return column.size();
    }

    public int columnCapacity() {
        MasonryScan current = scan();
        return current != null && current.valid() ? current.height() * LimeRules.COLUMN_ENTRIES_PER_CELL : 0;
    }

    public int drawnCount() {
        return drawn.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static boolean columnCharge(ItemStack stack) {
        return LimeModule.stoneOf(stack) != null || columnFuel(stack) != null;
    }

    /** 能和石头一层层码在一起的燃料：木炭、煤、焦炭。木柴太长，只进火膛。不是燃料返回 null。 */
    private static FurnaceFuel columnFuel(ItemStack stack) {
        FurnaceFuel fuel = fuelOf(stack);
        return fuel != null && fuel.wood() ? null : fuel;
    }

    /** 往料柱顶上码一件。不是石灰岩、炭，或者料柱满了，返回 false。 */
    public boolean chargeColumn(ItemStack one) {
        if (!columnCharge(one) || column.size() >= columnCapacity()) {
            return false;
        }
        column.add(one.copyWithCount(1));
        setChanged();
        return true;
    }

    private void addDrawn(ItemStack stack) {
        for (ItemStack present : drawn) {
            if (ItemStack.isSameItemSameComponents(present, stack) && present.getCount() < present.getMaxStackSize()) {
                present.grow(1);
                return;
            }
        }
        drawn.add(stack);
    }

    /** 料柱里的料，从下往上。 */
    public java.util.List<ItemStack> column() {
        return java.util.List.copyOf(column);
    }

    /** 窑膛从下往上数，格位平分给各层。 */
    private int tierOf(int slot) {
        return slots() <= 0 ? 0 : Math.min(furnace.tiers() - 1, slot * furnace.tiers() / slots());
    }

    private int columnTier(int index) {
        return Math.min(furnace.tiers() - 1, index / LimeRules.COLUMN_ENTRIES_PER_CELL);
    }

    private void takeFromColumn(int index) {
        column.remove(index);
        System.arraycopy(columnSoak, index + 1, columnSoak, index, columnSoak.length - index - 1);
        columnSoak[columnSoak.length - 1] = 0;
    }

    /** 料柱的一秒：石头照窑膛里的规矩吃热分解；火膛有空，最底下的炭落下去；烧透了的落到窑底。 */
    private void descend() {
        if (columnSoak.length < columnCapacity() + 1) columnSoak = java.util.Arrays.copyOf(columnSoak, columnCapacity() + 1);
        WareFiring.soak(column, columnSoak, furnace, this::columnTier, false, com.trtr.crafting.KilnWares.RULES,
                (before, after) -> KilnRecipes.notifyFired(level, worldPosition, before, after));
        // The fire reaches for the nearest charcoal as soon as it wants some; what lies right above it falls in by itself.
        for (int index = 0; index < column.size() && (columnTier(index) == 0 || furnace.fuelCount() == 0); index++) {
            FurnaceFuel fuel = columnFuel(column.get(index));
            if (fuel == null) continue;
            if (!furnace.addFuel(fuel, params())) break;
            takeFromColumn(index--);
        }
        while (!column.isEmpty() && drawnCount() < DRAWN_LIMIT && !columnCharge(column.getFirst())) {
            addDrawn(column.getFirst());
            takeFromColumn(0);
        }
    }

    /** 料柱盖住窑口几成，火光就少照出去几成。 */
    @Override
    public FurnaceParams stepParams() {
        FurnaceParams here = super.stepParams();
        double cover = column.isEmpty() ? 0 : Math.min(1, (double) column.size() / columnCapacity());
        return cover <= 0 ? here : here.toBuilder().loss(here.lossWattsPerK() * (1 - FurnaceParams.OPEN_LOSS_SHARE * cover)).build();
    }

    /** 扔进窑口的、窑口上架着的漏斗里的石灰岩和木炭收进料柱；漏斗每次一件，按层次来。 */
    private void collectThrown() {
        MasonryScan current = scan();
        if (level == null || current == null || !current.valid()) {
            return;
        }
        int x0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE,
                z1 = Integer.MIN_VALUE;
        for (MasonryScan.Pos cell : current.interior()) {
            x0 = Math.min(x0, cell.x()); y0 = Math.min(y0, cell.y()); z0 = Math.min(z0, cell.z());
            x1 = Math.max(x1, cell.x()); y1 = Math.max(y1, cell.y()); z1 = Math.max(z1, cell.z());
        }
        for (MasonryScan.Pos cell : current.interior()) {
            if (cell.y() != y1 || !(level.getBlockEntity(new BlockPos(cell.x(), y1 + 1, cell.z())) instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper)
                    || !hopper.getBlockState().getValue(net.minecraft.world.level.block.HopperBlock.ENABLED)) {
                continue;
            }
            for (int slot = 0; slot < hopper.getContainerSize(); slot++) {
                ItemStack held = hopper.getItem(slot);
                if (!held.isEmpty() && insertItem(held.copyWithCount(1), false)) {
                    hopper.removeItem(slot, 1);
                    break;
                }
            }
        }
        if (column.size() >= columnCapacity()) return;
        // 内膛本身，加上窑口上方一格：扔在窑外的东西不收。
        net.minecraft.world.phys.AABB shaft = new net.minecraft.world.phys.AABB(x0, y0, z0, x1 + 1, y1 + 2, z1 + 1);
        for (var entity : level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, shaft,
                net.minecraft.world.entity.item.ItemEntity::isAlive)) {
            ItemStack stack = entity.getItem();
            while (!stack.isEmpty() && chargeColumn(stack)) {
                stack.shrink(1);
            }
            if (stack.isEmpty()) {
                entity.discard();
            } else {
                entity.setItem(stack);
            }
        }
    }

    // —— 漏斗（fluid.ItemPort.Device）：顶上进料，底下出灰 ——

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!columnCharge(one)) return false;
        int stones = 0;
        for (ItemStack each : column) if (columnFuel(each) == null) stones++;
        int room = columnCapacity(), wanted = stones * LimeRules.CHARCOAL_PER_STONE;
        FurnaceFuel fuel = columnFuel(one);
        // Stone never takes the places that the charcoal to burn it needs, however long the kiln takes to get hot: a
        // hopper used to fill the column with stone while the charcoal in it went to warm the kiln, and then the fire died.
        if (fuel == null) {
            return stones < Math.max(1, room / (1 + LimeRules.CHARCOAL_PER_STONE)) && column.size() < room && (simulate || chargeColumn(one));
        }
        if (column.size() - stones + furnace.fuelCount() >= Math.max(1, wanted)) return false;
        if (column.size() < room) return simulate || chargeColumn(one);
        // A column that somebody has thrown full of stone: the charcoal goes down between the stones to the hearth.
        return simulate || addFuel(fuel);
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (drawn.isEmpty() || max <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack first = drawn.getFirst();
        ItemStack taken = first.copyWithCount(Math.min(max, first.getCount()));
        if (!simulate) {
            first.shrink(taken.getCount());
            if (first.isEmpty()) drawn.removeFirst();
            setChanged();
        }
        return taken;
    }

    // —— 盐釉（docs/013 釉）：窑烧到炻器温度时往里投盐 ——

    /** 投一份盐：窑里没上釉的缸坯、陶缸挂上盐釉，放出氯化氢，窑周围的草木枯死。窑不够热返回 false。 */
    public boolean throwSalt() {
        if (furnace.temperature() < LimeRules.Glaze.SALT.maturingK()) {
            return false;
        }
        ware.replace(stack -> {
            if ((stack.is(LimeModule.RAW_CROCK.get()) || stack.is(LimeModule.CROCK.get())) && LimeModule.glazeOf(stack) == null) {
                ItemStack glazed = stack.copy();
                glazed.set(LimeModule.GLAZE.get(), LimeRules.Glaze.SALT.key());
                return glazed;
            }
            return null;
        });
        LimeModule.saltFumes(level, worldPosition, 1);
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            com.trtr.integration.ReactionWatch.near(server, worldPosition, com.trtr.chem.LimeChemistry.SALT_GLAZING);
        }
        setChanged();
        return true;
    }

    public KilnHearthBlockEntity(BlockPos pos, BlockState state) {
        super(LimeModule.KILN_HEARTH_ENTITY.get(), pos, state);
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.shaft();
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.tiers(scan.height()).blast(true).air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL).build();
    }

    public int slots() {
        MasonryScan current = scan();
        return current != null && current.valid() ? Math.min(MAX_SLOTS, current.volume() * SLOTS_PER_CELL) : 0;
    }

    @Override
    protected void onRescan(MasonryScan scan) {
        ware.removeBeyond(scan.valid() ? Math.min(MAX_SLOTS, scan.volume() * SLOTS_PER_CELL) : 0).forEach(this::drop);
    }

    /** 该窑温下保温后会变成什么；没有变化返回 null。 */
    public static ItemStack result(ItemStack stack, double temperatureK) {
        Mixture stone = LimeModule.stoneOf(stack);
        if (stone != null) {
            return switch (LimeRules.product(stone, temperatureK)) {
                case QUICKLIME -> new ItemStack(LimeModule.QUICKLIME.get(), stack.getCount());
                case HYDRAULIC_LIME -> new ItemStack(LimeModule.HYDRAULIC_LIME.get(), stack.getCount());
                default -> null;
            };
        }
        return KilnRecipes.result(stack, temperatureK);
    }

    public static int soakSeconds(ItemStack stack) {
        return LimeModule.stoneOf(stack) != null ? LimeRules.CALCINE_SECONDS : KilnRules.SOAK_SECONDS;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return LimeModule.stoneOf(stack) != null || KilnRecipes.accepts(stack) || stack.is(com.trtr.life.LifeModule.SALT.get());
    }

    @Override
    protected com.trtr.chem.Mixture ware(int tier) {
        com.trtr.chem.Mixture all = ware.heatLoad(tier, this::tierOf);
        for (int index = 0; index < column.size(); index++) {
            if (columnTier(index) == tier) all = all.plusAll(com.trtr.component.HeatLoad.of(column.get(index)));
        }
        return all;
    }

    @Override
    protected void process() {
        ware.step(furnace, this::tierOf, smothered(), com.trtr.crafting.KilnWares.RULES, (before, after) -> {
            if (level == null) return;
            KilnRecipes.notifyFired(level, worldPosition, before, after);
            if (before.is(LimeModule.RAW_CROCK.get()) && LimeModule.glazeOf(before) == LimeRules.Glaze.SALT) {
                LimeModule.saltFumes(level, worldPosition, before.getCount());
            }
        });
        if (!column.isEmpty()) descend();
        transformed();
        collectThrown();
        for (FurnaceFuel wood : new FurnaceFuel[] {FurnaceFuel.FIREWOOD, FurnaceFuel.GREEN_FIREWOOD}) {
            while (furnace.burntCount(wood) >= LimeRules.FIREWOOD_PER_ASH) {
                furnace.takeBurnt(wood, LimeRules.FIREWOOD_PER_ASH);
                ash++;
            }
        }
        furnace.takeBurnt(FurnaceFuel.CHARCOAL, Integer.MAX_VALUE);
    }

    /** 服务端共用：问过的温度都记着。 */
    private static final WareFiring<ItemStack> FIRING = new WareFiring<>(com.trtr.crafting.KilnWares.RULES);

    /** 窑里一件件装着的东西，照此刻这样烧下去会怎样，缺燃料时按 fuel 补（docs/054 第 17 条）。料柱不算在内，它自己带着炭。 */
    public com.trtr.process.FurnaceTrial.Plan trial(FurnaceFuel fuel) {
        FurnaceParams here = stepParams();
        com.trtr.process.FurnaceModel now = furnace.copy();
        now.divide(here);
        for (int tier = 0; tier < now.tiers(); tier++) now.setWare(tier, ware(tier), here.ambientK());
        return com.trtr.process.FurnaceTrial.plan(now, com.trtr.process.FurnaceTrial.Setup.of(here), ware.trial(FIRING, this::tierOf, here), fuel, null, null);
    }

    public int insert(ItemStack stack) {
        int moved = accepts(stack) ? ware.insert(stack, slots()) : 0;
        if (moved > 0) setChanged();
        return moved;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(com.trtr.life.LifeModule.SALT.get())) {
            if (!throwSalt()) {
                return false;
            }
            stack.consume(1, player);
            return true;
        }
        return insert(stack) > 0;
    }

    /** 再热也不会变的物品算成品。 */
    public static boolean finished(ItemStack stack) {
        for (double probe : PROBES_K) {
            if (result(stack, probe) != null) return false;
        }
        return true;
    }

    /** 取出一格：先成品，再草木灰，最后是没烧好的。 */
    public ItemStack takeOut() {
        ItemStack taken;
        if (!drawn.isEmpty()) {
            taken = drawn.removeFirst();
        } else if (!ware.any(KilnHearthBlockEntity::finished) && ash > 0) {
            taken = new ItemStack(LimeModule.WOOD_ASH.get(), ash);
            ash = 0;
        } else {
            taken = ware.takeOut(KilnHearthBlockEntity::finished);
        }
        setChanged();
        return taken;
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack taken = takeOut();
        if (!taken.isEmpty()) {
            KnappingMenu.give(player, taken);
        }
    }

    public boolean isEmpty() {
        return ware.isEmpty() && column.isEmpty() && drawn.isEmpty();
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.hearth_status", fireColorText(), fuelCount(),
                ware.count() + column.size() + drawnCount(), structureStatus());
    }

    @Override
    protected void spill() {
        ware.removeAll().forEach(this::drop);
        column.forEach(this::drop);
        drawn.forEach(this::drop);
        column.clear();
        drawn.clear();
    }

    @Override
    public void dropContents() {
        spill();
        drop(new ItemStack(LimeModule.WOOD_ASH.get(), ash));
        ash = 0;
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ware.save(tag, registries);
        tag.putInt("ash", ash);
        tag.put("column", saveList(column, registries));
        tag.put("drawn", saveList(drawn, registries));
        tag.putIntArray("column_soak_ms", WareFiring.milliseconds(columnSoak));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ware.load(tag, registries);
        ash = tag.getInt("ash");
        loadList(column, tag.getList("column", net.minecraft.nbt.Tag.TAG_COMPOUND), registries);
        loadList(drawn, tag.getList("drawn", net.minecraft.nbt.Tag.TAG_COMPOUND), registries);
        int[] soaked = tag.getIntArray("column_soak_ms");
        columnSoak = new double[soaked.length];
        WareFiring.recall(columnSoak, soaked, new int[0]);
    }

    private static net.minecraft.nbt.ListTag saveList(java.util.List<ItemStack> stacks, HolderLookup.Provider registries) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) list.add(stack.save(registries));
        }
        return list;
    }

    private static void loadList(java.util.List<ItemStack> stacks, net.minecraft.nbt.ListTag list, HolderLookup.Provider registries) {
        stacks.clear();
        for (net.minecraft.nbt.Tag element : list) {
            ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) element);
            if (!stack.isEmpty()) stacks.add(stack);
        }
    }
}
