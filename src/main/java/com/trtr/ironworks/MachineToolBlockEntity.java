package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;

import com.trtr.crafting.KnappingMenu;
import com.trtr.knowledge.Milestones;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MachineTools;
import com.trtr.process.MachineTools.Tool;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 机床（docs/014 机床）：脚踏车床、镗床、丝杠车床、刨铣床、磨床共用。一个进料格，做好的零件摆在床边，8 秒一件。
 * 脚踏车床不接传动：空手右键踩踏板，踩一下转两秒。
 *
 * <p>零件有多准由这台机床此刻的样子定（{@link MachineTools.Setup}）：装没装走刀的丝杠、丝杠自己多准、轴转得多快、
 * 主轴在瓦里旷了多少。尺寸切得合不合标准看拿什么量：床边能挂一把千分尺或一副量规。丝杠车床没有丝杠走不了刀，别的机床手摇着也能干。
 * 做什么活看毛坯（{@code IronworksModule.jobs}），同一件毛坯做得成几样时潜行空手右键换一样。
 */
public class MachineToolBlockEntity extends MechanicalBlockEntity {
    private ItemStack input = ItemStack.EMPTY;
    /** 做好的零件，一摞一摞摆着：尺寸不同的叠不到一起。 */
    private final List<ItemStack> made = new ArrayList<>();
    /** 床身下面的屑盘：切下来的都在这里，和零件一起取走。 */
    private final List<ItemStack> chips = new ArrayList<>();
    private ItemStack screw = ItemStack.EMPTY;
    /** 装着的刀具：锻造模块的凿头。高速钢（W ≥ 18%）的刀切削快三倍（chem.AlloySteel）；不装刀按原速。 */
    private ItemStack cutter = ItemStack.EMPTY;
    /** 挂在床边的千分尺或者量规；没有就拿卡钳和钢尺量。 */
    private ItemStack measure = ItemStack.EMPTY;
    /** 挑定的活；没挑是 null。 */
    @org.jetbrains.annotations.Nullable
    private Item wanted;
    private double progress;
    private long treadledUntil = Long.MIN_VALUE;

