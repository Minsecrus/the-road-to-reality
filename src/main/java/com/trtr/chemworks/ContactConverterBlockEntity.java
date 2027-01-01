package com.trtr.chemworks;

import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.heat.Fires;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.AcidRules;
import com.trtr.process.Sintering;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 接触法转化器（docs/014 M4b）：下面架火，膛温落在 700～900 K 且装着催化剂时把炉气里的 SO2
 * 转成 SO3，沿气路送去吸收塔。炉气里的砷使铂网不可逆地失活（每 mol 砷 5%），钒触媒耐砷但只有七成活性。
 * 砷最后积在转化器里，取下的铂网带着它的中毒史（成分组件）。
 */
public class ContactConverterBlockEntity extends BlockEntity
        implements FurnaceStation, DeviceBlock.Steppable, com.trtr.fluid.GasReceiver, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double SO2_CAP_MOL = 80;

    private double temperature = Heat.AMBIENT_K;
    private ItemStack catalyst = ItemStack.EMPTY;
    private double arsenicPassed;
    private double so2;

    public ContactConverterBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.CONTACT_CONVERTER_ENTITY.get(), pos, state);
    }

    public double temperature() {
        return temperature;
    }

    public double so2() {
        return so2;
    }

    public double arsenicPassed() {
        return arsenicPassed;
    }

    public ItemStack catalyst() {
        return catalyst;
    }

    /** 装着的触媒从多少度起烧结。 */
    private double sinterK() {
        return catalyst.is(ChemWorksModule.VANADIUM_CATALYST.get()) ? Sintering.VANADIUM_K : Sintering.PLATINUM_K;
    }

    /** 当前活性：铂按通过的砷折损，钒 0.7，再乘烧结剩下的（记在触媒的组件上）；没装催化剂为 0。 */
    public double activity() {
        if (catalyst.is(ChemWorksModule.PLATINUM_NET.get())) {
            return AcidRules.platinumActivity(arsenicPassed) * SynthesisModule.activity(catalyst);
        }
        if (catalyst.is(ChemWorksModule.VANADIUM_CATALYST.get())) {
            return AcidRules.VANADIUM_ACTIVITY * SynthesisModule.activity(catalyst);
        }
        return 0;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        Mixture rest = gas;
        double arsenic = rest.amountOf(BronzeSubstances.ARSENIC_TRIOXIDE);
        if (arsenic > 0) {
            arsenicPassed += arsenic;
            rest = rest.plus(BronzeSubstances.ARSENIC_TRIOXIDE, -arsenic);
            if (catalyst.is(ChemWorksModule.PLATINUM_NET.get())) {
                com.trtr.integration.ProgressLinks.catalystPoisoned(level, worldPosition, activity());
            }
        }
        double taken = Math.min(rest.amountOf(com.trtr.chem.TRTRSubstances.SULFUR_DIOXIDE), Math.max(0, SO2_CAP_MOL - so2));
        if (taken > 0) {
            so2 += taken;
            rest = rest.plus(com.trtr.chem.TRTRSubstances.SULFUR_DIOXIDE, -taken);
        }
        setChanged();
        return rest;
    }

    @Override
    public void stepSecond() {
        if (level == null) {
            return;
        }
        temperature = Fires.warm(level, worldPosition, temperature, Mixture.empty(Heat.AMBIENT_K));
        SynthesisModule.sinter(catalyst, temperature, sinterK());
        double converted = AcidRules.contactStep(so2, temperature, activity());
        if (converted > 1e-9 && level instanceof ServerLevel server) {
            so2 -= converted;
            Atmosphere.release(server, worldPosition, FluidSubstances.SULFUR_TRIOXIDE, converted);
            Civilization.reach(server, Milestone.SULFURIC_ACID);
        }
        setChanged();
    }

    private static boolean isCatalyst(ItemStack stack) {
        return stack.is(ChemWorksModule.PLATINUM_NET.get()) || stack.is(ChemWorksModule.VANADIUM_CATALYST.get());
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return isCatalyst(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (!catalyst.isEmpty() || !isCatalyst(stack)) {
            return false;
        }
        catalyst = stack.split(1);
        // 装回一张旧铂网时接着它上次的中毒史。
        arsenicPassed = Compositions.of(catalyst).amountOf(BronzeSubstances.ARSENIC_TRIOXIDE);
        setChanged();
        return true;
    }

    /** 空手取回催化剂；铂网把通过的砷带在成分里（失活不可恢复，回收要王水）。 */
    @Override
    public void useEmpty(Player player) {
        if (catalyst.isEmpty()) {
            return;
        }
        ItemStack taken = catalyst;
        catalyst = ItemStack.EMPTY;
        if (taken.is(ChemWorksModule.PLATINUM_NET.get()) && arsenicPassed > 1e-9) {
            taken.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(
                    Compositions.of(taken).plus(BronzeSubstances.ARSENIC_TRIOXIDE,
                            arsenicPassed - Compositions.of(taken).amountOf(BronzeSubstances.ARSENIC_TRIOXIDE))));
        }
        arsenicPassed = 0;
        KnappingMenu.give(player, taken);
        setChanged();
    }

    @Override
    public Component status() {
        return SynthesisModule.sinterWarning(Component.translatable("message.trtr.contact_converter.status", com.trtr.knowledge.Senses.heat(this, temperature),
                Math.round(activity() * 100),
                String.format(java.util.Locale.ROOT, "%.1f", so2),
                Component.translatable(AcidRules.inWindow(temperature)
                        ? "message.trtr.contact_converter.in_window" : "message.trtr.contact_converter.out_window")), catalyst, temperature, sinterK());
    }

    @Override
    public void dropContents() {
        if (level != null && !catalyst.isEmpty()) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition, catalyst);
            catalyst = ItemStack.EMPTY;
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("temperature", temperature);
        tag.putDouble("arsenic", arsenicPassed);
        tag.putDouble("so2", so2);
        if (!catalyst.isEmpty()) {
            tag.put("catalyst", catalyst.save(registries));
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        arsenicPassed = tag.getDouble("arsenic");
        so2 = tag.getDouble("so2");
        catalyst = ItemStack.parseOptional(registries, tag.getCompound("catalyst"));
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

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return temperature;
    }

    @Override
    public void holdK(double kelvin) {
        temperature = kelvin;
    }
}
