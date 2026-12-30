package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.FluidItems;
import com.trtr.process.Weathering;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 风化床：保存堆着的矿和长出来的矾；规则在 process.Weathering。 */
public class WeatheringBedBlockEntity extends BlockEntity {
    /** 胆矾攒够这么多才收得起来（mol CuSO4）。 */
    public static final double BLUE_VITRIOL_MIN_MOL = 1;

    private Mixture ore = Mixture.empty(Heat.AMBIENT_K);
    private Mixture salts = Mixture.empty(Heat.AMBIENT_K);
    private int pieces;

    public WeatheringBedBlockEntity(BlockPos pos, BlockState state) {
        super(LeadSilverModule.WEATHERING_BED_ENTITY.get(), pos, state);
    }

    public int pieces() {
        return pieces;
    }

    public Mixture ore() {
        return ore;
    }

    public Mixture salts() {
        return salts;
    }

    public static boolean accepts(ItemStack stack) {
        return LeadSilverModule.isOreItem(stack) && Weathering.weatherable(Compositions.of(stack));
    }

    public boolean pile(ItemStack stack) {
        if (pieces >= Weathering.CAPACITY_ITEMS) {
            return false;
        }
        ore = ore.plusAll(Compositions.of(stack));
        pieces++;
        setChanged();
        return true;
    }

    /** 一次风化（方块的随机刻；测试直接调用）。 */
    public void weather(boolean raining) {
        if (level instanceof net.minecraft.server.level.ServerLevel) {
            com.trtr.integration.ReactionWatch.step(this, () -> {
                Weathering.Step step = Weathering.step(ore, raining);
                ore = step.ore();
                salts = salts.plusAll(step.salts());
            });
        } else {
            Weathering.Step step = Weathering.step(ore, raining);
            ore = step.ore();
            salts = salts.plusAll(step.salts());
        }
        setChanged();
    }

    /** 收矾：绿矾按份成物品，零头留在床上；胆矾攒够 1 mol 一并收成一包晶体。 */
    public List<ItemStack> gather() {
        List<ItemStack> out = new ArrayList<>();
        int portions = (int) Math.floor(salts.amountOf(FERROUS_SULFATE) / Weathering.VITRIOL_MOL + 1e-9);
        if (portions > 0) {
            out.add(new ItemStack(LeadSilverModule.GREEN_VITRIOL.get(), portions));
            salts = salts.plus(FERROUS_SULFATE, -portions * Weathering.VITRIOL_MOL);
        }
        double blue = salts.amountOf(COPPER_SULFATE);
        if (blue + 1e-9 >= BLUE_VITRIOL_MIN_MOL) {
            out.add(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, COPPER_SULFATE, blue)));
            salts = salts.plus(COPPER_SULFATE, -blue);
        }
        if (!out.isEmpty()) setChanged();
        return out;
    }

    /** 清走矿渣（成分原样带走，没风化完的矿也在里面）。 */
    public List<ItemStack> clear() {
        List<ItemStack> out = new ArrayList<>();
        if (!ore.isEmpty()) {
            out.add(Compositions.with(TRTRItems.SLAG.get(), ore));
        }
        ore = Mixture.empty(Heat.AMBIENT_K);
        pieces = 0;
        setChanged();
        return out;
    }

    public Component status() {
        double sulfide = ore.amountOf(PYRITE) + ore.amountOf(CHALCOPYRITE);
        return Component.translatable("message.trtr.weathering_bed.status", pieces,
                String.format(java.util.Locale.ROOT, "%.1f", sulfide),
                String.format(java.util.Locale.ROOT, "%.1f", salts.totalMoles()));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("ore", MixtureNbt.write(ore));
        tag.put("salts", MixtureNbt.write(salts));
        tag.putInt("pieces", pieces);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ore = MixtureNbt.read(tag.getCompound("ore"));
        salts = MixtureNbt.read(tag.getCompound("salts"));
        pieces = tag.getInt("pieces");
    }

    /** 状态变了就把外观属性对上（docs/033）；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
