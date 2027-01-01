package com.trtr.power;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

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
import com.trtr.fit.Serviced;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.item.HammerItem;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.Fits;
import com.trtr.process.Oiling;
import com.trtr.process.Vibration;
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
import net.minecraft.world.InteractionHand;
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
    /** 一件牛油、植物油抹得开多少，mL；和加进发动机的是同一件东西。 */
    private static final double GREASE_MB = 250;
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

    /** 接在状态行后面的话，一样一句；好好的什么也不说。松紧由 {@link MechanicalBlockEntity#bearingFeel} 说。 */
    List<Component> complaints() {
        List<Component> lines = new ArrayList<>();
        if (open) {
            lines.add(opened());
            return lines;
        }
        double dry = oiling().dryness();
        if (dry >= 0.5) lines.add(say("dry"));
        else if (dry > 0) lines.add(say("low"));
        if (crooked()) lines.add(say("off", towards()));
        return lines;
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

    static boolean isHammer(ItemStack stack) {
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
        int served = oil(near, GREASE_MB, false).size();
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

    // ---- 该修什么（com.trtr.fit.Serviced）

    /** 旷到这个份上，油发黑往外滴，贴着棒子听得出咯噔。 */
    private boolean loosening() {
        return machine.wornShare() > WEEPS && machine.vibration().level(Vibration.Sound.KNOCK) >= Vibration.AUDIBLE;
    }

    /** 这副轴承最该做的一步；有人拆开着在弄的、好好的返回 null。 */
    @Nullable
    Serviced.Repair due() {
        if (open && !broken()) return null;
        boolean through = broken() || machine.bearing().fit().play() >= machine.wornOut();
        if (through) return shell("broken", Serviced.Urgency.STOPPED);
        if (machine.bearingStuck()) return file(machine.bearing().seized() ? "seized" : "stuck", Serviced.Urgency.STOPPED);
        double dry = oiling().dryness();
        if (dry >= 0.5) return grease("dry", Serviced.Urgency.BAD);
        // It smokes with oil in it: either it was fitted too tight or the shaft is being bent round and round.
        boolean hot = machine.bearing().smoking();
        if (hot && machine.bearing().fit().tight() < Fits.EASY) return file("hot", Serviced.Urgency.BAD);
        if (crooked()) return Serviced.Repair.bare(hot ? "hot" : "off", "true", hot || offMm() > 2 * Oiling.OFF_SEEN_MM ? Serviced.Urgency.BAD : Serviced.Urgency.SOON, Serviced.First.STOP, hands -> trueUp());
        if (machine.bearingFeel().equals("knocking")) return shell("knocking", Serviced.Urgency.BAD);
        if (dry > 0) return grease("low", Serviced.Urgency.SOON);
        return loosening() ? shell("weeping", Serviced.Urgency.SOON) : null;
    }

    private Serviced.Repair shell(String sign, Serviced.Urgency urgency) {
        List<ItemStack> parts = Assembly.parts(machine);
        ItemStack sample = new ItemStack(!parts.isEmpty() || make() == Oiling.Make.METAL ? IronworksModule.TURNED_BUSHING.get()
                : machine.getBlockState().getBlock() instanceof GearboxBlock ? PowerModule.WOODEN_GEAR.get() : Items.OAK_PLANKS);
        return Serviced.Repair.of(sign, "shell", urgency, Serviced.First.STOP, stack -> Parts.feature(stack) == Parts.Feature.SEAT ? FitModule.betters(machine, stack) : parts.isEmpty() && fits(stack),
                sample, parts.isEmpty() ? 1 : Assembly.bushings(parts), this::renew);
    }

    private Serviced.Repair file(String sign, Serviced.Urgency urgency) {
        return Serviced.Repair.of(sign, "file", urgency, Serviced.First.STOP, FitModule::isFile, new ItemStack(com.trtr.forge.ToolKind.FILE.tool()), 1, hands -> {
            if (machine.speed() > 0) return false;
            while (machine.bearing().fit().tight() < Fits.EASY || machine.bearing().seized()) {
                ItemStack file = hands.getMainHandItem();
                if (!FitModule.isFile(file)) return false; // worn out on the way
                double before = machine.bearing().fit().gap();
                FitModule.mend(machine, hands, InteractionHand.MAIN_HAND, file);
                if (machine.bearing().fit().gap() == before && machine.bearing().seized()) return false;
                if (machine.bearing().fit().gap() == before) break;
            }
            return !machine.bearingStuck();
        });
    }

    private Serviced.Repair grease(String sign, Serviced.Urgency urgency) {
        return Serviced.Repair.of(sign, "oil", urgency, Serviced.First.NOTHING, stack -> stack.is(EngineModule.LUBRICANTS), new ItemStack(com.trtr.life.LifeModule.TALLOW.get()), 1, hands -> {
            double before = state.oilMb();
            grease(hands, hands.getMainHandItem());
            return state.oilMb() > before;
        });
    }

    /** 拆开，换上主手里的瓦，扣上，找正。油还没上：再问一次就是上油。 */
    private boolean renew(Player hands) {
        if (machine.speed() > 0) return false;
        boolean was = open;
        open = true;
        ItemStack held = hands.getMainHandItem();
        if (Parts.feature(held) != Parts.Feature.SEAT || FitModule.mend(machine, hands, InteractionHand.MAIN_HAND, held) == null) {
            if (machine.recorded() || !fits(held)) {
                open = was;
                return false;
            }
            service(hands, held, Direction.UP);
        }
        if (open) {
            open = was; // it would not go in: as it was
            return false;
        }
        machine.journalChanged();
        return trueUp();
    }

    /** 一下一下敲正。 */
    private boolean trueUp() {
        if (machine.speed() > 0 || open) return false;
        for (Direction side : Direction.values()) while (off(side) >= Oiling.OFF_SEEN_MM) tap(side);
        return !crooked();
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
        if (state.equals(Oiling.State.FRESH) && !open && shell.isEmpty()) return;
        CompoundTag own = new CompoundTag();
        own.putDouble("oil", state.oilMb());
        own.putBoolean("mineral", state.mineral());
        own.putBoolean("rolling", state.rolling());
        own.putDouble("east", east);
        own.putDouble("up", up);
        own.putDouble("south", south);
        own.putBoolean("open", open);
        if (!shell.isEmpty()) own.put("shell", shell.save(registries));
        tag.put("oiling", own);
    }

    /** 从前的机器没有这一项，当成刚抹好牛油的；点过油的（oiled_until）是满满一池机油。 */
    void load(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag own = tag.getCompound("oiling");
        open = own.getBoolean("open");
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
     */
    public record Worn(int play, int oil, boolean mineral, boolean rolling, boolean open, ItemContainerContents shell) {
        private static final int TENTHS = 10, QUARTERS = 4;
        public static final Codec<Worn> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, TENTHS).fieldOf("play").forGetter(Worn::play),
                Codec.intRange(0, QUARTERS).fieldOf("oil").forGetter(Worn::oil),
                Codec.BOOL.optionalFieldOf("mineral", false).forGetter(Worn::mineral),
                Codec.BOOL.optionalFieldOf("rolling", false).forGetter(Worn::rolling),
                Codec.BOOL.optionalFieldOf("open", false).forGetter(Worn::open),
                ItemContainerContents.CODEC.optionalFieldOf("shell", ItemContainerContents.EMPTY).forGetter(Worn::shell)).apply(instance, Worn::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Worn> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Worn::play, ByteBufCodecs.VAR_INT, Worn::oil, ByteBufCodecs.BOOL, Worn::mineral,
                ByteBufCodecs.BOOL, Worn::rolling, ByteBufCodecs.BOOL, Worn::open, ItemContainerContents.STREAM_CODEC, Worn::shell, Worn::new);

        /** 物品提示：看一眼就知道的毛病。 */
        List<Component> describe() {
            List<Component> lines = new ArrayList<>();
            String state = open ? play >= TENTHS ? "worn_through" : "without" : play >= 7 ? "bad" : play >= 3 ? "loose" : null;
            if (state != null) lines.add(Component.translatable("tooltip.trtr.bearing." + state).withStyle(ChatFormatting.GRAY));
            if (!open && oil == 0) lines.add(Component.translatable("tooltip.trtr.bearing.dry").withStyle(ChatFormatting.GRAY));
            return lines;
        }
    }

    /** 拆下来带走的样子；和新的没什么两样的返回 null。 */
    @Nullable
    Worn worn() {
        int play = machine.recorded() ? 0 : (int) Math.round(machine.wornShare() * Worn.TENTHS);
        int oil = (int) Math.round(state.oilMb() / Oiling.OIL_MB * Worn.QUARTERS);
        if (play == 0 && oil > Worn.QUARTERS / 2 && !open && shell.isEmpty() && !state.rolling()) return null;
        return new Worn(play, oil, state.mineral(), state.rolling(), open,
                shell.isEmpty() ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(List.of(shell)));
    }

    void restore(Worn worn) {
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
