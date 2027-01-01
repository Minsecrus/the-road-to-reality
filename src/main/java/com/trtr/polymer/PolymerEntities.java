package com.trtr.polymer;

import java.util.Locale;

import com.trtr.chem.GasMixture;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerReactions;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.ItemPort;
import com.trtr.petroleum.PetroleumBlocks;
import com.trtr.process.PolymerRules;
import com.trtr.synthesis.CompressorBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** 橡胶与塑料设备的方块实体。数值在 process.PolymerRules，反应在 chem.PolymerReactions。 */
public final class PolymerEntities {
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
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

    // ---------------------------------------------------------------- 硫化锅

    /**
     * 硫化锅（Goodyear 1839）：生胶片、硫黄、炭黑装进去，架在火上保温。140～170 ℃ 保温二十秒出软胶；
     * 硫配到橡胶质量四分之一以上出硬橡胶（埃博纳，早年的绝缘板）；过了 470 K 整锅烧焦冒烟。
     * 配比不对（硫少于 2%）就只能拿回黏糊糊的生胶——古德伊尔之前的橡胶雨衣夏天就是这么化掉的。
     * 三种胶（天然、丁钠、丁苯）一口锅，配比按质量对账；熟出来的件记着自己是哪种胶（成分组件），
     * 天然胶照旧不带组件（缺省成分就是它），旧存档里的件一件不变。
     */
    public static final class VulcanisingPanBlockEntity extends BlockEntity implements PetroleumBlocks.Device, ItemPort.Device, com.trtr.measure.Heated {
        /** 一锅至多装的橡胶，g（约六张天然胶片，12 mol 链节 × 68.1）。 */
        public static final double RUBBER_CAP_GRAMS = 820;

        private Mixture rubbers = Mixture.empty(Heat.AMBIENT_K);
        private double sulfurMol;
        private double blackMol;
        private int cureSeconds;
        private double temperature = Heat.AMBIENT_K;
        private final java.util.List<ItemStack> output = new java.util.ArrayList<>();

        public VulcanisingPanBlockEntity(BlockPos pos, BlockState state) {
            super(PolymerModule.VULCANISING_PAN_ENTITY.get(), pos, state);
        }

        public double rubberMol() {
            return rubbers.totalMoles();
        }

        private static Mixture rubberOf(ItemStack held) {
            return com.trtr.component.Compositions.of(held).filter(PolymerRules.RUBBERS::contains);
        }

        @Override
        public boolean wants(ItemStack held) {
            if (held.is(PolymerModule.CARBON_BLACK.get())) return true;
            if (rubberOf(held).totalMoles() > 0) return true;
            return com.trtr.component.Compositions.of(held).amountOf(com.trtr.chem.IronworksChemistry.SULFUR) > 0;
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (!insertItem(held.copyWithCount(1), false)) return;
            if (!player.hasInfiniteMaterials()) held.shrink(1);
            player.displayClientMessage(status(), true);
        }

        @Override
        public boolean insertItem(ItemStack one, boolean simulate) {
            Mixture contents = com.trtr.component.Compositions.of(one);
            Mixture rubber = rubberOf(one);
            if (rubber.totalMoles() > 0) {
                if (PolymerRules.rubberGrams(rubbers) + PolymerRules.rubberGrams(rubber) > RUBBER_CAP_GRAMS) return false;
                if (!simulate) {
                    rubbers = rubbers.plusAll(rubber);
                    cureSeconds = 0;
                    setChanged();
                }
                return true;
            }
            if (one.is(PolymerModule.CARBON_BLACK.get())) {
                if (!simulate) {
                    blackMol += contents.amountOf(TRTRSubstances.CARBON);
                    setChanged();
                }
                return true;
            }
            double sulfur = contents.amountOf(com.trtr.chem.IronworksChemistry.SULFUR);
            if (sulfur <= 0) return false;
            if (!simulate) {
                sulfurMol += sulfur;
                cureSeconds = 0;
                setChanged();
            }
            return true;
        }

