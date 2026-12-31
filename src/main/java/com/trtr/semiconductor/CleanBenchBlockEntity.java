package com.trtr.semiconductor;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.circuit.Part;
import com.trtr.component.Compositions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 洁净台：滤过的空气从后墙平平地吹出来，台面上比屋里干净一千倍。涂胶、摆铟珠、蒸铝、装管子都在这上面做。
 * 把片子和配件放上去，凑齐了自己做；做不成会说为什么，片子原样留在台上。
 *
 * <pre>
 * 锗片（n 型）+ 触须 8 + 玻璃管 2        → 晶体二极管 8
 * 锗片（n 型）+ 触须 16 + 管座 8        → 点接触晶体管 8
 * 锗片 + 铟                           → 摆好铟珠的锗片，去石英管炉里烧结
 * 烧结过的锗片 + 触须 16 + 管座 8       → 合金结晶体管 8
 * 长了氧化层的硅片 + 光刻胶             → 涂了胶的硅片
 * 引线窗开好的硅片 + 铝                 → 蒸了铝的硅片
 * 做完的硅片 + 管座                    → 平面晶体管，好的有几个装几个；刻的是电路图就是集成电路
 * 单面扩散的硅片 + 铜锭                 → 功率二极管 4
 * 单面扩散的硅片 + 触须 4               → 太阳电池
 * </pre>
 */
public class CleanBenchBlockEntity extends LabBlockEntity {
    public static final double WATTS = 250;
    private static final int SECONDS = 3;
    private static final int SLOTS = 6;
    /** 一片用掉的铟、铝，mol。 */
    private static final double INDIUM_PER_WAFER = 0.002;
    private static final double ALUMINUM_PER_WAFER = 0.002;
    private static final double METAL_CAPACITY = 1;

    private final List<ItemStack> parts = new ArrayList<>();
    private final List<ItemStack> out = new ArrayList<>();
    private double indium;
    private double aluminum;
    private int seconds;
    /** 上一次没做成的原因（译文键的末段）。 */
    private String trouble = "";

    public CleanBenchBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.CLEAN_BENCH_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    @Override
    protected boolean fitted() {
        return !parts.isEmpty();
    }

    /** 台面上的灰，粒/m³：风机转着，屋里的灰只漏过来千分之一。 */
    public double particles() {
        double room = CleanAir.particles(level, worldPosition);
        return ratio >= 0.5 ? Math.max(100, room * 1e-3) : room;
    }

