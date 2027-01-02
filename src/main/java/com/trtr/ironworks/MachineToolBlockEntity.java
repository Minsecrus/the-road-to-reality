package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;

import com.trtr.crafting.KnappingMenu;
import com.trtr.fit.Parts;
import com.trtr.forge.Workpieces;
import com.trtr.knowledge.Milestones;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MachineTools;
import com.trtr.process.MachineTools.Tool;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Muscle;
import com.trtr.process.Size;
import com.trtr.process.Wear;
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
public class MachineToolBlockEntity extends MechanicalBlockEntity implements com.trtr.block.Served {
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
    /** 夹具：料一搁就正，不用一件件找正。只夹得了一种零件。 */
    private ItemStack fixture = ItemStack.EMPTY;
    /** 换过刀、丝杠、量具、夹具或者换了活以后，还没有人看过头一件；头一件已经做出来，在等人看。 */
    private boolean unproved = true, awaiting;

    /** 刀刃钝了几成，丝杠的牙磨松了多少微米；卸下来时写在那件东西上。 */
    private double dull, worn;

    /** 刀装过、卸过几回：数控柜靠它知道要重新对刀。 */
    private int toolChanges;

    /** 数控切出来的一件：crashed 是撞了刀；两样都没有是这一下没切成，料还在。 */
    public record Cut(@org.jetbrains.annotations.Nullable Size size, boolean crashed) {
        public static final Cut NOTHING = new Cut(null, false), CRASHED = new Cut(null, true);
    }

    /** 贴在机床背上替人走刀的柜子（control 的数控柜）。开着的时候，做什么、切多大都听它的，不停车量尺寸。 */
    public interface Guide {
        /** 管的是不是这台机床；关着的柜子不管。 */
        boolean guides(BlockPos machine);

        /** 正在照程序走刀。 */
        boolean cutting();

        /** 此刻要做的零件；没有程序是 null。 */
        @org.jetbrains.annotations.Nullable
        Item part();

        /** 切了一秒。 */
        void second();

        /** 切完一件是什么样。raw 是这台机床此刻的样子，left 是毛坯上还剩多少料可切，微米。 */
        Cut cut(MachineTools.Setup raw, double left);

        /** 一件做好了。 */
        void made();

        /** 停在那里等人：要回零、要对刀、要按开始。整条纸带做完了不算，再来一轮不由守机床的人定。 */
        boolean needsHand();

        /** 照看一下：回零、对刀、按开始，一次做一样。没什么可做的返回 false。 */
        boolean attend();

        /** 量过一件，多留了这么多微米，往回补。 */
        void correct(double microns);

        /** 差在这以内是它本来就有的散，不用补，微米。 */
        double repeats();
    }

