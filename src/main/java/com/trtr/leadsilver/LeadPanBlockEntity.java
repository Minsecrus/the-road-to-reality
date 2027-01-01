package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.ChronicLoad;
import com.trtr.process.LeadSmelting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** 铅锅：保存锅里的料和锅温；规则在 process.LeadSmelting。 */
public class LeadPanBlockEntity extends BlockEntity implements Fumes.Source, com.trtr.measure.Heated {
    public static final int STEP_TICKS = 20;
    /** 篝火和明火上的锅温：暗红，与堆烧同温，刚好落在方铅矿焙烧的窗口里。 */
    public static final double CAMPFIRE_K = 950;

    /** 刮出来的残料里铜占到这个份额（摩尔），就算熔析剩下的粗铜。 */
    public static final double LIQUATED_COPPER_PURITY = 0.9;

    private final com.trtr.chem.Portions ladle = new com.trtr.chem.Portions();
    private Mixture contents = Mixture.empty(Heat.AMBIENT_K);
    private double temperature = Heat.AMBIENT_K;
    private boolean fuming;

    public LeadPanBlockEntity(BlockPos pos, BlockState state) {
        super(LeadSilverModule.LEAD_PAN_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, LeadPanBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
            com.trtr.integration.ReactionWatch.step(entity, entity::stepSecond);
        }
    }

    public Mixture contents() {
        return contents;
    }

    public double temperature() {
        return temperature;
    }

    /** 锅底的火：篝火与明火 950 K；架在窑、炉上取它们的炉温；没有火就是当地气温。 */
    public double heatSourceK() {
        if (level == null) return Heat.AMBIENT_K;
        BlockPos below = worldPosition.below();
        BlockState state = level.getBlockState(below);
        if (state.getBlock() instanceof CampfireBlock && state.getValue(CampfireBlock.LIT) || state.is(BlockTags.FIRE)) {
            return CAMPFIRE_K;
        }
        BlockEntity entity = level.getBlockEntity(below);
        if (entity instanceof FurnaceBlockEntity furnace) return furnace.temperature();
        return state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT) ? CAMPFIRE_K : Atmosphere.ambientK(level, worldPosition);
    }

    /** 能投进锅里的东西：木炭，或带铅、锡、银成分的物品。 */
    public static boolean accepts(ItemStack stack) {
        if (stack.is(Items.CHARCOAL)) {
            return true;
        }
        Mixture mixture = Compositions.of(stack);
        return LeadSmelting.leadAtoms(mixture) > 0 || mixture.contains(SILVER)
                || mixture.contains(TRTRSubstances.TIN);
    }

    public boolean charge(ItemStack stack) {
        Mixture added = Compositions.of(stack);
        if (added.isEmpty() || contents.totalMoles() + added.totalMoles() > LeadSmelting.PAN_CAPACITY_MOL + 1e-9) {
            return false;
        }
        contents = contents.plusAll(added);
        setChanged();
        return true;
    }

    /** 一步 = 一秒。测试直接调用。 */
    public void stepSecond() {
        temperature = Heat.step(temperature, heatSourceK());
        LeadSmelting.PanStep step = LeadSmelting.panStep(contents, temperature);
        contents = step.contents();
        boolean roasting = step.gases().amountOf(TRTRSubstances.SULFUR_DIOXIDE) > 1e-9;
        fuming = LeadSmelting.leadAtoms(contents) > 0 && (roasting || LeadSmelting.panMolten(contents, temperature));
        if (level != null) {
            Fumes.release(level, worldPosition, step.gases());
        }
        setChanged();
    }

    /** 锅里有熔铅或正在烧方铅矿时冒铅烟。 */
    @Override
    public double fume(ChronicLoad.Kind kind) {
        return kind == ChronicLoad.Kind.LEAD && fuming ? ChronicLoad.LEAD_FUME_PER_SECOND : 0;
    }

    public boolean molten() {
        return LeadSmelting.panMolten(contents, temperature);
    }

    /** 舀出一锭（10 mol）；没熔化或不够一锭返回空。 */
    public ItemStack ladle() {
        Mixture metal = LeadSmelting.panMetal(contents);
        if (!molten() || metal.totalMoles() + 1e-9 < Compositions.INGOT_MOL) {
            return ItemStack.EMPTY;
        }
        Mixture poured = ladle.pour(metal, Compositions.INGOT_MOL).atTemperature(Heat.AMBIENT_K);
        ItemStack ingot = Castings.ingot(poured);
        if (ingot == null) {
            ingot = Compositions.with(LeadSilverModule.CRUDE_LEAD.get(), poured);
        }
        contents = contents.minus(poured);
        setChanged();
        return com.trtr.forge.Workpieces.hot(ingot, Math.min(temperature, com.trtr.chem.MaterialProperties.liquidus(poured)), level, worldPosition);
    }

    /** 把锅刮干净：不够一锭的金属成一小块，其余成渣（熔析剩下的铜成粗铜）。成分原样带走。 */
    public List<ItemStack> scrape() {
        List<ItemStack> out = new ArrayList<>();
        Mixture metal = LeadSmelting.panMetal(contents).atTemperature(Heat.AMBIENT_K);
        Mixture residue = LeadSmelting.panResidue(contents).atTemperature(Heat.AMBIENT_K);
        if (metal.totalMoles() > 1e-9) {
            ItemStack lump = Castings.ingot(metal);
            out.add(lump != null ? lump : Compositions.with(LeadSilverModule.CRUDE_LEAD.get(), metal));
        }
        if (residue.totalMoles() > 1e-9) {
            // What liquation leaves behind is copper, not dross.
            boolean copper = residue.purityOf(TRTRSubstances.COPPER) >= LIQUATED_COPPER_PURITY;
            out.add(Compositions.with(copper ? TRTRItems.CRUDE_COPPER.get() : TRTRItems.SLAG.get(), residue));
        }
        for (ItemStack lump : out) com.trtr.forge.Workpieces.hot(lump, temperature, level, worldPosition);
        contents = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
        return out;
    }

    public Component status() {
        Mixture metal = LeadSmelting.panMetal(contents);
        String key = contents.isEmpty() ? "message.trtr.lead_pan.empty"
                : molten() ? "message.trtr.lead_pan.molten" : "message.trtr.lead_pan.solid";
        return Component.translatable(key, Component.translatable("fire.trtr." + Heat.FireColor.of(temperature).key()),
                String.format(java.util.Locale.ROOT, "%.1f", metal.totalMoles() / Compositions.INGOT_MOL));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("contents", MixtureNbt.write(contents));
        tag.putDouble("temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        contents = MixtureNbt.read(tag.getCompound("contents"));
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
    }

    /** 状态变了就把外观属性对上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }
}
