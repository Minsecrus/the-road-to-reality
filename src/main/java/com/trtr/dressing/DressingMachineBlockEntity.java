package com.trtr.dressing;

import java.util.Locale;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Dressing;
import com.trtr.process.GrainSize;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 接机械动力的选矿设备（docs/019 破碎、重选、浮选；功率见 docs/018 负载）。
 * 一个进料格、两个出料格（主产物；尾矿）。右键投料，空手取货，也接漏斗。没料或出料格满了就空转，不占功率。
 * 跳汰机和摇床是往复式的，接在凸轮轴侧面；其余是旋转负载。
 */
public class DressingMachineBlockEntity extends MechanicalBlockEntity implements IItemHandler {
    public enum Kind {
        /** 碾：石碾盘，400 W 正好是一头牲口；碎到中粒。 */
        EDGE_RUNNER(400, 4, false),
        /** 颚式破碎机：只吃整块矿，出粗粒。 */
        JAW_CRUSHER(com.trtr.process.JawPlates.CHUNK_JOULES, 1, false),
        /** 球磨机：磨到细粒。 */
        BALL_MILL(2000, 2, false),
        BUDDLE(200, 4, false),
        JIG(300, 2, true),
        SHAKING_TABLE(500, 2, true),
        FLOTATION_CELL(800, 4, false);

        private final double watts;
        private final double seconds;
        private final boolean reciprocating;

        Kind(double watts, double seconds, boolean reciprocating) {
            this.watts = watts;
            this.seconds = seconds;
            this.reciprocating = reciprocating;
        }

        public double watts() {
            return watts;
        }

        public double seconds() {
            return seconds;
        }

        public boolean crusher() {
            return this == EDGE_RUNNER || this == JAW_CRUSHER || this == BALL_MILL;
        }

        Dressing.Gravity gravity() {
            return switch (this) {
                case BUDDLE -> Dressing.Gravity.BUDDLE;
                case JIG -> Dressing.Gravity.JIG;
                case SHAKING_TABLE -> Dressing.Gravity.SHAKING_TABLE;
                default -> null;
            };
        }
    }

    /** 一件给料的产物：主产物和尾矿，都可以为空物品。 */
    public record Products(ItemStack primary, ItemStack secondary) {}

    /** 球磨机的磨球（docs/019：钢球消耗）。默认吃 trtr:grinding_balls，没有就停；可用 {@link #setGrindingMedia} 换掉。 */
    public interface GrindingMedia {
        /** 磨一份料之前调用：有球可用返回 true 并扣掉损耗；返回 false 则球磨机停下。 */
        boolean consume(DressingMachineBlockEntity mill, boolean simulate);
    }

    /** 默认：吃自己肚子里的钢球，一份球磨 {@link #BALL_PORTIONS} 份料。 */
    private static final GrindingMedia OWN_BALLS = (mill, simulate) -> {
        if (mill.balls <= 0) return false;
        if (!simulate) mill.balls--;
        return true;
    };
    private static volatile GrindingMedia grindingMedia = OWN_BALLS;

    public static void setGrindingMedia(GrindingMedia media) {
        grindingMedia = media == null ? OWN_BALLS : media;
    }

    /** 一份钢球磨这么多份料才磨光；球磨机里最多装四份。 */
    public static final int BALL_PORTIONS = 64;
    public static final int BALL_CAPACITY = 4 * BALL_PORTIONS;
    private int balls;

    public int balls() {
        return balls;
    }

    /** 加一份钢球；装不下返回 false。 */
    public boolean addBalls() {
        if (kind() != Kind.BALL_MILL || balls + BALL_PORTIONS > BALL_CAPACITY) return false;
        balls += BALL_PORTIONS;
        setChanged();
        return true;
    }

    /** 扩展点：别的东西也算供水（尾矿池的澄清水回用，docs/019 尾矿）。 */
    private static final java.util.List<java.util.function.BiPredicate<net.minecraft.world.level.Level, BlockPos>> WATER_SOURCES =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerWaterSource(java.util.function.BiPredicate<net.minecraft.world.level.Level, BlockPos> source) {
        WATER_SOURCES.add(source);
    }

    /** 一份药剂够浮选这么多份矿。 */
    public static final int REAGENT_DOSES = 8;
    public static final int REAGENT_CAPACITY = 64;
    private static final double[] CUTS = {Dressing.DEFAULT_CUT, 4.5, Dressing.GALENA_SPHALERITE_CUT, 6.5};