    private int count(Item item) {
        return parts.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private void spend(Item item, int count) {
        for (ItemStack stack : parts) {
            if (count <= 0) break;
            if (!stack.is(item)) continue;
            int taken = Math.min(count, stack.getCount());
            stack.shrink(taken);
            count -= taken;
        }
        parts.removeIf(ItemStack::isEmpty);
    }

    private ItemStack wafers() {
        for (ItemStack stack : parts) if (stack.has(Samples.WAFER.get())) return stack;
        return ItemStack.EMPTY;
    }

    @Override
    public void stepSecond() {
        ItemStack held = wafers();
        if (held.isEmpty() || out.size() >= 6) {
            seconds = 0;
            return;
        }
        if (++seconds < SECONDS) return;
        seconds = 0;
        Wafer wafer = Samples.wafer(held);
        trouble = "";
        try {
            boolean done = wafer.material() == Semiconductor.GERMANIUM ? germanium(held, wafer) : silicon(held, wafer);
            if (done) {
                parts.removeIf(ItemStack::isEmpty);
                sound(net.minecraft.sounds.SoundEvents.ITEM_FRAME_ADD_ITEM, 1.4F);
            }
        } catch (Devices.Failure failure) {
            trouble = failure.reason;
        }
        setChanged();
    }

    private static Part transistor(Devices.Numbers numbers) {
        return new Part(Part.Kind.TRANSISTOR, numbers.a(), numbers.b(), numbers.c());
    }

    private static Part diode(Devices.Numbers numbers) {
        return new Part(Part.Kind.DIODE, numbers.a(), numbers.b(), numbers.c());
    }

    private boolean germanium(ItemStack held, Wafer wafer) throws Devices.Failure {
        Item whisker = SemiconductorModule.CAT_WHISKER.get();
        Item header = SemiconductorModule.TRANSISTOR_HEADER.get();
        int dice = Devices.GERMANIUM_DICE;
        if (wafer.work().bead() == 2) {
            if (count(whisker) < 2 * dice || count(header) < dice) return false;
            Part part = transistor(Devices.alloyTransistor(wafer));
            finish(held, whisker, 2 * dice, header, dice, part.on(new ItemStack(SemiconductorModule.ALLOY_TRANSISTOR.get(), dice)));
            SemiconductorModule.milestone(this, "semiconductor/alloy_transistor");
            return true;
        }
        if (wafer.work().bead() == 0 && indium >= INDIUM_PER_WAFER) {
            if (wafer.surface().damage() > 0) throw new Devices.Failure("rough");
            indium -= INDIUM_PER_WAFER;
            stow(out, Samples.put(held.split(1), wafer.withWork(wafer.work().withBead(1, 0))));
            return true;
        }
        if (wafer.work().bead() != 0) return false;
        if (count(whisker) >= 2 * dice && count(header) >= dice) {
            Part part = transistor(Devices.pointTransistor(wafer));
            finish(held, whisker, 2 * dice, header, dice, part.on(new ItemStack(SemiconductorModule.POINT_CONTACT_TRANSISTOR.get(), dice)));
            SemiconductorModule.milestone(this, "semiconductor/point_contact");
            return true;
        }
        Item tube = com.trtr.lime.LimeModule.GLASS_TUBE.get();
        if (count(whisker) >= dice && count(tube) >= 2) {
            Part part = diode(Devices.pointDiode(wafer));
            finish(held, whisker, dice, tube, 2, part.on(new ItemStack(SemiconductorModule.CRYSTAL_DIODE.get(), dice)));
            return true;
        }
        return false;
    }

    private void finish(ItemStack wafer, Item first, int firstCount, Item second, int secondCount, ItemStack made) {
        wafer.shrink(1);
        spend(first, firstCount);
        spend(second, secondCount);
        stow(out, made);
    }

    private boolean silicon(ItemStack held, Wafer wafer) throws Devices.Failure {
        Item header = SemiconductorModule.TRANSISTOR_HEADER.get();
        Wafer.Work work = wafer.work();
        if (work.metal()) {
            if (count(header) == 0) return false;
            Part part = transistor(Devices.planarTransistor(wafer));
            boolean chip = work.design().isPresent();
            double area = chip ? work.design().get().area() : Devices.DIE_AREA;
            int dice = chip ? Devices.chips(work.design().get()) : Devices.SILICON_DICE;
            int good = (int) Math.floor(dice * Devices.yield(wafer, area));
            if (good == 0) throw new Devices.Failure("dusty");
            if (count(header) < good) {
                trouble = "headers";
                return false;
            }
            ItemStack made;
            if (chip) {
                made = new ItemStack(SemiconductorModule.INTEGRATED_CIRCUIT.get(), good);
                made.set(Chip.CHIP.get(), new Chip(work.design().get(), part));
            } else {
                made = part.on(new ItemStack(SemiconductorModule.PLANAR_TRANSISTOR.get(), good));
            }
            held.shrink(1);
            spend(header, good);
            stow(out, made);
            SemiconductorModule.milestone(this, chip ? "semiconductor/integrated_circuit" : "semiconductor/planar_transistor");
            return true;
        }
        if (work.masks() >= Devices.MASKS && wafer.surface().window() && aluminum >= ALUMINUM_PER_WAFER) {
            aluminum -= ALUMINUM_PER_WAFER;
            stow(out, Samples.put(held.split(1), wafer.withWork(work.metallised())));
            return true;
        }
        if (count(SemiconductorModule.PHOTORESIST.get()) > 0) {
            String refusal = Planar.refusesResist(wafer);
            if (refusal != null) throw new Devices.Failure(refusal);
            spend(SemiconductorModule.PHOTORESIST.get(), 1);
            stow(out, Samples.put(held.split(1), Planar.coated(wafer).dusted(CleanAir.fallout(particles()))));
            return true;
        }
        if (work.masks() == 0 && wafer.layers().size() == 1) {
            if (count(Items.COPPER_INGOT) > 0) {
                Devices.Rectifier diode = Devices.powerDiode(wafer);
                ItemStack made = diode(diode.part()).on(new ItemStack(SemiconductorModule.POWER_DIODE.get(), Devices.POWER_DICE));
                made.set(SemiconductorModule.REVERSE_VOLTS.get(), Trace.rounded(diode.reverseVolts()));
                held.shrink(1);
                spend(Items.COPPER_INGOT, 1);
                stow(out, made);
                return true;
            }
            if (count(SemiconductorModule.CAT_WHISKER.get()) >= 4) {
                double efficiency = Devices.solarEfficiency(wafer);
                ItemStack made = new ItemStack(SemiconductorModule.SOLAR_CELL.get());
                made.set(SemiconductorModule.EFFICIENCY.get(), Math.round(efficiency * 1000) / 1000.0);
                held.shrink(1);
                spend(SemiconductorModule.CAT_WHISKER.get(), 4);
                stow(out, made);
                SemiconductorModule.milestone(this, "semiconductor/solar_cell");
                return true;
            }
        }
        return false;
    }

    private static double metal(ItemStack stack, Substance substance) {
        Mixture mixture = Compositions.of(stack);
        double amount = mixture.amountOf(substance);
        return amount >= 0.9 * mixture.totalMoles() ? amount : 0;
    }

    private static final List<Predicate<ItemStack>> USEFUL = List.of(stack -> stack.has(Samples.WAFER.get()),
            stack -> stack.is(SemiconductorModule.CAT_WHISKER.get()), stack -> stack.is(SemiconductorModule.TRANSISTOR_HEADER.get()),
            stack -> stack.is(SemiconductorModule.PHOTORESIST.get()), stack -> stack.is(com.trtr.lime.LimeModule.GLASS_TUBE.get()),
            stack -> stack.is(Items.COPPER_INGOT));

    @Override
    protected boolean takes(ItemStack held) {
        return USEFUL.stream().anyMatch(test -> test.test(held)) || metal(held, SemiconductorSubstances.INDIUM) > 0 || metal(held, ElectricSubstances.ALUMINUM) > 0;
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        double more = metal(one, SemiconductorSubstances.INDIUM);
        double light = more > 0 ? 0 : metal(one, ElectricSubstances.ALUMINUM);
        if (more > 0 || light > 0) {
            if ((more > 0 ? indium : aluminum) >= METAL_CAPACITY) return false;
            if (!simulate) {
                indium += more;
                aluminum += light;
                setChanged();
            }
            return true;
        }
        if (USEFUL.stream().noneMatch(test -> test.test(one))) return false;
        for (ItemStack stack : parts) {
            if (ItemStack.isSameItemSameComponents(stack, one) && stack.getCount() < stack.getMaxStackSize()) {
                if (!simulate) {
                    stack.grow(1);
                    setChanged();
                }
                return true;
            }
        }
        // One kind of wafer at a time: a second kind waits its turn.
        if (parts.size() >= SLOTS || one.has(Samples.WAFER.get()) && !wafers().isEmpty()) return false;
        if (!simulate) {
            parts.add(one.copyWithCount(1));
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        return unstow(out, max, simulate);
    }

    /** 空手先取成品；蹲着连没用完的料一起收走。 */
    @Override
    public void useEmpty(Player player) {
        if (!out.isEmpty()) giveAll(player, out);
        else if (player.isShiftKeyDown()) giveAll(player, parts);
        super.useEmpty(player);
    }

    @Override
    public Component status() {
        var text = Component.translatable("message.trtr.clean_bench", CleanAir.feetClass(particles()));
        for (ItemStack stack : parts) text.append(" · ").append(stack.getHoverName()).append(" ×" + stack.getCount());
        if (indium > 1e-6) text.append(" · ").append(name(SemiconductorSubstances.INDIUM));
        if (aluminum > 1e-6) text.append(" · ").append(name(ElectricSubstances.ALUMINUM));
        if (!trouble.isEmpty()) text.append(" · ").append(Component.translatable("message.trtr.device_failure." + trouble));
        return text;
    }

    public String trouble() {
        return trouble;
    }

    @Override
    public void dropContents() {
        parts.forEach(this::drop);
        out.forEach(this::drop);
        if (indium > 0.001) drop(com.trtr.fluid.FluidItems.crystals(Mixture.of(com.trtr.chem.Heat.AMBIENT_K, SemiconductorSubstances.INDIUM, indium)));
        if (aluminum > 0.001) drop(com.trtr.electric.ElectricModule.metal(Mixture.of(com.trtr.chem.Heat.AMBIENT_K, ElectricSubstances.ALUMINUM, aluminum)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveStacks(tag, "parts", parts, registries);
        saveStacks(tag, "out", out, registries);
        tag.putDouble("indium", indium);
        tag.putDouble("aluminum", aluminum);
        tag.putString("trouble", trouble);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        loadStacks(tag, "parts", parts, registries);
        loadStacks(tag, "out", out, registries);
        indium = tag.getDouble("indium");
        aluminum = tag.getDouble("aluminum");
        trouble = tag.getString("trouble");
    }
}
