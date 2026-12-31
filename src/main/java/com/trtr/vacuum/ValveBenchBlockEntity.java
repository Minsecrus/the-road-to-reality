package com.trtr.vacuum;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlock;
import com.trtr.fluid.GasReceiver;
import com.trtr.lime.Glassware;
import com.trtr.lime.LimeModule;
import com.trtr.process.GlassRules;
import com.trtr.synthesis.GasRouting;
import com.trtr.vacuum.VacuumRules.Getter;
import com.trtr.vacuum.ValveRules.Anode;
import com.trtr.vacuum.ValveRules.Cathode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 制管台：煤气火焰和一套模子，一步一步把管子装起来。
 *
 * <pre>
 * 芯柱   玻璃管 + 封接丝，空手右键在火焰里压成；拿去退火
 * 装架   架上退过火的芯柱，从里往外：阴极 → 栅极（二极管不装）→ 阳极 → 消气剂（可不装）
 * 封壳   套上烧瓶，火焰封口，成一只没抽气的毛坯
 * </pre>
 *
 * 潜行空手右键调刚装上那件的尺寸。空手右键拆下最后一件。
 */
public class ValveBenchBlockEntity extends BlockEntity implements ElectricBlock.Handler, GasReceiver {
    /** 封一次口、压一根芯柱用的煤气，mol。 */
    public static final double FLAME_MOL = 0.5;
    private static final double GAS_CAPACITY = 20;

    /** 台上的活；只有玻璃管时 lead 是空串。 */
    @Nullable
    private ValveBuild draft;
    /** 台上的是压好的芯柱，不是还没压的玻璃管。 */
    private boolean mounted;
    private final List<ItemStack> parts = new ArrayList<>();
    private double flame;
    /** 上一只封好的管子：居民照着它做。 */
    @Nullable
    private ValveBuild pattern;

