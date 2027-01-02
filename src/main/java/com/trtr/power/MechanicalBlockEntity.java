package com.trtr.power;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import com.trtr.knowledge.Senses;
import com.trtr.measure.Turning;
import com.trtr.network.NetworkNodeBlockEntity;
import com.trtr.network.NetworkType;
import com.trtr.network.PowerNode;
import com.trtr.network.PowerSettlement;
import com.trtr.process.Cam;
import com.trtr.process.Shafting;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Serviced;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 机械网络里的方块实体：轴、齿轮箱、动力源、负载都从这里派生。加入、退出网络和转速由基类管。
 * 机器给出 {@link #demandWatts}（手上这点活按额定转速干要多少功率）和 {@link #ratedSpeed}，在 {@link #work} 里干一秒的活；
 * 动力源给出 {@link #drive}。轴速、扭矩、功率三个测点人人都有（{@link Turning}）。
 */
public abstract class MechanicalBlockEntity extends NetworkNodeBlockEntity<MechanicalBlockEntity, MechLink>
        implements PowerNode, Turning, Serviced {
    /** 转不动的时候，隔这么多秒吱嘎一声。 */
    private static final int STRAIN_SECONDS = 4;
    /** 转速变了这么多才告诉客户端、才记着要存盘。 */
    private static final double SHOWN_CHANGE = 0.01;

    private PowerSettlement.Result last = PowerSettlement.Result.IDLE;
    /** 自己这根轴此刻的转速，rad/s。动能就在这里。 */
    private double speed;
    private double angle;
    private double savedSpeed;
    /** 客户端知道的：turnedAt 那一刻转到 shownAngle，从那以后按 shownSpeed 转。 */
    private double shownSpeed;
    private double shownAngle;
    private long turnedAt;
    /** 轴承里的油、轴正不正、拆没拆开；松紧和发热在下面的 {@link #bearing}。 */
    private final Journal journal = new Journal(this);
    private boolean parted;
    /** 齿轮的效率按拓扑缓存，是照这时候的摩擦算的。 */
    private double reckoned = 1;
    /** 没有经过网络、直接让它干活时（测试）自己记的转角。 */
    private double turned;

    protected MechanicalBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ---- 轴和轴瓦（com.trtr.fit）：松紧由拼机器的零件定，转起来会热、会磨。没记用料的机器、轴和轮子当作配好的

    /** 卡死的轴要这么大劲才动得了，N·m：带着它的整根轴都停下来，皮带在轮子上打滑。 */
    private static final double STUCK_TORQUE = 1e6;
    /** 磨松了这么多微米才记着要存盘。 */
    private static final double SAVED_WEAR = 1;

    private com.trtr.process.Fits.Bearing bearing;
    private double cylinder, voids, strain, bored;
    /** 齿轮、机架、轴里的空洞，它们裂开的那一点，和已经断了的那一样。 */
    private double hollow, fatigue;
    @org.jetbrains.annotations.Nullable
    private com.trtr.fit.Parts.Feature broken;
    private boolean fitted;
    /** 记着自己是用哪些零件拼的。 */
    private boolean recorded;
    private double savedGap;
    /** 活塞上塞的是哪一种，磨掉了几成；null 是造的时候那一种。没有活塞的机器用不着。 */
    @Nullable
    private com.trtr.process.Packing packing;
    private double packingWorn;
    /** 轴在匀速之上来回扭得多快（rad/s），两边轴里来回的扭矩（N·m）。 */
    private double swayRate, swayTorque;

    private void readParts() {
        if (fitted || level == null) return;
        fitted = true;
        java.util.List<ItemStack> parts = com.trtr.fit.Assembly.parts(this);
        cylinder = com.trtr.fit.Assembly.cylinder(parts);
        recorded = !parts.isEmpty();
        voids = com.trtr.fit.Assembly.voids(parts, com.trtr.fit.Assembly.PRESSED);
        hollow = com.trtr.fit.Assembly.voids(parts, com.trtr.fit.Assembly.LOADED);
        broken = com.trtr.fit.Assembly.broken(parts, com.trtr.fit.Assembly.LOADED);
        com.trtr.process.Fits.Bearing began = com.trtr.fit.Assembly.fresh(parts, com.trtr.chem.Heat.AMBIENT_K);
        if (began == null) began = journal.plain();
        // What use has made of it comes from the save, or with the item; the parts only say how it began.
        bearing = bearing == null ? began
                : new com.trtr.process.Fits.Bearing(bearing.fit(), bearing.journal(), began.hardness(), bearing.kelvin(), bearing.seized()).wearing(began.share(), bearing.thinned());
        savedGap = bearing.fit().gap();
    }

    /** 这台机器的轴和轴瓦。 */
    public com.trtr.process.Fits.Bearing bearing() {
        readParts();
        return bearing;
    }

    /** 气缸不圆多少微米；没有气缸、没记用料是 0。 */
    public double cylinderForm() {
        readParts();
        return cylinder;
    }

    /** 裂纹长这么多（%）、缸壁磨掉这么多（微米）才记到零件上。 */
    private static final int CRACK_STEP = 5;
    /** 缸壁靠蒸汽、水套烘着，一百多度。 */
    private static final double BORE_K = 400;

    /**
     * 气缸顶着 atm 个大气压干了一秒。活塞把缸壁磨得不圆了一点（{@link com.trtr.process.Fits#bore}）。铸件里有空洞的，裂纹从孔边上一点一点长，裂通了汽就全漏光（{@link com.trtr.process.Soundness#cracking}）。
     */
    protected void strainCylinder(double atm) {
        readParts();
        if (cylinder > 0) {
            bored += com.trtr.process.Fits.bore(com.trtr.process.CastIron.HARDNESS, BORE_K);
            if (bored >= CRACK_STEP) {
                com.trtr.fit.Assembly.wornBore(this, CRACK_STEP);
                bored -= CRACK_STEP;
                fitted = false;
            }
        }
        if (voids <= 0) return;
        strain += 100 * com.trtr.process.Soundness.cracking(voids, atm);
        if (strain < CRACK_STEP) return;
        int grown = (int) strain;
        strain -= grown;
        boolean split = com.trtr.fit.Assembly.crack(this, com.trtr.fit.Assembly.PRESSED, grown);
        fitted = false; // the crack is a leak: read the parts again
        level.playSound(null, worldPosition, split ? SoundEvents.ANVIL_DESTROY : SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, split ? 1 : 0.3F, split ? 0.6F : 1.5F);
    }

    /**
     * 齿轮、机架、轴扛着负载转了一秒。里面有孔、有夹层的，照气缸那条规律从孔边上裂，断了机器就卡住，要拆开换一件。
     * 干活的机器总是照额定的劲在扛；动力源看它出了几成力。
     */
    private void strainParts(PowerSettlement.Result result) {
        readParts();
        if (hollow <= 0 || speed <= 0 && result.speed() <= 0 || result.torque() == 0) return;
        PowerSettlement.Line line = result.line();
        double share = demandWatts() > 0 || line.potentialWatts() <= 0 ? 1 : Math.min(1, line.sourceWatts() / line.potentialWatts());
        fatigue += 100 * com.trtr.process.Soundness.cracking(hollow, com.trtr.process.Soundness.RATED_ATM * share);
        if (fatigue < CRACK_STEP) return;
        int grown = (int) fatigue;
        fatigue -= grown;
        boolean snapped = com.trtr.fit.Assembly.crack(this, com.trtr.fit.Assembly.LOADED, grown);
        fitted = false;
        level.playSound(null, worldPosition, snapped ? SoundEvents.ANVIL_DESTROY : SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, snapped ? 1 : 0.3F, snapped ? 0.8F : 1.2F);
    }

    /** 换了一副轴瓦。 */
    public void refit(com.trtr.process.Fits.Bearing fresh) {
        bearing = fresh;
        fitted = false;
        readParts();
    }

    public Level level() {
        return level;
    }

    /** 轴瓦旷到多少微米这台机器就不能转了。 */
    public double wornOut() {
        return com.trtr.process.Fits.WORN_OUT;
    }

    /** 轴转不了：太紧、抱死，或者瓦磨穿了。 */
    public boolean bearingStuck() {
        com.trtr.process.Fits.Bearing now = bearing();
        return broken != null || now.stuck() || now.fit().play() >= wornOut();
    }

    /** 瓦磨掉了几成；1 是磨穿。 */
    public double wornShare() {
        double start = com.trtr.process.Fits.CLEARANCE;
        return Math.clamp((bearing().fit().play() - start) / (wornOut() - start), 0, 1);
    }

    /** 轴在瓦里晃，泵和气缸就从缝里漏：送出去的还剩几成。磨掉三成以前漏得看不出来，磨穿时漏掉一半。 */
    public double tight() {
        return 1 - 0.5 * Math.max(0, wornShare() - 0.3) / 0.7;
    }

    // ---- 活塞（process.Packing）

    /** 这台机器的活塞干的是什么活；没有活塞返回 null。 */
    @Nullable
    protected com.trtr.process.Packing.Duty piston() {
        return null;
    }

    public final com.trtr.process.Packing packing() {
        return packing == null ? piston().built() : packing;
    }

    /** 填料磨掉了几成。 */
    public final double packingWorn() {
        return packingWorn;
    }

    /** 送进缸里的有几成没从活塞边上漏掉：看缸镗得圆不圆，填料还剩多少。没有活塞的不漏。 */
    public double kept() {
        com.trtr.process.Packing.Duty duty = piston();
        return duty == null ? 1 : duty.kept(cylinderForm(), packing(), packingWorn);
    }

    /** 漏得比这多，站在旁边就看得见汽、听得见气。 */
    public static final double LEAKS = 0.9;

    /** 这件东西塞不塞得进这台机器的活塞。客户端也问。 */
    final boolean packs(ItemStack held) {
        return Pistons.of(held) != null && piston() != null;
    }

    /** 换填料：旧的掏出来，铁环是碎铁，皮和麻早磨成了渣。返回对他说的话。 */
    final Component repack(net.minecraft.world.entity.player.Player player, ItemStack held) {
        com.trtr.process.Packing fresh = Pistons.of(held);
        if (speed > 0) return Component.translatable("message.trtr.bearing.stop_first");
        if (!piston().suits(fresh)) return Component.translatable("message.trtr.packing.too_hot", held.getHoverName());
        if (packingWorn < 0.1 && fresh == packing()) return Component.translatable("message.trtr.packing.sound");
        boolean iron = packing() == com.trtr.process.Packing.RINGS;
        packing = fresh;
        packingWorn = 0;
        ItemStack old = iron ? com.trtr.ironworks.IronworksModule.chips(com.trtr.forge.Workpieces.wroughtIron(com.trtr.component.Weights.kgEach(Pistons.sample(com.trtr.process.Packing.RINGS)) * 1000 / com.trtr.chem.Element.FE.atomicMass())) : ItemStack.EMPTY;
        held.consume(1, player);
        if (!old.isEmpty()) com.trtr.crafting.KnappingMenu.give(player, old);
        level.playSound(null, worldPosition, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.7F, 0.8F);
        setChanged();
        return Component.translatable("message.trtr.packing.fitted", kept() < LEAKS ? Component.translatable("message.trtr.packing.bore") : Component.empty());
    }

    /** 活塞走了一秒：填料磨薄一点，漏得厉害的吱吱响。 */
    private void slide(PowerSettlement.Result result) {
        com.trtr.process.Packing.Duty duty = speed <= 0 || result.torque() == 0 ? null : piston();
        if (duty == null) return;
        packingWorn = Math.min(1, packingWorn + packing().worn(Math.min(Shafting.USEFUL_OVERSPEED, ratio()), journal.oiling().dryness(), duty.kelvin()));
        double lost = 1 - kept();
        if (lost > 1 - LEAKS && level.getGameTime() / 20 % 2 == 0) level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, (float) (0.5 * lost), 1.6F);
    }

    /** 漏得看得出来了，换一副填料。缸磨得不圆、填料还新的，换了也没用，要拆下来镗。 */
    @Nullable
    private Fault unpacked() {
        com.trtr.process.Packing.Duty duty = piston();
        if (duty == null || kept() >= LEAKS) return null;
        String leaks = "packing." + leaking();
        if (duty.kept(cylinderForm(), packing(), 0) < LEAKS) return Fault.of(this, leaks, "bore", Fault.Urgency.BAD, stopFirst(), 0, java.util.List.of(), null);
        Fault.Spare fresh = new Fault.Spare(stack -> Pistons.of(stack) != null && duty.suits(Pistons.of(stack)) && duty.kept(cylinderForm(), Pistons.of(stack), 0) >= LEAKS, Pistons.sample(packing()), 1);
        return Fault.of(this, leaks, packing() == com.trtr.process.Packing.RINGS ? "piston" : "packing", Fault.Urgency.BAD, stopFirst(), 500, java.util.List.of(fresh), who -> who.click(worldPosition, fresh.part()));
    }

    /** 轴承以外，拆下来要记在物品上的磨损：什么、几成。填料换过别的种类的，名字里带着种类。 */
    void ownWear(java.util.function.BiConsumer<String, Double> tell) {
        if (packing != null && piston() != null) tell.accept(packing.name().toLowerCase(Locale.ROOT), Math.max(0.1, packingWorn));
        else tell.accept("packing", packingWorn);
    }

    void wornOwn(String what, double share) {
        for (com.trtr.process.Packing each : com.trtr.process.Packing.values()) if (each.name().equalsIgnoreCase(what)) packing = each;
        if (what.equals("packing") || packing != null && packing.name().equalsIgnoreCase(what)) packingWorn = share;
    }

    /** 漏的是汽、气还是水。 */
    protected String leaking() {
        return "air";
    }

    protected final Fault.First stopFirst() {
        return speed > 0 ? Fault.First.STOP : Fault.First.NOTHING;
    }

    // ---- 扭振（network.ShaftSway、process.Torsion）

    @Override
    public void swayed(double rate, double torque) {
        swayRate = rate;
        swayTorque = torque;
    }

    /** 轴在匀速之上来回扭的那一份扭矩，N·m。 */
    public final double swayTorque() {
        return speed > 0 ? swayTorque : 0;
    }

    /** 这串轴和轮子自己扭起来有多快，折到这一格的转速上，rad/s，慢的在前，到 top 为止。 */
    public final java.util.List<Double> ring(double top) {
        return MechanicalNetwork.natural(this, top);
    }

    private boolean wooden() {
        return getBlockState().is(net.minecraft.tags.BlockTags.MINEABLE_WITH_AXE);
    }

    @Override
    public double stiffness() {
        return wooden() ? Shafting.WOODEN_SHAFT_STIFFNESS : Shafting.IRON_SHAFT_STIFFNESS;
    }

    @Override
    public double twistLoss() {
        return wooden() ? Shafting.WOOD_LOSS : Shafting.IRON_LOSS;
    }

    /** 轮子边上来回扭的那一份速度，rad/s；没在扭是 0。 */
    protected final double swayRate() {
        return speed > 0 ? swayRate : 0;
    }

    /** 东西没坏，是这样开着不行：抖得这么厉害，换个转速、垫皮圈、挪飞轮，只有主人拿得了主意。 */
    @Nullable
    protected Fault strained() {
        return speed <= 0 || vibration().level(com.trtr.process.Vibration.Sound.SHUDDER) < SHAKES ? null
                : Fault.of(this, "shaft.shudders", RETUNE, Fault.Urgency.BAD, Fault.First.NOTHING, 0, java.util.List.of(), null);
    }

    /** 整根轴哆嗦的那样活的名字。 */
    public static final String RETUNE = "retune";
    /** 站在旁边看得见轴在哆嗦，mm/s：再抖就不能开了（{@link com.trtr.process.Vibration.Loudness}）。 */
    private static final double SHAKES = 4.5;

    /** 摩擦是配得正好、刚抹了牛油时的几倍：松紧、油、轴正不正，都算上。 */
    private double rubbing() {
        return bearing().friction() * journal.oiling().friction();
    }

    final boolean recorded() {
        readParts();
        return recorded;
    }

    /** 齿轮、机架、轴里断了的那一件；都好好的是 null。 */
    @Nullable
    final com.trtr.fit.Parts.Feature brokenPart() {
        readParts();
        return broken;
    }

    /** 语言键 sense.trtr.fit.* 的后缀。 */
    public String bearingFeel() {
        com.trtr.process.Fits.Bearing now = bearing();
        if (broken != null) return "broken_" + broken.name().toLowerCase(Locale.ROOT);
        return now.seized() ? "seized" : com.trtr.fit.FitModule.feel(now.fit(), wornOut());
    }

    /** 该修什么（{@link Serviced}）：轴承的，和机器自己的，先做急的那一样。要问的走 {@link com.trtr.upkeep.Upkeep#due}。 */
    @Override
    @Nullable
    public final Fault due() {
        return level == null ? null : Serviced.worse(Serviced.worse(Serviced.worse(ailment(), journal.due()), unpacked()), strained());
    }

    /** 轴承以外，这台机器自己还有什么该修：换辊、换环、换刷子。 */
    @Nullable
    protected Fault ailment() {
        return null;
    }

    // ---- 听音与振动（docs/018）

    /** 机器自己来回冲撞的那一份，合轴跳多少毫米：锤头、捣杆落下来，单缸机的活塞来回。转得平平稳稳的是 0。 */
    protected double beat() {
        return isReciprocating() ? 3 : 0;
    }

    /** 这副轴承自己抖成什么样。 */
    public final com.trtr.process.Vibration vibration() {
        return apart() ? com.trtr.process.Vibration.NONE
                : com.trtr.process.Vibration.of(bearing().fit(), journal.oiling(), journal.make().scale, beat(), speed, swayRate, slack());
    }

    /** 齿磨出来的间隙，毫米；没有齿轮的是 0。 */
    protected double slack() {
        return 0;
    }

    /** 抵着它听见的、量到的：连旁边几格轴上传过来的也在里面，隔一格轻一半，所以要挨个比。皮带传不过声音来。 */
    public final com.trtr.process.Vibration heard() {
        com.trtr.process.Vibration heard = vibration();
        java.util.Set<BlockPos> seen = new java.util.HashSet<>(java.util.Set.of(worldPosition));
        java.util.List<MechanicalBlockEntity> ring = java.util.List.of(this);
        for (int steps = 1; steps <= FARTHEST && !ring.isEmpty(); steps++) {
            java.util.List<MechanicalBlockEntity> next = new java.util.ArrayList<>();
            for (MechanicalBlockEntity part : ring) {
                for (var link : part.networkLinks().entrySet()) {
                    if (link.getValue() != MechLink.DIRECT || !seen.add(link.getKey()) || !(level.getBlockEntity(link.getKey()) instanceof MechanicalBlockEntity other)) continue;
                    heard = heard.hearing(other.vibration(), steps);
                    next.add(other);
                }
            }
            ring = next;
        }
        return heard;
    }

    /** 再吵的轴承（每秒一百毫米，快散架了），隔这么多格也听不见。 */
    private static final int FARTHEST = com.trtr.process.Vibration.earshot(100);

    @Override
    public double measuredVibration() {
        return heard().total();
    }

    /** 状态行里说轴承的那一句：好好的就不说；带着千分尺（塞尺也算在里面）的人看得到旷多少。 */
    protected Component bearingNote() {
        net.minecraft.network.chat.MutableComponent note = Component.empty();
        bearingWords().forEach(word -> note.append(" · ").append(word));
        return note;
    }

    private java.util.List<Component> bearingWords() {
        java.util.List<Component> words = new java.util.ArrayList<>(journal.words(Senses.play(this, bearing().fit().play() * journal.make().scale)));
        if (piston() != null && kept() < LEAKS) words.add(Component.translatable("sense.trtr.packing." + leaking() + "." + (kept() < 0.2 ? "all" : kept() < 0.6 ? "much" : "some")));
        if (vibration().level(com.trtr.process.Vibration.Sound.SHUDDER) >= SHAKES) words.add(Component.translatable("sense.trtr.shaft.shudders"));
        return words;
    }

    /** 轴转了一秒：瓦热了多少，磨了多少。烫了冒烟，旷了咯噔响，抱死了尖叫一声。 */
    private void rub(boolean loaded) {
        com.trtr.process.Fits.Bearing now = bearing();
        if (apart() || speed <= 0 && !now.smoking()) return;
        // A bearing is made the size its load asks for, and sheds its heat by its size: every one warms as a machine's would.
        boolean grabbed = now.second(speed, Shafting.MACHINE_DRAG * rubbing(), journal.rubbed(loaded, now.kelvin()) * vibration().pounding(),
                recorded ? com.trtr.fluid.Atmosphere.ambientK(level, worldPosition) : com.trtr.chem.Heat.AMBIENT_K);
        journal.second();
        if (grabbed) level.playSound(null, worldPosition, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 1.8F);
        if (now.smoking()) journal.scorch();
        if (now.smoking() && level instanceof net.minecraft.server.level.ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5, 3, 0.2, 0.05, 0.2, 0.01);
        }
        if (speed > 0 && now.fit().play() > wornOut() / 2 && level.getGameTime() / 20 % 2 == 0) {
            level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.5F, 0.6F);
        }
        if (grabbed || Math.abs(now.fit().gap() - savedGap) > SAVED_WEAR) {
            savedGap = now.fit().gap();
            level.blockEntityChanged(worldPosition);
        }
        if (getBlockState().getBlock() instanceof MechBlock block && block.loss() > 0 && Math.abs(loss() / block.loss() / reckoned - 1) > 0.2) {
            reckoned = loss() / block.loss();
            rejoinNetwork();
        }
        if (now.fit().play() >= wornOut()) journal.fail();
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        com.trtr.fit.FitModule.Worn worn = input.get(com.trtr.fit.FitModule.WORN.get());
        bearing = worn == null ? null : new com.trtr.process.Fits.Bearing(new com.trtr.process.Fits.Running(worn.gap(), worn.form()), worn.journal(), 1, com.trtr.chem.Heat.AMBIENT_K, worn.seized())
                .wearing(0, worn.thinned());
        fitted = false;
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        com.trtr.process.Fits.Bearing now = bearing();
        if (!recorded) return; // the block drops with the whole of its bearing on it (Journal.Worn)
        com.trtr.process.Fits.Bearing began = com.trtr.fit.Assembly.fresh(com.trtr.fit.Assembly.parts(this), now.kelvin());
        if (began == null || now.seized() || !now.fit().equals(began.fit()) || now.journal() != began.journal()) {
            builder.set(com.trtr.fit.FitModule.WORN.get(), new com.trtr.fit.FitModule.Worn(now.fit().gap(), now.fit().form(), now.journal(), now.seized(), now.thinned()));
        }
    }

    @Override
    public void removeComponentsFromTag(net.minecraft.nbt.CompoundTag tag) {
        tag.remove("bearing");
        tag.remove("oiling");
        tag.remove("packing");
        tag.remove("packing_worn");
    }

    @Override
    protected NetworkType<MechanicalBlockEntity, MechLink> networkType() {
        return MechanicalNetwork.TYPE;
    }

    @Override
    protected MechanicalBlockEntity networkNode() {
        return this;
    }

    @Override
    protected Map<BlockPos, MechLink> networkLinks() {
        Map<BlockPos, MechLink> links = new HashMap<>();
        if (apart()) return links;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof MechanicalBlockEntity other && !other.apart()
                    && connects(side, other) && other.connects(side.getOpposite(), this)) {
                links.put(next, MechLink.DIRECT);
            }
        }
        addRemoteLinks(links);
        return links;
    }

    /** 不相邻的连接（皮带）。 */
    protected void addRemoteLinks(Map<BlockPos, MechLink> links) {
    }

    /** 这一面能不能与 other 相接。两边都同意才连上。 */
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return getBlockState().getBlock() instanceof MechBlock block && block.connects(getBlockState(), side);
    }

    public final Journal journal() {
        return journal;
    }

    /** 轴承泡在自己油底壳里的发动机：底壳里还有油是 1，干了是 0；别的机器是 NaN，靠人浇油。 */
    protected double sump() {
        return Double.NaN;
    }

    /** 轴承拆开着、磨穿了：轴不在座子里，这一截不传动。 */
    public final boolean apart() {
        return journal.open();
    }

    /** 轴承浇了油、拆开或装好了：记着存盘，通断和齿轮的效率都要重算。 */
    final void journalChanged() {
        setChanged();
        if (level == null || level.isClientSide()) return;
        boolean now = apart();
        if (now != parted || getBlockState().getBlock() instanceof MechBlock block && block.loss() > 0) rejoinNetwork();
        if (now != parted) {
            parted = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        }
    }

    /** 轴沿哪条线：轴和轮子看自己的朝向，机器看它接传动的那一面。 */
    Direction.Axis axle() {
        for (var property : getBlockState().getProperties()) {
            if (getBlockState().getValue(property) instanceof Direction.Axis axis) return axis;
        }
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof MechanicalBlockEntity other && connects(side, other)
                    && other.connects(side.getOpposite(), this)) return side.getAxis();
        }
        return Direction.Axis.Y;
    }

    /** 泵、风机、气缸：轴瓦松了，活塞和叶轮也跟着漏，同样转一圈送出去的少。 */
    protected boolean leaks() {
        return false;
    }

    /** 拧到多少牛米就断；拧不断的是无穷大。 */
    protected double breaksAt() {
        return Double.POSITIVE_INFINITY;
    }

    /** 拧过了头。结算完才调用，可以改方块、断连接。 */
    protected void snapped(double torque) {
    }

    /** 凸轮轴：侧面只带往复式负载。 */
    public boolean isCamshaft() {
        return false;
    }

    /** 往复式负载（锤、风箱、捣杆）：只能接在凸轮轴上。 */
    public boolean isReciprocating() {
        return false;
    }

    /** 这一面的转速是自己这根轴的几倍。齿轮箱的小齿轮那几面转得快。 */
    public double faceRatio(Direction side) {
        return 1;
    }

    @Override
    public double speed() {
        return speed;
    }

    @Override
    public double angle() {
        return angle;
    }

    @Override
    public void spin(double speed, double angle) {
        this.speed = speed;
        this.angle = angle;
    }

    @Override
    public double loss() {
        double loss = getBlockState().getBlock() instanceof MechBlock block ? block.loss() : 0;
        return loss > 0 ? Math.min(0.5, loss * journal.oiling().friction()) : loss;
    }

    @Override
    public double drag() {
        double drag = getBlockState().getBlock() instanceof MechBlock block ? block.drag() : Shafting.MACHINE_DRAG;
        if (bearingStuck() && !apart()) return STUCK_TORQUE;
        return drag * rubbing();
    }

    @Override
    public double inertia() {
        return getBlockState().getBlock() instanceof MechBlock block ? block.inertia() : Shafting.MACHINE_INERTIA;
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        journal.save(tag, registries);
        if (speed > 0) tag.putDouble("shaft_speed", speed);
        if (strain > 0) tag.putDouble("strain", strain);
        if (bored > 0) tag.putDouble("bored", bored);
        if (fatigue > 0) tag.putDouble("fatigue", fatigue);
        if (packing != null) tag.putString("packing", packing.name());
        if (packingWorn > 0) tag.putDouble("packing_worn", packingWorn);
        com.trtr.process.Fits.Bearing now = bearing();
        if (now != null && (recorded || now.seized() || Math.abs(now.fit().gap() - com.trtr.process.Fits.CLEARANCE) > 0.01)) {
            net.minecraft.nbt.CompoundTag fit = new net.minecraft.nbt.CompoundTag();
            fit.putDouble("gap", now.fit().gap());
            fit.putDouble("form", now.fit().form());
            fit.putDouble("journal", now.journal());
            fit.putDouble("kelvin", now.kelvin());
            fit.putBoolean("seized", now.seized());
            if (now.thinned() > 0) fit.putDouble("thinned", now.thinned());
            tag.put("bearing", fit);
        }
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        journal.load(tag, registries);
        parted = journal.open();
        speed = savedSpeed = tag.getDouble("shaft_speed");
        strain = tag.getDouble("strain");
        bored = tag.getDouble("bored");
        fatigue = tag.getDouble("fatigue");
        packing = tag.contains("packing") ? com.trtr.process.Packing.valueOf(tag.getString("packing")) : null;
        packingWorn = tag.getDouble("packing_worn");
        net.minecraft.nbt.CompoundTag fit = tag.getCompound("bearing");
        bearing = fit.isEmpty() ? null : new com.trtr.process.Fits.Bearing(new com.trtr.process.Fits.Running(fit.getDouble("gap"), fit.getDouble("form")), fit.getDouble("journal"), 1,
                fit.getDouble("kelvin"), fit.getBoolean("seized")).wearing(0, fit.getDouble("thinned"));
        fitted = false;
        if (tag.contains("turned_at")) turning((float) speed, (float) tag.getDouble("shaft_angle"), tag.getLong("turned_at"));
    }

    @Override
    public final void settled(PowerSettlement.Result result) {
        last = result;
        if (level != null && !isRemoved()) {
            if (moved(savedSpeed)) {
                savedSpeed = speed;
                level.blockEntityChanged(worldPosition); // the turning mass is part of the save
            }
            double ratio = Math.min(result.ratio(), Shafting.USEFUL_OVERSPEED), useful = leaks() ? ratio * tight() * kept() : ratio;
            com.trtr.integration.ReactionWatch.step(this, () -> work(useful));
            rub(result.torque() != 0);
            slide(result);
            shake();
            strainParts(result);
            com.trtr.block.RunningState.show(this, showsRunning(ratio));
            if (result.stalled() && result.torque() > 0) strain();
            if (result.twist() + swayTorque() > breaksAt()) snapped(result.twist() + swayTorque());
        }
    }

    /** 整根轴一阵阵地哆嗦：铁件哗哗响，抖下灰来。 */
    private void shake() {
        if (speed <= 0 || swayRate <= 0 || !(level instanceof net.minecraft.server.level.ServerLevel server) || vibration().level(com.trtr.process.Vibration.Sound.SHUDDER) < SHAKES) return;
        server.sendParticles(net.minecraft.core.particles.ParticleTypes.WHITE_ASH, worldPosition.getX() + 0.5, worldPosition.getY() + 0.3, worldPosition.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0);
        if ((server.getGameTime() / 20 + worldPosition.hashCode()) % 3 == 0) server.playSound(null, worldPosition, SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, 0.7F, 0.5F);
    }

    private boolean moved(double from) {
        return speed == 0 ? from != 0 : Math.abs(speed - from) > SHOWN_CHANGE * from;
    }

    /** 顶着劲却转不动：木头和铁吱嘎作响。 */
    private void strain() {
        if (level.getGameTime() / 20 % STRAIN_SECONDS != 0) return;
        level.playSound(null, worldPosition, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.BLOCKS, 0.5F, 0.5F);
    }

    // ---- 凸轮

    /** 顶着它的那截凸轮轴；没接着返回 null。 */
    @Nullable
    private TransmissionBlockEntity camshaft() {
        if (level == null) return null;
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof TransmissionBlockEntity shaft && shaft.isCamshaft() && !shaft.apart()
                    && connects(side, shaft) && shaft.connects(side.getOpposite(), this)) return shaft;
        }
        return null;
    }

    /** 顶着它的那圈凸块；没接在凸轮轴上时按木匠做出来的样子算。 */
    protected final Cam pushedBy() {
        TransmissionBlockEntity shaft = camshaft();
        return shaft == null ? Cam.PLAIN : shaft.cam();
    }

    /** 刚过去的这一秒被凸块顶起几次。同一截凸轮轴上，站在不同方位的先后不同。 */
    protected final int lifted(double ratio) {
        TransmissionBlockEntity shaft = camshaft();
        if (speed > 0 && shaft != null) return shaft.cam().lifts(angle - speed, angle, shaft.bearing(worldPosition));
        double from = turned;
        turned += ratio * ratedSpeed();
        return Cam.PLAIN.lifts(from, turned, 0);
    }

    /** 外观上算不算在转：默认轴转着就算。 */
    protected boolean showsRunning(double ratio) {
        return ratio > 0;
    }

    /**
     * 干一秒的活。ratio 是这一秒的转速比额定转速：0 是停着，慢了小于 1，快了大于 1，
     * 最多到 {@link Shafting#USEFUL_OVERSPEED}，轴再快活也不会更快。
     */
    protected void work(double ratio) {
    }

    // ---- 客户端的转动

    /** 客户端要不要看着它一圈圈地转（按转速画，见 power.client.ShaftClient）。 */
    protected boolean turnsInView() {
        return false;
    }

    /** 服务端：转速和客户端知道的差多了就返回要发的新读数，否则 null。 */
    final ShaftMotion.Turn news() {
        double swing = Math.min(MOST_SWING, speed > 0 ? swayRate / speed : 0);
        if (!turnsInView() || !moved(shownSpeed) && Math.abs(swing - shownSwing) < SEEN_SWING) return null;
        shownSwing = swing;
        turning((float) speed, (float) Math.IEEEremainder(angle - speed, 2 * Math.PI), level.getGameTime());
        return new ShaftMotion.Turn(worldPosition, (float) shownSpeed, (float) shownAngle, (float) shownSwing);
    }

    /** 扭过去、扭回来的角度，rad：看得出来的最小的一点，和画得出来的最大的一点。 */
    private static final double SEEN_SWING = 0.02, MOST_SWING = 0.5;
    /** 客户端画的哆嗦一秒几下：真的有十几下，屏幕上分不清，画慢些。 */
    private static final double SWINGS_A_SECOND = 6;
    private double shownSwing;

    final void swinging(float swing) {
        shownSwing = swing;
    }

    /** 从 at 那一刻的 angle 起，按 speed 转下去。 */
    final void turning(float speed, float angle, long at) {
        shownSpeed = speed;
        shownAngle = angle;
        turnedAt = at;
    }

    /** 客户端：从上一次报数起一共转了多少，rad，不折回。 */
    public final double shownTurn(float partialTick) {
        if (level == null) return 0;
        double seconds = (level.getGameTime() - turnedAt + partialTick) / 20;
        return shownAngle + shownSpeed * seconds + shownSwing * Math.sin(2 * Math.PI * SWINGS_A_SECOND * (level.getGameTime() + partialTick) / 20);
    }

    /** 客户端：此刻转到的角度，rad。 */
    public final float shownAngle(float partialTick) {
        return (float) Math.IEEEremainder(shownTurn(partialTick), 2 * Math.PI);
    }

    /** 客户端：此刻的转速，rad/s。 */
    public final float shownSpeed() {
        return (float) shownSpeed;
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        net.minecraft.nbt.CompoundTag tag = super.getUpdateTag(registries);
        if (apart()) {
            net.minecraft.nbt.CompoundTag opened = new net.minecraft.nbt.CompoundTag();
            opened.putBoolean("open", true);
            tag.put("oiling", opened);
        }
        if (turnsInView()) {
            tag.putDouble("shaft_speed", shownSpeed);
            tag.putDouble("shaft_angle", shownAngle);
            tag.putLong("turned_at", turnedAt);
        }
        return tag;
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    // ---- 测点。动力源、机器报自己的那份；只传动的部件报经过它的

    @Override
    public double measuredRpm() {
        return Shafting.toRpm(speed);
    }

    @Override
    public double measuredShaftWatts() {
        return last.torque() > 0 ? last.watts() : last.twist() * speed;
    }

    /** 停着时量到的是轴上拧着的劲。 */
    @Override
    public double measuredTorque() {
        return speed > 0 ? measuredShaftWatts() / speed : last.stalled() ? last.torque() > 0 ? Math.min(last.torque(), last.push()) : last.twist() : 0;
    }

    public PowerSettlement.Result lastResult() {
        return last;
    }

    /** 动力源用：上一秒轴上真正取走的，占它给得出的 offered 瓦的几成。水、汽按它用。 */
    protected double drawn(double offered) {
        return offered <= 0 ? 0 : Math.max(0, Math.min(1, last.watts() / offered));
    }

    /** 上次结算的转速比额定转速；停着是 0。 */
    public double ratio() {
        return last.ratio();
    }

    /** 这件物品右键上来有没有用。客户端也调用，不能改状态。空手总是有用（看状态、取货）。 */
    public boolean wants(ItemStack held) {
        return false;
    }

    /** 服务端：拿着 {@link #wants} 认可的物品右键。 */
    public void use(Player player, InteractionHand hand, ItemStack held) {
    }

    /** 服务端：空手右键。默认显示所在的轴转得怎样。 */
    public void useEmpty(Player player) {
        player.displayClientMessage(status(), true);
    }

    /** 先写看得见的：转得多快，合不合它的脾气，转不动差多少；带着测功仪的人后面才有数（{@link Senses}）。 */
    public Component status() {
        if (networkRefused()) {
            return Component.translatable("message.trtr.network_too_large", com.trtr.network.NetworkGraph.MAX_NODES);
        }
        net.minecraft.network.chat.MutableComponent status = Component.empty();
        boolean held = speed <= 0 && !apart() && bearingStuck(); // why it stands is all there is to say
        if (!held) status.append(going());
        for (Component word : bearingWords()) (status.getSiblings().isEmpty() ? status : status.append(" · ")).append(word);
        return status;
    }

    private Component going() {
        PowerSettlement.Line line = last.line();
        if (line.jammed()) return Component.translatable("message.trtr.shaft.jammed");
        if (speed > 0) {
            Component turns = Senses.turning(this, measuredRpm(), measuredTorque());
            return (hasPace() ? Component.translatable("message.trtr.shaft.machine", turns, pace(), rpm(ratedSpeed()), line.parts())
                    : Component.translatable("message.trtr.shaft.turning", turns, line.parts()));
        }
        return last.stalled() ? Component.translatable("message.trtr.shaft.stalled", Senses.straining(this, last.hold() / last.push(), measuredTorque()), line.parts())
                : Component.translatable("message.trtr.shaft.idle", line.parts());
    }

    /** 机器转得合不合适，看它干活的样子就知道。 */
    private Component pace() {
        double ratio = last.ratio();
        return Component.translatable("sense.trtr.pace." + (ratio < 0.5 ? "crawling" : ratio < 0.9 ? "slow" : ratio < 1.5 ? "right" : "fast"));
    }

    /** 有没有自己的额定转速：动力源和机器有，只传动的部件转多快都行。 */
    protected boolean hasPace() {
        return true;
    }

    private static String rpm(double speed) {
        return String.format(Locale.ROOT, "%.0f", Shafting.toRpm(speed));
    }

    protected static String watts(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    /** 方块被拆掉时掉出内容物。 */
    public void dropContents() {
    }

    protected void drop(ItemStack stack) {
        if (level != null && !stack.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
    }
}