        @Override
        public ItemStack extractItem(int max, boolean simulate) {
            if (output.isEmpty()) return ItemStack.EMPTY;
            ItemStack head = output.get(0);
            ItemStack taken = head.copyWithCount(Math.min(max, head.getCount()));
            if (!simulate) {
                head.shrink(taken.getCount());
                if (head.isEmpty()) output.remove(0);
                setChanged();
            }
            return taken;
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            double fire = fireBelowK(level, worldPosition);
            // 蒸汽夹层把锅压在硫化窗口的顶上（和热压模一个做法）：夹层完好时烧不焦。
            temperature = Math.min(PolymerRules.CURE_MAX_K, Heat.step(temperature, Double.isNaN(fire) ? Atmosphere.ambientK(level, worldPosition) : fire));
            double grams = PolymerRules.rubberGrams(rubbers);
            if (grams <= 0) return;
            if (temperature < PolymerRules.CURE_MIN_K || temperature > PolymerRules.CURE_MAX_K) {
                cureSeconds = 0;
                return;
            }
            PolymerRules.Cure cure = PolymerRules.cure(PolymerRules.sulfurFractionOf(grams, sulfurMol));
            if (cure == PolymerRules.Cure.UNDER) return; // 硫不够：保温多久都只是热生胶
            if (++cureSeconds < PolymerRules.CURE_SECONDS) {
                setChanged();
                return;
            }
            boolean reinforced = PolymerRules.blackFractionOf(grams, blackMol) >= PolymerRules.REINFORCED_BLACK;
            // 一种胶出一种件：配比（硫、炭黑）按各自的质量份分给它
            int made = 0;
            for (Substance rubber : PolymerRules.RUBBERS) {
                double amount = rubbers.amountOf(rubber);
                double per = PolymerRules.resinMolPerItem(rubber);
                int count = (int) Math.floor(amount / per);
                if (count <= 0) continue;
                output.add(cured(rubber, cure, reinforced, count, grams));
                made += count;
            }
            rubbers = Mixture.empty(Heat.AMBIENT_K);
            sulfurMol = 0;
            blackMol = 0;
            cureSeconds = 0;
            if (made > 0) com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/vulcanised");
            setChanged();
        }

        /** 这种胶熟成什么件。天然胶不带成分组件（缺省成分正是它，旧存档照旧堆叠）；合成胶把成分记在件上。 */
        private ItemStack cured(Substance rubber, PolymerRules.Cure cure, boolean reinforced, int count, double totalGrams) {
            boolean natural = rubber == PolymerSubstances.NATURAL_RUBBER;
            net.minecraft.world.item.Item made = cure == PolymerRules.Cure.EBONITE ? PolymerModule.EBONITE.get()
                    : !reinforced ? PolymerModule.VULCANISED_RUBBER.get()
                    : natural ? PolymerModule.REINFORCED_RUBBER.get()
                    : rubber == PolymerSubstances.SBR ? PolymerModule.SBR_TREAD.get() : PolymerModule.BUNA_TREAD.get();
            if (natural) return new ItemStack(made, count);
            double per = PolymerRules.resinMolPerItem(rubber);
            double share = per * rubber.molarMass() / totalGrams; // 一件分到的硫和炭黑
            ItemStack one = com.trtr.component.Compositions.with(made, Mixture.of(Heat.AMBIENT_K, rubber, per)
                    .plus(com.trtr.chem.IronworksChemistry.SULFUR, sulfurMol * share)
                    .plus(TRTRSubstances.CARBON, blackMol * share));
            one.setCount(count);
            return one;
        }

        @Override
        public void useEmpty(Player player) {
            if (!output.isEmpty()) {
                ItemStack taken = extractItem(64, false);
                player.getInventory().placeItemBackInInventory(taken);
                return;
            }
            player.displayClientMessage(status(), true);
        }

        private Component status() {
            double fraction = PolymerRules.sulfurFractionOf(PolymerRules.rubberGrams(rubbers), sulfurMol);
            return Component.translatable("message.trtr.vulcanising_pan", number(rubbers.totalMoles()), number(100 * fraction),
                    number(blackMol), com.trtr.knowledge.Senses.heat(this, temperature), number(cureSeconds));
        }

