package com.trtr.polymer;

import java.util.Locale;

import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerReactions;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.ItemPort;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.PolymerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 挤出机（docs/046）：螺杆把熔料从口模里顶出来，电线包覆机（1879 年的古塔胶机）就是它的前身。
 * 轴带动，机筒下面要有火；换口模（潜行空手）出不同的东西：裸线进去出绝缘电缆，PVC 出管子，
 * 聚乙烯吹成薄膜，生胶出胶管。机筒过热会把 PVC 烧分解，氯化氢从机头冒出来。
 * 聚四氟乙烯不熔流，这台机器吃不了它——去电阻炉里烧结。
 */
public class ExtruderBlockEntity extends MechanicalBlockEntity implements ItemPort.Device {
    public enum Die { CABLE, PIPE, FILM, HOSE }

    /** 机筒至多存的链节 mol。 */
    public static final double BUFFER_MOL = 8;

    private Mixture barrel = Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
    private ItemStack wire = ItemStack.EMPTY;
    private ItemStack out = ItemStack.EMPTY;
    private Die die = Die.CABLE;
    private double progress;

    public ExtruderBlockEntity(BlockPos pos, BlockState state) {
        super(PolymerModule.EXTRUDER_ENTITY.get(), pos, state);
    }

    public Die die() {
        return die;
    }

    /** 换口模（测试和展品直接调；玩家潜行空手点）。 */
    public void setDie(Die wanted) {
        die = wanted;
        progress = 0;
        setChanged();
    }

    public Mixture barrel() {
        return barrel;
    }

    private static boolean isPolymerStock(ItemStack held) {
        Mixture contents = com.trtr.component.Compositions.of(held);
        if (contents.amountOf(PolymerSubstances.PTFE) > 0) return false; // 不熔流，烧结去
        if (contents.amountOf(com.trtr.chem.IronworksChemistry.SULFUR) > 0) return false; // 硫化过的是热固的，熔不回去
        return contents.amountOf(PolymerSubstances.POLYETHYLENE) > 0 || contents.amountOf(PolymerSubstances.PVC) > 0
                || contents.amountOf(PolymerSubstances.HDPE) > 0
                || contents.amountOf(PolymerSubstances.NATURAL_RUBBER) > 0
                || contents.amountOf(PolymerSubstances.POLYBUTADIENE) > 0
                || contents.amountOf(PolymerSubstances.SBR) > 0;
    }

    private static boolean isWire(ItemStack held) {
        return held.is(com.trtr.electric.ElectricModule.OVERHEAD_WIRE.asItem());
    }

    @Override
    public boolean wants(ItemStack held) {
        return isPolymerStock(held) || isWire(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!insertItem(held.copyWithCount(1), false)) {
            player.displayClientMessage(status(), true);
            return;
        }
        if (!player.hasInfiniteMaterials()) held.shrink(1);
        player.displayClientMessage(status(), true);
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (isWire(one)) {
            if (!wire.isEmpty() && (!ItemStack.isSameItemSameComponents(wire, one) || wire.getCount() >= 16)) return false;
            if (!simulate) {
                if (wire.isEmpty()) wire = one.copyWithCount(1);
                else wire.grow(1);
                setChanged();
            }
            return true;
        }
        if (!isPolymerStock(one)) return false;
        Mixture polymers = com.trtr.component.Compositions.of(one)
                .filter(ExtruderBlockEntity::isInsulation);
        if (barrel.totalMoles() + polymers.totalMoles() > BUFFER_MOL) return false;
        if (!simulate) {
            barrel = barrel.plusAll(polymers);
            setChanged();
        }
        return true;
    }

    /** 机筒认的料。低压聚乙烯（HDPE）太硬，只走管口模；包线和吹膜仍是软料的活。 */
    private static boolean isInsulation(Substance substance) {
        return substance == PolymerSubstances.POLYETHYLENE || substance == PolymerSubstances.PVC
                || substance == PolymerSubstances.HDPE
                || substance == PolymerSubstances.NATURAL_RUBBER || substance == PolymerSubstances.POLYBUTADIENE
                || substance == PolymerSubstances.SBR;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (out.isEmpty()) return ItemStack.EMPTY;
        ItemStack taken = out.copyWithCount(Math.min(max, out.getCount()));
        if (!simulate) {
            out.shrink(taken.getCount());
            setChanged();
        }
        return taken;
    }

    /** 机筒里占大头的那种链节。 */
    private Substance mainPolymer() {
        Substance main = null;
        double most = 0;
        for (var entry : barrel.asMap().entrySet()) {
            if (isInsulation(entry.getKey()) && entry.getValue() > most) {
                most = entry.getValue();
                main = entry.getKey();
            }
        }
        return main;
    }

    private boolean rubberOnly(Substance main) {
        return main == PolymerSubstances.NATURAL_RUBBER || main == PolymerSubstances.POLYBUTADIENE
                || main == PolymerSubstances.SBR;
    }

    /** 管口模吃的料：低压聚乙烯的管承十个大气压，PVC 的四个；有硬料先出硬管。 */
    private Substance pipeStock() {
        return barrel.amountOf(PolymerSubstances.HDPE) >= PolymerRules.PIPE_POLYMER_MOL ? PolymerSubstances.HDPE
                : PolymerSubstances.PVC;
    }

