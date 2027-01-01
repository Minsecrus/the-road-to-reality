package com.trtr.bloomery;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.TRTRItems;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.Blooms;
import com.trtr.forge.TongsItem;
import com.trtr.forge.Workpieces;
import com.trtr.knowledge.Milestones;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.BloomeryRules;
import com.trtr.process.BloomeryRules.Kind;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.ShaftFurnace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;

/**
 * 块炼竖炉的核心（docs/013 M3b 竖炉），方块是出渣口。砖或耐火砖砂浆砌筑的 1×1 竖井，出渣口、风口、炉门
 * 都砌在最底一格内膛（炉缸）的四壁上。
 *
 * 温度、点火、炉衬损耗由基类的通用炉窑模型管；料柱、铁坯、渣由 {@link ShaftFurnace} 逐层求解。
 * 风从风口方块（{@link TuyereBlockEntity}）来：出渣口自己不接风箱。
 */
public class BloomeryBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation {
    /** 每秒从炉口收进来的料，至多这么多份。 */
    public static final int CHARGES_PER_SECOND = 4;

    private final ShaftFurnace shaft = new ShaftFurnace();
    private boolean atBottom = true;

    public BloomeryBlockEntity(BlockPos pos, BlockState state) {
        super(BloomeryModule.BLOOMERY_ENTITY.get(), pos, state);
    }