    public MachineToolBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.MACHINE_TOOL_ENTITY.get(), pos, state);
    }

    public Tool tool() {
        return IronworksModule.toolOf(getBlockState().getBlock());
    }

    public ItemStack input() {
        return input;
    }

    /** 做好的第一摞；没有返回空。 */
    public ItemStack output() {
        return made.isEmpty() ? ItemStack.EMPTY : made.getFirst();
    }

    /** 装着的走刀丝杠；没有返回空。 */
    public ItemStack screw() {
        return screw;
    }

    public ItemStack measure() {
        return measure;
    }

    /** 挑一样活来做；null 是随毛坯。 */
    public void choose(@org.jetbrains.annotations.Nullable Item part) {
        wanted = part;
        setChanged();
    }

    /** 手里这件毛坯上了床会做成什么；做不了返回 null。 */
    @org.jetbrains.annotations.Nullable
    public Item partOf(ItemStack blank) {
        IronworksModule.Job job = IronworksModule.job(tool(), blank, wanted);
        return job == null ? null : job.part();
    }

    private MachineTools.Measuring measuring() {
        return measure.isEmpty() ? MachineTools.Measuring.CALLIPERS : measure.is(com.trtr.fit.FitModule.LIMIT_GAUGE.get()) ? MachineTools.Measuring.GAUGE
                : MachineTools.Measuring.MICROMETER;
    }

    /** 以 ratio 倍的额定转速切，这台机床是什么样子。没淬过火的软刀早早就钝了，切起来像快了一半。 */
    public MachineTools.Setup setup(double ratio) {
        boolean dull = !cutter.isEmpty() && tool() != Tool.GRINDER && !com.trtr.forge.Workpieces.treatment(cutter).hardened();
        return new MachineTools.Setup(tool(), screw.isEmpty() ? Double.NaN : com.trtr.fit.Parts.size(screw).form(),
                (tool().humanPowered() ? 1 : ratio) * (dull ? 1.5 : 1), bearing() == null ? com.trtr.process.Fits.CLEARANCE : bearing().fit().play());
    }

    /** 能走刀。 */
    private boolean feeds() {
        return tool() != Tool.SCREW_LATHE || !screw.isEmpty();
    }

    public ItemStack cutter() {
        return cutter;
    }

    /** 磨床换上碳化硅砂轮要的磨料，mol；磨得比原装的石砂轮快三倍（docs/017 碳化硅磨料 9.5）。 */
    public static final double WHEEL_GRIT_MOL = 5;
    public static final double CARBORUNDUM_SPEED = 3;

    /** 能装进这台机床的刀具：磨床认一份碳化硅，其余认锻打出来的凿头。 */
    public boolean isCutter(ItemStack stack) {
        return tool() == Tool.GRINDER ? isGrit(stack) : com.trtr.forge.ToolKind.ofHead(stack) == com.trtr.forge.ToolKind.CHISEL;
    }

    private static boolean isGrit(ItemStack stack) {
        return stack.is(com.trtr.fluid.FluidModule.CRYSTALS.get())
                && com.trtr.component.Compositions.of(stack).amountOf(com.trtr.chem.LateChemSubstances.SILICON_CARBIDE) >= WHEEL_GRIT_MOL;
    }

    /** 切削速度的倍数：由刀具的钢决定，高速钢 ×3；磨床看有没有碳化硅砂轮。 */
    public double cuttingSpeed() {
        if (tool() == Tool.GRINDER) return isGrit(cutter) ? CARBORUNDUM_SPEED : 1.0;
        return cutter.isEmpty() ? 1.0 : com.trtr.chem.AlloySteel.cuttingSpeedFactor(com.trtr.component.Compositions.of(cutter));
    }

    /** 装刀（换下来的那把返回）；不是刀具返回 null。 */
    public ItemStack installCutter(ItemStack stack) {
        if (!isCutter(stack)) return null;
        ItemStack old = cutter;
        cutter = stack.split(1);
        setChanged();
        return old;
    }

    public List<ItemStack> chips() {
        return chips;
    }

    /** 倒掉屑盘，返回里面的东西。 */
    public List<ItemStack> takeChips() {
        List<ItemStack> taken = List.copyOf(chips);
        chips.clear();
        if (!taken.isEmpty()) setChanged();
        return taken;
    }

    /** 摆到旁边，一样的归到一摞。 */
    private static void pile(List<ItemStack> piles, ItemStack one) {
        ItemStack left = one.copy();
        for (ItemStack there : piles) {
            if (!ItemStack.isSameItemSameComponents(there, left)) continue;
            int moved = Math.min(left.getCount(), there.getMaxStackSize() - there.getCount());
            there.grow(moved);
            left.shrink(moved);
        }
        if (!left.isEmpty()) piles.add(left);
    }

    private boolean canWork() {
        return feeds() && IronworksModule.job(tool(), input, wanted) != null;
    }

    /** 做一件出来，用掉一件毛坯。 */
    private ItemStack cutOne(double ratio) {
        IronworksModule.Job job = IronworksModule.job(tool(), input, wanted);
        boolean finishing = com.trtr.fit.Parts.feature(input) != null && input.is(job.part()) && com.trtr.fit.Parts.feature(input).mates();
        com.trtr.process.Size size = MachineTools.cut(setup(ratio), measuring(), finishing ? com.trtr.fit.Parts.size(input).spare() : Double.POSITIVE_INFINITY,
                measuring() == MachineTools.Measuring.GAUGE ? com.trtr.fit.Parts.size(measure).form() : Double.NaN, level.getRandom().nextGaussian());
        IronworksModule.Machined done = IronworksModule.machining(tool(), input, wanted, size);
        if (done.part().is(com.trtr.steel.SteelModule.TAPS_AND_DIES.get())) com.trtr.steel.Threading.mark(done.part(), screw);
        done.chips().forEach(bit -> pile(chips, bit));
        input.shrink(1);
        pile(made, done.part());
        return done.part();
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return !tool().humanPowered() && super.connects(side, other) && !other.isReciprocating();
    }

    /** 刀快几倍，一秒切下的铁屑就多几倍，吃的功率也多几倍。 */
    @Override
    public double demandWatts() {
        return canWork() ? tool().watts() * cuttingSpeed() : 0;
    }

    @Override
    protected void work(double ratio) {
        double speed = tool().humanPowered() ? (level.getGameTime() <= treadledUntil ? 1 : 0) : ratio;
        if (speed <= 0 || !canWork()) return;
        double[] step = MechanicalPower.advance(progress, speed * cuttingSpeed(), seconds());
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            ItemStack result = cutOne(speed);
            if (result.is(IronworksModule.BORED_CYLINDER.get()) && level instanceof ServerLevel server) {
                Milestones.awardNear(server, worldPosition, 16, "steam/precision");
            }
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.2F, 1.2F);
        setChanged();
    }

    /** 做一件要多久：切的时间，加上停车量尺寸的。 */
    private double seconds() {
        return MachineTools.SECONDS * (1 + measuring().time());
    }

    /** 踩一下踏板。 */
    public void treadle() {
        treadledUntil = level.getGameTime() + MachineTools.TREADLE_HOLD_SECONDS * 20L;
    }

    /** 放料；返回收下的件数。这台机床加工不了的东西不收。 */
    public int insert(ItemStack stack) {
        if (IronworksModule.job(tool(), stack, wanted) == null) return 0;
        if (!input.isEmpty() && !ItemStack.isSameItemSameComponents(input, stack)) return 0;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - input.getCount());
        if (moved <= 0) return 0;
        if (input.isEmpty()) input = stack.copyWithCount(moved); else input.grow(moved);
        stack.shrink(moved);
        setChanged();
        return moved;
    }

    /** 装走刀的丝杠（换下来的那根返回）；不是丝杠返回 null。 */
    public ItemStack installScrew(ItemStack stack) {
        if (!IronworksModule.isScrew(stack)) return null;
        ItemStack old = screw;
        screw = stack.split(1);
        setChanged();
        return old;
    }

    /** 床边挂一把千分尺或一副量规（换下来的那件返回）；别的返回 null。 */
    public ItemStack installMeasure(ItemStack stack) {
        if (!isMeasure(stack)) return null;
        ItemStack old = measure;
        measure = stack.split(1);
        setChanged();
        return old;
    }

    private static boolean isMeasure(ItemStack stack) {
        return stack.is(com.trtr.fit.FitModule.LIMIT_GAUGE.get()) || stack.is(com.trtr.knowledge.KnowledgeModule.MICROMETER.get());
    }

    /** 这件比装着的准：丝杠、量规拿到磨床跟前，是装上还是拿来磨，就看这个。 */
    private static boolean better(ItemStack held, ItemStack fitted) {
        return fitted.isEmpty() || com.trtr.fit.Parts.size(held).form() < com.trtr.fit.Parts.size(fitted).form();
    }

    /** 取走第一摞。 */
    public ItemStack takeOutput() {
        ItemStack taken = made.isEmpty() ? ItemStack.EMPTY : made.removeFirst();
        setChanged();
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return isCutter(held) || isMeasure(held) || IronworksModule.isScrew(held) || IronworksModule.job(tool(), held, wanted) != null
                || IronworksModule.refusal(tool(), held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        boolean work = IronworksModule.job(tool(), held, wanted) != null;
        ItemStack old = installCutter(held);
        if (old == null && !(work && !better(held, measure))) old = installMeasure(held);
        if (old == null && !(work && !better(held, screw))) old = installScrew(held);
        if (old != null) {
            if (!old.isEmpty()) KnappingMenu.give(player, old);
        } else if (insert(held) == 0) {
            String refusal = IronworksModule.refusal(tool(), held);
            if (refusal != null) {
                player.displayClientMessage(Component.translatable("message.trtr.machine_tool." + refusal), true);
                return;
            }
        }
        player.displayClientMessage(toolStatus(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !input.isEmpty()) {
            List<IronworksModule.Job> jobs = IronworksModule.jobs(tool(), input);
            int now = jobs.indexOf(IronworksModule.job(tool(), input, wanted));
            if (jobs.size() > 1) choose(jobs.get((now + 1) % jobs.size()).part());
        } else if (!made.isEmpty() || !chips.isEmpty() && !canWork()) {
            while (!made.isEmpty()) KnappingMenu.give(player, takeOutput());
            takeChips().forEach(stack -> KnappingMenu.give(player, stack));
        } else if (tool().humanPowered() && canWork()) {
            treadle();
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            setChanged();
        }
        player.displayClientMessage(toolStatus(), true);
    }

    /**
     * 先说切出来的面是什么样、毛病主要在哪里，玩家照着改；挂着量规的说过不过得去。带着千分尺的人看得到误差多少。
     */
    public Component toolStatus() {
        if (bearingStuck()) return status();
        if (!feeds()) return Component.translatable("message.trtr.machine_tool.needs_screw");
        MachineTools.Setup now = setup(ratio() > 0 ? ratio() : 1);
        net.minecraft.network.chat.MutableComponent finish = com.trtr.fit.FitModule.finish(now.form()).copy()
                .append(com.trtr.knowledge.Senses.microns(this, "form", now.form()));
        finish.append(" · ").append(Component.translatable("sense.trtr.error." + now.worst().name().toLowerCase(java.util.Locale.ROOT)));
        if (measuring() == MachineTools.Measuring.GAUGE) {
            finish.append(" · ").append(Component.translatable("sense.trtr.gauge." + (MachineTools.passes(now.form(), com.trtr.fit.Parts.size(measure).form()) ? "goes" : "stops")));
        }
        int count = made.stream().mapToInt(ItemStack::getCount).sum();
        Item part = partOf(input);
        return Component.translatable("message.trtr.machine_tool.status", finish, part == null ? Component.translatable("message.trtr.machine_tool.nothing") : part.getDescription(),
                input.getCount(), count, (int) Math.round(100 * progress / seconds())).append(bearingNote());
    }

    @Override
    public void dropContents() {
        drop(input);
        made.forEach(this::drop);
        made.clear();
        drop(screw);
        drop(cutter);
        drop(measure);
        takeChips().forEach(this::drop);
        measure = ItemStack.EMPTY;
        cutter = ItemStack.EMPTY;
        input = ItemStack.EMPTY;
        screw = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!measure.isEmpty()) tag.put("measure", measure.save(registries));
        if (wanted != null) tag.putString("wanted", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(wanted).toString());
        ListTag parts = new ListTag();
        made.forEach(stack -> parts.add(stack.save(registries)));
        tag.put("made", parts);
        if (!screw.isEmpty()) tag.put("screw", screw.save(registries));
        if (!cutter.isEmpty()) tag.put("cutter", cutter.save(registries));
        tag.putDouble("progress", progress);
        ListTag tray = new ListTag();
        chips.forEach(stack -> tray.add(stack.save(registries)));
        tag.put("chips", tray);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = tag.contains("input") ? ItemStack.parseOptional(registries, tag.getCompound("input")) : ItemStack.EMPTY;
        measure = tag.contains("measure") ? ItemStack.parseOptional(registries, tag.getCompound("measure")) : ItemStack.EMPTY;
        wanted = tag.contains("wanted") ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.ResourceLocation.tryParse(tag.getString("wanted"))).orElse(null) : null;
        made.clear();
        for (Tag stack : tag.getList("made", Tag.TAG_COMPOUND)) ItemStack.parse(registries, stack).ifPresent(made::add);
        if (tag.contains("output")) ItemStack.parse(registries, tag.getCompound("output")).ifPresent(made::add); // saved when there was room for one pile
        screw = tag.contains("screw") ? ItemStack.parseOptional(registries, tag.getCompound("screw")) : ItemStack.EMPTY;
        cutter = tag.contains("cutter") ? ItemStack.parseOptional(registries, tag.getCompound("cutter")) : ItemStack.EMPTY;
        progress = tag.getDouble("progress");
        chips.clear();
        for (Tag stack : tag.getList("chips", Tag.TAG_COMPOUND)) ItemStack.parse(registries, stack).ifPresent(chips::add);
    }
}
