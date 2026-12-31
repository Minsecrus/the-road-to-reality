package com.trtr.semiconductor;

import static com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_DIOXIDE;
import static com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_TETRACHLORIDE;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.LiquidPort;
import com.trtr.life.Protection;
import com.trtr.process.ProtectionRules;
import com.trtr.synthesis.SynthesisEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 通风柜：铅衬的槽，前面一扇拉门，风机把烟抽上去（顶上接烟囱或气管）。槽里是什么，片子放进去就怎么样：
 *
 * <pre>
 * 清水                冲洗；把一瓶四氯化锗慢慢倒进水里，水解成二氧化锗，水里剩下盐酸
 * 氢氟酸 + 硝酸        抛光腐蚀，两面各去 20 µm，锯磨的伤没了；放出棕色的二氧化氮
 * 只有氢氟酸           只吃氧化层，不吃硅：曝过光的片子就此开窗，没涂胶的整片褪光
 * </pre>
 * 断了电风机不转，烟留在屋里。氢氟酸沾手当时不疼，一分钟后才发作：戴手套，别把手伸进去。
 */
public class EtchingSinkBlockEntity extends LabBlockEntity implements LiquidPort {
    public static final double WATTS = 150;
    public static final double TANK_MB = 1000;
    private static final int SECONDS = 4;
    private static final int MAX_WAFERS = 16;
    /** 浓度低于它就不起作用，mol/L。 */
    private static final double WORKING = 1;
    /** 一片溶掉多少硅或锗，mol（两面各 20 µm）；开一次窗溶掉多少二氧化硅，mol。 */
    private static final double DISSOLVED_MOL = 0.0025;
    private static final double OXIDE_MOL = 0.0002;

    private Solution tank = Solution.EMPTY;
    private ItemStack work = ItemStack.EMPTY;
    private final List<ItemStack> out = new ArrayList<>();
    private int seconds;

    public EtchingSinkBlockEntity(BlockPos pos, BlockState state) {
        super(SemiconductorModule.ETCHING_SINK_ENTITY.get(), pos, state);
    }

    public Solution tank() { return tank; }

    @Override
    protected double watts() {
        return tank.isEmpty() ? 0 : WATTS;
    }

    @Override
    protected boolean fitted() {
        return !tank.isEmpty();
    }

    private boolean strong(com.trtr.chem.Substance acid) {
        return tank.concentration(acid) >= WORKING;
    }

    private boolean fluoric() {
        return tank.solutes().amountOf(SynthesisSubstances.HYDROFLUORIC_ACID) > 0.01;
    }

    @Override
    public void stepSecond() {
        FluidTransport.push(this);
        if (!powered() && fluoric() && level.getGameTime() % 100 < 20) acidFumes("message.trtr.hf_fumes");
        if (work.isEmpty()) {
            seconds = 0;
            return;
        }
        if (++seconds < SECONDS) return;
        seconds = 0;
        if (work.is(SemiconductorModule.GERMANIUM_TETRACHLORIDE_BOTTLE.get())) {
            if (hydrolyse()) return;
        } else {
            Wafer wafer = Samples.wafer(work);
            int count = work.getCount();
            Wafer after = wafer == null ? null : process(wafer, count);
            if (after != null) {
                ItemStack done = work.copy();
                Samples.put(done, after);
                stow(out, done);
                work = ItemStack.EMPTY;
                sound(net.minecraft.sounds.SoundEvents.BOTTLE_EMPTY, 1.1F);
                setChanged();
                return;
            }
        }
        stow(out, work); // nothing in the tank acts on it: back as it was
        work = ItemStack.EMPTY;
        setChanged();
    }

