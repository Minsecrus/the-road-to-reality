package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.life.LifeModule;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.Cell;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.IronworksFuels;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 平炉（docs/014）：硅砖或白云石砖（≥2000 K）砌的封闭反射炉，核心旁边挨着两座蓄热室，炉顶上立烟囱。
 * 有蓄热室预热空气，焦炭和煤才烧得到 1900 K 以上。装生铁、废钢，加矿石加速脱碳，碱性炉底加石灰去磷；
 * 至多 200 锭，约十分钟一炉。用取样勺舀试样看含碳量，到了想要的成分空手出钢。
 */
public class OpenHearthBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation {
    /** 经蓄热室预热的炉气：火温 1700 K，极限 1950 K。 */
    public static final FurnaceFuel REGENERATIVE_GAS =
            FurnaceFuel.register(new FurnaceFuel("regenerative_gas", 100, 1700, 0, 12, 1950, 10));
    public static final double CAPACITY_FE_MOL = Steelmaking.OPEN_HEARTH_INGOTS * Steelmaking.INGOT_FE_MOL;

    private Mixture bath = Mixture.empty(Heat.AMBIENT_K);
    private int seconds;

    public OpenHearthBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.OPEN_HEARTH_ENTITY.get(), pos, state);
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.closed().withMinRating(2000);
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.stack(PuddlingFurnaceBlockEntity.chimneyCells(level, scan), PuddlingFurnaceBlockEntity.MAX_CHIMNEY)
                .air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL).fuelCapacity(32).build();
    }

    public int regenerators() {
        int count = 0;
        if (level == null) return 0;
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof HotBlastStoveBlockEntity) count++;
        }
        return count;
    }

    /** 有两座蓄热室时，加进来的焦炭和煤按预热空气的炉气烧。 */
    @Override
    public boolean addFuel(FurnaceFuel fuel) {
        boolean solid = fuel == IronworksFuels.COKE || fuel == IronworksFuels.COAL;
        return super.addFuel(solid && regenerators() >= 2 ? REGENERATIVE_GAS : fuel);
    }

    public Cell.Lining lining() {
        MasonryScan scan = scan();
        return scan != null && scan.valid() ? scan.lining() : Cell.Lining.NEUTRAL;
    }

    public Mixture bath() {
        return bath;
    }

    public int seconds() {
        return seconds;
    }

    public double carbonPercent() {
        return bath.isEmpty() ? 0 : IronProperties.carbonPercent(bath);
    }

    public boolean hot() {
        return furnace.temperature() >= Steelmaking.OPEN_HEARTH_MIN_K;
    }

    /** 漏斗口用：这一类物品装不装（不真装）。 */
    public boolean wouldCharge(ItemStack stack) {
        // 试装一次再放回去：答案和 charge 完全一致（漏斗问过之后就真的给，装不下的那件会丢）。
        Mixture before = bath;
        boolean fits = add(stack);
        bath = before;
        return fits;
    }

    /** 装一件料：铁料、赤铁矿之类的氧化铁矿石，或石灰。 */
    public boolean charge(ItemStack stack) {
        boolean added = add(stack);
        if (added) setChanged();
        return added;
    }

    private boolean add(ItemStack stack) {
        if (!structureValid()) return false;
        Mixture piece = IronworksModule.ironCharge(stack);
        if (piece == null) {
            Mixture mixture = Compositions.of(stack);
            if (IronworksModule.isCoke(stack) || mixture.isEmpty()) return false;
            if (mixture.amountOf(TRTRSubstances.HEMATITE) > 0) {
                piece = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HEMATITE, mixture.amountOf(TRTRSubstances.HEMATITE))
                        .plus(TRTRSubstances.SILICA, mixture.amountOf(TRTRSubstances.SILICA));
            } else if (mixture.amountOf(TRTRSubstances.CALCIUM_OXIDE) > 0 && BlastFurnaceRules.ironMol(mixture) <= 0) {
                piece = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_OXIDE, mixture.amountOf(TRTRSubstances.CALCIUM_OXIDE));
            } else {
                return false;
            }
        }
        if (Steelmaking.ironMol(bath) + IronProperties.ironMol(piece) > CAPACITY_FE_MOL + 1e-6) {
            return false;
        }
        bath = bath.plusAll(piece);
        return true;
    }

    @Override
    protected void process() {
        furnace.takeBurnt(REGENERATIVE_GAS, Integer.MAX_VALUE);
        furnace.takeBurnt(IronworksFuels.COKE, Integer.MAX_VALUE);
        furnace.takeBurnt(IronworksFuels.COAL, Integer.MAX_VALUE);
        if (Steelmaking.ironMol(bath) > 0 && hot()) {
            bath = Steelmaking.openHearthSecond(bath.atTemperature(furnace.temperature()), lining());
            seconds++;
        }
    }

    /** 出钢。 */
    public List<ItemStack> tapSteel() {
        List<ItemStack> out = new ArrayList<>();
        if (Steelmaking.ironMol(bath) <= 0 || level == null) return out;
        out.addAll(IronworksModule.steelBars(Steelmaking.steel(bath), 1500, level.getGameTime(), ambientK()));
        Mixture slag = Steelmaking.slag(bath);
        int phosphate = Steelmaking.thomasPhosphate(slag);
        for (int left = phosphate; left > 0; left -= 64) {
            out.add(new ItemStack(LifeModule.THOMAS_PHOSPHATE.get(), Math.min(64, left)));
        }
        Mixture rest = slag.filter(substance -> !substance.id().equals("tricalcium_phosphate"));
        int pieces = (int) Math.floor(rest.totalMoles() / BlastFurnaceBlockEntity.SLAG_ITEM_MOL + 1e-9);
        for (int left = pieces; left > 0; left -= 64) {
            out.add(new ItemStack(IronworksModule.BLAST_FURNACE_SLAG.get(), Math.min(64, left)));
        }
        bath = Mixture.empty(Heat.AMBIENT_K);
        seconds = 0;
        setChanged();
        return out;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        if (stack.is(IronworksModule.SAMPLING_SPOON.get()) || IronworksModule.ironCharge(stack) != null) return true;
        if (IronworksModule.isCoke(stack)) return false;
        Mixture mixture = Compositions.of(stack);
        return mixture.amountOf(TRTRSubstances.HEMATITE) > 0
                || mixture.amountOf(TRTRSubstances.CALCIUM_OXIDE) > 0 && BlastFurnaceRules.ironMol(mixture) <= 0;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(IronworksModule.SAMPLING_SPOON.get())) {
            bath = Samples.scoop(player, this, bath, hot());
            setChanged();
            return true;
        }
        int moved = 0;
        while (!stack.isEmpty() && charge(stack)) {
            stack.consume(1, player);
            moved++;
        }
        return moved > 0;
    }

    @Override
    public void useEmpty(Player player) {
        if (hot() && seconds > 0) {
            tapSteel().forEach(stack -> KnappingMenu.give(player, stack));
        }
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.open_hearth.status", fireColorText(), fuelCount(),
                regenerators(), String.format(Locale.ROOT, "%.0f", Steelmaking.ironMol(bath) / Steelmaking.INGOT_FE_MOL),
                Component.translatable("sense.trtr.bath." + boil()), seconds);
    }

    /** 熔池的样子：碳和渣里的氧化铁碰上就冒一氧化碳，碳越少泡越少。含碳到底多少，舀一勺试样去看（{@link Samples}）。 */
    private String boil() {
        if (bath.isEmpty()) return "empty";
        if (!hot()) return "pasty";
        double carbon = carbonPercent();
        return carbon >= 1 ? "rolling" : carbon >= 0.4 ? "bubbling" : carbon >= 0.1 ? "winking" : "flat";
    }

    @Override
    protected void spill() {
        int ingots = (int) Math.floor(Steelmaking.ironMol(bath) / Steelmaking.INGOT_FE_MOL + 1e-9);
        if (ingots > 0) {
            Mixture each = com.trtr.process.CastIron.portion(IronProperties.metalPart(bath), Steelmaking.INGOT_FE_MOL);
            for (int i = 0; i < ingots; i++) drop(IronworksModule.pigIngot(each));
        }
        bath = Mixture.empty(Heat.AMBIENT_K);
        seconds = 0;
    }

    @Override
    public void dropContents() {
        spill();
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("bath", MixtureNbt.write(bath));
        tag.putInt("seconds", seconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bath = MixtureNbt.read(tag.getCompound("bath"));
        seconds = tag.getInt("seconds");
    }
}
