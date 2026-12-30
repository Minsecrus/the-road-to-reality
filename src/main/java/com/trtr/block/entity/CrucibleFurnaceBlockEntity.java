package com.trtr.block.entity;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.process.Crucible;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/** 坩埚炉（docs/012）：保存坩埚内容物、炉温、鼓风余量。熔炼规则在 process.Crucible。 */
public class CrucibleFurnaceBlockEntity extends ThermalBlockEntity implements com.trtr.forge.BlastTarget {
    public static final int BLAST_PER_PUMP = 5;
    public static final int BLAST_LIMIT = 10;
    public static final double RECYCLE_WEAR_LOSS = 0.2;

    private static final java.util.List<java.util.function.Predicate<ItemStack>> CHARGEABLE =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块登记可以装入坩埚的物品（成分由 Compositions 给出）。 */
    public static void registerChargeable(java.util.function.Predicate<ItemStack> rule) {
        CHARGEABLE.add(rule);
    }

    private static final java.util.List<java.util.function.BiFunction<TRTRItems.CastShape, Mixture, ItemStack>> CAST_RESULTS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块决定某种金属液浇进某种范得到什么物品（返回 null 表示不管）。先登记的优先。 */
    public static void registerCastResult(java.util.function.BiFunction<TRTRItems.CastShape, Mixture, ItemStack> rule) {
        CAST_RESULTS.add(rule);
    }

    private final Crucible crucible = new Crucible();
    private int blast;

    public CrucibleFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(TRTRBlockEntities.CRUCIBLE_FURNACE.get(), pos, state);
    }

    public Crucible crucible() {
        return crucible;
    }

    public boolean lidOpen() {
        return getBlockState().getValue(com.trtr.block.CrucibleFurnaceBlock.OPEN);
    }

    @Override
    public boolean blast() {
        pump();
        return true;
    }

    /** 风箱压一次：5 秒鼓风，最多积累 10 秒。 */
    public void pump() {
        blast = Math.min(BLAST_LIMIT, blast + BLAST_PER_PUMP);
        setChanged();
    }

    public int blastSeconds() {
        return blast;
    }

    @Override
    protected double targetTemperature(Heat.Fuel burning) {
        return Heat.furnaceTarget(burning, blast > 0);
    }

    @Override
    protected void process() {
        if (blast > 0) {
            blast--;
        }
        crucible.step(temperature, lidOpen());
    }

    /** 这件物品能否从炉口装进坩埚。 */
    public static boolean chargeable(ItemStack stack) {
        for (var rule : CHARGEABLE) {
            if (rule.test(stack)) return true;
        }
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get())
                || stack.is(TRTRItems.SLAG.get()) || stack.is(TRTRItems.CRUDE_COPPER.get())
                || stack.is(Items.COPPER_INGOT) || stack.is(Items.CHARCOAL)
                || TRTRItems.CastShape.ofMetalItem(stack) != null;
    }

    /** 一件物品带进坩埚的物料。用过的铜器按磨损折损（docs/012 回炉）。 */
    public static Mixture chargeOf(ItemStack stack) {
        Mixture mixture = Compositions.of(stack);
        if (TRTRItems.CastShape.ofTool(stack) != null && stack.isDamageableItem() && stack.getMaxDamage() > 0) {
            double wear = (double) stack.getDamageValue() / stack.getMaxDamage();
            mixture = mixture.scaled(1.0 - RECYCLE_WEAR_LOSS * wear);
        }
        return mixture;
    }

    /** 装入一件；装不下返回 false。 */
    /** 此刻装不装得下这一件（漏斗先问再给）。 */
    public boolean wouldCharge(ItemStack stack) {
        return crucible.fits(chargeOf(stack));
    }

    public boolean charge(ItemStack stack) {
        boolean added = crucible.add(chargeOf(stack));
        if (added) setChanged();
        return added;
    }

    public boolean canCast(TRTRItems.CastShape shape) {
        return crucible.canPour(temperature, shape.metalMol());
    }

    /** 浇铸一件。锭范出铜锭（铜 ≥ 98%）或粗铜；其余出带成分的工具头。 */
    public ItemStack cast(TRTRItems.CastShape shape) {
        Mixture poured = crucible.pour(shape.metalMol());
        setChanged();
        for (var rule : CAST_RESULTS) {
            ItemStack result = rule.apply(shape, poured);
            if (result != null) return result;
        }
        if (shape == TRTRItems.CastShape.INGOT) {
            return MaterialProperties.isIngotGrade(poured) ? new ItemStack(Items.COPPER_INGOT)
                    : Compositions.with(TRTRItems.CRUDE_COPPER.get(), poured);
        }
        // 没有工具头的范（钟范）而没有模块接手：浇出来的东西只能回炉。
        return Compositions.with(shape.head() == null ? TRTRItems.CRUDE_COPPER.get() : shape.head(), poured);
    }

    /** 扒渣；没熔化时等于清空坩埚。没有东西可扒返回空。 */
    public ItemStack skim() {
        Mixture removed = crucible.molten(temperature) ? crucible.skim() : crucible.dump();
        setChanged();
        return removed.isEmpty() ? ItemStack.EMPTY : Compositions.with(TRTRItems.SLAG.get(), removed);
    }

    /**
     * 熔体的一句话：以铜为主的（铜、青铜、砷铜）报成色，青铜按含锡量说颜色；别的金属（铅、锡、银、锌……）
     * 说是哪种金属的熔液，不再一律叫"铜液"。
     */
    public static Component moltenText(Mixture metal, double ingots) {
        String amount = String.format(java.util.Locale.ROOT, "%.1f", ingots);
        com.trtr.chem.Substance main = null;
        double most = 0;
        for (var entry : metal.asMap().entrySet()) {
            if (entry.getValue() > most) {
                most = entry.getValue();
                main = entry.getKey();
            }
        }
        if (main == null || main == com.trtr.chem.TRTRSubstances.COPPER
                || MaterialProperties.atomPercent(metal, com.trtr.chem.Element.CU) >= 50) {
            return Component.translatable("message.trtr.crucible_molten", amount,
                    Component.translatable("tooltip.trtr.copper." + com.trtr.chem.CopperAlloy.appearance(metal)));
        }
        return Component.translatable("message.trtr.crucible_molten_other",
                Component.translatable("substance.trtr." + main.id()), amount);
    }

    public Component status() {
        Component contents;
        if (crucible.isEmpty()) {
            contents = Component.translatable("message.trtr.crucible_empty");
        } else if (crucible.molten(temperature)) {
            contents = moltenText(crucible.metal(), crucible.pourable() / Compositions.INGOT_MOL);
        } else {
            contents = Component.translatable("message.trtr.crucible_solid");
        }
        return Component.translatable("message.trtr.furnace_status", fireColorText(), fuelCount(), contents);
    }

    public void dropContents() {
        Mixture rest = crucible.dump();
        if (!rest.isEmpty()) {
            drop(Compositions.with(TRTRItems.SLAG.get(), rest));
        }
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("crucible", MixtureNbt.write(crucible.contents()));
        tag.putInt("blast", blast);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        crucible.setContents(MixtureNbt.read(tag.getCompound("crucible")));
        blast = tag.getInt("blast");
    }
}