    private Wafer process(Wafer wafer, int count) {
        boolean silicon = wafer.material() == Semiconductor.SILICON;
        if (strong(SynthesisSubstances.HYDROFLUORIC_ACID) && strong(FluidSubstances.NITRIC_ACID)) {
            var reaction = silicon ? SemiconductorReactions.SILICON_ETCHING : SemiconductorReactions.GERMANIUM_ETCHING;
            Mixture solid = Mixture.of(Heat.AMBIENT_K, wafer.material().substance(), DISSOLVED_MOL * count);
            consume(reaction, solid);
            // Nitric oxide meets the air above the bath and goes brown.
            release(SynthesisSubstances.NITROGEN_DIOXIDE, DISSOLVED_MOL * count * 4 / 3);
            return Planar.etched(wafer);
        }
        if (strong(SynthesisSubstances.HYDROFLUORIC_ACID)) {
            if (!silicon) return Planar.rinsed(wafer);
            if (wafer.surface().oxide() > 0) consume(SemiconductorReactions.SILICA_ETCHING, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.SILICA, OXIDE_MOL * count));
            Wafer after = Planar.stripped(wafer);
            if (after.surface().window() && !wafer.surface().window()) SemiconductorModule.milestone(this, "semiconductor/window");
            return after;
        }
        return tank.waterMb() >= 100 && tank.solutes().totalMoles() < 1e-3 * tank.waterMb() / 18 ? Planar.rinsed(wafer) : null;
    }

    private void consume(com.trtr.chem.Reaction reaction, Mixture solid) {
        Mixture before = tank.solutes().plusAll(solid);
        Mixture after = reaction.solve(before).output();
        tank = tank.withSolutes(after.filter(substance -> !substance.equals(TRTRSubstances.WATER) && !substance.equals(SynthesisSubstances.NITRIC_OXIDE)
                && !solid.contains(substance)));
    }

    /** 四氯化锗倒进清水：GeCl₄ + 2H₂O → GeO₂ + 4HCl。水里已经很酸就倒不进去：浓盐酸里它不水解。 */
    private boolean hydrolyse() {
        double mol = Lab.GERMANE_BOTTLE_MOL;
        if (tank.waterMb() < 200 || tank.concentration(FluidSubstances.HYDROCHLORIC_ACID) > 6) return false;
        ItemStack powder = new ItemStack(SemiconductorModule.PURE_GERMANIUM_DIOXIDE.get());
        powder.set(SemiconductorModule.TRACE.get(), work.getOrDefault(SemiconductorModule.TRACE.get(), Trace.NONE));
        work.shrink(1);
        Mixture settled = SemiconductorReactions.GERMANIUM_HYDROLYSIS.solve(Mixture.of(Heat.AMBIENT_K, GERMANIUM_TETRACHLORIDE, mol)
                .plus(TRTRSubstances.WATER, 2 * mol)).output();
        tank = tank.withWater(tank.waterMb() - 2 * mol * Solution.WATER_MOLAR_MASS)
                .plusSolute(FluidSubstances.HYDROCHLORIC_ACID, settled.amountOf(FluidSubstances.HYDROCHLORIC_ACID));
        if (settled.amountOf(GERMANIUM_DIOXIDE) > 0) stow(out, powder);
        stow(out, new ItemStack(SemiconductorModule.REAGENT_BOTTLE.get()));
        if (!powered()) acidFumes("message.trtr.chlorosilane_fumes");
        sound(net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, 1.4F);
        setChanged();
        return true;
    }

    @Override
    protected boolean takes(ItemStack held) {
        return held.has(Samples.WAFER.get()) || held.is(SemiconductorModule.GERMANIUM_TETRACHLORIDE_BOTTLE.get()) || isContainer(held);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!one.has(Samples.WAFER.get()) && !one.is(SemiconductorModule.GERMANIUM_TETRACHLORIDE_BOTTLE.get()) || tank.isEmpty() || out.size() >= 8
                || work.getCount() >= MAX_WAFERS || !work.isEmpty() && !ItemStack.isSameItemSameComponents(work, one)) return false;
        if (!simulate) {
            if (work.isEmpty()) work = one.copyWithCount(1);
            else work.grow(1);
            setChanged();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        return unstow(out, max, simulate);
    }

    /** 往氢氟酸槽里伸手：没戴手套就沾上了。 */
    private void reach(Player player) {
        if (!fluoric() || player.isCreative() || !player.level().getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS)
                || Protection.worn(player).contains(ProtectionRules.Gear.GLOVES)) return;
        SynthesisEvents.exposeToHf(player, 2);
        player.displayClientMessage(Component.translatable("message.trtr.hf_splash"), true);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (isContainer(held)) {
            Solution content = held(held);
            if (content.isEmpty()) {
                Solution taken = drain(FluidItems.capacity(held));
                if (!taken.isEmpty()) afterScooping(player, hand, held, taken);
            } else {
                afterPouring(player, hand, held, content, fill(content));
            }
            player.displayClientMessage(status(), true);
            return;
        }
        super.use(player, hand, held);
        reach(player);
    }

    @Override
    public void useEmpty(Player player) {
        if (!out.isEmpty()) {
            giveAll(player, out);
            super.useEmpty(player);
            reach(player);
            return;
        }
        super.useEmpty(player);
    }

    // —— 液口 ——

    @Override
    public double freeMb() {
        return Math.max(0, TANK_MB - tank.volumeMb());
    }

    @Override
    public double fill(Solution incoming) {
        double volume = incoming.volumeMb();
        double taken = Math.min(volume, freeMb());
        if (taken <= 1e-6 || !incoming.suspended().isEmpty()) return 0;
        var mixed = com.trtr.process.Solutions.mix(tank, incoming.portion(taken), com.trtr.chem.FluidReactions.AQUEOUS);
        tank = mixed.solution();
        if (!mixed.gas().isEmpty()) send(mixed.gas());
        setChanged();
        return taken;
    }

    /** 有红石信号时放空：换药液。 */
    @Override
    public double outflowMb() {
        return level != null && level.hasNeighborSignal(worldPosition) ? tank.volumeMb() : 0;
    }

    @Override
    public Solution peek(double milliBuckets) {
        return tank.portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = tank.portion(milliBuckets);
        double volume = tank.volumeMb();
        tank = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6 ? Solution.EMPTY : tank.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    @Override
    public Component status() {
        String bath = tank.isEmpty() ? "empty" : strong(SynthesisSubstances.HYDROFLUORIC_ACID) ? strong(FluidSubstances.NITRIC_ACID) ? "polish" : "oxide"
                : tank.solutes().totalMoles() < 1e-3 * tank.waterMb() / 18 ? "water" : "idle";
        var text = Component.translatable("message.trtr.etching_sink", Math.round(tank.volumeMb()), Component.translatable("message.trtr.etching_sink." + bath));
        if (!work.isEmpty()) text.append(" · ").append(work.getHoverName()).append(" ×" + work.getCount());
        return top(text, tank.solutes());
    }

    @Override
    public void dropContents() {
        drop(work);
        out.forEach(this::drop);
        if (fluoric()) acidFumes("message.trtr.hf_fumes");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("tank", writeSolution(tank));
        writeStack(tag, "work", work, registries);
        saveStacks(tag, "out", out, registries);
        tag.putInt("seconds", seconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tank = tag.contains("tank") ? readSolution(tag.getCompound("tank")) : Solution.EMPTY;
        work = readStack(tag, "work", registries);
        loadStacks(tag, "out", out, registries);
        seconds = tag.getInt("seconds");
    }
}