    /** 这一刻做得出当前口模的东西吗（机筒料够、要线有线、出料口不堵）。 */
    private boolean canWork(double barrelK) {
        if (Double.isNaN(barrelK) || barrelK < PolymerRules.BARREL_MIN_K) return false;
        Substance main = mainPolymer();
        if (main == null) return false;
        if (!out.isEmpty() && out.getCount() >= out.getMaxStackSize()) return false;
        return switch (die) {
            // 硬聚乙烯挤不成皮和膜：太硬（docs/046）——软料的活它不顶
            case CABLE -> !wire.isEmpty() && main != PolymerSubstances.HDPE
                    && barrel.amountOf(main) >= PolymerRules.CABLE_POLYMER_MOL;
            case PIPE -> barrel.amountOf(pipeStock()) >= PolymerRules.PIPE_POLYMER_MOL;
            case FILM -> barrel.amountOf(PolymerSubstances.POLYETHYLENE) >= PolymerRules.FILM_POLYMER_MOL;
            case HOSE -> rubberOnly(main) && barrel.amountOf(main) >= PolymerRules.HOSE_RUBBER_MOL;
        };
    }

    private double barrelK() {
        return level == null ? Double.NaN : PolymerEntities.fireBelowK(level, worldPosition);
    }

    @Override
    public double demandWatts() {
        return canWork(barrelK()) ? PolymerRules.EXTRUDER_WATTS : 0;
    }

    @Override
    protected void work(double ratio) {
        if (!(level instanceof ServerLevel server)) return;
        double barrelK = barrelK();
        // PVC 烧过头分解：氯化氢从机头冒出来，炭留在机筒里结焦
        if (!Double.isNaN(barrelK) && barrelK >= PolymerRules.PVC_DECOMPOSES_K && barrel.amountOf(PolymerSubstances.PVC) > 0) {
            Reaction.Result result = PolymerReactions.PVC_DECOMPOSITION.solve(barrel.atTemperature(barrelK));
            if (result.occurred()) {
                barrel = result.output();
                Mixture gas = Mixture.empty(barrelK)
                        .plus(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, barrel.amountOf(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID))
                        .plus(TRTRSubstances.HYDROGEN, barrel.amountOf(TRTRSubstances.HYDROGEN));
                for (var entry : gas.asMap().entrySet()) barrel = barrel.plus(entry.getKey(), -entry.getValue());
                Atmosphere.release(server, worldPosition, gas);
                setChanged();
            }
        }
        if (ratio <= 0 || !canWork(barrelK)) {
            progress = 0;
            return;
        }
        progress += ratio;
        if (progress < PolymerRules.EXTRUDE_SECONDS) {
            setChanged();
            return;
        }
        progress = 0;
        Substance main = mainPolymer();
        switch (die) {
            case CABLE -> {
                ItemStack cable = new ItemStack(PolymerModule.INSULATED_CABLE.get());
                com.trtr.component.Composition metal = wire.get(com.trtr.TRTRComponents.COMPOSITION.get());
                if (metal != null) cable.set(com.trtr.TRTRComponents.COMPOSITION.get(), metal);
                cable.set(PolymerModule.INSULATION.get(), main.id());
                wire.shrink(1);
                barrel = barrel.plus(main, -PolymerRules.CABLE_POLYMER_MOL);
                give(cable);
            }
            case PIPE -> {
                Substance stock = pipeStock();
                barrel = barrel.plus(stock, -PolymerRules.PIPE_POLYMER_MOL);
                give(new ItemStack(stock == PolymerSubstances.HDPE ? PolymerModule.HDPE_PIPE.get() : PolymerModule.PVC_PIPE.get()));
            }
            case FILM -> {
                barrel = barrel.plus(PolymerSubstances.POLYETHYLENE, -PolymerRules.FILM_POLYMER_MOL);
                give(new ItemStack(PolymerModule.FILM.get()));
            }
            case HOSE -> {
                barrel = barrel.plus(main, -PolymerRules.HOSE_RUBBER_MOL);
                give(new ItemStack(PolymerModule.RUBBER_HOSE.get()));
            }
        }
        setChanged();
    }

    private void give(ItemStack made) {
        if (out.isEmpty()) {
            out = made;
        } else if (ItemStack.isSameItemSameComponents(out, made)) {
            out.grow(made.getCount());
        } else {
            drop(made);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            die = Die.values()[(die.ordinal() + 1) % Die.values().length];
            progress = 0;
            setChanged();
            player.displayClientMessage(Component.translatable("message.trtr.extruder_die",
                    Component.translatable("message.trtr.die." + die.name().toLowerCase(Locale.ROOT))), true);
            return;
        }
        if (!out.isEmpty()) {
            player.getInventory().placeItemBackInInventory(extractItem(64, false));
            return;
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.extruder",
                Component.translatable("message.trtr.die." + die.name().toLowerCase(Locale.ROOT)),
                String.format(Locale.ROOT, "%.1f", barrel.totalMoles()), wire.getCount()).append(" · ").append(super.status());
    }

    @Override
    public void dropContents() {
        drop(out);
        drop(wire);
        out = ItemStack.EMPTY;
        wire = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("barrel", MixtureNbt.write(barrel));
        if (!wire.isEmpty()) tag.put("wire", wire.save(registries, new CompoundTag()));
        if (!out.isEmpty()) tag.put("out", out.save(registries, new CompoundTag()));
        tag.putString("die", die.name());
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        barrel = MixtureNbt.read(tag.getCompound("barrel"));
        wire = tag.contains("wire") ? ItemStack.parse(registries, tag.getCompound("wire")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        out = tag.contains("out") ? ItemStack.parse(registries, tag.getCompound("out")).orElse(ItemStack.EMPTY) : ItemStack.EMPTY;
        try {
            die = Die.valueOf(tag.getString("die"));
        } catch (IllegalArgumentException outdated) {
            die = Die.CABLE;
        }
        progress = tag.getDouble("progress");
    }

}
