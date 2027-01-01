package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.chem.Heat;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.ChronicLoad;
import com.trtr.process.Cupellation;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 灰吹炉：单方块，通用炉窑模型的固定参数特例，可鼓风。先放灰皿，再放粗铅；烧到 1170 K 以上并鼓风，
 * 铅氧化成密陀僧被灰皿吸走。铅吹尽时方块状态 FLASH 置真，空手取下银扣和吃饱的灰皿。
 */
public class CupellationHearthBlockEntity extends FurnaceBlockEntity implements FurnaceStation, Fumes.Source {
    public static final FurnaceParams PARAMS = FurnaceParams.builder().blast(true).build();

    private Mixture cupel = Mixture.empty(Heat.AMBIENT_K);
    private double absorbed;
    private Mixture metal = Mixture.empty(Heat.AMBIENT_K);
    private boolean fuming;

    public CupellationHearthBlockEntity(BlockPos pos, BlockState state) {
        super(LeadSilverModule.CUPELLATION_HEARTH_ENTITY.get(), pos, state);
    }

    @Override
    public FurnaceParams params() {
        return PARAMS;
    }

    public boolean hasCupel() {
        return !cupel.isEmpty();
    }

    public Mixture metal() {
        return metal;
    }

    public double absorbed() {
        return absorbed;
    }

    public boolean flashed() {
        return getBlockState().getValue(CupellationHearthBlock.FLASH);
    }

    private double room() {
        return hasCupel() ? Cupellation.CUPEL_CAPACITY_MOL - absorbed : 0;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return metal.plusAll(cupel);
    }

    @Override
    protected void process() {
        // The blast counter has already been run down for this second: a pump lasts while any of it is left.
        Cupellation.Step step = Cupellation.step(metal, furnace.temperature(), furnace.blastSeconds() > 0, room());
        fuming = step.oxidised() > 0;
        if (fuming) {
            metal = step.metal();
            absorbed += step.absorbed();
            if (level != null) {
                Fumes.release(level, worldPosition, Mixture.of(Heat.AMBIENT_K, LITHARGE, step.fume()));
            }
        }
        syncFlash();
    }

    /** 吹着的时候冒铅烟。 */
    @Override
    public double fume(ChronicLoad.Kind kind) {
        return kind == ChronicLoad.Kind.LEAD && fuming ? ChronicLoad.LEAD_FUME_PER_SECOND : 0;
    }

    private void syncFlash() {
        boolean flash = hasCupel() && Cupellation.finished(metal);
        if (level != null && getBlockState().getValue(CupellationHearthBlock.FLASH) != flash) {
            level.setBlock(worldPosition, getBlockState().setValue(CupellationHearthBlock.FLASH, flash), 3);
        }
    }

    private static boolean cupellable(ItemStack stack) {
        LeadAlloys.Cast kind = LeadAlloys.classify(Compositions.of(stack));
        return (kind == LeadAlloys.Cast.LEAD || kind == LeadAlloys.Cast.CRUDE_LEAD)
                && (stack.is(LeadSilverModule.CRUDE_LEAD.get()) || stack.is(LeadSilverModule.LEAD_INGOT.get()));
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(LeadSilverModule.CUPEL.get()) || cupellable(stack)
                || stack.getItem() instanceof net.minecraft.world.item.ShovelItem;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.getItem() instanceof net.minecraft.world.item.ShovelItem) {
            int portions = rake();
            if (portions > 0) {
                KnappingMenu.give(player, new ItemStack(LeadSilverModule.LITHARGE_ITEM.get(), portions));
            }
            return portions > 0;
        }
        if (stack.is(LeadSilverModule.CUPEL.get())) {
            if (hasCupel()) return false;
            cupel = Compositions.of(stack);
            absorbed = 0;
        } else {
            Mixture added = Compositions.of(stack);
            double leadAfter = metal.amountOf(LEAD) + added.amountOf(LEAD);
            if (!hasCupel() || leadAfter * Cupellation.ABSORBED_SHARE > room() + 1e-9) return false;
            metal = metal.plusAll(added);
        }
        stack.consume(1, player);
        syncFlash();
        setChanged();
        return true;
    }

    /** 此刻收不收这一件灰皿或粗铅（漏斗先问再给）。 */
    public boolean wouldCharge(ItemStack stack) {
        if (stack.is(LeadSilverModule.CUPEL.get())) return !hasCupel();
        return cupellable(stack) && hasCupel()
                && (metal.amountOf(LEAD) + Compositions.of(stack).amountOf(LEAD)) * Cupellation.ABSORBED_SHARE <= room() + 1e-9;
    }

    /** 灰皿连同吸进去的密陀僧；没用过的原样退回。 */
    private ItemStack cupelItem() {
        return absorbed > 1e-9 ? Compositions.with(LeadSilverModule.SPENT_CUPEL.get(), Cupellation.spentCupel(cupel, absorbed))
                : new ItemStack(LeadSilverModule.CUPEL.get());
    }

    /**
     * 用锹耙灰皿边上的密陀僧（docs/013 灰吹法：密陀僧是灰吹炉的主产物）：灰皿里吸着的 PbO 每够 1.35 mol 耙出一份，
     * 灰皿腾出地方接着吸。返回耙出的份数。
     */
    public int rake() {
        int portions = (int) Math.floor(absorbed / LeadSilverModule.LITHARGE_MOL + 1e-9);
        if (portions > 0) {
            absorbed -= portions * LeadSilverModule.LITHARGE_MOL;
            setChanged();
        }
        return portions;
    }

    /** 取下皿上的东西：吹完了是银扣，没吹完是剩下的粗铅；灰皿一并取下。 */
    public java.util.List<ItemStack> takeAll() {
        java.util.List<ItemStack> out = new java.util.ArrayList<>();
        if (!metal.isEmpty()) {
            Mixture cold = metal.atTemperature(Heat.AMBIENT_K);
            out.add(Compositions.with(Cupellation.finished(metal) ? LeadSilverModule.SILVER_BUTTON.get()
                    : LeadSilverModule.CRUDE_LEAD.get(), cold));
        }
        if (hasCupel()) {
            out.add(cupelItem());
        }
        metal = Mixture.empty(Heat.AMBIENT_K);
        cupel = Mixture.empty(Heat.AMBIENT_K);
        absorbed = 0;
        syncFlash();
        setChanged();
        return out;
    }

    @Override
    public void useEmpty(Player player) {
        // Mid-blow the lead is a seething puddle: only a finished button, or a cold hearth, can be cleared.
        if (Cupellation.finished(metal) || metal.isEmpty() || furnace.temperature() < LeadAlloys.LEAD_MELT_K) {
            takeAll().forEach(stack -> KnappingMenu.give(player, stack));
        }
    }

    @Override
    public Component status() {
        String key = !hasCupel() ? "message.trtr.cupellation.no_cupel"
                : Cupellation.finished(metal) ? "message.trtr.cupellation.flash"
                : metal.isEmpty() ? "message.trtr.cupellation.empty" : "message.trtr.cupellation.blowing";
        return Component.translatable(key, fireColorText(), fuelCount(),
                String.format(java.util.Locale.ROOT, "%.1f", metal.amountOf(LEAD)));
    }

    @Override
    public void dropContents() {
        takeAll().forEach(this::drop);
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("cupel", MixtureNbt.write(cupel));
        tag.put("metal", MixtureNbt.write(metal));
        tag.putDouble("absorbed", absorbed);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cupel = MixtureNbt.read(tag.getCompound("cupel"));
        metal = MixtureNbt.read(tag.getCompound("metal"));
        absorbed = tag.getDouble("absorbed");
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