        @Override
        public void dropContents() {
            if (level == null) return;
            for (ItemStack stack : output) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                        worldPosition.getZ(), stack);
            }
            output.clear();
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("rubbers", MixtureNbt.write(rubbers));
            tag.putDouble("sulfur", sulfurMol);
            tag.putDouble("black", blackMol);
            tag.putInt("cure", cureSeconds);
            tag.putDouble("temperature", temperature);
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (ItemStack stack : output) list.add(stack.save(registries, new CompoundTag()));
            tag.put("output", list);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            // 旧存档只有一个数，而且只可能是天然胶
            rubbers = tag.contains("rubbers") ? MixtureNbt.read(tag.getCompound("rubbers"))
                    : Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, tag.getDouble("rubber"));
            sulfurMol = tag.getDouble("sulfur");
            blackMol = tag.getDouble("black");
            cureSeconds = tag.getInt("cure");
            temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
            output.clear();
            for (net.minecraft.nbt.Tag entry : tag.getList("output", 10)) {
                ItemStack.parse(registries, (CompoundTag) entry).ifPresent(output::add);
            }
        }

        /** 测点：温度。 */
        @Override
        public double measuredK() {
            return temperature;
        }
    }

    // ---------------------------------------------------------------- 聚合釜

    /**
     * 聚合釜：厚壁小釜，压缩机从一面往里打单体（docs/046）。
     * 高压聚乙烯要 1200 atm 以上、440～560 K、痕量氧引发——氧占乙烯二十分之一以上就飞温爆釜（ICI 炸过的那种）。
     * 氯乙烯和四氟乙烯在带水的釜里温和聚合；丁二烯丢进金属钠在 300～380 K 聚成丁钠橡胶。
     * 聚合物沉成粉，从侧口掏出来（漏斗也行）。
     */
    public static final class AutoclaveBlockEntity extends BlockEntity
            implements PetroleumBlocks.Device, GasReceiver, CompressorBlockEntity.Target, ItemPort.Device, com.trtr.measure.Measured {
        /** 气路常压侧最多顶到的压力：再高要压缩机。 */
        public static final double MAINS_ATM = 5;

        private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
        private Mixture polymer = Mixture.empty(Heat.AMBIENT_K);
        private double waterMb;
        private double temperature = Heat.AMBIENT_K;

        public AutoclaveBlockEntity(BlockPos pos, BlockState state) {
            super(PolymerModule.AUTOCLAVE_ENTITY.get(), pos, state);
        }

        public Mixture charge() {
            return charge;
        }

        public Mixture polymer() {
            return polymer;
        }

        public double temperatureK() {
            return temperature;
        }

        public double pressureAtm() {
            return new GasMixture(charge, PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, temperature).pressureAtm();
        }

        /** 直接灌水相（测试和展品用；玩家拿桶倒）。 */
        public void fillWater(double mb) {
            waterMb += mb;
            setChanged();
        }

        @Override
        public double roomMol() {
            return new GasMixture(charge, PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, temperature)
                    .room(PolymerRules.AUTOCLAVE_MAX_ATM);
        }

        @Override
        public Mixture inject(Mixture gas) {
            double total = gas.totalMoles();
            double room = roomMol();
            if (total <= 0 || room <= 1e-9) return gas;
            double fraction = Math.min(1, room / total);
            charge = charge.plusAll(gas.scaled(fraction));
            setChanged();
            return gas.scaled(1 - fraction);
        }

        /** 气路常压侧：顶到 5 atm 为止，再多要压缩机打。 */
        @Override
        public Mixture receiveGas(Mixture gas) {
            double room = new GasMixture(charge, PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, temperature).room(MAINS_ATM);
            if (room <= 1e-9) return gas;
            double fraction = Math.min(1, room / Math.max(1e-9, gas.totalMoles()));
            charge = charge.plusAll(gas.scaled(fraction));
            setChanged();
            return gas.scaled(1 - fraction);
        }

        @Override
        public boolean wants(ItemStack held) {
            if (com.trtr.fluid.WaterPails.full(held)) return true;
            com.trtr.chem.Solution content = com.trtr.fluid.FluidItems.content(held);
            if (!content.isEmpty() && content.solutes().isEmpty() && content.suspended().isEmpty()) return true;
            return com.trtr.component.Compositions.of(held).amountOf(com.trtr.chem.ElectricSubstances.SODIUM) > 0
                    || com.trtr.component.Compositions.of(held).amountOf(com.trtr.chem.SynthesisSubstances.CHROMIA) > 0
                    || com.trtr.component.Compositions.of(held).amountOf(PolymerSubstances.ADIPIC_ACID) > 0;
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (com.trtr.fluid.WaterPails.full(held)) {
                waterMb += com.trtr.fluid.WaterPails.BUCKET_MB;
                player.setItemInHand(hand, com.trtr.fluid.WaterPails.emptied(held));
            } else if (com.trtr.fluid.FluidItems.capacity(held) > 0) {
                com.trtr.chem.Solution content = com.trtr.fluid.FluidItems.content(held);
                waterMb += content.waterMb();
                com.trtr.fluid.FluidItems.setContent(held, com.trtr.chem.Solution.EMPTY);
            } else {
                // 丢进釜里的固体：两种催化剂——金属钠（丁钠）和铬绿（Phillips 低压聚乙烯）——
                // 和尼龙的己二酸（熔融缩聚的酸那一半，胺从气口进）
                double sodium = com.trtr.component.Compositions.of(held).amountOf(com.trtr.chem.ElectricSubstances.SODIUM);
                double chromia = com.trtr.component.Compositions.of(held).amountOf(com.trtr.chem.SynthesisSubstances.CHROMIA);
                double adipic = com.trtr.component.Compositions.of(held).amountOf(PolymerSubstances.ADIPIC_ACID);
                if (sodium <= 0 && chromia <= 0 && adipic <= 0) return;
                if (sodium > 0) charge = charge.plus(com.trtr.chem.ElectricSubstances.SODIUM, sodium);
                if (chromia > 0) charge = charge.plus(com.trtr.chem.SynthesisSubstances.CHROMIA, chromia);
                if (adipic > 0) charge = charge.plus(PolymerSubstances.ADIPIC_ACID, adipic);
                if (!player.hasInfiniteMaterials()) held.shrink(1);
            }
            setChanged();
            player.displayClientMessage(status(), true);
        }

        @Override
        public boolean insertItem(ItemStack one, boolean simulate) {
            return false;
        }

        @Override
        public ItemStack extractItem(int max, boolean simulate) {
            for (var entry : polymer.asMap().entrySet()) {
                net.minecraft.world.item.Item item = resinItem(entry.getKey());
                if (item == null) continue;
                double per = PolymerRules.resinMolPerItem(entry.getKey());
                int count = Math.min(max, (int) Math.floor(entry.getValue() / per));
                if (count <= 0) continue;
                if (!simulate) {
                    polymer = polymer.plus(entry.getKey(), -count * per);
                    setChanged();
                }
                return new ItemStack(item, count);
            }
            return ItemStack.EMPTY;
        }

        private static net.minecraft.world.item.Item resinItem(Substance polymer) {
            if (polymer == PolymerSubstances.POLYETHYLENE) return PolymerModule.POLYETHYLENE.get();
            if (polymer == PolymerSubstances.HDPE) return PolymerModule.HDPE.get();
            if (polymer == PolymerSubstances.PVC) return PolymerModule.PVC_RESIN.get();
            if (polymer == PolymerSubstances.PTFE) return PolymerModule.PTFE_RESIN.get();
            if (polymer == PolymerSubstances.POLYBUTADIENE) return PolymerModule.BUNA_RUBBER.get();
            if (polymer == PolymerSubstances.SBR) return PolymerModule.SBR_RUBBER.get();
            if (polymer == PolymerSubstances.NYLON66) return PolymerModule.NYLON_CHIPS.get();
            return null;
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            double fire = fireBelowK(level, worldPosition);
            // 厚壁和夹套压着温度：干釜到 540 K 为止（LDPE 的工作点），带水的釜让水相恒温在沸点上。
            double target = Double.isNaN(fire) ? Atmosphere.ambientK(level, worldPosition)
                    : Math.min(fire, waterMb >= PolymerRules.AUTOCLAVE_WATER_MB ? 373 : PolymerRules.JACKET_K);
            temperature = Heat.step(temperature, target);
            charge = charge.atTemperature(temperature);
            // 飞温：氧配多了，聚合一起步整釜乙烯就分解，釜炸开。
            double ethylene = charge.amountOf(com.trtr.chem.PetroleumSubstances.ETHYLENE);
            if (ethylene > 0.5 && pressureAtm() >= PolymerRules.LDPE_MIN_ATM
                    && temperature >= PolymerReactions.ETHYLENE_POLYMERISATION.condition().minTempK()
                    && charge.amountOf(TRTRSubstances.OXYGEN) > PolymerRules.RUNAWAY_OXYGEN * ethylene) {
                burst(server);
                return;
            }
            // 冷釜装满再烧热会超压：爆破片先开，多出的气放掉（模型正面那只短管就是它）。
            // 带水的釜是低压设备，安全阀整定在 50 atm——不聚的氢（脱氢的副产）也从这里吹出去。
            boolean wet = waterMb >= PolymerRules.AUTOCLAVE_WATER_MB;
            double over = pressureAtm() - (wet ? PolymerRules.WATER_POT_VENT_ATM : PolymerRules.AUTOCLAVE_MAX_ATM);
            if (over > 0) {
                Mixture vented = new GasMixture(charge, PolymerRules.AUTOCLAVE_VOLUME_BLOCKS, temperature)
                        .take(charge.totalMoles() * over / pressureAtm());
                for (var entry : vented.asMap().entrySet()) charge = charge.plus(entry.getKey(), -entry.getValue());
                Atmosphere.release(server, worldPosition, vented);
            }
            boolean made = false;
            for (Reaction reaction : new Reaction[] {PolymerReactions.ETHYLENE_POLYMERISATION,
                    PolymerReactions.PHILLIPS_POLYMERISATION, PolymerReactions.VINYL_POLYMERISATION,
                    PolymerReactions.TFE_POLYMERISATION, PolymerReactions.SBR_COPOLYMERISATION,
                    PolymerReactions.BUNA_POLYMERISATION,
                    // 尼龙的熔融缩聚：带水的釜恒温在 373，根本够不着 500 K 的窗口——干釜才是它的家
                    PolymerReactions.NYLON_POLYCONDENSATION}) {
                if (reaction == PolymerReactions.ETHYLENE_POLYMERISATION && pressureAtm() < PolymerRules.LDPE_MIN_ATM) continue;
                if ((reaction == PolymerReactions.VINYL_POLYMERISATION || reaction == PolymerReactions.TFE_POLYMERISATION
                        || reaction == PolymerReactions.SBR_COPOLYMERISATION
                        || reaction == PolymerReactions.PHILLIPS_POLYMERISATION) && !wet) continue;
                if (reaction == PolymerReactions.PHILLIPS_POLYMERISATION
                        && (pressureAtm() < PolymerRules.HDPE_MIN_ATM // 真实 30～40 atm 的淤浆法
                        // 氧会毒死铬催化剂——这也正是低压法没有高压那种飞温的原因
                        || charge.amountOf(TRTRSubstances.OXYGEN) > PolymerRules.PHILLIPS_OXYGEN_POISON
                                * Math.max(1e-9, charge.amountOf(PetroleumSubstances.ETHYLENE)))) continue;
                Reaction.Result result = reaction.solve(charge);
                if (!result.occurred()) continue;
                charge = result.output();
                made = true;
            }
            if (made) {
                // 链节是固体，沉到釜底的粉里
                for (Substance made_ : new Substance[] {PolymerSubstances.POLYETHYLENE, PolymerSubstances.HDPE,
                        PolymerSubstances.PVC, PolymerSubstances.PTFE, PolymerSubstances.POLYBUTADIENE,
                        PolymerSubstances.SBR, PolymerSubstances.NYLON66}) {
                    double mol = charge.amountOf(made_);
                    if (mol <= 0) continue;
                    polymer = polymer.plus(made_, mol);
                    charge = charge.plus(made_, -mol);
                }
                if (polymer.amountOf(PolymerSubstances.POLYETHYLENE) > 0) {
                    com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/polythene");
                }
            }
            setChanged();
        }

        private void burst(ServerLevel server) {
            // 整釜乙烯分解成炭黑和甲烷，随爆炸散出去；炭黑记一笔空气污染。
            Mixture wrecked = PolymerReactions.ETHYLENE_RUNAWAY.solve(charge.atTemperature(PolymerRules.RUNAWAY_K)).output();
            server.removeBlock(worldPosition, false);
            server.explode(null, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    PolymerRules.BURST_POWER, Level.ExplosionInteraction.BLOCK);
            Atmosphere.release(server, worldPosition, wrecked.filter(s -> s != TRTRSubstances.CARBON));
            com.trtr.environment.Pollution.addAirborne(server, worldPosition, 0,
                    0.01 * wrecked.amountOf(TRTRSubstances.CARBON), 0, 0);
        }

        @Override
        public void useEmpty(Player player) {
            if (player.isShiftKeyDown()) {
                ItemStack taken = extractItem(64, false);
                if (!taken.isEmpty()) {
                    player.getInventory().placeItemBackInInventory(taken);
                    return;
                }
            }
            player.displayClientMessage(status(), true);
        }

        private Component status() {
            return Component.translatable("message.trtr.autoclave", number(charge.totalMoles()), com.trtr.knowledge.Senses.atmDial(this, pressureAtm(), 2000),
                    com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, temperature, 600), number(waterMb), number(polymer.totalMoles()));
        }

        @Override
        public void dropContents() {
            if (level == null) return;
            ItemStack taken;
            while (!(taken = extractItem(64, false)).isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(),
                        worldPosition.getZ(), taken);
            }
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("charge", MixtureNbt.write(charge));
            tag.put("polymer", MixtureNbt.write(polymer));
            tag.putDouble("water", waterMb);
            tag.putDouble("temperature", temperature);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
            charge = MixtureNbt.read(tag.getCompound("charge")).atTemperature(temperature);
            polymer = MixtureNbt.read(tag.getCompound("polymer"));
            waterMb = tag.getDouble("water");
        }

        // ---- 测点

        @Override
        public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
            return java.util.Set.of(com.trtr.measure.Quantity.TEMPERATURE, com.trtr.measure.Quantity.PRESSURE);
        }

        @Override
        public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
            return switch (quantity) {
                case TEMPERATURE -> temperature;
                case PRESSURE -> com.trtr.measure.Quantity.ATM_KPA * Math.max(0, pressureAtm() - 1);
                default -> Double.NaN;
            };
        }
    }

    // ---------------------------------------------------------------- 炭黑槽

    /**
     * 槽法炭黑（1870 年代起）：天然气的小火舔着铁槽，火心缺氧，碳析在槽底上刮下来就是炭黑。
     * 收率低得惊人——大半的气白白烧掉，这正是它便宜不了的原因。接气管进气，下面点火。
     */
    public static final class SootChannelBlockEntity extends BlockEntity implements PetroleumBlocks.Device, GasReceiver, ItemPort.Device {
        public static final double GAS_CAP_MOL = 20;

        private double methaneMol;
        private double carbonMol;

        public SootChannelBlockEntity(BlockPos pos, BlockState state) {
            super(PolymerModule.SOOT_CHANNEL_ENTITY.get(), pos, state);
        }

        public double carbonMol() {
            return carbonMol;
        }

        @Override
        public Mixture receiveGas(Mixture gas) {
            double take = Math.min(gas.amountOf(PetroleumSubstances.METHANE), GAS_CAP_MOL - methaneMol);
            if (take <= 0) return gas;
            methaneMol += take;
            setChanged();
            return gas.plus(PetroleumSubstances.METHANE, -take);
        }

        @Override
        public void stepSecond() {
            if (!(level instanceof ServerLevel server)) return;
            double fire = fireBelowK(level, worldPosition);
            if (Double.isNaN(fire) || methaneMol <= 1e-6) return;
            double burnt = Math.min(PolymerRules.CHANNEL_GAS_MOL, methaneMol);
            methaneMol -= burnt;
            double toBlack = burnt * PolymerRules.CHANNEL_YIELD;
            // 火心缺氧的那一份按反应析碳；其余烧干净成烟（空气里的氧，和锅炉一个记法）
            Mixture core = Mixture.of(Math.max(fire, 1100), PetroleumSubstances.METHANE, toBlack)
                    .plus(TRTRSubstances.OXYGEN, toBlack);
            Reaction.Result result = PolymerReactions.CHANNEL_BLACK.solve(core);
            carbonMol += result.output().amountOf(TRTRSubstances.CARBON);
            Mixture smoke = Mixture.empty(fire)
                    .plus(TRTRSubstances.CARBON_DIOXIDE, burnt - toBlack)
                    .plusAll(result.output().filter(s -> s == TRTRSubstances.WATER));
            Atmosphere.release(server, worldPosition, smoke);
            com.trtr.environment.Pollution.addAirborne(server, worldPosition, 0, 0.002, 0, 0);
            setChanged();
        }

        @Override
        public boolean insertItem(ItemStack one, boolean simulate) {
            return false;
        }

        @Override
        public ItemStack extractItem(int max, boolean simulate) {
            int count = Math.min(max, (int) Math.floor(carbonMol / PolymerRules.BLACK_MOL_PER_ITEM));
            if (count <= 0) return ItemStack.EMPTY;
            if (!simulate) {
                carbonMol -= count * PolymerRules.BLACK_MOL_PER_ITEM;
                setChanged();
            }
            return new ItemStack(PolymerModule.CARBON_BLACK.get(), count);
        }

        @Override
        public void useEmpty(Player player) {
            ItemStack taken = extractItem(64, false);
            if (!taken.isEmpty()) {
                player.getInventory().placeItemBackInInventory(taken);
                return;
            }
            player.displayClientMessage(Component.translatable("message.trtr.soot_channel",
                    number(methaneMol), number(carbonMol)), true);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putDouble("methane", methaneMol);
            tag.putDouble("carbon", carbonMol);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            methaneMol = tag.getDouble("methane");
            carbonMol = tag.getDouble("carbon");
        }
    }

    private PolymerEntities() {}
}
