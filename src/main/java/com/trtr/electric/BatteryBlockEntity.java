package com.trtr.electric;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.FluidContent;
import com.trtr.fluid.FluidItems;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.EnergyBuffer;
import com.trtr.process.ElectricSources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 化学电源（docs/014 M4c 电源）。
 *
 * <pre>
 * 伏打电堆    每对 0.8 V，10 W；带负载约 10 秒输出减半（极化），歇着慢慢恢复；消耗锌
 * 丹尼尔电池  1.1 V，30 W，稳定；消耗锌和硫酸铜溶液，铜沉在铜极上
 * 铅酸蓄电池  2.05 V，每格 200 kJ；灌了硫酸才能用；充放效率 75%（在结算里）
 * </pre>
 *
 * 拆下来，存着的电、灌过的酸和隔筒里的溶液都跟着物品走（{@link CellContents}）。
 */
public class BatteryBlockEntity extends ElectricBlockEntity implements EnergyBuffer, com.trtr.fluid.ItemPort.Device,
        com.trtr.fluid.LiquidPort, com.trtr.measure.Measured {
    public enum Kind { PILE, DANIELL, LEAD_ACID }

    private double zinc;
    private double factor = 1;
    private Solution solution = Solution.EMPTY;
    private double copper;
    private double stored;
    private boolean filled;
    /** 这一秒从它这里送出去的电，J。 */
    private double sent;
    /** 正在充、正在放，W：充为正。 */
    private double flow;

    public BatteryBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.BATTERY_ENTITY.get(), pos, state);
    }

    /** 还剩的锌，mol。 */
    public double zincMol() {
        return zinc;
    }

    /** 丹尼尔电池铜极上沉积的铜，mol。 */
    public double copperMol() {
        return copper;
    }

    public Kind kind() {
        return getBlockState().getBlock() instanceof ElectricBlock block ? block.kind() : Kind.PILE;
    }

    /** 电堆此刻的输出比例：1 是新的，极化后趋近 0。 */
    public double pileFactor() {
        return factor;
    }

    public Solution solution() {
        return solution;
    }

    public boolean isFilled() {
        return filled;
    }

    // ---- ElectricNode

    @Override
    public double generationWatts() {
        return switch (kind()) {
            case PILE -> zinc > 0 ? ElectricSources.PILE_WATTS * factor : 0;
            case DANIELL -> zinc > 1e-6 && solution.solutes().amountOf(FluidSubstances.COPPER_SULFATE) > 1e-6
                    ? ElectricSources.DANIELL_WATTS : 0;
            case LEAD_ACID -> 0;
        };
    }

    @Override
    public void supplied(double watts) {
        sent = watts;
    }

    @Override
    public EnergyBuffer battery() {
        return kind() == Kind.LEAD_ACID && filled ? this : null;
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        double joules = sent;
        sent = 0;
        // 铅酸电池不是发电机，不报出力：它"可逆"的证据是结算真的从储存里放了电。
        boolean proves = kind() == Kind.LEAD_ACID ? filled && stored > 0 && result.battery() > 0.01 : joules > 0.01;
        if (proves) {
            com.trtr.integration.ProgressLinks.near(level, worldPosition, switch (kind()) {
                case PILE -> "electric/frog_leg";
                case DANIELL -> "electric/steady_current";
                case LEAD_ACID -> "electric/reversible";
            });
        }
        switch (kind()) {
            case PILE -> {
                boolean loaded = joules > 0.01;
                if (loaded) zinc = Math.max(0, zinc - ElectricSources.zincFor(joules, ElectricSources.PILE_PAIR_VOLTS));
                factor = ElectricSources.pileFactor(factor, loaded);
            }
            case DANIELL -> {
                double sulfate = solution.solutes().amountOf(FluidSubstances.COPPER_SULFATE);
                double used = Math.min(Math.min(zinc, sulfate), ElectricSources.zincFor(joules, ElectricSources.DANIELL_VOLTS));
                if (used > 0) {
                    zinc -= used;
                    copper += used;
                    solution = solution.withSolutes(solution.solutes()
                            .plus(FluidSubstances.COPPER_SULFATE, -used).plus(ElectricSubstances.ZINC_SULFATE, used));
                }
            }
            case LEAD_ACID -> {
                flow = stored - before;
                before = stored;
                if (gassing()) bubble();
            }
        }
        setChanged();
    }

    /** 上一次结算后存着的，用来看是在充还是在放。 */
    private double before;

    /** 快充满了：电池收不下的那一截拿去分解水，液面翻泡。老电工就是看它停的充电机。 */
    private boolean gassing() {
        return flow > 0 && stored > ElectricSources.LEAD_ACID_GASSING * capacityJoules();
    }

    private void bubble() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        server.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP, worldPosition.getX() + 0.5, worldPosition.getY() + 1.02,
                worldPosition.getZ() + 0.5, 6, 0.3, 0.02, 0.3, 0.01);
        if (server.getRandom().nextInt(4) == 0) {
            server.playSound(null, worldPosition, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.25F, 1.6F);
        }
    }

    /** 酸的比重：放电时硫酸进了极板，酸越来越稀。充满约 1.28，放空约 1.10（蓄电池维护用的就是这两个数）。没灌酸是 NaN。 */
    public double acidDensity() {
        return kind() == Kind.LEAD_ACID && filled ? ElectricSources.leadAcidDensity(stored / capacityJoules()) : Double.NaN;
    }

    // ---- EnergyBuffer (lead-acid)

    @Override
    public double storedJoules() {
        return stored;
    }

    @Override
    public double capacityJoules() {
        return ElectricSources.LEAD_ACID_JOULES;
    }

    @Override
    public double chargeWatts() {
        return ElectricSources.LEAD_ACID_CHARGE_WATTS;
    }

    @Override
    public double dischargeWatts() {
        return ElectricSources.leadAcidDischargeWatts(stored / capacityJoules());
    }

    @Override
    public void setStoredJoules(double joules) {
        stored = Math.max(0, Math.min(capacityJoules(), joules));
        setChanged();
    }

    // ---- interaction

    private static double zincIn(ItemStack stack) {
        Mixture metal = Compositions.of(stack);
        double zinc = metal.amountOf(ElectricSubstances.ZINC);
        return zinc > 0 && metal.purityOf(ElectricSubstances.ZINC) >= 0.9 ? zinc : 0;
    }

    private double zincCapacity() {
        return kind() == Kind.PILE ? ElectricSources.PILE_ZINC_MOL : ElectricSources.DANIELL_ZINC_MOL;
    }

    @Override
    public boolean wants(ItemStack held) {
        return switch (kind()) {
            case PILE -> zincIn(held) > 0;
            case DANIELL -> zincIn(held) > 0 || FluidItems.capacity(held) > 0;
            case LEAD_ACID -> !filled && FluidItems.capacity(held) > 0;
        };
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        double metal = zincIn(held);
        if (metal > 0 && kind() != Kind.LEAD_ACID) {
            if (zinc + metal > zincCapacity() + 1e-6) {
                player.displayClientMessage(Component.translatable("message.trtr.cell_full"), true);
                return;
            }
            zinc += metal;
            held.consume(1, player);
            level.playSound(null, worldPosition, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 0.6F, 1.2F);
        } else if (kind() == Kind.DANIELL) {
            Solution carried = FluidItems.content(held);
            if (carried.isEmpty() && !solution.isEmpty()) {
                // An empty vessel dips the liquor out: spent zinc sulfate has to go before fresh copper sulfate fits in.
                ItemStack vessel = held.split(1);
                Solution drawn = solution.portion(Math.min(FluidItems.capacity(vessel), solution.volumeMb()));
                double left = solution.volumeMb() - drawn.volumeMb();
                solution = left < 1 ? Solution.EMPTY : solution.portion(left);
                FluidItems.setContent(vessel, drawn);
                if (held.isEmpty()) player.setItemInHand(hand, vessel);
                else com.trtr.crafting.KnappingMenu.give(player, vessel);
                level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.6F, 1.0F);
                setChanged();
                player.displayClientMessage(status(), true);
                return;
            }
            double room = ElectricSources.DANIELL_CAPACITY_MB - solution.volumeMb();
            if (carried.isEmpty() || room < 1) {
                player.displayClientMessage(status(), true);
                return;
            }
            Solution poured = carried.volumeMb() <= room ? carried : carried.portion(room);
            solution = solution.plus(poured);
            FluidItems.setContent(held, carried.volumeMb() <= room ? Solution.EMPTY
                    : carried.scaled(1 - poured.volumeMb() / carried.volumeMb()));
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
        } else if (kind() == Kind.LEAD_ACID) {
            Solution carried = FluidItems.content(held);
            if (!ElectricSources.fillsLeadAcid(carried.volumeMb(), carried.massFraction(FluidSubstances.SULFURIC_ACID))) {
                player.displayClientMessage(Component.translatable("message.trtr.battery_needs_acid"), true);
                return;
            }
            FluidItems.setContent(held, carried.volumeMb() - ElectricSources.LEAD_ACID_FILL_MB < 1 ? Solution.EMPTY
                    : carried.scaled(1 - ElectricSources.LEAD_ACID_FILL_MB / carried.volumeMb()));
            fill();
            level.playSound(null, worldPosition, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.6F, 0.8F);
        }
        setChanged();
        player.displayClientMessage(status(), true);
    }

    /** 灌酸。 */
    public void fill() {
        filled = true;
        setChanged();
    }

    // ---- 管道化（docs/014：电池接上连续供料）——漏斗投锌，管道进硫酸铜液（丹尼尔）或 30% 硫酸（铅酸）。

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (kind() == Kind.LEAD_ACID) return false;
        double metal = zincIn(one);
        if (metal <= 0 || zinc + metal > zincCapacity() + 1e-6) return false;
        if (!simulate) {
            zinc += metal;
            setChanged();
        }
        return true;
    }

    @Override
    public double freeMb() {
        return switch (kind()) {
            case DANIELL -> Math.max(0, ElectricSources.DANIELL_CAPACITY_MB - solution.volumeMb());
            case LEAD_ACID -> filled ? 0 : ElectricSources.LEAD_ACID_FILL_MB;
            default -> 0;
        };
    }

    @Override
    public double fill(Solution incoming) {
        if (incoming.isEmpty()) return 0;
        if (kind() == Kind.DANIELL) return pour(incoming);
        if (kind() == Kind.LEAD_ACID && !filled
                && ElectricSources.fillsLeadAcid(incoming.volumeMb(), incoming.massFraction(FluidSubstances.SULFURIC_ACID))) {
            fill();
            return Math.min(incoming.volumeMb(), ElectricSources.LEAD_ACID_FILL_MB);
        }
        return 0;
    }

    /** 往电池里加锌（测试和自动化用）；返回收下的量。 */
    public double addZinc(double mol) {
        double taken = Math.max(0, Math.min(mol, zincCapacity() - zinc));
        zinc += taken;
        setChanged();
        return taken;
    }

    /** 往丹尼尔电池里倒溶液；返回收下的体积。 */
    public double pour(Solution incoming) {
        double room = ElectricSources.DANIELL_CAPACITY_MB - solution.volumeMb();
        if (kind() != Kind.DANIELL || incoming.isEmpty() || room < 1e-6) return 0;
        Solution part = incoming.volumeMb() <= room ? incoming : incoming.portion(room);
        solution = solution.plus(part);
        setChanged();
        return part.volumeMb();
    }

    @Override
    public void useEmpty(Player player) {
        if (kind() == Kind.DANIELL && copper >= 0.01 && !player.isShiftKeyDown()) {
            ItemStack plate = ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, copper));
            copper = 0;
            setChanged();
            com.trtr.crafting.KnappingMenu.give(player, plate);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        return switch (kind()) {
            case PILE -> Component.translatable("message.trtr.pile", number(zinc),
                    Component.translatable("sense.trtr.pile." + (factor > 0.8 ? "fresh" : factor > 0.3 ? "filmed" : "smothered")));
            case DANIELL -> Component.translatable("message.trtr.daniell", number(zinc),
                    number(solution.solutes().amountOf(FluidSubstances.COPPER_SULFATE)), number(copper));
            case LEAD_ACID -> !filled ? Component.translatable("message.trtr.battery_needs_acid")
                    : Component.translatable("sense.trtr.battery." + (gassing() ? "gassing" : flow > 0.5 ? "charging" : flow < -0.9 * dischargeWatts() ? "strained" : flow < -0.5 ? "giving"
                            : stored < 0.02 * capacityJoules() ? "flat" : "resting")).append(com.trtr.knowledge.Senses.density(this, acidDensity()))
                            .append(" · ").append(super.status());
        };
    }

    @Override
    public int analogSignal() {
        return kind() == Kind.LEAD_ACID ? (int) Math.round(15 * stored / capacityJoules()) : 0;
    }

    @Override
    public void dropContents() {
        if (zinc >= 0.01) drop(ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.ZINC, zinc)));
        if (copper >= 0.01) drop(ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, copper)));
        zinc = 0;
        copper = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("zinc", zinc);
        tag.putDouble("factor", factor);
        tag.putDouble("copper", copper);
        tag.putDouble("stored", stored);
        tag.putBoolean("filled", filled);
        tag.putDouble("water", solution.waterMb());
        tag.put("solutes", MixtureNbt.write(solution.solutes()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        zinc = tag.getDouble("zinc");
        factor = tag.contains("factor") ? tag.getDouble("factor") : 1;
        copper = tag.getDouble("copper");
        stored = tag.getDouble("stored");
        filled = tag.getBoolean("filled");
        solution = Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")), Heat.AMBIENT_K);
        before = stored;
    }

    // ---- 拆下来带走

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        CellContents contents = input.get(ElectricModule.CELL_CONTENTS.get());
        if (contents == null) return;
        filled = contents.filled();
        before = stored = Math.min(capacityJoules(), contents.joules());
        solution = contents.liquid().toSolution();
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (filled || !solution.isEmpty()) {
            builder.set(ElectricModule.CELL_CONTENTS.get(), new CellContents(stored, filled, FluidContent.of(solution)));
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        for (String key : new String[] {"stored", "filled", "water", "solutes"}) tag.remove(key);
    }

    // ---- 测点

    @Override
    public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
        return java.util.Set.of(com.trtr.measure.Quantity.DENSITY);
    }

    @Override
    public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
        return switch (quantity) {
            case DENSITY -> acidDensity();
            default -> Double.NaN;
        };
    }
}
