package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.FluidItems;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.ChronicLoad;
import com.trtr.process.FurnaceParams;
import com.trtr.process.RetortRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 下行蒸馏罐：单方块，通用炉窑模型的固定参数特例（不鼓风：木柴 1150 K，木炭 1300 K）。
 * 罐里的料按 process.RetortRules 反应，凝下来的锌、汞、硫、三氧化硫存在冷凝室里：
 * 空手取锌锭和硫磺，玻璃瓶接汞，装了水的陶罐或木桶把三氧化硫接成硫酸。蹲下空手清出残渣。
 */
public class RetortBlockEntity extends FurnaceBlockEntity implements FurnaceStation, Fumes.Source,
        com.trtr.fluid.ItemPort.Device {
    public static final FurnaceParams PARAMS = FurnaceParams.builder().build();
    /** 接酸的水至少是三氧化硫消耗量的这么多倍，免得接出发烟的浓酸。 */
    public static final double MIN_WATER_MB_PER_MOL = 50;

    private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
    private Mixture condensate = Mixture.empty(Heat.AMBIENT_K);
    private double mercuryFume;

    public RetortBlockEntity(BlockPos pos, BlockState state) {
        super(LeadSilverModule.ZINC_RETORT_ENTITY.get(), pos, state);
    }

    @Override
    public FurnaceParams params() {
        return PARAMS;
    }

    public Mixture charge() {
        return charge;
    }

    public Mixture condensate() {
        return condensate;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return charge;
    }

    @Override
    protected void process() {
        mercuryFume = 0;
        if (charge.isEmpty()) {
            return;
        }
        RetortRules.Result result = RetortRules.step(charge, furnace.temperature());
        charge = result.residue().atTemperature(Heat.AMBIENT_K);
        condensate = condensate.plusAll(result.condensate());
        mercuryFume = result.lost().amountOf(MERCURY) * ChronicLoad.MERCURY_PER_MOL;
        if (level != null && !result.lost().isEmpty()) {
            Fumes.release(level, worldPosition, result.lost());
        }
    }

    /** 这一秒从缝里跑掉的汞蒸气。 */
    @Override
    public double fume(ChronicLoad.Kind kind) {
        return kind == ChronicLoad.Kind.MERCURY ? mercuryFume : 0;
    }

    private boolean acidCatcher(ItemStack stack) {
        return FluidItems.capacity(stack) > 0 && condensate.amountOf(SULFUR_TRIOXIDE) > 1e-9
                && FluidItems.content(stack).waterMb() >= condensate.amountOf(SULFUR_TRIOXIDE) * MIN_WATER_MB_PER_MOL;
    }

    private boolean mercuryCatcher(ItemStack stack) {
        return stack.is(Items.GLASS_BOTTLE) && condensate.amountOf(MERCURY) + 1e-9 >= LeadSilverModule.MERCURY_FLASK_MOL;
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return acidCatcher(stack) || stack.is(Items.GLASS_BOTTLE) || FluidItems.capacity(stack) > 0
                || RetortRules.distillable(Compositions.of(stack));
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (mercuryCatcher(stack)) {
            condensate = condensate.plus(MERCURY, -LeadSilverModule.MERCURY_FLASK_MOL);
            stack.consume(1, player);
            KnappingMenu.give(player, new ItemStack(LeadSilverModule.MERCURY_FLASK.get()));
            setChanged();
            return true;
        }
        if (acidCatcher(stack)) {
            double trioxide = condensate.amountOf(SULFUR_TRIOXIDE);
            ItemStack vessel = stack.split(1);
            Solution water = FluidItems.content(vessel);
            // SO3 + H2O -> H2SO4: each mole takes a mole of water with it.
            FluidItems.setContent(vessel, Solution.of(water.waterMb() - trioxide * Solution.WATER_MOLAR_MASS,
                    water.solutes().plus(SULFURIC_ACID, trioxide), water.suspended(), water.temperatureK()));
            condensate = condensate.plus(SULFUR_TRIOXIDE, -trioxide);
            KnappingMenu.give(player, vessel);
            setChanged();
            return true;
        }
        if (stack.is(Items.GLASS_BOTTLE) || FluidItems.capacity(stack) > 0) {
            return false;
        }
        return chargeItem(stack, player);
    }

    /** 往罐里装一件料（木炭由方块从顶面送进来）。 */
    public boolean chargeItem(ItemStack stack, Player player) {
        Mixture added = Compositions.of(stack);
        if (added.isEmpty() || charge.totalMoles() + added.totalMoles() > RetortRules.CAPACITY_MOL + 1e-9) {
            return false;
        }
        charge = charge.plusAll(added);
        stack.consume(1, player);
        setChanged();
        return true;
    }

    /** 漏斗口（docs/014）：投可蒸馏的料和燃料，从下面接锌锭和硫磺。
     * 木炭两用：罐里的氧化锌还缺还原剂时装进罐（和顶面右键一样），不缺就当燃料。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        boolean charcoal = one.is(Items.CHARCOAL);
        if (charcoal && wantsCarbon()) {
            Mixture added = Compositions.of(one);
            if (charge.totalMoles() + added.totalMoles() <= RetortRules.CAPACITY_MOL + 1e-9) {
                if (!simulate) {
                    charge = charge.plusAll(added);
                    setChanged();
                }
                return true;
            }
        }
        com.trtr.process.FurnaceFuel fuel = fuelOf(one);
        if (fuel != null) {
            if (fuelCount() >= params().fuelCapacity()) return false;
            if (!simulate) addFuel(fuel);
            return true;
        }
        Mixture added = Compositions.of(one);
        // Room is kept for the charcoal the zinc of the charge still wants, which a hopper also brings: an ore hopper
        // alone would otherwise fill the pot to the brim and the reductant could never get in.
        if (added.isEmpty() || !RetortRules.distillable(added)
                || charge.totalMoles() + added.totalMoles() + reductantRoom(charge.plusAll(added)) > RetortRules.CAPACITY_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            charge = charge.plusAll(added);
            setChanged();
        }
        return true;
    }

    /** Room, in mol, for whole pieces of charcoal enough to reduce the zinc of this charge. */
    private static double reductantRoom(Mixture charge) {
        double wanted = charge.amountOf(com.trtr.chem.LeadSilverSubstances.SMITHSONITE)
                + charge.amountOf(com.trtr.chem.LeadSilverSubstances.ZINC_OXIDE) - charge.amountOf(com.trtr.chem.TRTRSubstances.CARBON);
        if (wanted <= 1e-9) return 0;
        double piece = Compositions.of(new ItemStack(Items.CHARCOAL)).amountOf(com.trtr.chem.TRTRSubstances.CARBON);
        return piece <= 0 ? wanted : Math.ceil(wanted / piece - 1e-9) * piece;
    }

    /** 罐里的锌料（炉甘石、氧化锌）还缺多少还原碳。 */
    private boolean wantsCarbon() {
        double zinc = charge.amountOf(com.trtr.chem.LeadSilverSubstances.SMITHSONITE)
                + charge.amountOf(com.trtr.chem.LeadSilverSubstances.ZINC_OXIDE);
        return zinc > charge.amountOf(com.trtr.chem.TRTRSubstances.CARBON) + 1e-9;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (max <= 0) return ItemStack.EMPTY;
        if (condensate.amountOf(ZINC) + 1e-9 >= Compositions.INGOT_MOL) {
            if (!simulate) {
                condensate = condensate.plus(ZINC, -Compositions.INGOT_MOL);
                setChanged();
            }
            return new ItemStack(LeadSilverModule.ZINC_INGOT.get());
        }
        if (condensate.amountOf(SULFUR) + 1e-9 >= LeadSilverModule.SULFUR_MOL) {
            if (!simulate) {
                condensate = condensate.plus(SULFUR, -LeadSilverModule.SULFUR_MOL);
                setChanged();
            }
            return new ItemStack(LeadSilverModule.SULFUR.get());
        }
        // A spent charge (nothing left in it that distils) comes out below as slag, so that fresh ore has room:
        // the same as clearing the residue by hand, which needs no skill.
        if (!charge.isEmpty() && !RetortRules.distillable(charge)) {
            if (simulate) return Compositions.with(TRTRItems.SLAG.get(), charge);
            return takeResidue();
        }
        return ItemStack.EMPTY;
    }

    /** 从冷凝室取一件成品：够一锭的锌，或够一份的硫磺。 */
    public ItemStack takeProduct() {
        if (condensate.amountOf(ZINC) + 1e-9 >= Compositions.INGOT_MOL) {
            condensate = condensate.plus(ZINC, -Compositions.INGOT_MOL);
            setChanged();
            return new ItemStack(LeadSilverModule.ZINC_INGOT.get());
        }
        if (condensate.amountOf(SULFUR) + 1e-9 >= LeadSilverModule.SULFUR_MOL) {
            condensate = condensate.plus(SULFUR, -LeadSilverModule.SULFUR_MOL);
            setChanged();
            return new ItemStack(LeadSilverModule.SULFUR.get());
        }
        return ItemStack.EMPTY;
    }

    /** 清出罐里的残渣（成分原样带走）。 */
    public ItemStack takeResidue() {
        if (charge.isEmpty()) {
            return ItemStack.EMPTY;
        }
        // 蒸完汞齐，罐里剩的是金银：按金属出（银扣），不是渣。
        boolean noble = com.trtr.process.Cupellation.noble(charge) >= 0.9 * charge.totalMoles();
        ItemStack residue = Compositions.with(noble ? LeadSilverModule.SILVER_BUTTON.get() : TRTRItems.SLAG.get(), charge);
        charge = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
        return residue;
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack taken = player.isShiftKeyDown() ? takeResidue() : takeProduct();
        if (!taken.isEmpty()) {
            KnappingMenu.give(player, taken);
        }
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.retort.status", fireColorText(), fuelCount(),
                amount(charge.totalMoles()), amount(condensate.amountOf(ZINC)), amount(condensate.amountOf(MERCURY)),
                amount(condensate.amountOf(SULFUR)), amount(condensate.amountOf(SULFUR_TRIOXIDE)));
    }

    private static String amount(double mol) {
        return String.format(java.util.Locale.ROOT, "%.1f", mol);
    }

    @Override
    public void dropContents() {
        drop(takeResidue());
        // What is left in the receiver goes with the block: zinc and sulfur as lumps, mercury and trioxide are lost.
        Mixture solid = condensate.filter(substance -> substance == ZINC || substance == SULFUR);
        if (!solid.isEmpty()) {
            drop(Compositions.with(TRTRItems.SLAG.get(), solid));
        }
        condensate = Mixture.empty(Heat.AMBIENT_K);
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("charge", MixtureNbt.write(charge));
        tag.put("condensate", MixtureNbt.write(condensate));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        charge = MixtureNbt.read(tag.getCompound("charge"));
        condensate = MixtureNbt.read(tag.getCompound("condensate"));
    }
}