    private ItemStack input = ItemStack.EMPTY;
    private ItemStack primary = ItemStack.EMPTY;
    private ItemStack secondary = ItemStack.EMPTY;
    private double progress;
    private double cut = Dressing.DEFAULT_CUT;
    private int reagent;
    /** 颚式破碎机上装着的颚板；空的时候用机器自带的光板，慢，但不磨损。 */
    private ItemStack plate = ItemStack.EMPTY;

    public DressingMachineBlockEntity(BlockPos pos, BlockState state) {
        super(DressingModule.MACHINE_ENTITY.get(), pos, state);
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof DressingMachineBlock block ? block.kind() : Kind.EDGE_RUNNER;
    }

    public ItemStack input() {
        return input;
    }

    private static boolean isPlate(ItemStack stack) {
        return stack.is(com.trtr.ironworks.IronworksModule.JAW_PLATE.get());
    }

    /** 装一副颚板，返回换下来的（可能为空）；这台机器不用颚板返回 null。 */
    public ItemStack fitPlate(ItemStack stack) {
        if (kind() != Kind.JAW_CRUSHER || !isPlate(stack)) return null;
        ItemStack old = plate;
        plate = stack.split(1);
        bareJaws = false;
        setChanged();
        return old;
    }

    /** 碎一块，矿石啃掉颚板一点；齿平了就拆下来当碎铁，退回自带的光板。 */
    private void wearPlate() {
        if (plate.isEmpty()) return;
        Mixture metal = Compositions.of(plate);
        plate.setDamageValue(plate.getDamageValue() + 1);
        if (plate.getDamageValue() >= plate.getMaxDamage()) {
            filings = filings.plusAll(metal);
            plate = ItemStack.EMPTY;
            bareJaws = true;
            level.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 0.8F, 0.6F);
        } else if (!metal.isEmpty()) {
            Mixture left = metal.scaled(1 - 1000 * com.trtr.process.JawPlates.chunkKg(metal) / metal.totalMass());
            plate.set(com.trtr.TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(left));
            filings = filings.plusAll(metal.minus(Compositions.of(plate)));
        }
    }

    /** 颚板磨光了，这会儿用的是自带的光板。 */
    private boolean bareJaws;
    /** 颚板的齿、肚子里的钢球剩到这几成，就该备下一副了。 */
    private static final double LOW = 0.15;

    /** 颚板的齿磨平了，钢球磨光了。没装过颚板的、还没给料的空磨机不算毛病。 */
    @Override
    @org.jetbrains.annotations.Nullable
    protected com.trtr.upkeep.Fault ailment() {
        if (kind() == Kind.BALL_MILL && balls <= LOW * BALL_PORTIONS && !input.isEmpty()) {
            var fresh = com.trtr.upkeep.Upkeep.just(DressingModule.GRINDING_BALLS.get(), 1);
            return com.trtr.upkeep.Fault.of(this, balls <= 0 ? "balls.gone" : "balls.low", "balls", balls <= 0 ? com.trtr.upkeep.Fault.Urgency.STOPPED : com.trtr.upkeep.Fault.Urgency.SOON,
                    com.trtr.upkeep.Fault.First.NOTHING, 100, java.util.List.of(fresh), who -> who.click(worldPosition, fresh.part()));
        }
        boolean thin = !plate.isEmpty() && plate.getDamageValue() >= (1 - LOW) * plate.getMaxDamage();
        if (kind() != Kind.JAW_CRUSHER || !thin && !bareJaws) return null;
        var jaws = new com.trtr.upkeep.Fault.Spare(stack -> isPlate(stack) && stack.getDamageValue() < stack.getMaxDamage() / 2, new ItemStack(com.trtr.ironworks.IronworksModule.JAW_PLATE.get()), 1);
        return com.trtr.upkeep.Fault.of(this, bareJaws ? "jaws.gone" : "jaws.worn", "jaws", bareJaws ? com.trtr.upkeep.Fault.Urgency.BAD : com.trtr.upkeep.Fault.Urgency.SOON,
                speed() > 0 ? com.trtr.upkeep.Fault.First.STOP : com.trtr.upkeep.Fault.First.NOTHING, 500, java.util.List.of(jaws), who -> who.click(worldPosition, jaws.part()));
    }

    /** 磨下来的钢混在料里，出料口的磁铁拣出来攒在这里。 */
    private Mixture filings = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
    /** 攒够这么多 mol 才拣出来给人，合半根铁条。 */
    private static final double HANDFUL_MOL = com.trtr.process.Forging.BAR_MOL / 2.0;

    private ItemStack takeFilings() {
        if (filings.totalMoles() < 1e-3) return ItemStack.EMPTY;
        ItemStack scrap = com.trtr.ironworks.IronworksModule.chips(filings);
        filings = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        return scrap;
    }

    /** 跳汰机的隔膜由凸块一下下顶：一圈多顶几次、顶得高些，水就多冲几回。别的机器一圈一圈都一样。 */
    private double strokes() {
        if (!isReciprocating()) return 1;
        com.trtr.process.Cam cam = pushedBy(), plain = com.trtr.process.Cam.PLAIN;
        return cam.lobes() * cam.height() / (plain.lobes() * plain.height());
    }

    /** 主产物：碎好的料或精矿。 */
    public ItemStack output() {
        return primary;
    }

    public ItemStack tailings() {
        return secondary;
    }

    /** 摇床的密度分界。 */
    public double cut() {
        return cut;
    }

    public void setCut(double value) {
        cut = Dressing.clampCut(value);
        setChanged();
    }

    /** 别的模块接进来的给料（洗煤）：这台机器收这件物品就返回产物，不收返回 null。 */
    public interface SpecialFeed {
        Products process(Kind kind, ItemStack stack);
    }

    private static final java.util.List<SpecialFeed> SPECIAL_FEEDS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：登记一种不走矿物粒度那一套的给料。先于本模块自己的规则判断。 */
    public static void registerSpecialFeed(SpecialFeed feed) {
        SPECIAL_FEEDS.add(feed);
    }

    /** 这件物品进这台机器会出什么；不收返回 null。 */
    public Products process(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Kind kind = kind();
        for (SpecialFeed feed : SPECIAL_FEEDS) {
            Products special = feed.process(kind, stack);
            if (special != null) return special;
        }
        switch (kind) {
            case EDGE_RUNNER, BALL_MILL -> {
                ItemStack crushed = Grains.crushed(stack, kind == Kind.BALL_MILL ? GrainSize.FINE : GrainSize.MEDIUM);
                return crushed.isEmpty() ? null : new Products(crushed, ItemStack.EMPTY);
            }
            case JAW_CRUSHER -> {
                return Grains.isChunk(stack) ? new Products(Grains.crushed(stack, GrainSize.COARSE), ItemStack.EMPTY) : null;
            }
            default -> {
                if (!Grains.isMaterial(stack)) return null;
                Dressing.Feed feed = Grains.feed(stack);
                Dressing.Split split;
                if (kind == Kind.FLOTATION_CELL) {
                    if (!Dressing.floatable(feed.grain())) return null;
                    split = Dressing.flotation(feed);
                } else {
                    split = Dressing.gravity(feed, kind.gravity(), kind == Kind.SHAKING_TABLE ? cut : kind.gravity().defaultCut());
                }
                return new Products(Grains.concentrate(split.concentrate(), feed.grain()),
                        Grains.tailings(split.tailings(), feed.grain()));
            }
        }
    }

    @Override
    public boolean isReciprocating() {
        return kind().reciprocating;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return isReciprocating() ? other.isCamshaft() : super.connects(side, other) && !other.isReciprocating();
    }

    private static boolean fits(ItemStack slot, ItemStack result) {
        return result.isEmpty() || slot.isEmpty() || (ItemStack.isSameItemSameComponents(slot, result)
                && slot.getCount() + result.getCount() <= slot.getMaxStackSize());
    }

    /** 湿法设备（淘洗台、跳汰机、摇床、浮选槽）每份料用的水，mB：从挨着的水里（{@link com.trtr.water.Waters}）或流体容器里取，随尾矿带走。 */
    public static final double WET_WATER_MB = 50;

    /** 是不是湿法设备：破碎是干的，重选和浮选离不开水。 */
    public boolean wet() {
        return !kind().crusher();
    }

    private com.trtr.fluid.VesselBlockEntity waterVessel() {
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof com.trtr.fluid.VesselBlockEntity vessel
                    && vessel.solution().waterMb() >= WET_WATER_MB) {
                return vessel;
            }
        }
        return null;
    }

    /** 挨着会回水的池子（尾矿池）：水流回去再用，不计量。 */
    private boolean recycled() {
        for (Direction side : Direction.values()) {
            for (var source : WATER_SOURCES) {
                if (source.test(level, worldPosition.relative(side))) return true;
            }
        }
        return false;
    }

    /** 供水（docs/019 重选、浮选；流体系统 docs/018）：六面里有水方块，或有装着至少一份水的流体容器。干式设备总是 true。 */
    public boolean hasWater() {
        return !wet() || level == null || recycled() || com.trtr.water.Waters.beside(level, worldPosition) != null || waterVessel() != null;
    }

    private void drawWater() {
        if (!wet() || recycled()) return;
        BlockPos water = com.trtr.water.Waters.beside(level, worldPosition);
        if (water != null && level instanceof net.minecraft.server.level.ServerLevel server) {
            com.trtr.water.Waters.draw(server, water, WET_WATER_MB, worldPosition);
            return;
        }
        com.trtr.fluid.VesselBlockEntity vessel = waterVessel();
        if (vessel != null) vessel.drain(WET_WATER_MB);
    }

    private boolean canWork() {
        Products products = process(input);
        if (products == null || !fits(primary, products.primary()) || !fits(secondary, products.secondary())) {
            return false;
        }
        if (!hasWater()) {
            return false;
        }
        if (kind() == Kind.FLOTATION_CELL && reagent <= 0) {
            return false;
        }
        return kind() != Kind.BALL_MILL || grindingMedia.consume(this, true);
    }

    /** 选矿机从水轮时代用起，按慢轴做。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return canWork() ? kind().watts() * strokes() * (plate.isEmpty() ? 1 : com.trtr.process.JawPlates.SPEED) : 0;
    }

    private static ItemStack merge(ItemStack slot, ItemStack result) {
        if (result.isEmpty()) return slot;
        if (slot.isEmpty()) return result;
        slot.grow(result.getCount());
        return slot;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !canWork()) {
            return;
        }
        double pace = ratio * strokes() * (plate.isEmpty() ? 1 : com.trtr.process.JawPlates.SPEED);
        double[] step = MechanicalPower.advance(progress, pace, kind().seconds());
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            Products products = process(input);
            if (kind() == Kind.BALL_MILL) {
                grindingMedia.consume(this, false);
                filings = filings.plusAll(Compositions.of(new ItemStack(DressingModule.GRINDING_BALLS.get())).scaled(1.0 / BALL_PORTIONS));
            }
            if (kind() == Kind.FLOTATION_CELL) reagent--;
            wearPlate();
            drawWater();
            input.shrink(1);
            primary = merge(primary, products.primary());
            secondary = merge(secondary, products.secondary());
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, kind().crusher() ? SoundEvents.STONE_BREAK : SoundEvents.GENERIC_SPLASH,
                SoundSource.BLOCKS, 0.3F, 0.8F + (float) ratio * 0.4F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(kind().crusher() ? new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GRAVEL.defaultBlockState())
                            : ParticleTypes.SPLASH,
                    worldPosition.getX() + 0.5, worldPosition.getY() + 1.05, worldPosition.getZ() + 0.5, 3, 0.2, 0.02, 0.2, 0.01);
        }
        setChanged();
    }

    /** 投料：放得进多少放多少，返回放进去的件数。 */
    public int insert(ItemStack stack) {
        int before = stack.getCount();
        return before - insertItem(0, stack, false).getCount();
    }

    private boolean isReagent(ItemStack held) {
        return kind() == Kind.FLOTATION_CELL && held.is(DressingModule.FLOTATION_REAGENT.get());
    }

    private boolean isBalls(ItemStack held) {
        return kind() == Kind.BALL_MILL && held.is(DressingModule.GRINDING_BALLS.get());
    }

    @Override
    public boolean wants(ItemStack held) {
        return isReagent(held) || isBalls(held) || kind() == Kind.JAW_CRUSHER && isPlate(held) || process(held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (kind() == Kind.JAW_CRUSHER && isPlate(held) && speed() > 0) {
            player.displayClientMessage(Component.translatable("message.trtr.bearing.stop_first"), true);
            return;
        }
        ItemStack worn = fitPlate(held);
        if (worn != null) {
            if (!worn.isEmpty()) KnappingMenu.give(player, worn);
            player.displayClientMessage(status(), true);
            return;
        }
        if (isBalls(held)) {
            if (addBalls()) held.shrink(1);
            player.displayClientMessage(Component.translatable("message.trtr.grinding_balls", balls), true);
            return;
        }
        if (isReagent(held)) {
            if (reagent + REAGENT_DOSES > REAGENT_CAPACITY) {
                player.displayClientMessage(Component.translatable("message.trtr.processor_full"), true);
                return;
            }
            reagent += REAGENT_DOSES;
            held.shrink(1);
            player.displayClientMessage(Component.translatable("message.trtr.flotation_reagent", reagent), true);
            setChanged();
            return;
        }
        int moved = insert(held);
        if (moved > 0) {
            held.shrink(moved);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.processor_full"), true);
        }
    }

    /** 颚式破碎机的状态里带上颚板还能碎多少块。 */
    @Override
    public Component status() {
        if (kind() != Kind.JAW_CRUSHER) return super.status();
        Component jaws = plate.isEmpty() ? Component.translatable("message.trtr.jaw_plate.none")
                : Component.translatable("message.trtr.jaw_plate.left", plate.getMaxDamage() - plate.getDamageValue());
        return Component.empty().append(super.status()).append(" ").append(jaws);
    }

    /** 空手：潜行调摇床的分界，潜行卸下颚板；否则先取成品，没有成品取回原料，都没有就看状态。 */
    @Override
    public void useEmpty(Player player) {
        if (kind() == Kind.SHAKING_TABLE && player.isShiftKeyDown()) {
            int index = 0;
            for (int i = 0; i < CUTS.length; i++) {
                if (Math.abs(CUTS[i] - cut) < 1e-6) index = (i + 1) % CUTS.length;
            }
            setCut(CUTS[index]);
            player.displayClientMessage(Component.translatable("message.trtr.shaking_table_cut",
                    String.format(Locale.ROOT, "%.1f", cut)), true);
            return;
        }
        if (player.isShiftKeyDown() && !plate.isEmpty()) {
            KnappingMenu.give(player, plate);
            plate = ItemStack.EMPTY;
            setChanged();
            return;
        }
        if (!primary.isEmpty() || !secondary.isEmpty()) {
            if (!primary.isEmpty()) KnappingMenu.give(player, primary);
            if (!secondary.isEmpty()) KnappingMenu.give(player, secondary);
            if (filings.totalMoles() >= HANDFUL_MOL) KnappingMenu.give(player, takeFilings());
            primary = ItemStack.EMPTY;
            secondary = ItemStack.EMPTY;
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            progress = 0;
        } else {
            if (!hasWater()) {
                player.displayClientMessage(Component.translatable("message.trtr.dressing_needs_water"), true);
            } else if (kind() == Kind.FLOTATION_CELL && reagent <= 0) {
                player.displayClientMessage(Component.translatable("message.trtr.flotation_no_reagent"), true);
            } else {
                super.useEmpty(player);
            }
            return;
        }
        setChanged();
    }

    @Override
    public void dropContents() {
        drop(input);
        drop(primary);
        drop(secondary);
        drop(plate);
        drop(takeFilings());
        plate = ItemStack.EMPTY;
        input = ItemStack.EMPTY;
        primary = ItemStack.EMPTY;
        secondary = ItemStack.EMPTY;
    }

    // —— IItemHandler：0 进料，1 主产物，2 尾矿 ——

    @Override
    public int getSlots() {
        return 3;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == 0 ? input : slot == 1 ? primary : secondary;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot != 0 || stack.isEmpty() || process(stack) == null) return stack;
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, stack)) return stack;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - input.getCount());
        if (moved <= 0) return stack;
        if (!simulate) {
            if (input.isEmpty()) input = stack.copyWithCount(moved); else input.grow(moved);
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        ItemStack from = slot == 1 ? primary : slot == 2 ? secondary : ItemStack.EMPTY;
        if (from.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int moved = Math.min(amount, from.getCount());
        ItemStack taken = from.copyWithCount(moved);
        if (!simulate) {
            from.shrink(moved);
            if (slot == 1 && primary.isEmpty()) primary = ItemStack.EMPTY;
            if (slot == 2 && secondary.isEmpty()) secondary = ItemStack.EMPTY;
            setChanged();
        }
        return taken;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == 0 && process(stack) != null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!primary.isEmpty()) tag.put("output", primary.save(registries));
        if (!secondary.isEmpty()) tag.put("tailings", secondary.save(registries));
        tag.putDouble("progress", progress);
        tag.putDouble("cut", cut);
        tag.putInt("reagent", reagent);
        tag.putInt("balls", balls);
        if (!filings.isEmpty()) tag.put("filings", com.trtr.component.MixtureNbt.write(filings));
        if (!plate.isEmpty()) tag.put("plate", plate.save(registries));
        if (bareJaws) tag.putBoolean("bare_jaws", true);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = read(tag, "input", registries);
        primary = read(tag, "output", registries);
        secondary = read(tag, "tailings", registries);
        progress = tag.getDouble("progress");
        cut = tag.contains("cut") ? Dressing.clampCut(tag.getDouble("cut")) : Dressing.DEFAULT_CUT;
        reagent = tag.getInt("reagent");
        balls = tag.getInt("balls");
        filings = com.trtr.component.MixtureNbt.read(tag.getCompound("filings"));
        plate = read(tag, "plate", registries);
        bareJaws = tag.getBoolean("bare_jaws");
    }

    static ItemStack read(CompoundTag tag, String key, HolderLookup.Provider registries) {
        return tag.contains(key) ? ItemStack.parseOptional(registries, tag.getCompound(key)) : ItemStack.EMPTY;
    }
}
