package com.trtr.petroleum;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumReactions;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.LiquidPort;
import com.trtr.haulage.Carried;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.process.IronworksFuels;
import com.trtr.process.PetroleumRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** 石油工艺设备的方块实体。数值在 process.PetroleumRules，反应在 chem.PetroleumReactions。 */
public final class PetroleumEntities {
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    /** 下面的火（与容器同一个规矩）：篝火、小炉、点着的炉子。 */
    static double fireBelowK(Level level, BlockPos pos) {
        BlockPos below = pos.below();
        BlockState state = level.getBlockState(below);
        if (level.getBlockEntity(below) instanceof com.trtr.block.entity.SmallFurnaceBlockEntity small) {
            return small.isLit() ? small.temperature() : Double.NaN;
        }
        if (state.is(BlockTags.FIRE) || state.getFluidState().is(FluidTags.LAVA)) {
            return 900;
        }
        if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT)) {
            return state.is(BlockTags.CAMPFIRES) ? 900 : 1100;
        }
        return Double.NaN;
    }

    // ---------------------------------------------------------------- 井口分离器

    /**
     * 分离器：采出液静置分层。溶解气从顶上放出（接气管就收得住），盐水沉到正下方的容器里，
     * 油层从侧口走管道。油水不分家，炼出来的每一段都带盐，烧哪儿锈哪儿——这台设备就是为这个存在的。
     */
    public static final class SeparatorBlockEntity extends BlockEntity implements LiquidPort, PetroleumBlocks.Device {
        public static final double CAPACITY_MB = 4000;
        private Solution contents = Solution.EMPTY;

        public SeparatorBlockEntity(BlockPos pos, BlockState state) {
            super(PetroleumModule.SEPARATOR_ENTITY.get(), pos, state);
        }

        public Solution contents() {
            return contents;
        }

        @Override
        public double freeMb() {
            return Math.max(0, CAPACITY_MB - contents.volumeMb());
        }

        @Override
        public double fill(Solution incoming) {
            if (incoming.isEmpty()) return 0;
            double taken = Math.min(incoming.volumeMb(), freeMb());
            if (taken <= 0) return 0;
            contents = contents.plus(incoming.portion(taken));
            setChanged();
            return taken;
        }

        /** 油层：凝住的油（蜡、沥青）溶在轻油里一起走，只有气相不算。 */
        private Mixture oilLayer() {
            return Oils.layer(contents).filter(substance ->
                    substance.phaseAt(Math.max(contents.temperatureK(), Heat.AMBIENT_K)) != Substance.Phase.GAS);
        }

        @Override
        public double outflowMb() {
            return Oils.volumeMb(oilLayer());
        }

        @Override
        public Solution peek(double milliBuckets) {
            Mixture oil = oilLayer();
            double volume = Oils.volumeMb(oil);
            if (volume <= 1e-9) return Solution.EMPTY;
            return Oils.of(oil.scaled(Math.min(1, milliBuckets / volume)));
        }

        @Override
        public Solution drain(double milliBuckets) {
            Solution out = peek(milliBuckets);
            for (var entry : out.solutes().asMap().entrySet()) {
                contents = contents.plusSolute(entry.getKey(), -entry.getValue());
            }
            setChanged();
            return out;
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            // 1. 溶解气闪蒸：常温下是气体的成分都从顶上走。
            Mixture gas = contents.solutes().filter(substance ->
                    substance.phaseAt(Math.max(contents.temperatureK(), Heat.AMBIENT_K)) == Substance.Phase.GAS);
            if (!gas.isEmpty()) {
                for (var entry : gas.asMap().entrySet()) {
                    contents = contents.plusSolute(entry.getKey(), -entry.getValue());
                }
                Atmosphere.release(server, worldPosition, gas); // 放气的格子是设备自己，气路从正上方找起
            }
            // 2. 盐水沉底，交给正下方的容器。
            if (level.getBlockEntity(worldPosition.below()) instanceof LiquidPort port && port != this) {
                Solution brine = Oils.aqueous(contents);
                double volume = brine.volumeMb();
                if (volume > 1e-6) {
                    double taken = port.fill(brine.portion(Math.min(volume, port.freeMb())));
                    if (taken > 0) {
                        double kept = 1 - Math.min(1, taken / volume);
                        contents = Solution.of(contents.waterMb() * kept,
                                contents.solutes().filter(Oils::isOil).plusAll(brine.solutes().scaled(kept)),
                                contents.suspended().scaled(kept), contents.temperatureK());
                    }
                }
            }
            // 3. 油层走管道。
            if (outflowMb() > 1e-6) FluidTransport.push(this);
            setChanged();
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage(Component.translatable("message.trtr.separator",
                    number(Oils.volumeMb(oilLayer())), number(Oils.aqueous(contents).volumeMb())), true);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("water", MixtureNbt.write(Mixture.of(contents.temperatureK(), TRTRSubstances.WATER, contents.waterMb())));
            tag.put("solutes", MixtureNbt.write(contents.solutes()));
            tag.put("suspended", MixtureNbt.write(contents.suspended()));
            tag.putDouble("temperature", contents.temperatureK());
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            double temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
            double water = MixtureNbt.read(tag.getCompound("water")).amountOf(TRTRSubstances.WATER);
            contents = Solution.of(water, MixtureNbt.read(tag.getCompound("solutes")),
                    MixtureNbt.read(tag.getCompound("suspended")), temperature);
        }
    }

    // ---------------------------------------------------------------- 裂化釜

    /**
     * 裂化釜：铆接铁釜，火上烧到 620 K 重油断链（伯顿法）；装进烧过的黏土（熟料、碎砖，按成分认偏高岭土）
     * 就是催化裂化，570 K 就走，汽油多、还出丁二烯和氢，焦炭糊在黏土上，糊满了要蹲下空手掏出来。
     * 气体从顶上放出，接气管进储气柜；火撤了、凉下来，釜里的汽油才放进管道。
     */
    public static final class CrackingStillBlockEntity extends BlockEntity implements LiquidPort, PetroleumBlocks.Device, com.trtr.measure.Heated {
        public static final double CAPACITY_MB = 1000;
        /** 焦炭糊到催化剂的这个倍数（mol C / mol 偏高岭土）就不催了。 */
        public static final double COKE_LIMIT = 2.0;

        private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
        private double catalystMol;
        private double cokeMol;

        public CrackingStillBlockEntity(BlockPos pos, BlockState state) {
            super(PetroleumModule.CRACKING_STILL_ENTITY.get(), pos, state);
        }

        public Mixture charge() {
            return charge;
        }

        public double cokeMol() {
            return cokeMol;
        }

        private boolean working() {
            return level != null && !Double.isNaN(fireBelowK(level, worldPosition));
        }

        @Override
        public double freeMb() {
            return Math.max(0, CAPACITY_MB - Oils.volumeMb(charge));
        }

        @Override
        public double fill(Solution incoming) {
            Mixture oil = Oils.layer(incoming);
            if (oil.isEmpty() || incoming.waterMb() > 1e-6) return 0; // 只收无水的油：水进热釜是爆沸
            double volume = incoming.volumeMb();
            double taken = Math.min(volume, freeMb());
            if (taken <= 0) return 0;
            charge = charge.plusAll(oil.scaled(taken / volume));
            setChanged();
            return taken;
        }

        @Override
        public double outflowMb() {
            return working() ? 0 : Oils.volumeMb(charge.filter(Oils::isOil));
        }

        @Override
        public Solution peek(double milliBuckets) {
            Mixture oil = charge.filter(Oils::isOil);
            double volume = Oils.volumeMb(oil);
            if (volume <= 1e-9) return Solution.EMPTY;
            return Oils.of(oil.scaled(Math.min(1, milliBuckets / volume)));
        }

        @Override
        public Solution drain(double milliBuckets) {
            Solution out = peek(milliBuckets);
            for (var entry : out.solutes().asMap().entrySet()) {
                charge = charge.plus(entry.getKey(), -entry.getValue());
            }
            setChanged();
            return out;
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            double fire = fireBelowK(level, worldPosition);
            if (Double.isNaN(fire)) {
                charge = charge.atTemperature(Heat.step(charge.temperatureK(), Atmosphere.ambientK(level, worldPosition)));
                if (outflowMb() > 1e-6) FluidTransport.push(this);
                setChanged();
                return;
            }
            charge = charge.atTemperature(Heat.step(charge.temperatureK(), fire));
            boolean catalysed = catalystMol > 0 && cokeMol < catalystMol * COKE_LIMIT;
            Mixture working = charge;
            if (catalysed) working = working.plus(TRTRSubstances.METAKAOLIN, catalystMol);
            boolean broke = false;
            for (Reaction reaction : catalysed ? PetroleumReactions.CATALYTIC_CRACKING : PetroleumReactions.THERMAL_CRACKING) {
                Reaction.Result result = reaction.solve(working);
                if (result.occurred()) {
                    working = result.output();
                    broke = true;
                }
            }
            if (broke) com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/cracked");
            if (catalysed) working = working.plus(TRTRSubstances.METAKAOLIN, -catalystMol);
            charge = working;
            // 焦炭记在催化剂账上；氢和气态烯烃从顶上走
            double carbon = charge.amountOf(TRTRSubstances.CARBON);
            if (carbon > 0) {
                cokeMol += carbon;
                charge = charge.plus(TRTRSubstances.CARBON, -carbon);
            }
            Mixture gas = charge.filter(substance -> substance.phaseAt(Heat.AMBIENT_K) == Substance.Phase.GAS);
            if (!gas.isEmpty()) {
                for (var entry : gas.asMap().entrySet()) charge = charge.plus(entry.getKey(), -entry.getValue());
                Atmosphere.release(server, worldPosition, gas);
            }
            setChanged();
        }

        @Override
        public boolean wants(ItemStack held) {
            return held.is(PetroleumModule.OIL_SAND.get())
                    || com.trtr.component.Compositions.of(held).amountOf(TRTRSubstances.METAKAOLIN) > 0;
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (held.is(PetroleumModule.OIL_SAND.get())) {
                // 干馏油砂：油和沥青进釜，砂子留在釜底，蹲下空手掏
                Mixture sand = com.trtr.component.Compositions.of(held);
                if (Oils.volumeMb(charge.plusAll(sand)) > CAPACITY_MB) return;
                charge = charge.plusAll(sand);
            } else {
                double mol = com.trtr.component.Compositions.of(held).amountOf(TRTRSubstances.METAKAOLIN);
                if (mol <= 0) return;
                catalystMol += mol;
            }
            if (!player.hasInfiniteMaterials()) held.shrink(1);
            setChanged();
            player.displayClientMessage(status(), true);
        }

        @Override
        public void useEmpty(Player player) {
            double grit = charge.amountOf(TRTRSubstances.SILICA);
            if (player.isShiftKeyDown() && (cokeMol > 0.5 || grit > 0.5)) {
                // 掏出釜底的焦炭和砂子；糊了焦的黏土一起弃掉
                Mixture spent = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, cokeMol)
                        .plus(TRTRSubstances.SILICA, grit);
                Carried.give(player, FluidItems.crystals(spent.filter(s -> spent.amountOf(s) > 0)));
                charge = charge.plus(TRTRSubstances.SILICA, -grit);
                cokeMol = 0;
                catalystMol = 0;
                setChanged();
            }
            player.displayClientMessage(status(), true);
        }

        private Component status() {
            boolean fouled = catalystMol > 0 && cokeMol >= catalystMol * COKE_LIMIT;
            return Component.translatable(fouled ? "message.trtr.cracking_fouled" : "message.trtr.cracking_still",
                    number(Oils.volumeMb(charge)), com.trtr.knowledge.Senses.heat(this, charge.temperatureK()), number(catalystMol), number(cokeMol));
        }

        @Override
        public void dropContents() {
            if (cokeMol > 0.5 && level != null) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                        worldPosition.getZ(), FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, cokeMol)));
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("charge", MixtureNbt.write(charge));
            tag.putDouble("temperature", charge.temperatureK());
            tag.putDouble("catalyst", catalystMol);
            tag.putDouble("coke", cokeMol);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            charge = MixtureNbt.read(tag.getCompound("charge"))
                    .atTemperature(tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
            catalystMol = tag.getDouble("catalyst");
            cokeMol = tag.getDouble("coke");
        }

        /** 测点：温度。 */
        @Override
        public double measuredK() {
            return charge.isEmpty() ? Double.NaN : charge.temperatureK();
        }
    }

    // ---------------------------------------------------------------- 加氢精制

    /**
     * 加氢精制器：含硫的油和氢气一起加热到 600 K，苯并噻吩加氢成乙苯，硫成硫化氢从顶上出去——
     * 接气管送吸收塔或储气柜，那是酸厂的硫。氢从侧面的气管来（电解或水煤气变换）。
     */
    public static final class HydrotreaterBlockEntity extends BlockEntity implements LiquidPort, GasReceiver, PetroleumBlocks.Device, com.trtr.measure.Heated {
        public static final double CAPACITY_MB = 1000;
        public static final double HYDROGEN_CAP_MOL = 100;

        private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
        private double hydrogenMol;

        public HydrotreaterBlockEntity(BlockPos pos, BlockState state) {
            super(PetroleumModule.HYDROTREATER_ENTITY.get(), pos, state);
        }

        public Mixture charge() {
            return charge;
        }

        public double hydrogenMol() {
            return hydrogenMol;
        }

        @Override
        public Mixture receiveGas(Mixture gas) {
            double take = Math.min(gas.amountOf(TRTRSubstances.HYDROGEN), HYDROGEN_CAP_MOL - hydrogenMol);
            if (take <= 0) return gas;
            hydrogenMol += take;
            setChanged();
            return gas.plus(TRTRSubstances.HYDROGEN, -take);
        }

        @Override
        public double freeMb() {
            return Math.max(0, CAPACITY_MB - Oils.volumeMb(charge));
        }

        @Override
        public double fill(Solution incoming) {
            Mixture oil = Oils.layer(incoming);
            if (oil.isEmpty() || incoming.waterMb() > 1e-6) return 0;
            double volume = incoming.volumeMb();
            double taken = Math.min(volume, freeMb());
            if (taken <= 0) return 0;
            charge = charge.plusAll(oil.scaled(taken / volume));
            setChanged();
            return taken;
        }

        private boolean sweet() {
            return charge.amountOf(PetroleumSubstances.BENZOTHIOPHENE) < 1e-6;
        }

        @Override
        public double outflowMb() {
            return sweet() ? Oils.volumeMb(charge) : 0;
        }

        @Override
        public Solution peek(double milliBuckets) {
            double volume = Oils.volumeMb(charge);
            if (volume <= 1e-9) return Solution.EMPTY;
            return Oils.of(charge.scaled(Math.min(1, milliBuckets / volume)));
        }

        @Override
        public Solution drain(double milliBuckets) {
            Solution out = peek(milliBuckets);
            for (var entry : out.solutes().asMap().entrySet()) {
                charge = charge.plus(entry.getKey(), -entry.getValue());
            }
            setChanged();
            return out;
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            double fire = fireBelowK(level, worldPosition);
            if (!Double.isNaN(fire)) {
                charge = charge.atTemperature(Heat.step(charge.temperatureK(), fire));
                Mixture working = charge.plus(TRTRSubstances.HYDROGEN, hydrogenMol);
                Reaction.Result result = PetroleumReactions.HYDRODESULFURIZATION.solve(working);
                if (result.occurred()) {
                    working = result.output();
                    hydrogenMol = working.amountOf(TRTRSubstances.HYDROGEN);
                    working = working.plus(TRTRSubstances.HYDROGEN, -hydrogenMol);
                    double sour = working.amountOf(PetroleumSubstances.HYDROGEN_SULFIDE);
                    if (sour > 0) {
                        working = working.plus(PetroleumSubstances.HYDROGEN_SULFIDE, -sour);
                        Atmosphere.release(server, worldPosition,
                                Mixture.of(charge.temperatureK(), PetroleumSubstances.HYDROGEN_SULFIDE, sour));
                    }
                    charge = working;
                    if (sweet()) com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/sweet_oil");
                }
            } else {
                charge = charge.atTemperature(Heat.step(charge.temperatureK(), Atmosphere.ambientK(level, worldPosition)));
            }
            if (outflowMb() > 1e-6) FluidTransport.push(this);
            setChanged();
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage(Component.translatable(sweet() ? "message.trtr.hydrotreater_sweet"
                            : "message.trtr.hydrotreater", number(Oils.volumeMb(charge)), number(hydrogenMol),
                    com.trtr.knowledge.Senses.heat(this, charge.temperatureK())), true);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("charge", MixtureNbt.write(charge));
            tag.putDouble("temperature", charge.temperatureK());
            tag.putDouble("hydrogen", hydrogenMol);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            charge = MixtureNbt.read(tag.getCompound("charge"))
                    .atTemperature(tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
            hydrogenMol = tag.getDouble("hydrogen");
        }

        /** 测点：温度。 */
        @Override
        public double measuredK() {
            return charge.isEmpty() ? Double.NaN : charge.temperatureK();
        }
    }

    // ---------------------------------------------------------------- 燃油喷嘴

    /**
     * 燃油喷嘴：挨着点着的锅炉，把油雾化了喷进炉膛。烧不掉的油雾退回罐里；烟气（二氧化碳、含硫油的二氧化硫）
     * 从喷嘴这里散出去，上面有烟囱就走烟囱。
     */
    public static final class OilBurnerBlockEntity extends BlockEntity implements LiquidPort, PetroleumBlocks.Device {
        public static final double CAPACITY_MB = 1000;
        private Mixture fuel = Mixture.empty(Heat.AMBIENT_K);

        public OilBurnerBlockEntity(BlockPos pos, BlockState state) {
            super(PetroleumModule.OIL_BURNER_ENTITY.get(), pos, state);
        }

        public Mixture fuel() {
            return fuel;
        }

        @Override
        public double freeMb() {
            return Math.max(0, CAPACITY_MB - Oils.volumeMb(fuel));
        }

        @Override
        public double fill(Solution incoming) {
            Mixture oil = Oils.layer(incoming);
            if (oil.isEmpty() || incoming.waterMb() > 1e-6) return 0;
            double volume = incoming.volumeMb();
            double taken = Math.min(volume, freeMb());
            if (taken <= 0) return 0;
            fuel = fuel.plusAll(oil.scaled(taken / volume));
            setChanged();
            return taken;
        }

        private BoilerBlockEntity boiler() {
            for (Direction side : Direction.values()) {
                if (level.getBlockEntity(worldPosition.relative(side)) instanceof BoilerBlockEntity boiler) {
                    return boiler;
                }
            }
            return null;
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            BoilerBlockEntity boiler = boiler();
            double volume = Oils.volumeMb(fuel);
            if (boiler == null || volume <= 1e-6) return;
            double send = Math.min(PetroleumRules.BURNER_MB_PER_SECOND, volume);
            Mixture mist = fuel.scaled(send / volume).atTemperature(600);
            if (IronworksFuels.gasJoules(mist) <= 0) return;
            fuel = fuel.scaled(1 - send / volume);
            Mixture left = boiler.receiveGas(mist);
            // 油雾退回罐里，烟气散出去
            Mixture back = left.filter(Oils::isOil);
            for (var entry : back.asMap().entrySet()) {
                fuel = fuel.plus(entry.getKey(), entry.getValue());
            }
            Mixture smoke = left.filter(substance -> !Oils.isOil(substance));
            if (!smoke.isEmpty()) {
                Atmosphere.release(server, worldPosition, smoke);
            }
            setChanged();
        }

        @Override
        public void useEmpty(Player player) {
            player.displayClientMessage(Component.translatable(boiler() == null ? "message.trtr.burner_no_boiler"
                    : "message.trtr.oil_burner", number(Oils.volumeMb(fuel))), true);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("fuel", MixtureNbt.write(fuel));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            fuel = MixtureNbt.read(tag.getCompound("fuel"));
        }
    }

    // ---------------------------------------------------------------- 煤油灯与煤油炉

    /**
     * 煤油灯（1853，平芯玻璃罩）与煤油炉。拿着装煤油的罐右键上油，打火石点着。
     * 含硫的煤油点得着，但冒黑烟放二氧化硫，光也暗——加氢精制存在的另一个理由。
     * 炉子顶上架容器就是火：蒸发、蒸馏都使得。
     */
    public static final class KeroseneBurnerBlockEntity extends BlockEntity implements PetroleumBlocks.Device {
        private double fuelMb;
        private boolean sour;
        private int ticksLit;

        public KeroseneBurnerBlockEntity(BlockPos pos, BlockState state) {
            super(PetroleumModule.KEROSENE_BURNER_ENTITY.get(), pos, state);
        }

        public boolean isLamp() {
            return getBlockState().is(PetroleumModule.KEROSENE_LAMP.get());
        }

        public double fuelMb() {
            return fuelMb;
        }

        private boolean lit() {
            return getBlockState().hasProperty(BlockStateProperties.LIT) && getBlockState().getValue(BlockStateProperties.LIT);
        }

        private void setLit(boolean value) {
            if (level != null && lit() != value) {
                level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, value), 3);
            }
        }

        @Override
        public boolean wants(ItemStack held) {
            if (held.is(Items.FLINT_AND_STEEL) || held.is(Items.TORCH)) return true;
            Mixture oil = Oils.layer(FluidItems.content(held));
            return PetroleumRules.lampKerosene(oil) || PetroleumRules.sourKerosene(oil);
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (held.is(Items.FLINT_AND_STEEL) || held.is(Items.TORCH)) {
                if (fuelMb > 1e-6 && !lit()) {
                    setLit(true);
                    level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.FLINTANDSTEEL_USE,
                            net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 1.0F);
                    if (held.is(Items.FLINT_AND_STEEL)) held.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND
                            ? net.minecraft.world.entity.EquipmentSlot.MAINHAND : net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                } else if (fuelMb <= 1e-6) {
                    player.displayClientMessage(Component.translatable("message.trtr.kerosene_empty"), true);
                }
                return;
            }
            Solution content = FluidItems.content(held);
            Mixture oil = Oils.layer(content);
            double volume = content.volumeMb();
            double room = PetroleumRules.LAMP_TANK_MB - fuelMb;
            double poured = Math.min(volume, room);
            if (poured <= 1e-6) return;
            fuelMb += poured;
            sour = sour || PetroleumRules.sourKerosene(oil);
            FluidItems.setContent(held, content.portion(volume - poured));
            setChanged();
            player.displayClientMessage(status(), true);
        }

        @Override
        public void useEmpty(Player player) {
            if (lit()) {
                setLit(false); // 空手掐灭
                return;
            }
            player.displayClientMessage(status(), true);
        }

        private Component status() {
            return Component.translatable(sour ? "message.trtr.kerosene_sour" : "message.trtr.kerosene_burner", number(fuelMb));
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server) || !lit()) return;
            double perSecond = (isLamp() ? PetroleumRules.LAMP_MB_PER_MINUTE : PetroleumRules.HEATER_MB_PER_MINUTE) / 60;
            fuelMb = Math.max(0, fuelMb - perSecond);
            if (sour && ++ticksLit % 60 == 0) {
                // 硫超标的煤油：烟熏火燎，放二氧化硫（一分钟结一次账）
                double mol = PetroleumRules.LAMP_MB_PER_MINUTE / 1000 * 0.75 * 0.035; // 一分钟的油里按硫计
                Atmosphere.release(server, worldPosition, TRTRSubstances.SULFUR_DIOXIDE, Math.max(0.02, mol));
                com.trtr.environment.Pollution.addAirborne(server, worldPosition, 0, 0.02, 0, 0);
            }
            if (fuelMb <= 1e-6) {
                fuelMb = 0;
                sour = false;
                setLit(false);
            }
            setChanged();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putDouble("fuel", fuelMb);
            tag.putBoolean("sour", sour);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            fuelMb = tag.getDouble("fuel");
            sour = tag.getBoolean("sour");
        }
    }

    private PetroleumEntities() {}
}
