package com.trtr.power;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.engine.EngineModule;
import com.trtr.fit.Assembly;
import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.item.HammerItem;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.Fits;
import com.trtr.process.Oiling;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Fault.Spare;
import com.trtr.upkeep.Fault.Urgency;
import com.trtr.upkeep.Mender;
import com.trtr.upkeep.Upkeep;
import com.trtr.process.Size;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 一台机器的轴承里，除了松紧以外的事（docs/018 磨损与检修）：还有多少油、轴正不正、是不是拆开着，和人动手的那几步——浇油、
 * 拆开、换瓦、找正。松紧、发热、抱死是 {@link MechanicalBlockEntity#bearing} 的（com.trtr.fit）；记着用料的机器换瓦走
 * {@link com.trtr.fit.FitModule#mend}，轴、轮子、木机器和从前的机器没有记录，换上去的瓦记在这里。
 *
 * <p>拆下来的机器把这些带在物品上（{@link Worn}），放下去还是那副轴承，挖一下再放不会变新。
 */
public final class Journal {
    private static TagKey<Item> tag(String name) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name));
    }

    /** 铁机器换得上的瓦：车出来的铜套、磨出来的轴承；后一种滚着走。 */
    public static final TagKey<Item> SHELLS = tag("bearing_shells"), ROLLING = tag("rolling_bearings");
    /** 一件油抹得开多少毫升、算不算矿物油，都只问它的成分（{@link com.trtr.life.Tallow}）：油脂那本账是土地与生命记的。 */
    /** 拿锤子轻轻敲一下，轴承座挪多少毫米。 */
    private static final double TAP_MM = 0.25;
    /** 重新装上去的轴，没找正之前每个方向偏多少毫米。 */
    private static final double OFF_LEAST_MM = 0.4, OFF_MOST_MM = 1.0;
    /** 有毛病的轴承隔这么多秒响一声。 */
    private static final int SIGN_SECONDS = 4;
    /** 瓦磨掉这么多成，油就留不住，黑的滴下来。 */
    private static final double WEEPS = 0.3;
    /** 没有玩家在场（工人、测试）时够得着多远，格。 */
    private static final double REACH = 4.5;

    private final MechanicalBlockEntity machine;
    private Oiling.State state = Oiling.State.FRESH;
    private double savedOil = state.oilMb();
    /** 没记用料的机器换上去的瓦；空的是出厂的那副。 */
    private ItemStack shell = ItemStack.EMPTY;
    /** 拆开着，或者磨穿了、轴掉了下来：这一截不传动。 */
    private boolean open;
    /** 轴线往东、往上、往南各偏了多少毫米。 */
    private double east, up, south;

    Journal(MechanicalBlockEntity machine) {
        this.machine = machine;
    }

    /** 木机器也镶得进铜瓦、装得上轴承，从此和铁机器一样：木瓦架在快轴上，牛油几十分钟就甩光了。 */
    public Oiling.Make make() {
        return shell.is(SHELLS) ? Oiling.Make.METAL : built();
    }

    /** 出厂是哪种做法：木头做的、跟着水轮慢慢转的是木瓦；木架子里装着快轴的机器，轴承也是铁的。 */
    private Oiling.Make built() {
        boolean slow = !machine.hasPace() || machine.ratedSpeed() <= com.trtr.process.Shafting.MILL;
        return slow && machine.getBlockState().is(BlockTags.MINEABLE_WITH_AXE) ? Oiling.Make.WOOD : Oiling.Make.METAL;
    }

    /** 此刻的油和轴。油底壳里有油的发动机，轴承一直泡着。 */
    public Oiling.State oiling() {
        double sump = machine.sump();
        return Double.isNaN(sump) ? state : state.withOil(sump * Oiling.OIL_MB, true);
    }

    /** 机床的油也浇在丝杠上，它照这份油膜磨。 */
    public double coefficient() {
        return oiling().coefficient();
    }

    public ItemStack shell() {
        return shell;
    }

    public boolean open() {
        return open;
    }

    /** 没记用料的机器的那副瓦：出厂的当作配得正好；换上去的看它自己的尺寸。 */
    Fits.Bearing plain() {
        if (!shell.is(SHELLS)) return new Fits.Bearing(new Fits.Running(Fits.CLEARANCE, 0), 0, 1, AIR_K);
        Size size = Parts.size(shell);
        return new Fits.Bearing(Fits.running(0, size.spare(), size.form()), 0, Parts.hardness(shell), AIR_K);
    }

    private static final double AIR_K = com.trtr.chem.Heat.AMBIENT_K;

    // ---- 每秒

    /** 一副配得正好的纯铜瓦这一秒磨掉多少，微米。loaded：在出力或吃力。 */
    double rubbed(boolean loaded, double kelvin) {
        return oiling().rubbed(make(), machine.speed(), loaded, kelvin);
    }

    /** 转了一秒：滴走一点油，有毛病的响一声。 */
    void second() {
        double speed = machine.speed();
        if (speed <= 0) return;
        if (Double.isNaN(machine.sump())) state = state.dripped(make(), speed, machine.wornShare());
        if (Math.abs(state.oilMb() - savedOil) > 1) {
            savedOil = state.oilMb();
            machine.getLevel().blockEntityChanged(machine.getBlockPos());
        }
        if (machine.getLevel() instanceof ServerLevel server && (server.getGameTime() / 20 + machine.getBlockPos().hashCode()) % SIGN_SECONDS == 0) signs(server);
    }

    /** 轴瓦磨穿，轴掉了下来。剩下的瓦和磨下来的屑都还在座子里。 */
    void fail() {
        if (open) return;
        open = true;
        sound(SoundEvents.ANVIL_LAND, 0.5F);
        machine.journalChanged();
    }

    private void signs(ServerLevel level) {
        BlockPos pos = machine.getBlockPos();
        double dry = oiling().dryness();
        if (dry > 0) {
            level.playSound(null, pos, SoundEvents.ARMOR_STAND_HIT, SoundSource.BLOCKS, (float) (0.2 + 0.4 * dry), 1.9F);
        } else if (state.offMm() > 2 * Oiling.OFF_SEEN_MM) {
            level.playSound(null, pos, SoundEvents.MINECART_RIDING, SoundSource.BLOCKS, 0.12F, 0.7F);
        }
        if (machine.wornShare() > WEEPS && oiling().oilMb() > 0) {
            level.sendParticles(ParticleTypes.FALLING_OBSIDIAN_TEAR, pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5, 2, 0.1, 0, 0.1, 0);
        }
    }

    // ---- 看得见的毛病

    /**
     * 状态行里说轴承的那几句，一样一句；好好的什么也不说。play 是带着千分尺的人读得到的旷量，前面带分隔，没带是空的。
     * 开始往外滴黑油的那一种站着看不出来，留给听棒。
     */
    List<Component> words(Component play) {
        if (open) return List.of(opened());
        List<Component> words = new ArrayList<>();
        boolean fit = false;
        for (Trouble trouble : troubles()) {
            String loose = switch (trouble) {
                case PART, SEIZED, STUCK, KNOCKING -> machine.bearingFeel();
                case THROUGH -> "worn_out";
                case HOT -> "hot";
                default -> null;
            };
            if (loose != null) {
                if (fit) continue; // one word for how it sits is enough
                fit = true;
                words.add(Component.translatable("sense.trtr.fit." + loose).append(play));
            } else if (trouble != Trouble.WEEPING) {
                words.add(trouble == Trouble.CROOKED || trouble == Trouble.OFF ? say("off", towards()) : say(trouble == Trouble.DRY ? "dry" : "low"));
            }
        }
        String feel = machine.bearingFeel();
        boolean fine = feel.equals("right") || feel.equals("loose");
        if (!fit && !(fine && play.getString().isEmpty())) words.addFirst(Component.translatable("sense.trtr.fit." + feel).append(play));
        return words;
    }

    /** 轴细了，标准的瓦装上去也旷：拆开的时候一并说，好去磨床上光一光轴，或者车一只留着料的瓦来锉。 */
    private Component opened() {
        MutableComponent line = say(broken() ? "broken" : "open", needs());
        boolean thin = Assembly.thinShaft(Assembly.parts(machine), machine.bearing().thinned()) > com.trtr.process.MachineTools.TOLERANCE / 2;
        return thin ? line.append(" · ").append(Component.translatable("sense.trtr.fit.thin_shaft")) : line;
    }

    private boolean broken() {
        return machine.wornShare() >= 1;
    }

    private static MutableComponent say(String key, Object... args) {
        return Component.translatable("sense.trtr.bearing." + key, args);
    }

    private Component needs() {
        return say("needs." + (machine.getBlockState().getBlock() instanceof GearboxBlock ? "gear" : built() == Oiling.Make.WOOD ? "wood" : "metal"));
    }

    private boolean crooked() {
        for (Direction side : Direction.values()) if (off(side) >= Oiling.OFF_SEEN_MM) return true;
        return false;
    }

    /** 粉笔抵着转一圈，哪一侧蹭出印子，轴就偏向哪一侧。 */
    public Component towards() {
        MutableComponent words = Component.empty();
        for (Direction side : Direction.values()) {
            if (off(side) < Oiling.OFF_SEEN_MM) continue;
            if (!words.getSiblings().isEmpty()) words.append(Component.translatable("describe.trtr.separator"));
            words.append(Component.translatable("sense.trtr.side." + side.getSerializedName()));
        }
        return words;
    }

    /** 轴线往这一侧偏了多少毫米；偏向对面是负的。 */
    public double off(Direction side) {
        return east * side.getStepX() + up * side.getStepY() + south * side.getStepZ();
    }

    // ---- 动手

    public static boolean isHammer(ItemStack stack) {
        return stack.getItem() instanceof HammerItem || ForgeAnvilBlock.isHammer(stack);
    }

    /** 这件东西合不合这副轴承：哪种机器都装得上铜套和滚动轴承；木机器换一块硬木，齿轮箱换一只木齿轮也行。 */
    public boolean fits(ItemStack held) {
        if (held.is(SHELLS)) return true;
        if (machine.getBlockState().getBlock() instanceof GearboxBlock) return held.is(PowerModule.WOODEN_GEAR.get());
        return built() == Oiling.Make.WOOD && held.is(ItemTags.PLANKS);
    }

    /** 拿着它右键，是不是来伺候轴承的。客户端也问，所以木板只在拆开以后才算，平时照样能贴着机器放。 */
    boolean serves(ItemStack held) {
        return held.is(EngineModule.LUBRICANTS) && Double.isNaN(machine.sump()) || isHammer(held) || open && fits(held) || held.is(SHELLS);
    }

    /** 服务端：把手里的东西用上去。face 是点着的那一面。 */
    Component service(Player player, ItemStack held, Direction face) {
        if (held.is(EngineModule.LUBRICANTS)) return grease(player, held);
        if (machine.speed() > 0) return Component.translatable("message.trtr.bearing.stop_first");
        if (isHammer(held)) {
            if (!open && crooked()) return tap(face);
            if (open && broken()) return opened();
            open = !open;
            sound(make() == Oiling.Make.WOOD ? SoundEvents.WOOD_BREAK : SoundEvents.SMITHING_TABLE_USE, 0.8F);
            machine.journalChanged();
            return Component.translatable(open ? "message.trtr.bearing.opened" : "message.trtr.bearing.closed", needs());
        }
        if (!open) return Component.translatable("message.trtr.bearing.open_first");
        remains().forEach(piece -> KnappingMenu.give(player, piece));
        if (held.is(PowerModule.WOODEN_GEAR.get()) && machine instanceof TransmissionBlockEntity box) box.recogged();
        shell = held.split(1);
        machine.refit(plain());
        closed(shell.is(ROLLING));
        return fitted();
    }

    /** 新瓦装上以后说的话：往哪边偏；要是太紧，还得锉。 */
    public Component fitted() {
        MutableComponent line = Component.translatable("message.trtr.bearing.fitted", towards());
        return machine.bearingStuck() ? line.append(" · ").append(Component.translatable("sense.trtr.fit." + machine.bearingFeel())) : line;
    }

    private Component grease(Player player, ItemStack held) {
        if (open) return opened();
        List<Journal> near = within(player);
        if (near.stream().allMatch(one -> one.state.oilMb() > Oiling.OIL_MB / 2)) return Component.translatable("message.trtr.bearing.oiled_enough");
        int served = oil(near, com.trtr.life.Tallow.millilitres(held), com.trtr.life.Tallow.mineral(held)).size();
        held.consume(1, player);
        sound(SoundEvents.HONEY_BLOCK_SLIDE, 0.8F);
        return Component.translatable("message.trtr.bearing.greased", served);
    }

    /** 站在一处，把够得着的、同一根轴上的轴承都浇一遍。给出油壶里的 mb 毫升，返回用掉多少。 */
    public double oilAround(@Nullable Player player, double mb) {
        double before = 0, after = 0;
        List<Journal> near = within(player);
        for (Journal one : near) before += one.state.oilMb();
        oil(near, mb, true);
        for (Journal one : near) after += one.state.oilMb();
        return after - before;
    }

    /** 这副在前，其余的从最干的起。 */
    private List<Journal> within(@Nullable Player player) {
        List<Journal> near = new ArrayList<>();
        Level level = machine.getLevel();
        var line = machine.networkComponent();
        if (line != null) {
            for (BlockPos pos : line.nodes()) {
                boolean reached = player == null ? pos.closerThan(machine.getBlockPos(), REACH) : player.canInteractWithBlock(pos, 0);
                if (reached && !pos.equals(machine.getBlockPos()) && level.getBlockEntity(pos) instanceof MechanicalBlockEntity other
                        && Double.isNaN(other.sump()) && !other.apart()) near.add(other.journal());
            }
        }
        near.sort(Comparator.comparingDouble(one -> one.state.oilMb()));
        if (!open && Double.isNaN(machine.sump())) near.addFirst(this);
        return near;
    }

    private static List<Journal> oil(List<Journal> near, double mb, boolean mineral) {
        List<Journal> served = new ArrayList<>();
        for (Journal one : near) {
            double there = one.state.oilMb(), poured = Math.min(mb, Oiling.OIL_MB - there);
            if (poured < 1) continue;
            mb -= poured;
            // Mixed, it behaves like whichever there is more of.
            double alike = one.state.mineral() == mineral ? there + poured : poured;
            one.state = one.state.withOil(there + poured, alike >= (there + poured) / 2 == mineral);
            one.savedOil = there + poured;
            one.machine.journalChanged();
            served.add(one);
        }
        return served;
    }

    /** 换下来的瓦和屑，合起来就是装上去的那么多金属。出厂的那副算在机器自己身上，拆机器时一起还；木瓦只剩碎屑。 */
    public List<ItemStack> remains() {
        if (!shell.is(SHELLS)) return List.of();
        Mixture metal = Compositions.of(shell);
        return metal.isEmpty() ? List.of() : List.of(IronworksModule.chips(metal));
    }

    /** 新瓦装好，盖扣上了。轴还没正，油也还没上。 */
    public void closed(boolean rolling) {
        open = false;
        Direction.Axis axis = machine.axle();
        RandomSource random = machine.getLevel().random;
        east = axis == Direction.Axis.X ? 0 : knocked(random);
        up = axis == Direction.Axis.Y ? 0 : knocked(random);
        south = axis == Direction.Axis.Z ? 0 : knocked(random);
        state = new Oiling.State(0, false, offMm(), rolling);
        scorched = false;
        sound(SoundEvents.SMITHING_TABLE_USE, 0.7F);
        machine.journalChanged();
    }

    /** 布景用：直接装好一副瓦，轴正着，油也上满了。 */
    public void install(ItemStack part) {
        shell = part;
        machine.refit(plain());
        state = new Oiling.State(Oiling.OIL_MB, false, 0, part.is(ROLLING));
        machine.journalChanged();
    }

    private static double knocked(RandomSource random) {
        return (random.nextBoolean() ? 1 : -1) * (OFF_LEAST_MM + (OFF_MOST_MM - OFF_LEAST_MM) * random.nextDouble());
    }

    private double offMm() {
        return Math.sqrt(east * east + up * up + south * south);
    }

    /** 找正：敲哪一面，轴承座就往对面挪一点。敲过了头要从对面敲回来。 */
    private Component tap(Direction face) {
        if (face.getAxis() == machine.axle()) return Component.translatable("message.trtr.bearing.tap_side", towards());
        east -= TAP_MM * face.getStepX();
        up -= TAP_MM * face.getStepY();
        south -= TAP_MM * face.getStepZ();
        state = state.withOff(offMm());
        sound(SoundEvents.ANVIL_PLACE, 1.6F);
        machine.journalChanged();
        return crooked() ? say("off", towards()) : Component.translatable("message.trtr.bearing.aligned");
    }

    // ---- 该修什么（com.trtr.upkeep.Serviced）

    /** 这副轴承会有的毛病，急的在前。 */
    enum Trouble {
        /** 瓦磨穿、轴掉了下来；齿轮、机架、轴断了一件；抱死；太紧转不动；干了；配得太紧冒过烟；歪了；咯噔响；缺油；开始旷了，往外滴黑油。 */
        THROUGH(Urgency.STOPPED), PART(Urgency.STOPPED), SEIZED(Urgency.STOPPED), STUCK(Urgency.STOPPED), DRY(Urgency.BAD), HOT(Urgency.BAD), CROOKED(Urgency.BAD),
        KNOCKING(Urgency.BAD), OFF(Urgency.SOON), LOW(Urgency.SOON), WEEPING(Urgency.SOON);

        final Urgency urgency;

        Trouble(Urgency urgency) {
            this.urgency = urgency;
        }

        /** 语言键 sign.trtr.bearing.* 的后缀。 */
        String kind() {
            return "bearing." + (this == CROOKED ? "off" : name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /**
     * 此刻有哪些毛病。轴承的好坏只在这里判断：状态行、检修牌、维修工、听棒都从这一列里取。有人拆开着在弄的不算，那是他的事。
     */
    List<Trouble> troubles() {
        List<Trouble> found = new ArrayList<>();
        Fits.Bearing bearing = machine.bearing();
        if (broken() || bearing.fit().play() >= machine.wornOut()) return List.of(Trouble.THROUGH);
        if (open) return List.of();
        if (machine.brokenPart() != null) found.add(Trouble.PART);
        if (bearing.seized()) found.add(Trouble.SEIZED);
        else if (bearing.stuck()) found.add(Trouble.STUCK);
        double dry = oiling().dryness();
        if (dry >= 0.5) found.add(Trouble.DRY);
        if (scorched && bearing.fit().tight() < Fits.EASY) found.add(Trouble.HOT);
        if (crooked()) found.add(offMm() > 2 * Oiling.OFF_SEEN_MM || bearing.smoking() ? Trouble.CROOKED : Trouble.OFF);
        if (machine.bearingFeel().equals("knocking")) found.add(Trouble.KNOCKING);
        if (dry > 0 && dry < 0.5) found.add(Trouble.LOW);
        // The oil turns black and weeps out, and a rod on the housing hears the first knocks.
        if (!found.contains(Trouble.KNOCKING) && machine.wornShare() > WEEPS) found.add(Trouble.WEEPING);
        found.sort(Comparator.naturalOrder());
        return found;
    }

    /** 配得太紧，转起来冒过烟：停下来凉了，瓦上烤焦的油印还在，锉过才算完。 */
    private boolean scorched;

    void scorch() {
        if (machine.bearing().fit().tight() < Fits.EASY) scorched = true;
    }

    /** 最急的那一处怎么修。油底壳里的油归发动机自己说。 */
    @Nullable
    Fault due() {
        List<Trouble> troubles = troubles();
        for (Trouble trouble : troubles) {
            Fault fault = switch (trouble) {
                case THROUGH, KNOCKING, WEEPING -> shell(trouble);
                // Nothing to be done where it stands: it has to be taken to pieces, and another part made.
                case PART -> Fault.of(machine, "part." + machine.brokenPart().name().toLowerCase(java.util.Locale.ROOT), "rebuild", trouble.urgency, first(), 0, List.of(), null);
                case SEIZED, STUCK, HOT -> Fault.of(machine, trouble.kind(), "file", trouble.urgency, first(), 200,
                        List.of(new Spare(FitModule::isFile, new ItemStack(com.trtr.forge.ToolKind.FILE.tool()), 1)),
                        who -> Mender.until(() -> machine.bearing().fit().tight() >= Fits.EASY && !machine.bearing().seized(), () -> who.click(machine.getBlockPos(), FitModule::isFile)));
                case CROOKED, OFF -> Fault.of(machine, trouble.kind(), "true", trouble.urgency, first(), 200, List.of(Upkeep.hammer()), this::trueUp);
                case DRY, LOW -> !Double.isNaN(machine.sump()) ? null
                        : Fault.of(machine, trouble.kind(), Upkeep.OILING, trouble.urgency, Fault.First.NOTHING, 40, List.of(Upkeep.grease()), who -> who.click(machine.getBlockPos(), Upkeep.OIL));
            };
            if (fault != null) return fault;
        }
        return null;
    }

    private Fault.First first() {
        return machine.speed() > 0 ? Fault.First.STOP : Fault.First.NOTHING;
    }

    /** 拆开，换瓦，找正，上油：四步要的东西一次备齐。轴磨细了的，仓库里标准的瓦装上去还是旷，不算备件，要写明白是哪一种。 */
    private Fault shell(Trouble trouble) {
        List<ItemStack> parts = Assembly.parts(machine);
        Predicate<ItemStack> shell = stack -> stack.is(SHELLS) ? FitModule.betters(machine, stack) : parts.isEmpty() && fits(stack);
        ItemStack sample = new ItemStack(IronworksModule.TURNED_BUSHING.get());
        for (ItemStack cheap : List.of(new ItemStack(PowerModule.WOODEN_GEAR.get()), new ItemStack(Items.OAK_PLANKS))) if (make() == Oiling.Make.WOOD && shell.test(cheap)) sample = cheap;
        boolean thin = Assembly.thinShaft(parts, machine.bearing().thinned()) > com.trtr.process.MachineTools.TOLERANCE / 2;
        return opened(trouble.kind(), thin ? "shell_full" : "shell", trouble.urgency, new Spare(shell, sample, Assembly.bushings(parts)));
    }

    /** 齿磨薄了：拆开，换一只齿轮，找正，上油。木齿是一只只镶上去的，水车匠年年都要换。 */
    Fault recog() {
        return opened("gears.thin", "gears", Urgency.BAD, Upkeep.just(PowerModule.WOODEN_GEAR.get(), 1));
    }

    private Fault opened(String kind, String job, Urgency urgency, Spare part) {
        return Fault.of(machine, kind, job, urgency, first(), 500, List.of(part, Upkeep.hammer(), Upkeep.grease()), who -> {
            Mender.until(() -> open, () -> tap(who));
            who.click(machine.getBlockPos(), part.part());
            trueUp(who);
            who.click(machine.getBlockPos(), Upkeep.OIL);
        });
    }

    /** 轴往哪一侧偏得看得出来；正着的是 null。 */
    @Nullable
    private Direction leaning() {
        for (Direction side : Direction.values()) if (off(side) >= Oiling.OFF_SEEN_MM) return side;
        return null;
    }

    /** 拿锤子敲一下：歪着的往正里敲，正着的就是拆开。 */
    private void tap(Mender who) {
        Direction side = leaning();
        who.click(machine.getBlockPos(), side == null ? Direction.UP : side, Journal::isHammer, null, false);
    }

    private void trueUp(Mender who) {
        Mender.until(() -> open || leaning() == null, () -> tap(who));
    }

    // ---- 滴油杯（DripOilerBlockEntity）

    /** 油少了两成，滴油杯就补满它。拆开着的、泡在油底壳里的不用。返回滴进去多少。 */
    double dripped(double mb, boolean mineral) {
        double before = state.oilMb();
        if (open || !Double.isNaN(machine.sump()) || before > 0.8 * Oiling.OIL_MB) return 0;
        oil(List.of(this), mb, mineral);
        return state.oilMb() - before;
    }

    /** 滴油杯管不管得着它。 */
    boolean oiledByHand() {
        return !open && Double.isNaN(machine.sump());
    }

    private void sound(SoundEvent sound, float pitch) {
        machine.getLevel().playSound(null, machine.getBlockPos(), sound, SoundSource.BLOCKS, 0.5F, pitch);
    }

    // ---- 存盘

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (state.equals(Oiling.State.FRESH) && !open && !scorched && shell.isEmpty()) return;
        CompoundTag own = new CompoundTag();
        own.putDouble("oil", state.oilMb());
        own.putBoolean("mineral", state.mineral());
        own.putBoolean("rolling", state.rolling());
        own.putDouble("east", east);
        own.putDouble("up", up);
        own.putDouble("south", south);
        own.putBoolean("open", open);
        if (scorched) own.putBoolean("scorched", true);
        if (!shell.isEmpty()) own.put("shell", shell.save(registries));
        tag.put("oiling", own);
    }

    /** 从前的机器没有这一项，当成刚抹好牛油的；点过油的（oiled_until）是满满一池机油。 */
    void load(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag own = tag.getCompound("oiling");
        open = own.getBoolean("open");
        scorched = own.getBoolean("scorched");
        east = own.getDouble("east");
        up = own.getDouble("up");
        south = own.getDouble("south");
        shell = own.contains("shell") ? ItemStack.parseOptional(registries, own.getCompound("shell")) : ItemStack.EMPTY;
        state = tag.contains("oiling") ? new Oiling.State(own.getDouble("oil"), own.getBoolean("mineral"), offMm(), own.getBoolean("rolling")) : Oiling.State.FRESH;
        if (tag.contains("oiled_until")) state = state.withOil(Oiling.OIL_MB, true);
        savedOil = state.oilMb();
    }

    // ---- 带在物品上

    /**
     * 用过的机器拆下来是什么样。数都取整，差不多的两台还能叠在一起；还新的、油还多的不带。
     *
     * @param play  瓦磨掉了十分之几；记着用料的机器，松紧另带着（com.trtr.fit），这里是 0
     * @param oil   油还有四分之几
     * @param shell 换上去的瓦
     * @param own   机器自己别处磨掉了十分之几：齿、填料
     */
    public record Worn(int play, int oil, boolean mineral, boolean rolling, boolean open, ItemContainerContents shell, java.util.Map<String, Integer> own) {
        private static final int TENTHS = 10, QUARTERS = 4;
        public static final Codec<Worn> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, TENTHS).fieldOf("play").forGetter(Worn::play),
                Codec.intRange(0, QUARTERS).fieldOf("oil").forGetter(Worn::oil),
                Codec.BOOL.optionalFieldOf("mineral", false).forGetter(Worn::mineral),
                Codec.BOOL.optionalFieldOf("rolling", false).forGetter(Worn::rolling),
                Codec.BOOL.optionalFieldOf("open", false).forGetter(Worn::open),
                ItemContainerContents.CODEC.optionalFieldOf("shell", ItemContainerContents.EMPTY).forGetter(Worn::shell),
                Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("own", java.util.Map.of()).forGetter(Worn::own)).apply(instance, Worn::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Worn> STREAM_CODEC = ByteBufCodecs.fromCodecWithRegistries(CODEC);

        /** 物品提示：看一眼就知道的毛病。 */
        List<Component> describe() {
            List<Component> lines = new ArrayList<>();
            String state = open ? play >= TENTHS ? "worn_through" : "without" : play >= 7 ? "bad" : play >= 3 ? "loose" : null;
            if (state != null) lines.add(Component.translatable("tooltip.trtr.bearing." + state).withStyle(ChatFormatting.GRAY));
            if (!open && oil == 0) lines.add(Component.translatable("tooltip.trtr.bearing.dry").withStyle(ChatFormatting.GRAY));
            own.forEach((what, tenths) -> {
                if (tenths >= 3) lines.add(Component.translatable("tooltip.trtr.worn." + what).withStyle(ChatFormatting.GRAY));
            });
            return lines;
        }
    }

    /** 拆下来带走的样子；和新的没什么两样的返回 null。 */
    @Nullable
    Worn worn() {
        int play = machine.recorded() ? 0 : (int) Math.round(machine.wornShare() * Worn.TENTHS);
        int oil = (int) Math.round(state.oilMb() / Oiling.OIL_MB * Worn.QUARTERS);
        java.util.Map<String, Integer> own = new java.util.TreeMap<>();
        machine.ownWear((what, share) -> {
            if (share >= 0.05) own.put(what, (int) Math.round(share * Worn.TENTHS));
        });
        if (play == 0 && oil > Worn.QUARTERS / 2 && !open && shell.isEmpty() && !state.rolling() && own.isEmpty()) return null;
        return new Worn(play, oil, state.mineral(), state.rolling(), open,
                shell.isEmpty() ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(List.of(shell)), java.util.Map.copyOf(own));
    }

    void restore(Worn worn) {
        worn.own().forEach((what, tenths) -> machine.wornOwn(what, tenths / (double) Worn.TENTHS));
        shell = worn.shell().copyOne();
        open = worn.open();
        state = new Oiling.State(Oiling.OIL_MB * worn.oil() / Worn.QUARTERS, worn.mineral(), 0, worn.rolling());
        savedOil = state.oilMb();
        if (!machine.recorded()) {
            Fits.Bearing began = plain();
            double gap = began.fit().gap() + (machine.wornOut() - Fits.CLEARANCE) * worn.play() / Worn.TENTHS;
            machine.refit(new Fits.Bearing(new Fits.Running(gap, began.fit().form()), 0, began.hardness(), AIR_K));
        }
        machine.journalChanged();
    }
}
