package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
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
import com.trtr.process.OpenHearthBath;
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
    /** 两座蓄热室轮换，把进炉的空气和煤气预热到这么热（西门子平炉的蓄热室 1000～1200 ℃）。 */
    public static final double REGENERATED_K = 1350;
    public static final double CAPACITY_FE_MOL = OpenHearthBath.CAPACITY_FE_MOL;

    /** 熔池；每秒一步，试算（{@link com.trtr.process.SteelTrial}）走的也是它。 */
    private final OpenHearthBath inside = new OpenHearthBath();

    public OpenHearthBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.OPEN_HEARTH_ENTITY.get(), pos, state);
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.closed().withMinRating(2000);
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.stack(PuddlingFurnaceBlockEntity.chimneyCells(level, scan))
                .air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL).build();
    }

    public int regenerators() {
        int count = 0;
        if (level == null) return 0;
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof HotBlastStoveBlockEntity) count++;
        }
        return count;
    }

    /** 有两座蓄热室时，进炉的空气是预热过的；再热硅砖炉顶就往下滴，炉工把风收着。 */
    @Override
    public FurnaceParams params() {
        FurnaceParams params = super.params();
        return regenerators() >= 2 ? params.toBuilder().airAt(REGENERATED_K).maxTarget(Steelmaking.OPEN_HEARTH_ROOF_K).build() : params;
    }

    @Override
    protected Mixture ware() {
        return bath();
    }

    public Cell.Lining lining() {
        MasonryScan scan = scan();
        return scan != null && scan.valid() ? scan.lining() : Cell.Lining.NEUTRAL;
    }

    public Mixture bath() {
        return inside.bath();
    }

    /** 熔池，别动它。 */
    public OpenHearthBath inside() {
        return inside;
    }

    public int seconds() {
        return inside.seconds();
    }

    public double carbonPercent() {
        return bath().isEmpty() ? 0 : IronProperties.carbonPercent(bath());
    }

    public boolean hot() {
        return OpenHearthBath.hot(furnace.temperature());
    }

    /** 漏斗口用：这一类物品装不装（不真装）。 */
    public boolean wouldCharge(ItemStack stack) {
        // 试装一次再放回去：答案和 charge 完全一致（漏斗问过之后就真的给，装不下的那件会丢）。
        Mixture before = bath();
        boolean fits = add(stack);
        inside.setBath(before);
        return fits;
    }

    /** 装一件料：铁料、赤铁矿之类的氧化铁矿石，或石灰。 */
    public boolean charge(ItemStack stack) {
        boolean added = add(stack);
        if (added) setChanged();
        return added;
    }

    private boolean add(ItemStack stack) {
        return structureValid() && add(inside, stack);
    }

    /** 装一件料，装不下、不收的返回 false。界面的试算先往抄出来的那份里装。 */
    public static boolean add(OpenHearthBath inside, ItemStack stack) {
        Mixture piece = com.trtr.steel.Scrap.charge(stack);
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
        if (!com.trtr.steel.Scrap.fits(inside.bath(), piece, CAPACITY_FE_MOL)) return false;
        inside.setBath(inside.bath().plusAll(piece));
        return true;
    }

    @Override
    protected void process() {
        furnace.takeBurnt(FurnaceFuel.COKE, Integer.MAX_VALUE);
        furnace.takeBurnt(FurnaceFuel.COAL, Integer.MAX_VALUE);
        com.trtr.steel.Scrap.smoke(level, worldPosition, inside.second(furnace.temperature(), lining()));
    }

    /** 出钢：炉门边上挨着钢包就流进包里，装不下的和没有包的浇成钢锭。 */
    public List<ItemStack> tapSteel() {
        List<ItemStack> out = new ArrayList<>();
        Mixture bath = bath();
        if (Steelmaking.ironMol(bath) <= 0 || level == null) return out;
        Mixture steel = com.trtr.steel.Tapping.into(level, ladlePlaces(), Steelmaking.steel(bath), furnace.temperature());
        out.addAll(IronworksModule.steelBars(steel, 1500, level.getGameTime(), ambientK()));
        Mixture slag = Steelmaking.slag(bath);
        int phosphate = Steelmaking.thomasPhosphate(slag);
        for (int left = phosphate; left > 0; left -= 64) {
            out.add(new ItemStack(LifeModule.THOMAS_PHOSPHATE.get(), Math.min(64, left)));
        }
        out.addAll(IronworksModule.slagPieces(slag.plus(com.trtr.chem.IronworksChemistry.TRICALCIUM_PHOSPHATE, -phosphate * Steelmaking.PHOSPHATE_PER_FERTILIZER),
                furnace.temperature(), level, worldPosition));
        inside.clear();
        setChanged();
        return out;
    }

    /** 出钢时钢包放在哪几格接得住。 */
    public List<BlockPos> ladlePlaces() {
        return java.util.Arrays.stream(Direction.values()).map(worldPosition::relative).toList();
    }

    @Override
    public Component refusal(ItemStack stack) {
        return com.trtr.steel.Scrap.refusal(stack);
    }

    @Override
    public boolean accepts(ItemStack stack) {
        if (stack.is(IronworksModule.SAMPLING_SPOON.get()) || com.trtr.steel.Scrap.charge(stack) != null) return true;
        if (IronworksModule.isCoke(stack)) return false;
        Mixture mixture = Compositions.of(stack);
        return mixture.amountOf(TRTRSubstances.HEMATITE) > 0
                || mixture.amountOf(TRTRSubstances.CALCIUM_OXIDE) > 0 && BlastFurnaceRules.ironMol(mixture) <= 0;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(IronworksModule.SAMPLING_SPOON.get())) {
            inside.setBath(Samples.scoop(player, this, bath(), hot()));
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

    /** 化平了、炼过的才倒得出。 */
    public boolean canTap() {
        return hot() && seconds() > 0;
    }

    /** 空手打开界面（{@link com.trtr.scene.BathMenu}）；没砌好的说哪里不对，蹲下空手还是出钢。 */
    @Override
    public boolean open(Player player) {
        return structureValid() && com.trtr.scene.BathMenu.open(player, this);
    }

    @Override
    public void useEmpty(Player player) {
        if (canTap()) {
            tapSteel().forEach(stack -> KnappingMenu.give(player, stack));
        }
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        return Component.translatable("message.trtr.open_hearth.status", fireColorText(), fuelCount(),
                regenerators(), String.format(Locale.ROOT, "%.0f", Steelmaking.ironMol(bath()) / Steelmaking.INGOT_FE_MOL),
                Component.translatable("sense.trtr.bath." + boil()), seconds());
    }

    /** 熔池的样子：碳和渣里的氧化铁碰上就冒一氧化碳，碳越少泡越少。含碳到底多少，舀一勺试样去看（{@link Samples}）。 */
    private String boil() {
        if (bath().isEmpty()) return "empty";
        if (!hot()) return "pasty";
        double carbon = carbonPercent();
        return carbon >= 1 ? "rolling" : carbon >= 0.4 ? "bubbling" : carbon >= 0.1 ? "winking" : "flat";
    }

    @Override
    protected void spill() {
        IronworksModule.pigs(IronProperties.metalPart(bath())).forEach(this::drop);
        IronworksModule.slagPieces(bath().filter(IronProperties::isSlag), Heat.AMBIENT_K, level, worldPosition).forEach(this::drop);
        inside.clear();
    }

    @Override
    public void dropContents() {
        spill();
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        com.trtr.component.SteelNbt.write(inside, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        com.trtr.component.SteelNbt.read(tag, inside);
    }
}
