package com.trtr.ironworks;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.knowledge.Milestones;
import com.trtr.life.LifeModule;
import com.trtr.multiblock.Cell;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.CastIron;
import com.trtr.process.Steelmaking;
import com.trtr.process.Steelmaking.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 转炉（docs/014）：梨形炉，底吹空气。铁水从鼓风炉的砂沟流进来（转炉挨着砂沟或出铁口），活塞鼓风机对着它吹。
 * 酸性转炉是硅砖衬，碱性转炉是白云石衬，要先加石灰；看火焰（空手右键）判断终点，停风后空手出钢。
 * 吹完加镜铁回碳脱氧。出的钢是带成分的铁条，渣是炉渣，碱性炉的磷渣是托马斯磷肥。
 */
public class ConverterBlockEntity extends BlockEntity implements Device {
    public static final double CAPACITY_FE_MOL = Steelmaking.CONVERTER_INGOTS * Steelmaking.INGOT_FE_MOL;
    private static final int BLAST_HOLD_TICKS = 30;

    private Mixture bath = Mixture.empty(Steelmaking.CHARGE_K);
    private Mixture charged = Mixture.empty(Steelmaking.CHARGE_K);
    private double liningWear;
    private int blownSeconds;
    private long blastTick = Long.MIN_VALUE;