    /** 管着这台机床的柜子；没有返回 null。 */
    @org.jetbrains.annotations.Nullable
    public Guide guide() {
        if (level == null || tool().humanPowered()) return null;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = worldPosition.relative(side);
            if (level.isLoaded(at) && level.getBlockEntity(at) instanceof Guide guide && guide.guides(worldPosition)) return guide;
        }
        return null;
    }

    public int toolChanges() {
        return toolChanges;
    }

    @Override
    public boolean ready() {
        return !awaitingInspection() && (!made.isEmpty() || !chips.isEmpty() && !canWork());
    }

    /** 床上有料，刀也走得动。 */
    public boolean hasWork() {
        return canWork();
    }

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

    /** 刀刃钝了几成。 */
    public double dullness() {
        return dull;
    }

    private ItemStack unscrewed() {
        ItemStack out = screw;
        if (!out.isEmpty() && worn >= 1) out = Parts.sized(out.copy(), Size.of(Parts.size(out).spare(), screwForm()));
        screw = ItemStack.EMPTY;
        worn = 0;
        return out;
    }

    private ItemStack unclamped() {
        ItemStack out = cutter;
        if (!out.isEmpty()) {
            Workpieces.setWear(out, dull);
            toolChanges++;
        }
        cutter = ItemStack.EMPTY;
        dull = 0;
        return out;
    }

    /** 装着的丝杠此刻多不准，微米：做出来就有的，加上牙磨松的。 */
    public double screwForm() {
        return Parts.size(screw).form() + worn;
    }

    /** 切一秒：刀刃钝一点，丝杠的牙磨一点（床子的油也浇在丝杠上）。磨床的碳化硅砂轮磨光了就没了，磨粒混在磨下来的泥里。 */
    private void wearTools() {
        if (!cutter.isEmpty()) dull = Math.min(1, dull + (tool() == Tool.GRINDER ? 1 : 1 / com.trtr.process.SteelUse.edge(Workpieces.hardness(cutter), Workpieces.toughness(cutter, false))) / Wear.EDGE_SECONDS);
        if (tool() == Tool.GRINDER && dull >= 1) {
            cutter = ItemStack.EMPTY;
            dull = 0;
            toolChanges++;
        }
        if (!screw.isEmpty()) {
            worn += 1e6 * Wear.rubbed(journal().coefficient(), Wear.pascals(Wear.COPPER), MachineTools.SCREW_PASCALS, MachineTools.SCREW_SPEED, com.trtr.chem.Heat.AMBIENT_K);
        }
    }

    /** 刃钝到这个份上，切下来的面就拉毛了。 */
    private static final double BLUNT = 0.75;
    /** 换刀那样活的名字：守床子的机工自己也会做。 */
    public static final String CUTTING = "cutter";

    /**
     * 刀钝了换一把快的；钝的那把拿去磨。换刀时退开刀架就行，不用停整根轴。丝杠的牙磨松到光这一样就吃掉半个公差，也该换了；
     * 做得糙的丝杠不算毛病，要不要换一根更准的，看要车多准的活，机工自己定。
     */
    @Override
    @org.jetbrains.annotations.Nullable
    protected com.trtr.upkeep.Fault ailment() {
        if (cutter.isEmpty() || dull < BLUNT) return looseScrew();
        boolean wheel = tool() == Tool.GRINDER;
        var keen = new com.trtr.upkeep.Fault.Spare(stack -> isCutter(stack) && Workpieces.wear(stack) < 0.25, wheel ? cutter.copyWithCount(1) : new ItemStack(cutter.getItem()), 1);
        return com.trtr.upkeep.Fault.of(this, wheel ? "cutter.wheel" : "cutter.blunt", CUTTING, dull >= 1 ? com.trtr.upkeep.Fault.Urgency.BAD : com.trtr.upkeep.Fault.Urgency.SOON,
                com.trtr.upkeep.Fault.First.NOTHING, 50, java.util.List.of(keen), who -> who.click(worldPosition, keen.part()));
    }

    /** 牙磨松了这么多微米，车出来的活光为它就要差半个公差。 */
    private static final double LOOSE_SCREW = MachineTools.TOLERANCE / 2 / MachineTools.SCREW_COPIED;

    @org.jetbrains.annotations.Nullable
    private com.trtr.upkeep.Fault looseScrew() {
        if (screw.isEmpty() || worn < LOOSE_SCREW) return null;
        var truer = new com.trtr.upkeep.Fault.Spare(stack -> IronworksModule.isScrew(stack) && Parts.size(stack).form() < screwForm() - LOOSE_SCREW / 2, new ItemStack(screw.getItem()), 1);
        return com.trtr.upkeep.Fault.of(this, "screw", "screw", com.trtr.upkeep.Fault.Urgency.SOON, stopFirst(), 250, java.util.List.of(truer), who -> who.click(worldPosition, truer.part()));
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
        if (wanted != part) changedSetup();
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

    /** 以 ratio 倍的额定转速切，这台机床是什么样子。钝刀子不是切是蹭，像快了一半。 */
    public MachineTools.Setup setup(double ratio) {
        return new MachineTools.Setup(tool(), screw.isEmpty() ? Double.NaN : screwForm(),
                (tool().humanPowered() ? 1 : ratio) * (1 + 0.5 * dull), bearing() == null ? com.trtr.process.Fits.CLEARANCE : bearing().fit().play(), holding());
    }

    /** 料夹歪多少：有合用的夹具看夹具，没有就找正，挂着千分尺的找得准。 */
    private double holding() {
        if (!MachineTools.needsHolding(tool())) return 0;
        return jigged() ? Parts.size(fixture).form() : measuring() == MachineTools.Measuring.MICROMETER ? MachineTools.CLOCKED : MachineTools.BY_EYE;
    }

    /** 挂着的夹具正好是这样活的。 */
    public boolean jigged() {
        IronworksModule.Job job = IronworksModule.job(tool(), input, wanted);
        return job != null && !fixture.isEmpty() && com.trtr.fit.FitModule.held(fixture) == job.part();
    }

    public ItemStack fixture() {
        return fixture;
    }

    /** 挂一副夹具（换下来的那副返回）；这台机床用不着的返回 null。 */
    public ItemStack installFixture(ItemStack stack) {
        if (!isFixture(stack)) return null;
        ItemStack old = fixture;
        fixture = stack.split(1);
        changedSetup();
        setChanged();
        return old;
    }

    public boolean isFixture(ItemStack stack) {
        return stack.is(com.trtr.fit.FitModule.FIXTURE.get()) && MachineTools.needsHolding(tool());
    }

    /** 仓库里这副夹具夹的正是床子上这样活。 */
    public boolean isFixtureForThis(ItemStack stack) {
        IronworksModule.Job job = IronworksModule.job(tool(), input, wanted);
        return job != null && isFixture(stack) && com.trtr.fit.FitModule.held(stack) == job.part();
    }

    // ---- 首件

    private void changedSetup() {
        unproved = true;
        awaiting = false;
    }

    /** 旁边扳着红石的，换过装备以后做完头一件就停，等人看过放行。 */
    public boolean proving() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    /** 头一件做好了，在等人看。 */
    public boolean awaitingInspection() {
        return awaiting && proving();
    }

    /** 看过了，接着做。 */
    public void release() {
        unproved = awaiting = false;
        setChanged();
    }

    /** 能走刀。 */
    private boolean feeds() {
        return tool() != Tool.SCREW_LATHE || !screw.isEmpty();
    }

    public ItemStack cutter() {
        return cutter;
    }

    /** 磨床换上碳化硅或氧化铝砂轮要的磨料，mol；碳化硅（摩氏 9.5）快三倍，刚玉/氧化铝（摩氏 9.0）快 2.2 倍。 */
    public static final double WHEEL_GRIT_MOL = 5;
    public static final double CARBORUNDUM_SPEED = 3;
    public static final double ALUMINA_SPEED = 2.2;

    /** 能装进这台机床的刀具：磨床认一份碳化硅或氧化铝磨料，其余认锻打出来的凿头。 */
    public boolean isCutter(ItemStack stack) {
        return tool() == Tool.GRINDER ? isGrit(stack) : com.trtr.forge.ToolKind.ofHead(stack) == com.trtr.forge.ToolKind.CHISEL;
    }

    /** 磨料砂轮对应的磨削倍率：碳化硅 3×，刚玉（氧化铝）2.2×，石砂轮 1×。 */
    public static double gritSpeed(ItemStack stack) {
        if (!stack.is(com.trtr.fluid.FluidModule.CRYSTALS.get())) return 1.0;
        com.trtr.chem.Mixture grit = com.trtr.component.Compositions.of(stack);
        if (grit.amountOf(com.trtr.chem.LateChemSubstances.SILICON_CARBIDE) >= WHEEL_GRIT_MOL) return CARBORUNDUM_SPEED;
        if (grit.amountOf(com.trtr.chem.ElectricSubstances.ALUMINA) >= WHEEL_GRIT_MOL) return ALUMINA_SPEED;
        return 1.0;
    }

    private static boolean isGrit(ItemStack stack) {
        return gritSpeed(stack) > 1.0;
    }

    /** 切削速度的倍数：由刀具的钢决定，高速钢 ×3；磨床看有没有碳化硅或氧化铝砂轮。刀越钝越快不起来，钝透了和不装刀一样。 */
    public double cuttingSpeed() {
        double keen = tool() == Tool.GRINDER ? gritSpeed(cutter)
                : cutter.isEmpty() ? 1.0 : com.trtr.chem.AlloySteel.cuttingSpeedFactor(com.trtr.component.Compositions.of(cutter));
        return 1 + (keen - 1) * (1 - dull);
    }

    /** 装刀（换下来的那把返回）；不是刀具返回 null。 */
    public ItemStack installCutter(ItemStack stack) {
        if (!isCutter(stack)) return null;
        ItemStack old = unclamped();
        changedSetup();
        cutter = stack.split(1);
        dull = Workpieces.wear(cutter);
        toolChanges++;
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
        Guide guide = guide();
        if (guide == null) return !awaitingInspection() && feeds() && IronworksModule.job(tool(), input, wanted) != null;
        // The servo turns the screw and holds the very tool the tape was written for: without either there is nothing to drive.
        return guide.cutting() && !screw.isEmpty() && !cutter.isEmpty() && guide.part() != null && IronworksModule.jobs(tool(), input).stream().anyMatch(job -> job.part() == guide.part());
    }

    /** 数控走完一件。没切成返回空。 */
    private ItemStack cutBy(Guide guide, double ratio) {
        wanted = guide.part();
        boolean finishing = Parts.feature(input) != null && input.is(wanted) && Parts.feature(input).mates();
        Cut cut = guide.cut(setup(ratio), finishing ? Parts.size(input).spare() : Double.POSITIVE_INFINITY);
        if (cut.crashed()) { // the cutter is in pieces, and so is the blank
            pile(chips, IronworksModule.chips(com.trtr.component.Compositions.of(input).withoutGases()));
            input.shrink(1);
            cutter = ItemStack.EMPTY;
            dull = 0;
            toolChanges++;
        }
        if (cut.size() == null) return ItemStack.EMPTY;
        ItemStack made = made(cut.size());
        guide.made();
        return made;
    }

    /** 做一件出来，用掉一件毛坯。 */
    private ItemStack cutOne(double ratio) {
        Guide guide = guide();
        if (guide != null) return cutBy(guide, ratio);
        IronworksModule.Job job = IronworksModule.job(tool(), input, wanted);
        boolean finishing = com.trtr.fit.Parts.feature(input) != null && input.is(job.part()) && com.trtr.fit.Parts.feature(input).mates();
        com.trtr.process.Size size = MachineTools.cut(setup(ratio), measuring(), finishing ? com.trtr.fit.Parts.size(input).spare() : Double.POSITIVE_INFINITY,
                measuring() == MachineTools.Measuring.GAUGE ? com.trtr.fit.Parts.size(measure).form() : Double.NaN, level.getRandom().nextGaussian(),
                Parts.spareOf(Parts.feature(new ItemStack(job.part())), Parts.deviation(measure)));
        if (input.is(com.trtr.fit.FitModule.LIMIT_GAUGE.get())) { // a gauge ground true keeps its size, unless there is something to grind it to
            size = new com.trtr.process.Size(measure.isEmpty() ? Parts.size(input).spare() : (int) (5 * Math.round(Parts.deviation(measure) / 5)), size.form());
        }
        return made(size);
    }

    private ItemStack made(Size size) {
        IronworksModule.Machined done = IronworksModule.machining(tool(), input, wanted, size);
        if (done.part().is(com.trtr.steel.SteelModule.TAPS_AND_DIES.get())) com.trtr.steel.Threading.mark(done.part(), screw);
        done.chips().forEach(bit -> pile(chips, bit));
        input.shrink(1);
        awaiting = guide() == null && unproved && proving(); // a tape stops for its own reasons
        if (!proving()) unproved = false;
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
        wearTools();
        Guide guide = guide();
        if (guide != null) guide.second();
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
        // The work is set up true by hand whoever drives the tool: a tape does not clamp it.
        return MachineTools.SECONDS * (1 + (guide() == null ? measuring().time() : 0) + (MachineTools.needsHolding(tool()) && !jigged() ? MachineTools.SETTING_UP : 0));
    }

    /** 踩一下踏板。返回因此多转了几秒。 */
    public double treadle() {
        long now = level.getGameTime(), until = now + MachineTools.TREADLE_HOLD_SECONDS * 20L;
        double added = (until - Math.max(now, treadledUntil)) / 20.0;
        treadledUntil = until;
        return added;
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
        ItemStack old = unscrewed();
        changedSetup();
        screw = stack.split(1);
        setChanged();
        return old;
    }

    /** 床边挂一把千分尺或一副量规（换下来的那件返回）；别的返回 null。 */
    public ItemStack installMeasure(ItemStack stack) {
        if (!isMeasure(stack)) return null;
        ItemStack old = measure;
        measure = stack.split(1);
        com.trtr.knowledge.InstrumentItem.settle(measure, level.getRandom());
        changedSetup();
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
        return isCutter(held) || isMeasure(held) || isFixture(held) || IronworksModule.isScrew(held) || IronworksModule.job(tool(), held, wanted) != null
                || IronworksModule.refusal(tool(), held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        boolean work = IronworksModule.job(tool(), held, wanted) != null;
        ItemStack old = installCutter(held);
        if (old == null) old = installFixture(held);
        if (old == null && !(work && !better(held, measure))) old = installMeasure(held);
        if (old == null && !(work && !screw.isEmpty() && Parts.size(held).form() >= screwForm())) old = installScrew(held);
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
        } else if (player.isShiftKeyDown() && !cutter.isEmpty()) {
            KnappingMenu.give(player, unclamped());
            setChanged();
        } else if (!made.isEmpty() || !chips.isEmpty() && !canWork()) {
            // First what was made, then, asked again, what was cut away: a hand that holds one thing at a time can keep them apart.
            if (made.isEmpty()) takeChips().forEach(stack -> KnappingMenu.give(player, stack));
            while (!made.isEmpty()) KnappingMenu.give(player, takeOutput());
        } else if (awaitingInspection()) {
            release();
        } else if (tool().humanPowered() && canWork()) {
            player.causeFoodExhaustion(Muscle.exhaustion(Muscle.TREADING * treadle(), Muscle.Limb.LEGS));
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
        net.minecraft.network.chat.MutableComponent line = Component.translatable("message.trtr.machine_tool.status", finish, part == null ? Component.translatable("message.trtr.machine_tool.nothing") : part.getDescription(),
                input.getCount(), count, (int) Math.round(100 * progress / seconds()));
        if (dull >= BLUNT) line.append(" · ").append(Component.translatable("message.trtr.machine_tool." + (tool() == Tool.GRINDER ? "wheel_worn" : "blunt")));
        if (MachineTools.needsHolding(tool()) && !fixture.isEmpty()) line.append(" · ").append(Component.translatable("message.trtr.machine_tool." + (jigged() || input.isEmpty() ? "fixture" : "wrong_fixture")));
        if (awaitingInspection()) line.append(" · ").append(Component.translatable("message.trtr.machine_tool.first_piece"));
        return line.append(bearingNote());
    }

    @Override
    public void dropContents() {
        drop(input);
        made.forEach(this::drop);
        made.clear();
        drop(unscrewed());
        drop(unclamped());
        drop(measure);
        drop(fixture);
        fixture = ItemStack.EMPTY;
        takeChips().forEach(this::drop);
        measure = ItemStack.EMPTY;
        input = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!measure.isEmpty()) tag.put("measure", measure.save(registries));
        if (!fixture.isEmpty()) tag.put("fixture", fixture.save(registries));
        tag.putBoolean("unproved", unproved);
        tag.putBoolean("awaiting", awaiting);
        if (wanted != null) tag.putString("wanted", net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(wanted).toString());
        ListTag parts = new ListTag();
        made.forEach(stack -> parts.add(stack.save(registries)));
        tag.put("made", parts);
        if (!screw.isEmpty()) tag.put("screw", screw.save(registries));
        if (!cutter.isEmpty()) tag.put("cutter", cutter.save(registries));
        tag.putDouble("progress", progress);
        tag.putDouble("dull", dull);
        tag.putDouble("screw_worn", worn);
        tag.putInt("tool_changes", toolChanges);
        ListTag tray = new ListTag();
        chips.forEach(stack -> tray.add(stack.save(registries)));
        tag.put("chips", tray);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = tag.contains("input") ? ItemStack.parseOptional(registries, tag.getCompound("input")) : ItemStack.EMPTY;
        measure = tag.contains("measure") ? ItemStack.parseOptional(registries, tag.getCompound("measure")) : ItemStack.EMPTY;
        fixture = ItemStack.parseOptional(registries, tag.getCompound("fixture"));
        unproved = tag.getBoolean("unproved");
        awaiting = tag.getBoolean("awaiting");
        wanted = tag.contains("wanted") ? net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(
                net.minecraft.resources.ResourceLocation.tryParse(tag.getString("wanted"))).orElse(null) : null;
        made.clear();
        for (Tag stack : tag.getList("made", Tag.TAG_COMPOUND)) ItemStack.parse(registries, stack).ifPresent(made::add);
        if (tag.contains("output")) ItemStack.parse(registries, tag.getCompound("output")).ifPresent(made::add); // saved when there was room for one pile
        screw = tag.contains("screw") ? ItemStack.parseOptional(registries, tag.getCompound("screw")) : ItemStack.EMPTY;
        cutter = tag.contains("cutter") ? ItemStack.parseOptional(registries, tag.getCompound("cutter")) : ItemStack.EMPTY;
        progress = tag.getDouble("progress");
        dull = tag.getDouble("dull");
        worn = tag.getDouble("screw_worn");
        toolChanges = tag.getInt("tool_changes");
        chips.clear();
        for (Tag stack : tag.getList("chips", Tag.TAG_COMPOUND)) ItemStack.parse(registries, stack).ifPresent(chips::add);
    }
}
