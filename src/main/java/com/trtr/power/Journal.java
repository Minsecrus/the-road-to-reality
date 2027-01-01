package com.trtr.power;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.engine.EngineModule;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.item.HammerItem;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.Bearing;
import com.trtr.process.Wear;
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
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 一台机器的轴承（docs/018 磨损与检修）：磨了多少、还有多少油、轴正不正、装着什么瓦、是不是拆开着。规则在
 * {@link Bearing}，这里管看得见听得见的样子，和人动手的那几步：浇油、拆开、换瓦、找正。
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
    /** 比周围热这么多，手放上去烫得缩回来；再热就冒烟。 */
    private static final double TOO_HOT_TO_TOUCH = 40, SMOKES = 110;
    /** 没有玩家在场（工人、测试）时够得着多远，格。 */
    private static final double REACH = 4.5;

    private final MechanicalBlockEntity machine;
    private Bearing.State state = Bearing.State.FRESH;
    private Bearing.State saved = Bearing.State.FRESH;
    /** 换上去的瓦；空的是出厂的那副。 */
    private ItemStack shell = ItemStack.EMPTY;
    private Bearing.Shell made = Bearing.Shell.STOCK;
    /** 拆开着，或者磨穿了、轴掉了下来：这一截不传动。 */
    private boolean open;
    /** 轴线往东、往上、往南各偏了多少毫米。 */
    private double east, up, south;

    Journal(MechanicalBlockEntity machine) {
        this.machine = machine;
    }

    public Bearing.Make make() {
        return machine.getBlockState().is(BlockTags.MINEABLE_WITH_AXE) ? Bearing.Make.WOOD : Bearing.Make.METAL;
    }

    public Bearing.State state() {
        return state;
    }

    public ItemStack shell() {
        return shell;
    }

    public boolean open() {
        return open;
    }

    /** 磨掉了几成；1 是磨穿。 */
    public double share() {
        return state.share(make());
    }

    public Wear.Stage stage() {
        return Wear.stage(share());
    }

    public double friction() {
        return Bearing.friction(state, make(), made);
    }

    /** 轴在瓦里晃，泵和气缸就从缝里漏：送出去的还剩几成。松动以前不漏，磨穿时漏掉一半。 */
    public double tight() {
        return 1 - 0.5 * Math.clamp((share() - Wear.LOOSE_FROM) / (1 - Wear.LOOSE_FROM), 0, 1);
    }

    /** 比周围热几度。 */
    private double warming(boolean loaded) {
        return Bearing.warming(state, make(), made, machine.speed(), loaded);
    }

    // ---- 每秒

    /** 以此刻的转速转了一秒。loaded：在出力或吃力。磨穿了返回 true，这一截从此断开。 */
    boolean second(boolean loaded) {
        double speed = machine.speed();
        if (open || speed <= 0) return false;
        state = Bearing.second(state, make(), made, speed, loaded, Heat.AMBIENT_K); // a few degrees of weather do not matter here
        if (Math.abs(state.oilMb() - saved.oilMb()) > 1 || Math.abs(state.play() - saved.play()) > 0.01 * make().limit) {
            saved = state;
            machine.getLevel().blockEntityChanged(machine.getBlockPos());
        }
        if (share() >= 1) {
            fail();
            return true;
        }
        if (machine.getLevel() instanceof ServerLevel server
                && (server.getGameTime() / 20 + machine.getBlockPos().hashCode()) % SIGN_SECONDS == 0) {
            signs(server, loaded);
        }
        return false;
    }

    /** 轴瓦磨穿，轴掉了下来。剩下的瓦和磨下来的屑都还在座子里。 */
    void fail() {
        state = new Bearing.State(make().limit, state.oilMb(), state.mineral(), state.offMm());
        saved = state;
        open = true;
        Level level = machine.getLevel();
        level.playSound(null, machine.getBlockPos(), SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.7F, 0.5F);
        machine.journalChanged();
    }

    private void signs(ServerLevel level, boolean loaded) {
        BlockPos pos = machine.getBlockPos();
        double dry = state.dryness(), hot = warming(loaded);
        if (dry > 0) {
            cry(level, SoundEvents.ARMOR_STAND_HIT, (float) (0.2 + 0.4 * dry), 1.9F);
        } else if (stage() != Wear.Stage.SOUND) {
            cry(level, make() == Bearing.Make.WOOD ? SoundEvents.WOOD_HIT : SoundEvents.CHAIN_HIT, stage() == Wear.Stage.BAD ? 0.9F : 0.45F, 0.6F);
        } else if (state.offMm() > 2 * Bearing.OFF_SEEN_MM) {
            cry(level, SoundEvents.MINECART_RIDING, 0.12F, 0.7F);
        }
        double x = pos.getX() + 0.5, y = pos.getY() + 0.25, z = pos.getZ() + 0.5;
        if (hot > SMOKES) level.sendParticles(ParticleTypes.SMOKE, x, y + 0.4, z, 3, 0.15, 0.05, 0.15, 0.01);
        // Oil does not stay in a worn bearing: black drops under it.
        if (stage() != Wear.Stage.SOUND && state.oilMb() > 0) level.sendParticles(ParticleTypes.FALLING_OBSIDIAN_TEAR, x, y, z, 2, 0.1, 0, 0.1, 0);
    }

    private void cry(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, machine.getBlockPos(), sound, SoundSource.BLOCKS, volume, pitch);
    }

    // ---- 看得见的毛病

    /** 接在状态行后面的话，一样一句；好好的什么也不说。 */
    List<Component> complaints() {
        List<Component> lines = new ArrayList<>();
        if (open) {
            lines.add(say(share() >= 1 ? "broken" : "open", needs()));
            return lines;
        }
        double dry = state.dryness();
        if (dry >= 0.5) lines.add(say("dry"));
        else if (dry > 0) lines.add(say("low"));
        if (stage() != Wear.Stage.SOUND) lines.add(say(stage() == Wear.Stage.BAD ? "bad" : "loose"));
        if (machine.speed() > 0) {
            double hot = warming(machine.lastResult().torque() != 0);
            if (hot > SMOKES) lines.add(say("smoking"));
            else if (hot > TOO_HOT_TO_TOUCH) lines.add(say("hot"));
        }
        if (state.offMm() >= Bearing.OFF_SEEN_MM) lines.add(say("off", towards()));
        return lines;
    }

    private static MutableComponent say(String key, Object... args) {
        return Component.translatable("sense.trtr.bearing." + key, args);
    }

    private Component needs() {
        return say("needs." + (machine.getBlockState().getBlock() instanceof GearboxBlock ? "gear" : make() == Bearing.Make.WOOD ? "wood" : "metal"));
    }

    /** 粉笔抵着转一圈，哪一侧蹭出印子，轴就偏向哪一侧。 */
    private Component towards() {
        MutableComponent words = Component.empty();
        for (Direction side : Direction.values()) {
            if (off(side) < Bearing.OFF_SEEN_MM) continue;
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

    /** 这件东西合不合这副轴承：木机器换一块硬木，齿轮箱换一只木齿轮，铁机器换铜套或滚动轴承。 */
    public boolean fits(ItemStack held) {
        if (machine.getBlockState().getBlock() instanceof GearboxBlock) return held.is(PowerModule.WOODEN_GEAR.get());
        return make() == Bearing.Make.WOOD ? held.is(ItemTags.PLANKS) : held.is(SHELLS);
    }

    /** 拿着它右键，是不是来伺候轴承的。客户端也问，所以木板只在拆开以后才算，平时照样能贴着机器放。 */
    boolean serves(ItemStack held) {
        return held.is(EngineModule.LUBRICANTS) || isHammer(held) || open && fits(held) || held.is(SHELLS) && make() == Bearing.Make.METAL;
    }

    /** 服务端：把手里的东西用上去。face 是点着的那一面。 */
    Component service(Player player, ItemStack held, Direction face) {
        if (held.is(EngineModule.LUBRICANTS)) return grease(player, held);
        if (machine.speed() > 0) return Component.translatable("message.trtr.bearing.stop_first");
        if (isHammer(held)) {
            if (open) return say(share() >= 1 ? "broken" : "open", needs());
            if (state.offMm() >= Bearing.OFF_SEEN_MM) return tap(face);
            if (stage() == Wear.Stage.SOUND) return Component.translatable("message.trtr.bearing.sound");
            takeOut(player);
            return Component.translatable("message.trtr.bearing.opened", needs());
        }
        if (!open) return Component.translatable("message.trtr.bearing.open_first");
        fit(player, held.split(1));
        return Component.translatable("message.trtr.bearing.fitted", towards());
    }

    private Component grease(Player player, ItemStack held) {
        if (open) return say(share() >= 1 ? "broken" : "open", needs());
        List<Journal> near = within(player);
        if (near.stream().allMatch(one -> one.state.oilMb() > Bearing.OIL_MB / 2)) return Component.translatable("message.trtr.bearing.oiled_enough");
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
                        && other.journal() != null && !other.journal().open) near.add(other.journal());
            }
        }
        near.sort(Comparator.comparingDouble(one -> one.state.oilMb()));
        if (!open) near.addFirst(this);
        return near;
    }

    private static List<Journal> oil(List<Journal> near, double mb, boolean mineral) {
        List<Journal> served = new ArrayList<>();
        for (Journal one : near) {
            double poured = Math.min(mb, Bearing.OIL_MB - one.state.oilMb());
            if (poured < 1) continue;
            mb -= poured;
            double kept = one.state.mineral() == mineral ? one.state.oilMb() + poured : poured;
            boolean now = kept >= (one.state.oilMb() + poured) / 2 == mineral;
            one.state = new Bearing.State(one.state.play(), one.state.oilMb() + poured, now, one.state.offMm());
            one.machine.journalChanged();
            served.add(one);
        }
        return served;
    }

    /** 抹好油，按最多 mb 毫升的矿物油算（旧存档里点过油的，和布景）。 */
    void oiled(boolean mineral) {
        state = new Bearing.State(state.play(), Bearing.OIL_MB, mineral, state.offMm());
    }

    /** 拆开，取出旧瓦。磨下来的屑和剩下的那一圈一起收进手里；木瓦只剩碎屑。 */
    private void takeOut(Player player) {
        open = true;
        remains().forEach(piece -> KnappingMenu.give(player, piece));
        shell = ItemStack.EMPTY;
        made = Bearing.Shell.STOCK;
        sound(make() == Bearing.Make.WOOD ? SoundEvents.WOOD_BREAK : SoundEvents.SMITHING_TABLE_USE, 0.8F);
        machine.journalChanged();
    }

    /** 换下来的瓦和屑，合起来就是装上去的那么多金属。出厂的那副算在机器自己身上，拆机器时一起还。 */
    private List<ItemStack> remains() {
        if (shell.isEmpty() || make() == Bearing.Make.WOOD) return List.of();
        Mixture metal = Compositions.of(shell);
        return metal.isEmpty() ? List.of() : List.of(IronworksModule.chips(metal));
    }

    /** 装上新瓦，扣好盖。轴还没正，油也还没上。 */
    private void fit(@Nullable Player player, ItemStack part) {
        if (player != null) remains().forEach(piece -> KnappingMenu.give(player, piece));
        shell = part;
        made = shellOf(part);
        open = false;
        Direction.Axis axis = machine.axle();
        RandomSource random = machine.getLevel().random;
        east = axis == Direction.Axis.X ? 0 : knocked(random);
        up = axis == Direction.Axis.Y ? 0 : knocked(random);
        south = axis == Direction.Axis.Z ? 0 : knocked(random);
        state = new Bearing.State(Math.min(Fits.slackMm(part) / 1000, 0.5 * make().limit), 0, false, offMm());
        sound(SoundEvents.SMITHING_TABLE_USE, 0.7F);
        machine.journalChanged();
    }

    private static double knocked(RandomSource random) {
        return (random.nextBoolean() ? 1 : -1) * (OFF_LEAST_MM + (OFF_MOST_MM - OFF_LEAST_MM) * random.nextDouble());
    }

    private double offMm() {
        return Math.sqrt(east * east + up * up + south * south);
    }

    private Bearing.Shell shellOf(ItemStack part) {
        if (part.isEmpty() || make() == Bearing.Make.WOOD) return Bearing.Shell.STOCK;
        return new Bearing.Shell(Wear.hardness(Compositions.of(part)), part.is(ROLLING));
    }

    /** 找正：敲哪一面，轴承座就往对面挪一点。敲过了头要从对面敲回来。 */
    private Component tap(Direction face) {
        if (face.getAxis() == machine.axle()) return Component.translatable("message.trtr.bearing.tap_side", towards());
        east -= TAP_MM * face.getStepX();
        up -= TAP_MM * face.getStepY();
        south -= TAP_MM * face.getStepZ();
        state = new Bearing.State(state.play(), state.oilMb(), state.mineral(), offMm());
        sound(SoundEvents.ANVIL_PLACE, 1.6F);
        machine.journalChanged();
        boolean true_ = Direction.stream().allMatch(side -> off(side) < Bearing.OFF_SEEN_MM);
        return true_ ? Component.translatable("message.trtr.bearing.aligned") : say("off", towards());
    }

    private void sound(SoundEvent sound, float pitch) {
        machine.getLevel().playSound(null, machine.getBlockPos(), sound, SoundSource.BLOCKS, 0.5F, pitch);
    }

    // ---- 存盘

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (state.equals(Bearing.State.FRESH) && !open && shell.isEmpty()) return;
        CompoundTag own = new CompoundTag();
        own.putDouble("play", state.play());
        own.putDouble("oil", state.oilMb());
        own.putBoolean("mineral", state.mineral());
        own.putDouble("east", east);
        own.putDouble("up", up);
        own.putDouble("south", south);
        own.putBoolean("open", open);
        if (!shell.isEmpty()) own.put("shell", shell.save(registries));
        tag.put("bearing", own);
    }

    /** 从前的机器没有这一项，当成刚抹好牛油的；点过油的（oiled_until）是满满一池机油。 */
    void load(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag own = tag.getCompound("bearing");
        open = own.getBoolean("open");
        east = own.getDouble("east");
        up = own.getDouble("up");
        south = own.getDouble("south");
        shell = own.contains("shell") ? ItemStack.parseOptional(registries, own.getCompound("shell")) : ItemStack.EMPTY;
        made = shellOf(shell);
        state = tag.contains("bearing") ? new Bearing.State(own.getDouble("play"), own.getDouble("oil"), own.getBoolean("mineral"), offMm())
                : Bearing.State.FRESH;
        if (tag.contains("oiled_until")) oiled(true);
        saved = state;
    }

    // ---- 带在物品上

    /**
     * 用过的机器拆下来是什么样。数都取整，差不多的两台还能叠在一起；还新的、油还多的不带。
     *
     * @param play  瓦磨掉了十分之几
     * @param oil   油还有四分之几
     * @param shell 换上去的瓦
     */
    public record Worn(int play, int oil, boolean mineral, boolean open, ItemContainerContents shell) {
        private static final int TENTHS = 10, QUARTERS = 4;
        public static final Codec<Worn> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.intRange(0, TENTHS).fieldOf("play").forGetter(Worn::play),
                Codec.intRange(0, QUARTERS).fieldOf("oil").forGetter(Worn::oil),
                Codec.BOOL.optionalFieldOf("mineral", false).forGetter(Worn::mineral),
                Codec.BOOL.optionalFieldOf("open", false).forGetter(Worn::open),
                ItemContainerContents.CODEC.optionalFieldOf("shell", ItemContainerContents.EMPTY).forGetter(Worn::shell)).apply(instance, Worn::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Worn> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Worn::play, ByteBufCodecs.VAR_INT, Worn::oil, ByteBufCodecs.BOOL, Worn::mineral,
                ByteBufCodecs.BOOL, Worn::open, ItemContainerContents.STREAM_CODEC, Worn::shell, Worn::new);

        /** 物品提示：看一眼就知道的毛病。 */
        List<Component> describe() {
            List<Component> lines = new ArrayList<>();
            String state = open ? play >= TENTHS ? "worn_through" : "without" : switch (Wear.stage((double) play / TENTHS)) {
                case SOUND -> null;
                case LOOSE -> "loose";
                default -> "bad";
            };
            if (state != null) lines.add(Component.translatable("tooltip.trtr.bearing." + state).withStyle(ChatFormatting.GRAY));
            if (!open && oil == 0) lines.add(Component.translatable("tooltip.trtr.bearing.dry").withStyle(ChatFormatting.GRAY));
            return lines;
        }
    }

    /** 拆下来带走的样子；和新的没什么两样的返回 null。 */
    @Nullable
    Worn worn() {
        int play = (int) Math.round(share() * Worn.TENTHS), oil = (int) Math.round(state.oilMb() / Bearing.OIL_MB * Worn.QUARTERS);
        if (play == 0 && oil > Worn.QUARTERS / 2 && !open && shell.isEmpty()) return null;
        return new Worn(Math.min(play, Worn.TENTHS), oil, state.mineral(), open,
                shell.isEmpty() ? ItemContainerContents.EMPTY : ItemContainerContents.fromItems(List.of(shell)));
    }

    void restore(Worn worn) {
        shell = worn.shell().copyOne();
        made = shellOf(shell);
        open = worn.open();
        state = new Bearing.State(make().limit * worn.play() / Worn.TENTHS, Bearing.OIL_MB * worn.oil() / Worn.QUARTERS, worn.mineral(), 0);
        saved = state;
        machine.journalChanged();
    }
}