    // ---- structure

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.shaft().withMortarRequired(true)
                .withLimits(BloomeryRules.MAX_WIDTH, BloomeryRules.MAX_HEIGHT);
    }

    /** 炉缸在出渣口背后；朝向放反了也认，四面都试。 */
    @Override
    protected List<BlockPos> seeds() {
        List<BlockPos> seeds = new ArrayList<>();
        Direction back = getBlockState().getValue(FurnaceCoreBlock.FACING).getOpposite();
        seeds.add(worldPosition.relative(back));
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (side != back) seeds.add(worldPosition.relative(side));
        }
        return seeds;
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return com.trtr.process.BloomeryRules.hearth(fromGeometry).build();
    }

    @Override
    protected void onRescan(MasonryScan scan) {
        atBottom = true;
        if (scan.valid()) {
            for (MasonryScan.Pos cell : scan.interior()) {
                atBottom &= cell.y() >= scan.seed().y();
            }
        }
    }

    @Override
    public FurnaceParams params() {
        FurnaceParams base = super.params();
        return operable() ? shaft.params(base) : idleParams();
    }

    /** 结构合格，且出渣口在最底一格。 */
    public boolean operable() {
        return structureValid() && atBottom;
    }

    @Override
    protected boolean canRun() {
        return operable();
    }

    /** 炉缸：最底一格内膛。结构不合格时为 null。 */
    public BlockPos hearth() {
        MasonryScan current = scan();
        if (current == null || !current.valid()) {
            return null;
        }
        return new BlockPos(current.seed().x(), current.seed().y(), current.seed().z());
    }

    public int height() {
        MasonryScan current = scan();
        return current != null && current.valid() ? current.height() : 0;
    }

    /** 砌在同一个炉缸壁上的出渣口：风口、炉门靠它找到炉子。 */
    public static BloomeryBlockEntity find(Level level, BlockPos part) {
        for (Direction inward : Direction.Plane.HORIZONTAL) {
            BlockPos cell = part.relative(inward);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (level.getBlockEntity(cell.relative(side)) instanceof BloomeryBlockEntity furnace
                        && cell.equals(furnace.hearth())) {
                    return furnace;
                }
            }
        }
        return null;
    }

    private boolean doorOpen() {
        BlockPos hearth = hearth();
        if (hearth == null || level == null) {
            return false;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState state = level.getBlockState(hearth.relative(side));
            if (state.is(BloomeryModule.DOOR.get()) && state.getValue(FurnaceDoorBlock.OPEN)) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected boolean isOpen() {
        return doorOpen();
    }

    // ---- running

    public ShaftFurnace shaft() {
        return shaft;
    }

    /** 某个风口进来 mol 的空气。炉子没砌好时风进不去，返回 false。 */
    public boolean blow(BlockPos tuyere, double mol, double kelvin) {
        if (!operable()) {
            return false;
        }
        shaft.blow(tuyere.asLong(), mol, kelvin);
        setChanged();
        return true;
    }

    /** 出渣口不接风箱：风要从风口进。 */
    @Override
    public boolean takesBlast() {
        return false;
    }

    @Override
    public boolean blow(double mol, double kelvin) {
        return false;
    }

    @Override
    public boolean ignite() {
        if (!operable()) {
            return false;
        }
        shaft.beforeStep(furnace);
        return super.ignite();
    }

    /** 方块把木炭当燃料递过来：这里的炭是炉料，装进料柱。 */
    @Override
    public boolean addFuel(FurnaceFuel fuel) {
        return fuel == FurnaceFuel.CHARCOAL && charge(Compositions.of(new ItemStack(Items.CHARCOAL)));
    }

    /** 投一份料。结构不合格、料柱已满、不是炉料都返回 false。 */
    public boolean charge(Mixture piece) {
        if (!operable() || !shaft.charge(piece, height())) {
            return false;
        }
        setChanged();
        return true;
    }

    /** 此刻收不收这一件（漏斗先问再给）。 */
    public boolean wouldCharge(ItemStack stack) {
        if (BloomeryModule.chargeKind(stack) == null || !operable()) return false;
        Mixture piece = Compositions.of(stack);
        return !BloomeryRules.tooBig(piece) && shaft.canCharge(BloomeryRules.kindOf(piece), height());
    }

    /** 整块矿石（两份标准炉料以上）不收：要先敲成小块。 */
    public boolean charge(ItemStack stack) {
        if (BloomeryModule.chargeKind(stack) == null) {
            return false;
        }
        Mixture piece = Compositions.of(stack);
        if (BloomeryRules.tooBig(piece) || !operable()
                || !shaft.charge(piece, height(), BloomeryModule.reducibility(stack))) {
            return false;
        }
        setChanged();
        return true;
    }

    @Override
    public void stepSecond() {
        if (operable()) {
            collectThrown();
        }
        shaft.setBlocked(doorOpen());
        shaft.beforeStep(furnace);
        super.stepSecond();
    }

    @Override
    protected void process() {
        ShaftFurnace.Descent descent = shaft.afterStep(furnace);
        if (descent != null && level instanceof ServerLevel server) {
            BlockPos hearth = hearth();
            if (hearth != null) {
                server.sendParticles(ParticleTypes.LARGE_SMOKE, hearth.getX() + 0.5, hearth.getY() + height() + 0.2,
                        hearth.getZ() + 0.5, 4, 0.15, 0.1, 0.15, 0.01);
            }
        }
    }

    /** 扔进炉口的东西：按成分认得出的炉料一份一份收进料柱。 */
    private void collectThrown() {
        BlockPos hearth = hearth();
        if (hearth == null || level == null) {
            return;
        }
        AABB mouth = new AABB(hearth.getX(), hearth.getY(), hearth.getZ(), hearth.getX() + 1, hearth.getY() + height() + 1,
                hearth.getZ() + 1);
        int taken = 0;
        for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, mouth, ItemEntity::isAlive)) {
            ItemStack stack = entity.getItem();
            while (taken < CHARGES_PER_SECOND && !stack.isEmpty() && charge(stack)) {
                stack.shrink(1);
                taken++;
            }
            if (stack.isEmpty()) {
                entity.discard();
            } else {
                entity.setItem(stack);
            }
            if (taken >= CHARGES_PER_SECOND) {
                break;
            }
        }
    }

    // ---- player

    /** 捅渣的家伙：木棍或任何棍状物。 */
    public static boolean isPoker(ItemStack stack) {
        return stack.is(Items.STICK) || stack.is(Tags.Items.RODS);
    }

    /** 炉体部件上能用的物品：炉料、火把。捅渣只在出渣口。 */
    public boolean handles(ItemStack stack) {
        return FirewoodStackBlock.isTorch(stack) || BloomeryModule.chargeKind(stack) != null;
    }

    /** 风口、炉门上手持物品右键。 */
    public boolean use(ItemStack stack, Player player, InteractionHand hand) {
        if (FirewoodStackBlock.isTorch(stack)) {
            if (ignite() && level != null) {
                level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
                return true;
            }
            return false;
        }
        return useItem(stack, player, hand);
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return isPoker(stack) || BloomeryModule.chargeKind(stack) != null;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (isPoker(stack)) {
            return tap(player);
        }
        if (charge(stack)) {
            stack.consume(1, player);
            return true;
        }
        if (operable() && BloomeryRules.tooBig(Compositions.of(stack))) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.lump_too_big"), true);
        }
        return false;
    }

    @Override
    public void useEmpty(Player player) {}

    private BlockPos outside() {
        return worldPosition.relative(getBlockState().getValue(FurnaceCoreBlock.FACING));
    }

    private void pour(BlockPos at, ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, at.getX(), at.getY(), at.getZ(), stack);
        }
    }

    /** 把一份成分分成若干块物品，每块至多 lumpMol（按金属铁或按总量计）。 */
    private static List<ItemStack> lumps(Mixture mixture, net.minecraft.world.level.ItemLike item, double lumpMol, boolean byIron) {
        List<ItemStack> stacks = new ArrayList<>();
        double size = byIron ? BloomeryRules.metallicIronMol(mixture) : mixture.totalMoles();
        if (size < 0.01) {
            return stacks;
        }
        int count = (int) Math.max(1, Math.ceil(size / lumpMol - 1e-9));
        int whole = (int) Math.floor(size / lumpMol + 1e-9);
        for (int index = 0; index < count; index++) {
            double share = index < whole ? lumpMol / size : (size - whole * lumpMol) / size;
            stacks.add(BloomeryModule.withComposition(item, mixture.scaled(share)));
        }
        return stacks;
    }

    /** 放渣：渣和铁水从出渣口流出来。渣凝住了放不出。返回是否放出了东西。 */
    public boolean tap(Player player) {
        if (!operable()) {
            return false;
        }
        if (shaft.slag().isEmpty() && shaft.melt().isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.tap_empty"), true);
            return false;
        }
        if (furnace.temperature() < BloomeryRules.SLAG_FREEZE_K) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.tap_frozen"), true);
            return false;
        }
        List<ItemStack> slag = lumps(shaft.tapSlag(), TRTRItems.SLAG.get(), BloomeryRules.SLAG_LUMP_MOL, false);
        List<ItemStack> pig = lumps(shaft.tapMelt(), BloomeryModule.PIG_IRON.get(), BloomeryRules.PIG_LUMP_MOL, true);
        slag.forEach(stack -> pour(outside(), stack));
        pig.forEach(stack -> pour(outside(), stack));
        if (level instanceof ServerLevel server) {
            BlockPos out = outside();
            server.sendParticles(ParticleTypes.LAVA, out.getX() + 0.5, out.getY() + 0.3, out.getZ() + 0.5, 8, 0.2, 0.1, 0.2, 0.0);
            server.playSound(null, worldPosition, SoundEvents.LAVA_POP, SoundSource.BLOCKS, 1.0F, 0.8F);
        }
        player.displayClientMessage(Component.translatable("message.trtr.bloomery.tapped", slag.size(), pig.size()), true);
        if (!pig.isEmpty() && player instanceof net.minecraft.server.level.ServerPlayer server) {
            Milestones.award(server, BloomeryEvents.MILESTONE_ACCIDENT);
        }
        setChanged();
        return true;
    }

    public boolean hasBloom() {
        return shaft.hasBloom();
    }

    /**
     * 从拆开的炉门取铁坯：热的要火钳，凉透了可以空手。返回取出的铁坯（没取成为空）。
     */
    public ItemStack takeBloom(Player player, InteractionHand hand) {
        if (level == null || !shaft.hasBloom()) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.no_bloom"), true);
            return ItemStack.EMPTY;
        }
        if (!doorOpen()) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.door_closed"), true);
            return ItemStack.EMPTY;
        }
        ItemStack held = player.getItemInHand(hand);
        boolean tongs = TongsItem.isTongs(held);
        boolean hot = Workpieces.tooHotToTouch(furnace.temperature());
        if ((hot && !tongs) || (tongs && !TongsItem.held(held).isEmpty()) || (!tongs && !held.isEmpty())) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.bloom_hot"), true);
            return ItemStack.EMPTY;
        }
        BloomeryRules.Outcome outcome = shaft.outcome();
        ItemStack bloom = Blooms.createHot(shaft.bloom(), furnace.temperature(), level.getGameTime(), ambientK());
        if (tongs) {
            if (!TongsItem.grab(held, player, hand, bloom, level.getGameTime())) {
                return ItemStack.EMPTY;
            }
        } else {
            KnappingMenu.give(player, bloom);
        }
        shaft.takeBloom();
        level.playSound(null, worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.5F, 0.7F);
        player.displayClientMessage(Component.translatable("message.trtr.bloomery.outcome." + outcome.key(),
                (int) Math.round(Workpieces.slag(bloom))), true);
        BloomeryEvents.bloomTaken(player, bloom);
        if (height() >= BloomeryEvents.TALL_FURNACE && player instanceof net.minecraft.server.level.ServerPlayer server) {
            Milestones.award(server, BloomeryEvents.MILESTONE_TALLER_FURNACE);
        }
        setChanged();
        return bloom;
    }

    /** 扒炉：炉门拆开后把炉里剩下的东西全扒到 at 处（渣凝住、料挂住之后的出路）。 */
    public void rakeOut(Player player, BlockPos at) {
        if (!doorOpen()) {
            player.displayClientMessage(Component.translatable("message.trtr.bloomery.door_closed"), true);
            return;
        }
        contents().forEach(stack -> pour(at, stack));
        player.displayClientMessage(Component.translatable("message.trtr.bloomery.raked"), true);
        setChanged();
    }

    /** 把炉里的一切变成物品并清空：铁坯、渣、生铁、没烧完的炭、没走完的料。 */
    private List<ItemStack> contents() {
        List<ItemStack> stacks = new ArrayList<>();
        if (shaft.hasBloom()) {
            long now = level == null ? 0 : level.getGameTime();
            stacks.add(Blooms.createHot(shaft.takeBloom(), furnace.temperature(), now, ambientK()));
        }
        stacks.addAll(lumps(shaft.tapSlag(), TRTRItems.SLAG.get(), BloomeryRules.SLAG_LUMP_MOL, false));
        stacks.addAll(lumps(shaft.tapMelt(), BloomeryModule.PIG_IRON.get(), BloomeryRules.PIG_LUMP_MOL, true));
        double carbon = 0;
        for (ShaftFurnace.Layer layer : shaft.removeLayers()) {
            carbon += layer.carbonMol();
            Mixture rest = layer.solids().filter(substance -> !substance.equals(TRTRSubstances.CARBON));
            if (rest.totalMoles() < 0.01) {
                continue;
            }
            Kind kind = BloomeryRules.kindOf(rest);
            // Half-reduced burden goes back as ore if it still is one, otherwise as a lump of slaggy sinter.
            stacks.add(BloomeryModule.withComposition(kind == Kind.ORE ? BloomeryModule.ROASTED_IRON_ORE.get()
                    : kind == Kind.METAL ? BloomeryModule.PIG_IRON.get()
                    : kind == Kind.FLUX ? BloomeryModule.LIME_FLUX.get() : TRTRItems.SLAG.get(), rest));
        }
        int charcoal = (int) Math.floor(carbon / CharcoalHeap.CHARCOAL_PIECE_MOL + 1e-9);
        if (charcoal > 0) {
            stacks.add(new ItemStack(Items.CHARCOAL, charcoal));
        }
        return stacks;
    }

    @Override
    protected void spill() {
        contents().forEach(this::drop);
    }

    @Override
    public void dropContents() {
        spill();
    }

    @Override
    public Component status() {
        MasonryScan current = scan();
        if (current == null) {
            return Component.empty();
        }
        if (!current.valid()) {
            return current.failure() == MasonryScan.Failure.TOO_LARGE
                    ? Component.translatable("message.trtr.bloomery.too_large", BloomeryRules.MAX_HEIGHT) : structureStatus();
        }
        if (!atBottom) {
            return Component.translatable("message.trtr.bloomery.not_at_bottom");
        }
        Component state;
        if (shaft.choked()) {
            state = Component.translatable("message.trtr.bloomery.state.choked");
        } else if (doorOpen()) {
            state = Component.translatable("message.trtr.bloomery.state.door_open");
        } else if (shaft.layerCount() == 0 && shaft.hasBloom()) {
            state = Component.translatable("message.trtr.bloomery.state.done");
        } else if (furnace.isLit() && !shaft.isPreheated()) {
            state = Component.translatable("message.trtr.bloomery.state.preheating", shaft.preheatedSeconds(),
                    BloomeryRules.PREHEAT_SECONDS);
        } else if (shaft.activeBellows() > 0) {
            state = Component.translatable("message.trtr.bloomery.state.blast", shaft.activeBellows());
        } else {
            state = structureStatus();
        }
        return Component.translatable("message.trtr.bloomery.status", fireColorText(), shaft.layerCount(),
                ShaftFurnace.capacity(current.height()), (int) Math.round(Math.min(1, shaft.slagLevel()) * 100), state);
    }

    // ---- persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        CompoundTag data = new CompoundTag();
        ListTag layers = new ListTag();
        for (ShaftFurnace.Layer layer : shaft.layers()) {
            CompoundTag entry = new CompoundTag();
            entry.put("solids", MixtureNbt.write(layer.solids()));
            entry.putDouble("reducibility", layer.reducibility());
            entry.putDouble("temperature", layer.temperatureK());
            entry.putInt("fuel", layer.fuel());
            entry.putInt("ore", layer.ore());
            entry.putInt("flux", layer.flux());
            layers.add(entry);
        }
        data.put("layers", layers);
        data.put("bloom", MixtureNbt.write(shaft.rawBloom()));
        data.put("melt", MixtureNbt.write(shaft.melt()));
        data.put("slag", MixtureNbt.write(shaft.slag()));
        data.putInt("progress", shaft.progress());
        data.putDouble("iron_charged", shaft.ironCharged());
        data.putDouble("iron_taken", shaft.ironTaken());
        data.putDouble("cast_tapped", shaft.castIronTapped());
        data.putInt("descents", shaft.descents());
        data.putInt("preheated", shaft.preheatedSeconds());
        CompoundTag blast = new CompoundTag();
        shaft.blastTimers().forEach((tuyere, seconds) -> blast.putInt(Long.toString(tuyere), seconds));
        data.put("blast", blast);
        tag.put("shaft", data);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        CompoundTag data = tag.getCompound("shaft");
        List<ShaftFurnace.Layer> layers = new ArrayList<>();
        for (Tag element : data.getList("layers", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            layers.add(new ShaftFurnace.Layer(MixtureNbt.read(entry.getCompound("solids")),
                    entry.contains("reducibility") ? entry.getDouble("reducibility") : 1,
                    entry.contains("temperature") ? entry.getDouble("temperature") : com.trtr.chem.Heat.AMBIENT_K,
                    entry.getInt("fuel"), entry.getInt("ore"), entry.getInt("flux")));
        }
        Map<Long, Integer> blast = new HashMap<>();
        CompoundTag timers = data.getCompound("blast");
        for (String key : timers.getAllKeys()) {
            try {
                blast.put(Long.parseLong(key), timers.getInt(key));
            } catch (NumberFormatException ignored) {
                // A malformed key from a hand-edited save: drop that timer.
            }
        }
        shaft.restore(layers, MixtureNbt.read(data.getCompound("bloom")), MixtureNbt.read(data.getCompound("melt")),
                MixtureNbt.read(data.getCompound("slag")), data.getInt("progress"), data.getDouble("iron_charged"),
                data.getDouble("iron_taken"), data.getDouble("cast_tapped"), data.getInt("descents"), blast);
        // Saves from before the pre-heat rule: a furnace that was running counts as hot.
        shaft.setPreheatedSeconds(data.contains("preheated") ? data.getInt("preheated") : BloomeryRules.PREHEAT_SECONDS);
    }

    /** 铁坯的含碳量（质量百分数），供提示用。 */
    public double bloomCarbonPercent() {
        return IronProperties.carbonPercent(shaft.bloom());
    }
}