    public ValveBenchBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.VALVE_BENCH_ENTITY.get(), pos, state);
    }

    @Nullable
    public ValveBuild draft() { return draft; }
    public boolean mounted() { return mounted; }
    @Nullable
    public ValveBuild pattern() { return pattern; }
    public double flame() { return flame; }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double fuel = VacuumChemistry.fuel(gas), room = GAS_CAPACITY - flame;
        // Air mixed into the gas would strike back into the pipe.
        if (GasRouting.busy(this) || fuel < 0.4 * gas.totalMoles() || fuel <= 0 || room <= 1e-6) return gas;
        double share = Math.min(1, room / fuel);
        flame += fuel * share;
        setChanged();
        return gas.scaled(1 - share);
    }

    /** 点一次火；没气返回 false。 */
    private boolean burn(Player player) {
        if (flame < FLAME_MOL) {
            say(player, Component.translatable("message.trtr.valve_bench.no_gas"));
            return false;
        }
        flame -= FLAME_MOL;
        level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.4F, 1.6F);
        return true;
    }

    private static void say(Player player, Component text) {
        player.displayClientMessage(text, true);
    }

    private static String glass(ItemStack ware) {
        Mixture glass = Glassware.glassOf(ware);
        return glass == null ? GlassRules.GlassType.SODA_LIME.key() : GlassRules.type(glass).key();
    }

    @Nullable
    private static Cathode cathode(ItemStack stack) {
        if (stack.is(VacuumModule.COATED_CATHODE.get())) return Cathode.OXIDE;
        if (!stack.is(VacuumModule.FINE_WIRE.get())) return null;
        Mixture wire = Compositions.of(stack);
        if (wire.amountOf(com.trtr.chem.SynthesisSubstances.TUNGSTEN) < 0.9 * wire.totalMoles()) return null; // molybdenum sags long before it emits
        return wire.contains(VacuumChemistry.THORIUM_DIOXIDE) ? Cathode.THORIATED : Cathode.TUNGSTEN;
    }

    @Nullable
    private static Anode anode(ItemStack stack) {
        return stack.is(VacuumModule.NICKEL_ANODE.get()) ? Anode.NICKEL : stack.is(VacuumModule.MOLYBDENUM_ANODE.get()) ? Anode.MOLYBDENUM
                : stack.is(VacuumModule.TUNGSTEN_TARGET.get()) ? Anode.TARGET : null;
    }

    @Nullable
    private static Getter getter(ItemStack stack) {
        return stack.is(VacuumModule.MAGNESIUM_GETTER.get()) ? Getter.MAGNESIUM : stack.is(VacuumModule.BARIUM_GETTER.get()) ? Getter.BARIUM : null;
    }

    private static boolean envelope(ItemStack stack) {
        return stack.is(LimeModule.GLASS_FLASK.get()) || stack.is(VacuumModule.SCREEN_FLASK.get());
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(LimeModule.GLASS_TUBE.get()) || held.is(VacuumModule.SEAL_WIRE.get()) || held.is(VacuumModule.VALVE_STEM.get())
                || held.is(VacuumModule.FINE_WIRE.get()) || held.is(VacuumModule.COATED_CATHODE.get()) || anode(held) != null || getter(held) != null
                || envelope(held);
    }

    /** 这件东西此刻装上去成什么；装不上返回 null。 */
    @Nullable
    private ValveBuild fitted(ItemStack held) {
        if (draft == null) {
            if (held.is(LimeModule.GLASS_TUBE.get())) return ValveBuild.stem(glass(held), "", 0, false);
            ValveBuild stem = held.is(VacuumModule.VALVE_STEM.get()) ? held.get(VacuumModule.BUILD.get()) : null;
            return stem == null ? null : stem.withAnnealed(!Glassware.unannealed(held));
        }
        if (!mounted) {
            SealWire wire = held.get(VacuumModule.SEAL.get());
            return wire == null || !draft.lead().isEmpty() ? null : ValveBuild.stem(draft.glass(), wire.metal(), wire.expansion(), false);
        }
        if (draft.cathode() == null) return cathode(held) == null ? null : draft.withCathode(cathode(held), 1);
        if (draft.anode() == null) {
            if (held.is(VacuumModule.FINE_WIRE.get()) && draft.pitch() < 0) return draft.withPitch(2);
            return anode(held) == null ? null : draft.withAnode(anode(held), 1);
        }
        return getter(held) != null && draft.getter() == Getter.NONE ? draft.withGetter(getter(held)) : null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (envelope(held)) {
            sealIn(player, held);
            return;
        }
        ValveBuild next = fitted(held);
        if (next == null) {
            say(player, status());
            return;
        }
        mounted = draft == null ? held.is(VacuumModule.VALVE_STEM.get()) : mounted;
        draft = next;
        parts.add(held.copyWithCount(1));
        held.consume(1, player);
        level.playSound(null, worldPosition, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.6F, 1.6F);
        changed();
        say(player, status());
    }

    private void sealIn(Player player, ItemStack bulb) {
        if (draft == null || !mounted || !draft.complete()) {
            say(player, status());
            return;
        }
        if (Math.abs(ValveRules.glassExpansion(glass(bulb)) - ValveRules.glassExpansion(draft.glass())) > ValveRules.MAX_MISMATCH) {
            say(player, Component.translatable("message.trtr.valve_bench.glass_differs"));
            return;
        }
        if (!burn(player)) return;
        ValveBuild build = draft.withScreen(bulb.is(VacuumModule.SCREEN_FLASK.get()));
        ItemStack blank = new ItemStack(VacuumModule.VALVE_BLANK.get());
        blank.set(VacuumModule.BUILD.get(), build);
        bulb.consume(1, player);
        pattern = build;
        clear();
        KnappingMenu.give(player, blank);
        say(player, Component.translatable("message.trtr.valve_bench.sealed_in", Component.translatable("valve.trtr." + build.kind().key())));
    }

    private void clear() {
        draft = null;
        mounted = false;
        parts.clear();
        changed();
    }

    @Override
    public void useEmpty(Player player) {
        if (draft == null) {
            say(player, status());
        } else if (player.isShiftKeyDown()) {
            adjust();
            say(player, status());
        } else if (!mounted && !draft.lead().isEmpty()) {
            if (!burn(player)) return;
            ItemStack stem = new ItemStack(VacuumModule.VALVE_STEM.get());
            stem.set(VacuumModule.BUILD.get(), draft.withAnnealed(true)); // the flag on the item says whether it has been annealed yet
            stem.set(LimeModule.UNANNEALED.get(), true);
            clear();
            KnappingMenu.give(player, stem);
            say(player, Component.translatable("message.trtr.valve_bench.stem"));
        } else {
            KnappingMenu.give(player, removeLast());
            say(player, status());
        }
    }

    /** 换刚装上那件的尺寸：灯丝粗细、栅极螺距、阳极远近。 */
    public void adjust() {
        if (draft == null || draft.cathode() == null || draft.getter() != Getter.NONE) return;
        if (draft.anode() != null) draft = draft.withAnode(draft.anode(), (draft.gap() + 1) % ValveRules.ANODE_MM.length);
        else if (draft.pitch() >= 0) draft = draft.withPitch((draft.pitch() + 1) % ValveRules.PITCH_MM.length);
        else draft = draft.withCathode(draft.cathode(), (draft.filament() + 1) % ValveRules.FILAMENT_MM.length);
        changed();
    }

    private ItemStack removeLast() {
        ItemStack last = parts.remove(parts.size() - 1);
        if (parts.isEmpty()) {
            draft = null;
            mounted = false;
        } else if (!mounted) {
            draft = ValveBuild.stem(draft.glass(), "", 0, false);
        } else if (draft.getter() != Getter.NONE) {
            draft = draft.withGetter(Getter.NONE);
        } else if (draft.anode() != null) {
            draft = draft.withAnode(null, 1);
        } else if (draft.pitch() >= 0) {
            draft = draft.withPitch(-1);
        } else {
            draft = draft.withCathode(null, 1);
        }
        changed();
        return last;
    }

    private void changed() {
        setChanged();
        VacuumDeviceBlock.show(this, draft == null ? 0 : !mounted || draft.cathode() == null ? 1 : draft.anode() == null ? 2 : 3);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, value >= 10 ? "%.0f" : "%.1f", value);
    }

    /** 台上装到哪一步、下一件是什么、照现在的尺寸会是多少。 */
    public Component status() {
        if (draft == null) return Component.translatable("message.trtr.valve_bench.empty", number(flame));
        if (!mounted) {
            if (draft.lead().isEmpty()) return Component.translatable("message.trtr.valve_bench.tube", Component.translatable("glass.trtr.type." + draft.glass()));
            return Component.translatable(ValveRules.sealHolds(draft.glass(), draft.expansion(), true) ? "message.trtr.valve_bench.press"
                    : "message.trtr.valve_bench.mismatch", number(ValveRules.glassExpansion(draft.glass())), number(draft.expansion()));
        }
        if (draft.cathode() == null) return Component.translatable("message.trtr.valve_bench.wants_cathode");
        Anode size = draft.anode() == null ? Anode.NICKEL : draft.anode();
        if (draft.anode() == null && draft.pitch() < 0) {
            return Component.translatable("message.trtr.valve_bench.cathode", Component.translatable("cathode.trtr." + draft.cathode().key()),
                    String.format(Locale.ROOT, "%.2f", 2 * ValveRules.cathodeRadiusMm(draft.cathode(), draft.filament(), size)),
                    number(ValveRules.filamentWatts(draft.cathode(), draft.filament(), size)),
                    number(1000 * ValveRules.emissionAmperes(draft.cathode(), draft.filament(), size)));
        }
        if (draft.anode() == null) {
            return Component.translatable("message.trtr.valve_bench.grid", number(ValveRules.pitchMm(size, draft.pitch())),
                    number(ValveRules.mu(size, draft.gap(), draft.pitch())));
        }
        MutableComponent text = Component.translatable("message.trtr.valve_bench.anode", number(ValveRules.anodeRadiusMm(size, draft.gap())));
        if (draft.pitch() >= 0) text.append(" · μ " + number(ValveRules.mu(size, draft.gap(), draft.pitch())));
        double milliamps = 1000 * ValveRules.usefulPerveance(draft.cathode(), draft.filament(), size, draft.gap(), draft.pitch(), 1)
                * Math.pow(ValveRules.workingVolts(size), 1.5);
        text.append(" · " + number(ValveRules.workingVolts(size)) + " V " + number(milliamps) + " mA · ");
        return text.append(Component.translatable("getter.trtr." + draft.getter().key()));
    }

    @Override
    public int analogSignal() {
        return parts.size();
    }

    @Override
    public void dropContents() {
        for (ItemStack part : parts) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), part);
        parts.clear();
        draft = null;
    }

    private static void write(CompoundTag tag, String key, @Nullable ValveBuild build) {
        if (build != null) ValveBuild.CODEC.encodeStart(NbtOps.INSTANCE, build).ifSuccess(value -> tag.put(key, value));
    }

    @Nullable
    private static ValveBuild read(CompoundTag tag, String key) {
        return tag.contains(key) ? ValveBuild.CODEC.parse(NbtOps.INSTANCE, tag.get(key)).result().orElse(null) : null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        write(tag, "draft", draft);
        write(tag, "pattern", pattern);
        tag.putBoolean("mounted", mounted);
        tag.putDouble("flame", flame);
        ListTag list = new ListTag();
        for (ItemStack part : parts) list.add(part.save(registries));
        tag.put("parts", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        draft = read(tag, "draft");
        pattern = read(tag, "pattern");
        mounted = tag.getBoolean("mounted");
        flame = tag.getDouble("flame");
        parts.clear();
        for (Tag part : tag.getList("parts", Tag.TAG_COMPOUND)) {
            ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) part);
            if (!stack.isEmpty()) parts.add(stack);
        }
    }
}