    public ConverterBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.CONVERTER_ENTITY.get(), pos, state);
    }

    public Cell.Lining lining() {
        return getBlockState().is(IronworksModule.BASIC_CONVERTER.get()) ? Cell.Lining.BASIC : Cell.Lining.ACIDIC;
    }

    public Mixture bath() {
        return bath;
    }

    public boolean hasCharge() {
        return Steelmaking.ironMol(bath) > 1e-6;
    }

    public Phase phase() {
        return Steelmaking.phase(bath, lining());
    }

    public int blownSeconds() {
        return blownSeconds;
    }

    public double liningLeft() {
        return Math.max(0, 1 - liningWear / Steelmaking.CONVERTER_LINING_MOL);
    }

    public boolean blowing() {
        return level != null && level.getGameTime() - blastTick <= BLAST_HOLD_TICKS;
    }

    public double temperature() {
        return hasCharge() ? Steelmaking.blowTemperature(charged, bath) : Heat.AMBIENT_K;
    }

    /** 兑铁水：返回收下的铁量，mol。吹过的炉子要先出钢才能再兑。 */
    public double accept(Mixture hotMetal) {
        double room = CAPACITY_FE_MOL - Steelmaking.ironMol(bath);
        double available = IronProperties.ironMol(hotMetal);
        if (blownSeconds > 0 || room <= 1e-6 || available <= 1e-6) {
            return 0;
        }
        double taken = Math.min(room, available);
        Mixture portion = IronworksModule.freeCarbon(CastIron.portion(hotMetal, taken)).atTemperature(Steelmaking.CHARGE_K);
        bath = bath.plusAll(portion);
        charged = charged.plusAll(portion);
        setChanged();
        return taken;
    }

    /** 鼓风机吹一秒。 */
    public void blow(double ratio) {
        if (!hasCharge() || level == null) return;
        blastTick = level.getGameTime();
        Mixture before = bath;
        Phase was = phase();
        bath = Steelmaking.blowSecond(bath, lining(), Steelmaking.blowOxygen(bath, ratio));
        blownSeconds++;
        liningWear += Steelmaking.liningAttack(bath, lining(), before) * 1000 / Math.max(1, Steelmaking.ironMol(bath));
        DeviceBlock.setLit(level, worldPosition, true);
        Phase now = phase();
        if (now != was && level instanceof ServerLevel server) {
            if (now == Phase.END) Milestones.awardNear(server, worldPosition, 16, "steam/ninety_seconds");
            if (was == Phase.AFTERBLOW && now != Phase.AFTERBLOW) Milestones.awardNear(server, worldPosition, 16, "steam/phosphorus");
        }
        if (liningWear >= Steelmaking.CONVERTER_LINING_MOL) {
            breakOut();
        }
        setChanged();
    }

    /** 炉衬吃穿：钢水漏光，转炉报废。 */
    private void breakOut() {
        bath = Mixture.empty(Steelmaking.CHARGE_K);
        charged = bath;
        level.destroyBlock(worldPosition, false);
    }

    /** 出钢：钢锭和渣落在转炉前面。返回钢锭根数。 */
    public int pour() {
        if (!hasCharge() || level == null) return 0;
        BlockPos out = worldPosition.relative(getBlockState().getValue(DeviceBlock.FACING));
        Mixture steel = Steelmaking.steel(bath);
        Mixture slag = Steelmaking.slag(bath);
        int bars = 0;
        for (ItemStack stack : IronworksModule.steelBars(steel, 1500, level.getGameTime())) {
            bars += stack.getCount();
            Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5, stack);
        }
        int phosphate = Steelmaking.thomasPhosphate(slag);
        for (int left = phosphate; left > 0; left -= 64) {
            Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5,
                    new ItemStack(LifeModule.THOMAS_PHOSPHATE.get(), Math.min(64, left)));
        }
        Mixture rest = slag.filter(substance -> !substance.id().equals("tricalcium_phosphate"));
        int pieces = (int) Math.floor(rest.totalMoles() / BlastFurnaceBlockEntity.SLAG_ITEM_MOL + 1e-9);
        for (int left = pieces; left > 0; left -= 64) {
            Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5,
                    new ItemStack(IronworksModule.BLAST_FURNACE_SLAG.get(), Math.min(64, left)));
        }
        bath = Mixture.empty(Steelmaking.CHARGE_K);
        charged = bath;
        blownSeconds = 0;
        DeviceBlock.setLit(level, worldPosition, false);
        setChanged();
        return bars;
    }

    private static double limeMol(ItemStack stack) {
        if (IronworksModule.isPig(stack) || IronworksModule.isCoke(stack)) return 0;
        Mixture mixture = Compositions.of(stack);
        return BlastFurnaceRules.ironMol(mixture) > 0 ? 0 : mixture.amountOf(TRTRSubstances.CALCIUM_OXIDE);
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(IronworksModule.SPIEGELEISEN.get()) || limeMol(held) > 0;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(IronworksModule.SPIEGELEISEN.get())) {
            if (hasCharge()) {
                bath = Steelmaking.recarburise(bath, IronworksModule.freeCarbon(Compositions.of(held)));
                held.consume(1, player);
            }
        } else {
            // lime may go in before the iron: the whole stack at once
            bath = bath.plus(TRTRSubstances.CALCIUM_OXIDE, limeMol(held) * held.getCount());
            held.consume(held.getCount(), player);
        }
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (hasCharge() && !blowing() && blownSeconds > 0) {
            int bars = pour();
            player.displayClientMessage(Component.translatable("message.trtr.converter.poured", bars), true);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    public Component status() {
        if (!hasCharge()) {
            return Component.translatable("message.trtr.converter.empty", (int) Math.round(liningLeft() * 100));
        }
        return Component.translatable("message.trtr.converter.status",
                String.format(Locale.ROOT, "%.0f", Steelmaking.ironMol(bath) / Steelmaking.INGOT_FE_MOL),
                Component.translatable("message.trtr.converter.flame." + (blownSeconds == 0 ? "waiting" : phase().key())),
                blownSeconds, (int) Math.round(liningLeft() * 100));
    }

    @Override
    public void dropContents() {
        // molten charge is lost with the vessel
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("bath", MixtureNbt.write(bath));
        tag.put("charged", MixtureNbt.write(charged));
        tag.putDouble("lining_wear", liningWear);
        tag.putInt("blown", blownSeconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        bath = MixtureNbt.read(tag.getCompound("bath")).atTemperature(Steelmaking.CHARGE_K);
        charged = MixtureNbt.read(tag.getCompound("charged")).atTemperature(Steelmaking.CHARGE_K);
        liningWear = tag.getDouble("lining_wear");
        blownSeconds = tag.getInt("blown");
    }
}
