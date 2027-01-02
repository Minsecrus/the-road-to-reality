package com.trtr.block.entity;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KilnWares;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.KilnRules;
import com.trtr.process.WareFiring;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 陶窑（docs/012）：四个格位，每格最多 16 件；窑温够了并保温 30 秒后转变。 */
public class KilnBlockEntity extends SmallFurnaceBlockEntity implements com.trtr.upkeep.Serviced {
    public static final int SLOTS = 4;
    public static final int SLOT_LIMIT = 16;
    /** 高过这个窑温用手掏砖，细泥砖急冷开裂（docs/017）。 */
    public static final double FINE_CLAY_SHOCK_K = KilnRules.FINE_CLAY_SHOCK_K;
    public static final TagKey<Block> CHIMNEY = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "chimney"));

    private final NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final double[] soak = new double[SLOTS];

    /** 下层的两格挨着火膛，先热也最热；上层靠走上来的烟气，凉几十度，慢一步。 */
    public static int tierOf(int slot) {
        return slot < SLOTS / 2 ? 1 : 0;
    }

    /** 随手塞进去的先放下层。 */
    private static final int[] FILLING = {2, 3, 0, 1};

    public KilnBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.KILN.get(), pos, state);
    }

    /** 砌到这么高就看得出烟囱的好处了（进度树）；再高还有用，只是一节不如一节。 */
    public static final int TALL_CHIMNEY = 3;
    /** 试算说"这座窑改到最好也不行"之前，先试到这么高。再往上每节只多几度，不劝人砌；真砌了照样抽风。 */
    public static final int WORTH_BUILDING = 12;

    /** 窑正上方连续的烟囱方块数。 */
    public int chimneyHeight() {
        if (level == null) return 0;
        int height = 0;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable().move(0, 1, 0);
        while (level.getBlockState(cursor).is(CHIMNEY)) {
            height++;
            cursor.move(0, 1, 0);
        }
        return height;
    }

    @Override
    public FurnaceParams params() {
        return FurnaceParams.potteryKiln(chimneyHeight());
    }

    /** 陶窑靠烟囱抽风，没有进风口：风箱对着它等于没有炉子。 */
    @Override
    public boolean takesBlast() {
        return false;
    }

    @Override
    protected com.trtr.chem.Mixture ware(int tier) {
        return load(items, tier);
    }

    /** 这四格里第 tier 层的两格有多重的料。 */
    private static com.trtr.chem.Mixture load(java.util.List<ItemStack> items, int tier) {
        com.trtr.chem.Mixture all = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        for (int slot = 0; slot < SLOTS; slot++) if (tierOf(slot) == tier) all = all.plusAll(com.trtr.component.HeatLoad.of(items.get(slot)));
        return all;
    }

    @Override
    protected void process() {
        for (ItemStack ware : items) dry(ware);
        stepCrucibles();
        WareFiring.soak(items, soak, furnace, KilnBlockEntity::tierOf, smothered(), KilnWares.RULES,
                (before, after) -> KilnRecipes.notifyFired(level, worldPosition, before, after));
        transformed();
        sag();
    }

    /** 装了料的坩埚在窑里受热、还原、熔化，与坩埚炉共用同一套 {@link com.trtr.process.Crucible} 规则（docs/056 第三步）。 */
    private void stepCrucibles() {
        boolean anyChanged = false;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack ware = items.get(slot);
            if (!ware.is(com.trtr.TRTRItems.CRUCIBLE.get()) || com.trtr.item.CrucibleItem.isEmpty(ware)) continue;
            double tierK = furnace.temperature(tierOf(slot));
            var step = com.trtr.item.CrucibleItem.stepInKiln(ware, tierK, level, worldPosition);
            items.set(slot, step.stack());
            anyChanged = true;
            if (step.crackedNow() && level != null) {
                level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.DECORATED_POT_SHATTER,
                        net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.8F);
            }
            if (!step.noxiousFumes().isEmpty() && level instanceof net.minecraft.server.level.ServerLevel server) {
                com.trtr.fluid.Atmosphere.release(server, worldPosition, step.noxiousFumes().atTemperature(com.trtr.chem.Heat.AMBIENT_K));
            }
        }
        if (anyChanged) setChanged();
    }

    /** 一团夹砂陶泥糊得回窑身的几分之一。 */
    private static final double PATCH_MOL = com.trtr.process.FurnaceParams.LINING_CAPACITY / 4;
    private int cracksShown;

    /** 窑身软到什么地步：裂纹一道道爬出来，咯咯响；软透了就塌，坯和陶片散一地。 */
    private void sag() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        int stage = furnace.liningWear() <= 0 ? 0 : 1 + (int) (8 * (1 - furnace.liningLeft(params())));
        if (stage != cracksShown || stage > 0 && level.getGameTime() % 200 < STEP_TICKS) {
            server.destroyBlockProgress(-1 - worldPosition.hashCode(), worldPosition, stage == 0 ? -1 : Math.min(9, stage));
            if (stage > cracksShown && cracksShown > 0) com.trtr.knowledge.Cues.sound(server, worldPosition, com.trtr.process.SensoryCues.Sound.CREAK);
            cracksShown = stage;
        }
        if (!furnace.liningFailed(params())) return;
        server.destroyBlockProgress(-1 - worldPosition.hashCode(), worldPosition, -1);
        net.minecraft.world.level.block.Block.popResource(level, worldPosition, com.trtr.handwork.Sherds.pottery(4));
        level.destroyBlock(worldPosition, false);
    }

    /** 窑身软出了裂纹：凉下来糊泥。 */
    @Override
    public com.trtr.upkeep.Fault due() {
        if (level == null || furnace.liningWear() <= 0) return null;
        var clay = com.trtr.upkeep.Upkeep.just(com.trtr.TRTRItems.TEMPERED_CLAY.get(), (int) Math.ceil(furnace.liningWear() / PATCH_MOL));
        return com.trtr.upkeep.Fault.of(this, "kiln", "daub", furnace.liningLeft(params()) < 0.5 ? com.trtr.upkeep.Fault.Urgency.BAD : com.trtr.upkeep.Fault.Urgency.SOON,
                temperature() > com.trtr.process.ProtectionRules.BARE_HAND_MAX_K ? com.trtr.upkeep.Fault.First.STOP : com.trtr.upkeep.Fault.First.NOTHING, 250, java.util.List.of(clay),
                who -> com.trtr.upkeep.Mender.until(() -> furnace.liningWear() <= 0, () -> who.click(worldPosition, clay.part())));
    }

    /** 窑身裂了，凉下来拿夹砂陶泥糊上；用掉一团返回 true。 */
    public boolean patch() {
        if (furnace.liningWear() <= 0 || temperature() > com.trtr.process.ProtectionRules.BARE_HAND_MAX_K) return false;
        furnace.patch(PATCH_MOL);
        setChanged();
        return true;
    }

    /** 烧成了，可以取走。闷着烧的窑里，等着还原的矿还不算；装料坩埚化开或裂了才算。 */
    public boolean finished(ItemStack stack) {
        if (stack.is(com.trtr.TRTRItems.CRUCIBLE.get()) && !com.trtr.item.CrucibleItem.isEmpty(stack)) {
            return com.trtr.item.CrucibleItem.isCracked(stack)
                    || com.trtr.item.CrucibleItem.isMolten(stack, level == null ? 0 : level.getGameTime(), ambientK());
        }
        return KilnWares.done(stack, smothered());
    }

    /** 找一只窑里的坩埚（优先已熔化或裂了的），供火钳夹出；没有返回 -1。 */
    public int nextCrucible() {
        int fallback = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = items.get(slot);
            if (!stack.is(com.trtr.TRTRItems.CRUCIBLE.get())) continue;
            if (finished(stack)) return slot;
            if (fallback < 0) fallback = slot;
        }
        return fallback;
    }

    /** 装入尽可能多的件数，返回装入了多少。 */
    public int insert(ItemStack stack) {
        if (!KilnRecipes.accepts(stack)) {
            return 0;
        }
        int moved = 0;
        for (int pass = 0; pass < 2 && !stack.isEmpty(); pass++) {
            for (int slot : FILLING) {
                if (stack.isEmpty()) break;
                if (items.get(slot).isEmpty() == (pass == 1)) moved += insert(slot, stack, stack.getCount());
            }
        }
        return moved;
    }

    /** 往一格里装至多 max 件，返回装入了多少。后添的还没受热，那一格保温的进度按件数摊薄。 */
    public int insert(int slot, ItemStack stack, int max) {
        ItemStack present = items.get(slot);
        dry(stack);
        int count = Math.min(Math.min(max, stack.getCount()), roomFor(slot, stack));
        if (count <= 0) return 0;
        soak[slot] = WareFiring.diluted(soak[slot], present.getCount(), count);
        if (present.isEmpty()) {
            items.set(slot, stack.split(count));
        } else {
            present.grow(count);
            stack.shrink(count);
        }
        setChanged();
        return count;
    }

    /** 这一格还装得下几件这样的东西。 */
    public int roomFor(int slot, ItemStack stack) {
        return KilnRecipes.accepts(stack) ? roomFor(items.get(slot), stack) : 0;
    }

    /** 装着 present 的一格还装得下几件 stack；收不收得进窑另问。 */
    public static int roomFor(ItemStack present, ItemStack stack) {
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, stack)) return 0;
        return Math.max(0, Math.min(SLOT_LIMIT, stack.getMaxStackSize()) - present.getCount());
    }

    /** 取出一格：先取已完成的。 */
    public ItemStack takeOut() {
        int next = nextOut();
        return next < 0 ? ItemStack.EMPTY : takeOut(next, items.get(next).getCount());
    }

    /** 下一把掏出来的是哪一格：先取已完成的；窑空着是 −1。 */
    public int nextOut() {
        int chosen = -1;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (items.get(slot).isEmpty()) continue;
            if (finished(items.get(slot))) return slot;
            chosen = slot;
        }
        return chosen;
    }

    /** 这一格此刻掏出来见冷风会裂：窑还通红，里头是细泥砖。 */
    public boolean cracksIfTaken(int slot) {
        return furnace.temperature(tierOf(slot)) > KilnWares.RULES.shockK(items.get(slot));
    }

    /** 此刻装不装得下这一件（漏斗先问再给）。 */
    public boolean hasRoomFor(ItemStack stack) {
        return KilnRecipes.accepts(stack) && items.stream().anyMatch(present -> roomFor(present, stack) > 0);
    }

    /** 从一格里取走至多 max 件（漏斗用）。 */
    public ItemStack takeOut(int slot, int max) {
        ItemStack taken = items.get(slot).split(max);
        if (items.get(slot).isEmpty()) {
            items.set(slot, ItemStack.EMPTY);
            soak[slot] = 0;
        }
        setChanged();
        return taken;
    }

    /** 没点着的时候，从火膛里拿回一份柴，先拿多的那种。点着了就不伸手了。 */
    public ItemStack takeFuel() {
        FurnaceFuel most = isLit() ? null : furnace.fuelBed().entrySet().stream().max(java.util.Map.Entry.comparingByValue()).map(java.util.Map.Entry::getKey).orElse(null);
        if (most == null) return ItemStack.EMPTY;
        furnace.setFuel(most, furnace.fuelCount(most) - 1);
        setChanged();
        return new ItemStack(itemOf(most));
    }

    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    /** 这一格够热以后已经保温了几秒。 */
    public double soaked(int slot) {
        return soak[slot];
    }

    /** 试算的结果，和每一格各要什么火候（对着格位，没有要烧的是 null）。 */
    public record Trial(com.trtr.process.FurnaceTrial.Plan plan, java.util.List<WareFiring.Goal> goals, boolean endless) {}

    /** 服务端共用：问过的温度都记着。客户端的界面自己有一份，不和服务端的线程抢。 */
    private static final WareFiring<ItemStack> FIRING = new WareFiring<>(KilnWares.RULES);

    /** 照此刻这样烧下去会怎样，缺燃料时按 fuel 补（docs/054 第 17 条）。添柴的人和陶工都问这里。 */
    public Trial trial(FurnaceFuel fuel) {
        return trial(FIRING, furnace, stepParams(), items, soak, fuel);
    }

    /** 同一个问题，窑的样子由人给出：界面在客户端拿发过来的状态问。 */
    public static Trial trial(WareFiring<ItemStack> firing, com.trtr.process.FurnaceModel furnace, FurnaceParams params, java.util.List<ItemStack> load, double[] soak, FurnaceFuel fuel) {
        java.util.List<ItemStack> wares = new java.util.ArrayList<>();
        for (ItemStack stack : load) wares.add(stack.isEmpty() ? null : stack.copy());
        var charge = firing.load(wares, soak, KilnBlockEntity::tierOf, params);
        // The cold ware may have gone in since the last step; the fire has to warm it, so the trial must know of it.
        furnace = furnace.copy();
        furnace.divide(params);
        for (int tier = 0; tier < furnace.tiers(); tier++) furnace.setWare(tier, load(load, tier), params.ambientK());
        FurnaceParams best = params.toBuilder().stack(Math.max(WORTH_BUILDING, params.stackCells())).damper(com.trtr.furnacegear.DamperBlock.air(com.trtr.furnacegear.DamperBlock.WIDE_OPEN)).build();
        return new Trial(com.trtr.process.FurnaceTrial.plan(furnace, com.trtr.process.FurnaceTrial.Setup.of(params), charge, fuel,
                com.trtr.process.FurnaceTrial.Setup.of(best), FurnaceFuel.CHARCOAL), charge.goals(), charge.endless());
    }

    /** 装着的风门里关得最小的一扇，炉子的风量听它的（{@link #air()}）；没装返回 null。 */
    public BlockPos narrowestDamper() {
        if (level == null) return null;
        java.util.List<BlockPos> cells = new java.util.ArrayList<>();
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) cells.add(worldPosition.relative(side));
        for (int cell = 1; level.getBlockState(worldPosition.above(cell)).is(CHIMNEY); cell++) cells.add(worldPosition.above(cell));
        BlockPos narrowest = null;
        double air = Double.NaN;
        for (BlockPos cell : cells) {
            double narrower = narrower(air, cell);
            if (!Double.isNaN(narrower) && narrower != air) {
                air = narrower;
                narrowest = cell;
            }
        }
        return narrowest;
    }

    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    // ---- 从窑口看见的坯

    /** 客户端上次收到的四格：每格一件，只为画出来（{@code client.FurnaceContents}）。 */
    private final NonNullList<ItemStack> shown = NonNullList.withSize(SLOTS, ItemStack.EMPTY);

    public java.util.List<ItemStack> shown() {
        return java.util.Collections.unmodifiableList(shown);
    }

    /** 记下此刻每格装的是什么，返回和上次是不是不一样。件数不算。 */
    private boolean showWare() {
        boolean changed = false;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (ItemStack.isSameItemSameComponents(items.get(slot), shown.get(slot))) continue;
            shown.set(slot, items.get(slot).copyWithCount(1));
            changed = true;
        }
        return changed;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide() || isRemoved()) return;
        com.trtr.block.Looks.refresh(this);
        if (showWare()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        NonNullList<ItemStack> now = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
        for (int slot = 0; slot < SLOTS; slot++) now.set(slot, items.get(slot).copyWithCount(1));
        return ContainerHelper.saveAllItems(new CompoundTag(), now, registries);
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        shown.clear();
        ContainerHelper.loadAllItems(tag, shown, registries);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        handleUpdateTag(packet.getTag(), registries);
    }

    @Override
    public Component status() {
        int count = items.stream().mapToInt(ItemStack::getCount).sum();
        Component line = Component.translatable("message.trtr.kiln_status", fireColorText(), fuelCount(), count);
        if (setters > 0) line = line.copy().append(Component.translatable("message.trtr.kiln_setters", setters, SLOTS));
        if (furnace.liningWear() > 0) line = line.copy().append(Component.translatable("message.trtr.kiln_sags", Math.round(100 * furnace.liningLeft(params()))));
        return sherds == 0 ? line : line.copy().append(Component.translatable("message.trtr.kiln_sherds", sherds));
    }

    /** 垫窑用的碎陶片（docs/055 第 54 条）：至多 4 片，每格一片，减缓泥坯烧裂与急冷开裂。 */
    private int setters;

    public int setters() {
        return setters;
    }

    public boolean addSetter() {
        if (isLit() || setters >= SLOTS) return false;
        setters++;
        setChanged();
        return true;
    }

    public int takeSetters() {
        int taken = setters;
        setters = 0;
        if (taken > 0) setChanged();
        return taken;
    }

    /** 垫窑后烧裂概率的系数：铺满 4 片残片时烧裂减半。 */
    public double setterFactor() {
        return 1.0 - 0.5 * setters / SLOTS;
    }

    /** 坯搁在窑里也接着晾。 */
    private void dry(ItemStack ware) {
        if (level == null) return;
        com.trtr.clay.Clays.startDrying(ware, level, worldPosition);
        com.trtr.clay.Clays.settle(ware, level.getGameTime());
    }

    /** 烧裂、炸开的坯留在窑里的碎陶，和最后一次碎在哪一格。 */
    private int sherds, sherdSlot;

    /** ware 是正在烧成的那一格，碎了 pieces 件。 */
    public void addSherds(ItemStack ware, int pieces) {
        for (int slot = 0; slot < SLOTS; slot++) if (items.get(slot) == ware) sherdSlot = slot;
        sherds += pieces;
        setChanged();
    }

    /** 碎陶躺在哪一格，没有是 −1。 */
    public int sherdSlot() {
        return sherds > 0 ? sherdSlot : -1;
    }

    /** 掏出碎陶，返回几片。 */
    public int takeSherds() {
        int taken = sherds;
        sherds = 0;
        if (taken > 0) setChanged();
        return taken;
    }

    public void dropContents() {
        items.forEach(this::drop);
        items.clear();
        if (sherds > 0) drop(com.trtr.handwork.Sherds.pottery(takeSherds()));
        if (setters > 0) drop(com.trtr.handwork.Sherds.pottery(takeSetters()));
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ContainerHelper.saveAllItems(tag, items, registries);
        tag.putIntArray("soak_ms", WareFiring.milliseconds(soak));
        tag.putInt("sherds", sherds);
        if (setters > 0) tag.putInt("setters", setters);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.clear();
        ContainerHelper.loadAllItems(tag, items, registries);
        WareFiring.recall(soak, tag.getIntArray("soak_ms"), tag.getIntArray("soak"));
        sherds = tag.getInt("sherds");
        setters = Math.clamp(tag.getInt("setters"), 0, SLOTS);
    }
}
