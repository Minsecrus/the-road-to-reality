package com.trtr.fluid;

import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.MixtureNbt;
import com.trtr.heat.Fires;
import com.trtr.process.Absorption;
import com.trtr.process.Corrosion;
import com.trtr.process.Distillation;
import com.trtr.process.MaterialCompatibility;
import com.trtr.process.Solutions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/**
 * 容器的方块实体（docs/023 VesselBlockEntity）：一份溶液、沉底的固体、容量、材质、完好度、温度。
 * 每秒一步：溶解与反应 → 受热或冷却（蒸发、蒸馏）→ 降温析晶 → 按用途的额外动作 → 腐蚀 → 沿管道自流。
 * 全部规则在 com.trtr.process 里，这里只保存状态并把结果落到世界上。
 */
public class VesselBlockEntity extends BlockEntity implements LiquidPort, ItemPort.Device, com.trtr.measure.Filled,
        com.trtr.heat.WasteHeat.Taker, Patching.Walled, com.trtr.heat.Away.Cools {
    public static final int STEP_TICKS = 20;
    /** 日晒蒸发 mB/秒。 */
    public static final double SOLAR_MB = 2;
    /** 滤布架每秒滤过的 mB。 */
    public static final double FILTER_MB = 50;
    /** 一块滤布能用的次数（每截下一次滤饼算一次）。 */
    public static final int CLOTH_USES = 64;
    /** 沉降池每秒沉下的悬浮物比例。 */
    public static final double SETTLE_FRACTION = 0.1;
    /** 蚀穿后每秒漏掉的 mB。 */
    public static final double LEAK_MB = 100;
    /** 吸收塔每秒处理的气体 mol，每段每秒下淋的 mB。 */
    public static final double TOWER_GAS_MOL = 5;
    public static final double TRICKLE_MB = 100;
    /** 结晶池冷到这个温度就算冷透，按常温出晶。 */
    public static final double POND_COLD_K = 300;
    public static final double CONDENSER_K = 310;
    /** 漏斗往溶解槽、甑里添固体料，沉底的存到这么多 mol 为止。 */
    public static final double SOLIDS_PORT_MOL = 40;
    /** 沉底的晶体攒够这么多 mol，下面的漏斗才取走一份。 */
    public static final double CROP_PORT_MOL = 1;
    private static final double EPS = 1e-6;

    private Solution solution = Solution.EMPTY;
    private Mixture sediment = Mixture.empty(Heat.AMBIENT_K);
    private Mixture gas = Mixture.empty(Heat.AMBIENT_K);
    private int integrity = Corrosion.FULL_INTEGRITY;
    private int corrosionClock;
    private int cloth;
    private boolean cropTaken;
    /** 容器壁上的镀层（电气模块 trtr:plating 组件的值，process.Plating.Metal 的 id）；没镀过是 null。 */
    private String plating;
    /** 玻璃曲颈甑的玻璃成分（由曲颈甑物品带过来）；砖砌/陶甑为空。 */
    private Mixture glass = Mixture.empty(Heat.AMBIENT_K);

    /** 蚀穿的容器把液体漏到地上时的回调（docs/018 污染）。 */
    @FunctionalInterface
    public interface LeakListener {
        void onLeak(ServerLevel level, BlockPos pos, Solution leaked);
    }

    private static final java.util.List<LeakListener> LEAK_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：污染模块登记漏液的去处。 */
    public static void registerLeakListener(LeakListener listener) {
        LEAK_LISTENERS.add(listener);
    }

    /** 沉淀里某种物质够整份时，刮出来的是一件有名字的物品（煤焦油 → 煤沥青），而不是"某某晶体"。 */
    private record SolidForm(com.trtr.chem.Substance substance, java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item,
            double molPerItem) {}

    private static final java.util.List<SolidForm> SOLID_FORMS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：沉淀里每 molPerItem 的 substance 刮出一件 item；不足一份的仍按晶体取出。 */
    public static void registerSolidForm(com.trtr.chem.Substance substance,
            java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item, double molPerItem) {
        SOLID_FORMS.add(new SolidForm(substance, item, molPerItem));
    }

    /** 整份沉淀合起来是一种有名字的混合物（赤泥）：每 molPerItem 刮出一件，成分按 standard；偏离它的另记成分。 */
    private record MixedForm(java.util.function.Predicate<Mixture> test, java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item,
            double molPerItem, Mixture standard) {}

    private static final java.util.List<MixedForm> MIXED_FORMS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：沉淀满足 test 时每 molPerItem 刮出一件 item，standard 是它不带成分组件时的成分；漏斗等攒够一件才取。 */
    public static void registerMixedForm(java.util.function.Predicate<Mixture> test,
            java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> item, double molPerItem, Mixture standard) {
        MIXED_FORMS.add(new MixedForm(test, item, molPerItem, standard));
    }

    /** 容器里一秒走一步的慢变化（皂化；docs/020 制皂）：液和底渣都在这本账里，只是走得不快。 */
    public interface Slow {
        com.trtr.process.Solutions.Separation step(Solution liquor, Mixture sediment, double seconds);
    }

    private static final java.util.List<Slow> SLOW = new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * 扩展点（docs/027「反应」）：登记一种在容器里慢慢走的变化。瞬时的反应走 {@code FluidReactions.append}；
     * 要靠火候和时间的（皂化一锅要煮几个钟头）走这里，每秒调用一次。
     */
    public static void registerSlow(Slow slow) {
        SLOW.add(slow);
    }

    /** 甑上可以砌的精馏柱（有机模块；docs/038）。甑的蒸气从柱顶出去，柱越高馏分越纯（process.Fractionation）。 */
    private static final java.util.List<java.util.function.Predicate<BlockState>> COLUMNS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：登记一种算作精馏柱节的方块。 */
    public static void registerColumn(java.util.function.Predicate<BlockState> column) {
        COLUMNS.add(column);
    }

    private static boolean isColumn(BlockState state) {
        for (java.util.function.Predicate<BlockState> column : COLUMNS) {
            if (column.test(state)) {
                return true;
            }
        }
        return false;
    }

    /** 甑正上方连续的精馏柱节数。 */
    public int columnSections() {
        int sections = 0;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable().move(Direction.UP);
        while (level != null && sections < com.trtr.process.Fractionation.MAX_SECTIONS && isColumn(level.getBlockState(cursor))) {
            sections++;
            cursor.move(Direction.UP);
        }
        return sections;
    }

    private static MixedForm mixedForm(Mixture sediment) {
        for (MixedForm form : MIXED_FORMS) if (form.test().test(sediment)) return form;
        return null;
    }

    public VesselBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.VESSEL.get(), pos, state);
    }

    /** 内容变了就把液位、颜色类别、滤布对到方块状态上；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, VesselBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), STEP_TICKS) == 0) {
            com.trtr.integration.ReactionWatch.step(entity, entity::stepSecond);
        }
    }

    public VesselKind kind() {
        return ((VesselBlock) getBlockState().getBlock()).kind();
    }

    public Solution solution() {
        return solution;
    }

    /** 沉在底部的固体：晶体、滤饼、没溶完的料。 */
    public Mixture sediment() {
        return sediment;
    }

    /** 吸收塔底段里等待上行的气体。 */
    public Mixture gas() {
        return gas;
    }

    public int integrity() {
        return integrity;
    }

    public int cloth() {
        return cloth;
    }

    public double capacityMb() {
        return kind().capacityMb();
    }

    public double volumeMb() {
        return solution.volumeMb();
    }

    public double headY() {
        return worldPosition.getY() + Math.min(1, solution.volumeMb() / capacityMb());
    }

    @Override
    public double freeMb() {
        return integrity <= 0 ? 0 : Math.max(0, capacityMb() - solution.volumeMb());
    }

    /**
     * 这一秒能沿管道放出的量。两种情况下留住不放：正上方架着的设备（电解槽）说要留住电解液；
     * 下面生着火的甑还没烧到水的沸点——比水先出来的成分（溶着的气体）没赶完，釜液不放。
     */
    @Override
    public double outflowMb() {
        if (level == null) {
            return 0;
        }
        if (level.getBlockEntity(worldPosition.above()) instanceof LiquidPort.Gate gate && gate.holdsLiquor(this)) {
            return 0;
        }
        if (kind().role() == VesselKind.Role.STILL && Fires.under(level, worldPosition) != null
                && solution.temperatureK() < Solutions.BOILING_K - 1e-6) {
            return 0;
        }
        return solution.volumeMb();
    }

    /** 漏斗口：带成分的固体料进溶解槽和甑（沉底，存到 {@link #SOLIDS_PORT_MOL} 为止）；容器、工具不收。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        VesselKind.Role role = kind().role();
        if ((role != VesselKind.Role.DISSOLVER && role != VesselKind.Role.STILL) || integrity <= 0
                || FluidItems.capacity(one) > 0 || one.isDamageableItem()) {
            return false;
        }
        Mixture solids = com.trtr.component.Compositions.of(one);
        if (solids.isEmpty() || sediment.totalMoles() + solids.totalMoles() > SOLIDS_PORT_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            addSolids(solids);
        }
        return true;
    }

    /** 漏斗口：结晶池、沉降池、蒸发锅、储存容器里沉底的晶体够一份就取走；溶解槽和甑的料不让取。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        VesselKind.Role role = kind().role();
        if (role == VesselKind.Role.DISSOLVER || role == VesselKind.Role.STILL || role == VesselKind.Role.TOWER
                || sediment.totalMoles() < CROP_PORT_MOL) {
            return ItemStack.EMPTY;
        }
        Mixture kept = sediment;
        double seed = seedMol();
        sediment = sediment.plus(com.trtr.chem.SynthesisSubstances.GIBBSITE, -seed);
        MixedForm mixed = mixedForm(sediment);
        ItemStack crop = sediment.totalMoles() < (mixed == null ? CROP_PORT_MOL : mixed.molPerItem()) ? ItemStack.EMPTY : scrape(max);
        if (simulate || crop.isEmpty()) {
            sediment = kept;
        } else {
            sediment = sediment.plus(com.trtr.chem.SynthesisSubstances.GIBBSITE, seed);
            setChanged();
        }
        return crop;
    }

    /** 铝酸钠液要晶种才析得出（docs/014 拜耳法）：槽里还有液时，漏斗给槽底留 1 mol 氢氧化铝。 */
    private double seedMol() {
        return solution.isEmpty() ? 0 : Math.min(CROP_PORT_MOL, sediment.amountOf(com.trtr.chem.SynthesisSubstances.GIBBSITE));
    }

    public MaterialCompatibility.Rating rating() {
        return coatHolds() ? MaterialCompatibility.Rating.OK : MaterialCompatibility.rating(wall(), solution);
    }

    /** 此刻贴着液体的是什么：瓷剥了的搪瓷罐露着铁，釉裂了的陶罐会渗，玻璃曲颈甑按玻璃成分定。 */
    @Override
    public MaterialCompatibility.Material wall() {
        if (kind() == VesselKind.RETORT && !glass.isEmpty()) return com.trtr.clay.Glazing.glassWall(glass);
        return com.trtr.clay.Glazing.wall(kind(), components());
    }

    /** 玻璃曲颈甑的玻璃成分；不是玻璃做的返回空。 */
    public Mixture glass() {
        return glass;
    }

    /** 壁上的镀层；没有返回 null。 */
    public com.trtr.process.Plating.Metal plating() {
        return plating == null ? null : com.trtr.process.Plating.Metal.byId(plating);
    }

    public void setPlating(com.trtr.process.Plating.Metal metal) {
        plating = metal == null ? null : metal.id();
        setChanged();
    }

    /** 镀层挡得住现在装的东西（docs/017 镀层）：内容物碰不到壁材，不腐蚀。 */
    public boolean coatHolds() {
        com.trtr.process.Plating.Metal coat = plating();
        return coat != null && MaterialCompatibility.classify(solution).stream().allMatch(coat::resists);
    }

    /** 直接设定内容（放置带液体的容器、测试）。 */
    public void setSolution(Solution solution) {
        this.solution = solution;
        this.cropTaken = false;
        setChanged();
    }

    /**
     * 容器真的会装过量（docs/035 第 4 节：吸收塔吸进的气、腐蚀进来的壁材、setSolution 都不看容量）。
     * 超出容量一成以上的那部分每秒从沿上溢出来：掉在地上（走漏液的同一条账，污染照记）。
     * 一成的富余是让溶质的体积有地方待（装满水再溶进东西不该立刻漫出来）；塔节不溢——
     * 填料塔的持液本来就超过节的名义容量，塔自己把超过半塔的液放走。
     */
    private void overflow() {
        if (kind().role() == VesselKind.Role.TOWER) {
            return;
        }
        double over = solution.volumeMb() - capacityMb() * (1 + OVERFLOW_SLACK);
        if (over <= EPS) {
            return;
        }
        Solution spilt = drain(Math.min(over, LEAK_MB));
        if (level instanceof ServerLevel server) {
            for (LeakListener listener : LEAK_LISTENERS) {
                listener.onLeak(server, worldPosition, spilt);
            }
            server.sendParticles(ParticleTypes.SPLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5, 4, 0.3, 0.05, 0.3, 0);
        }
    }

    /** 容量之上还容得下的富余（溶质的体积）。 */
    public static final double OVERFLOW_SLACK = 0.10;

    /**
     * 倒入一份溶液：装得下多少收多少，与原有内容汇流并反应（放热、放气、喷溅）。
     * 返回实际收下的体积 mB；调用者从来源里扣掉同样的体积。
     */
    public double fill(Solution incoming) {
        double free = freeMb();
        if (incoming.isEmpty() || free <= EPS) {
            return 0;
        }
        double volume = incoming.volumeMb();
        Solution part = volume <= free ? incoming : incoming.portion(free);
        // 标称常温的意思是没记温度：清水就是当地的河水、井水那么凉，凉透了的溶液和这里的空气一样。
        if (part.temperatureK() == Heat.AMBIENT_K) {
            part = part.atTemperature(com.trtr.process.WaterQuality.fresh(part) ? Atmosphere.waterK(level, worldPosition) : Atmosphere.liquorK(level, worldPosition));
        }
        // 玻璃曲颈甑遇到超过热震上限的温差会炸裂（钠钙约 60 K，硼硅约 130～150 K）。
        if (kind() == VesselKind.RETORT && !glass.isEmpty()) {
            double wallK = solution.isEmpty() && solution.temperatureK() == Heat.AMBIENT_K
                    ? Atmosphere.liquorK(level, worldPosition) : solution.temperatureK();
            double shockK = com.trtr.chem.MaterialProperties.glassThermalShockK(glass);
            if (shockK > 0 && Math.abs(part.temperatureK() - wallK) > shockK) {
                damage(Corrosion.FULL_INTEGRITY);
                if (level instanceof ServerLevel server) {
                    server.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 1.0F, 1.0F);
                    for (Player player : server.getEntitiesOfClass(Player.class, new AABB(worldPosition).inflate(8))) {
                        player.displayClientMessage(Component.translatable("message.trtr.retort_thermal_shock"), true);
                    }
                }
            }
        }
        Solutions.Mixed mixed = Solutions.mix(solution, part, FluidReactions.AQUEOUS);
        solution = mixed.solution();
        cropTaken = false;
        vent(mixed.gas());
        if (mixed.spatter()) {
            spatter();
        }
        setChanged();
        return Math.min(volume, free);
    }

    /** 取出至多 mB 的一份（悬浮物随液体走，沉底的不走）。 */
    public Solution drain(double milliBuckets) {
        Solution taken = peek(milliBuckets);
        double volume = solution.volumeMb();
        solution = volume <= EPS || taken.volumeMb() >= volume - EPS
                ? Solution.EMPTY.atTemperature(solution.temperatureK())
                : solution.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    /** 看一眼将要取出的那一份，不改变内容。 */
    public Solution peek(double milliBuckets) {
        return solution.portion(milliBuckets);
    }

    /** 投入固体。 */
    public void addSolids(Mixture solids) {
        sediment = sediment.plusAll(solids);
        cropTaken = false;
        setChanged();
    }

    /** 把沉底的固体全部取出。 */
    public Mixture takeSediment() {
        Mixture taken = sediment;
        sediment = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
        return taken;
    }

    public boolean installCloth() {
        if (kind().role() != VesselKind.Role.FILTER || cloth >= CLOTH_USES) {
            return false;
        }
        cloth = CLOTH_USES;
        setChanged();
        return true;
    }

    /** 吸收塔：气体进塔。任何一段收到的气体都归到最底下那一段。 */
    public void acceptGas(Mixture incoming) {
        VesselBlockEntity bottom = this;
        while (bottom.level != null && bottom.level.getBlockEntity(bottom.worldPosition.below()) instanceof VesselBlockEntity below
                && below.kind().role() == VesselKind.Role.TOWER) {
            bottom = below;
        }
        bottom.gas = bottom.gas.plusAll(incoming);
        bottom.setChanged();
    }

    /** 露天、白天、没下雨：能晒。 */
    public boolean sunlit() {
        return level != null && level.canSeeSky(worldPosition.above()) && level.isDay() && !level.isRainingAt(worldPosition.above());
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (level == null) {
            return;
        }
        VesselKind.Role role = kind().role();
        if (integrity <= 0 && !solution.isEmpty()) {
            Solution leaked = drain(LEAK_MB);
            if (level instanceof ServerLevel server) {
                for (LeakListener listener : LEAK_LISTENERS) {
                    listener.onLeak(server, worldPosition, leaked);
                }
            }
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.DRIPPING_WATER, worldPosition.getX() + 0.5, worldPosition.getY() + 0.1,
                        worldPosition.getZ() + 0.5, 6, 0.3, 0.05, 0.3, 0);
            }
        }
        chemistry();
        double before = solution.temperatureK();
        thermal(role);
        crystallisation(role, solution.temperatureK() < before - 1e-9);
        switch (role) {
            case FILTER -> filter();
            case SETTLER -> settle();
            case TOWER -> tower();
            default -> { }
        }
        if (++corrosionClock >= 60) {
            corrosionClock = 0;
            corrodeMinute();
        }
        if (!solution.isEmpty() && solution.temperatureK() > wall().maxTemperatureK()) {
            damage(5);
        }
        overflow();
        if (role != VesselKind.Role.FILTER) {
            FluidTransport.push(this);
        }
        setChanged();
    }

    private void chemistry() {
        if (solution.isEmpty()) {
            return;
        }
        boolean metastable = kind().role() == VesselKind.Role.CRYSTALLISER && cropTaken;
        if (!sediment.isEmpty() && !metastable) {
            Solutions.Separation dissolved = Solutions.dissolve(solution, sediment);
            solution = dissolved.solution();
            sediment = dissolved.solids();
        }
        if (!metastable) {
            // 凝固的油受热化回液里（萘、沥青在甑里重新化开；chem.Oils：液态的油是溶质）。沉底的、浮在液里的都化。
            java.util.function.Predicate<Substance> melts = substance -> com.trtr.chem.Oils.isOil(substance)
                    && substance.phaseAt(solution.temperatureK()) == Substance.Phase.LIQUID;
            Mixture molten = sediment.filter(melts).plusAll(solution.suspended().filter(melts));
            if (!molten.isEmpty()) {
                sediment = sediment.filter(melts.negate());
                solution = solution.withSuspended(solution.suspended().filter(melts.negate()))
                        .withSolutes(solution.solutes().plusAll(molten));
            }
        }
        if (!solution.suspended().isEmpty()) {
            Solutions.Separation dissolved = Solutions.dissolve(
                    solution.withSuspended(Mixture.empty(solution.temperatureK())), solution.suspended());
            solution = dissolved.solution().withSuspended(dissolved.solids());
        }
        for (Slow slow : SLOW) {
            Solutions.Separation after = slow.step(solution, sediment, 1);
            solution = after.solution();
            sediment = after.solids();
        }
        Solutions.Reacted reacted = Solutions.react(solution, sediment, FluidReactions.AQUEOUS);
        if (reacted.occurred()) {
            com.trtr.integration.ProgressLinks.vesselReacted(level, worldPosition, solution, reacted.solution());
            solution = reacted.solution();
            sediment = reacted.sediment();
            vent(reacted.gas());
        }
    }

    /** 容器自己的那层壁，J/K。 */
    private static final double WALL_J_PER_K = Fires.BODY_J_PER_K;

    /** 冷热：下面有火就从火里取热，开了的水按汽化热蒸掉；没有火就朝当地气温凉下去。 */
    private void thermal(VesselKind.Role role) {
        if (solution.isEmpty()) {
            solution = solution.atTemperature(Atmosphere.liquorK(level, worldPosition));
            return;
        }
        double kelvin = solution.temperatureK();
        boolean watery = solution.waterMb() > 0;
        com.trtr.process.Flame flame = Fires.under(level, worldPosition);
        boolean heated = flame != null && flame.kelvin() > kelvin;
        double around = watery ? Atmosphere.liquorK(level, worldPosition) : Atmosphere.ambientK(level, worldPosition);
        if (!heated) {
            solution = solution.atTemperature(Solutions.cooled(solution, lossWattsPerK(), flame == null ? around : Math.max(around, flame.kelvin())));
            if (role == VesselKind.Role.PAN && sunlit()) evaporate(SOLAR_MB, false);
        } else if (role == VesselKind.Role.STILL) {
            // 混着油的料要靠柱子才分得开（docs/038）：裸甑的一步与 Distillation 完全相同。
            double joules = flame.give(Fires.POT_W_PER_K * (flame.kelvin() - kelvin));
            com.trtr.process.Fractionation.Step step = com.trtr.process.Fractionation.step(
                    solution, joules, WALL_J_PER_K, com.trtr.process.Fractionation.plates(columnSections()));
            solution = step.pot();
            if (!step.vapour().isEmpty()) {
                sendVapour(step.vapour());
            }
        } else if (role == VesselKind.Role.PAN && watery) {
            double capacity = Solutions.heatCapacity(solution) + WALL_J_PER_K;
            double spare = flame.give(Fires.POT_W_PER_K * (flame.kelvin() - kelvin)) - capacity * (Solutions.BOILING_K - kelvin);
            solution = solution.atTemperature(Solutions.BOILING_K + Math.min(0, spare) / capacity);
            if (spare > 0) evaporate(spare / Solutions.VAPORISATION_J_PER_MB, true);
        } else {
            // 盖着盖：水开了就只补散掉的那一点热，不往干里烧。
            double capacity = Solutions.heatCapacity(solution) + WALL_J_PER_K;
            double wanted = kelvin + Math.min(0.5, Fires.POT_W_PER_K / capacity) * (flame.kelvin() - kelvin);
            solution = solution.atTemperature(flame.warm(kelvin, watery ? Math.min(wanted, Solutions.BOILING_K) : wanted, capacity, around));
        }
        if (solution.temperatureK() > 330) {
            cropTaken = false;
        }
    }

    /** 一秒里从壁和液面散掉的热：水越多越耐凉；四周贴着保温砖、保温板，那几面就散得少。 */
    public double lossWattsPerK() {
        // Under a cell the vessel is the cell's own box, lid on.
        double own = level.getBlockEntity(worldPosition.above()) instanceof LiquidPort.Gate ? com.trtr.process.CellVoltage.CELL_W_PER_K : kind().lossWattsPerK();
        return own * com.trtr.heat.Lagging.bare(level, worldPosition, solution.temperatureK());
    }

    @Override
    public double keptEachSecond() {
        double capacity = Solutions.heatCapacity(solution) + WALL_J_PER_K;
        return capacity / (capacity + lossWattsPerK());
    }

    /** 隔着一面壁从旁边的冷凝器、烟道、乏汽管接过来的热：到水开为止。 */
    @Override
    public double takeHeat(double joules, double kelvin) {
        if (solution.isEmpty()) return 0;
        double here = solution.temperatureK(), to = solution.waterMb() > 0 ? Math.min(kelvin, Solutions.BOILING_K) : kelvin;
        if (to <= here) return 0;
        double capacity = Solutions.heatCapacity(solution) + WALL_J_PER_K;
        double taken = Math.min(joules, Math.min(Fires.SIDE_W_PER_K * (kelvin - here), capacity * (to - here)));
        solution = solution.atTemperature(here + taken / capacity);
        setChanged();
        return taken;
    }

    /** 蒸掉一些水，析出的晶体沉底。蒸发锅每步调用；测试也可以直接推进。 */
    public void evaporate(double milliBuckets, boolean toDryness) {
        Solutions.Evaporation result = Solutions.evaporate(solution, milliBuckets, toDryness);
        solution = result.solution();
        sediment = sediment.plusAll(result.crystals());
        setChanged();
    }

    /** 降温析出的晶体夹带杂质（结晶池除外）；其余原因（蒸发、反应）造成的过饱和干净地析出。 */
    private void crystallisation(VesselKind.Role role, boolean cooled) {
        if (solution.isEmpty()) {
            return;
        }
        if (role == VesselKind.Role.CRYSTALLISER) {
            // 池子凉透了才收：比周围高不过几度。天热的地方凉不到常温，析出的也就少些。
            double around = Atmosphere.ambientK(level, worldPosition);
            if (cropTaken || solution.temperatureK() > Math.max(POND_COLD_K, around + POND_COLD_K - Heat.AMBIENT_K)) {
                return;
            }
            Solutions.Separation crop = Solutions.crystallise(solution, Math.min(Math.max(Heat.AMBIENT_K, around), solution.temperatureK()));
            if (!crop.solids().isEmpty()) {
                solution = crop.solution();
                sediment = sediment.plusAll(crop.solids());
                cropTaken = true;
            }
            return;
        }
        if (role == VesselKind.Role.PAN && !cooled) {
            return; // evaporation has already taken its crop, and bittern is left alone
        }
        Solutions.Separation crop = cooled ? Solutions.chill(solution, solution.temperatureK()) : Solutions.precipitate(solution);
        if (!crop.solids().isEmpty()) {
            solution = crop.solution();
            sediment = sediment.plusAll(crop.solids());
        }
    }

    private void sendVapour(Mixture vapour) {
        // 砌了精馏柱的甑，蒸气从柱顶出去：冷凝器架在柱顶那一节的旁边。
        BlockPos head = worldPosition;
        while (isColumn(level.getBlockState(head.above()))) {
            head = head.above();
        }
        for (Direction direction : new Direction[] {Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST}) {
            BlockPos condenser = head.relative(direction);
            if (level.getBlockState(condenser).is(FluidModule.CONDENSER.get())
                    && level.getBlockEntity(condenser.below()) instanceof VesselBlockEntity receiver && receiver != this) {
                Solution condensed = Distillation.condense(vapour, CONDENSER_K);
                if (level instanceof net.minecraft.server.level.ServerLevel server) {
                    com.trtr.heat.WasteHeat.shed(server, condenser, Distillation.condensingJoules(vapour, CONDENSER_K), vapour.temperatureK());
                }
                double accepted = receiver.fill(condensed);
                double volume = condensed.volumeMb();
                if (volume > EPS && accepted < volume - EPS) {
                    vent(head, vapour.scaled(1 - accepted / volume));
                }
                return;
            }
        }
        vent(head, vapour);
    }

    /** 一层滤布糊上这么多泥就换一层，g。不到这么多的接着用。 */
    private static final double CLOTH_GRAMS = 5;
    private double clothLoad;

    private void filter() {
        if (cloth <= 0) {
            return;
        }
        if (!solution.suspended().isEmpty()) {
            clothLoad += solution.suspended().totalMass();
            sediment = sediment.plusAll(solution.suspended());
            solution = solution.withSuspended(Mixture.empty(solution.temperatureK()));
            if (clothLoad >= CLOTH_GRAMS) {
                clothLoad = 0;
                cloth--;
            }
        }
        if (!solution.isEmpty() && level.getBlockEntity(worldPosition.below()) instanceof VesselBlockEntity receiver) {
            double accepted = receiver.fill(peek(FILTER_MB));
            drain(accepted);
        }
    }

    private void settle() {
        Mixture suspended = solution.suspended();
        if (suspended.isEmpty()) {
            return;
        }
        Mixture down = suspended.totalMoles() < 1e-3 ? suspended : suspended.scaled(SETTLE_FRACTION);
        Mixture rest = suspended;
        for (var entry : down.asMap().entrySet()) {
            rest = rest.plus(entry.getKey(), -entry.getValue());
        }
        sediment = sediment.plusAll(down);
        solution = solution.withSuspended(rest);
    }

    /** 自下而上数这座塔有几段。 */
    public int towerHeight() {
        int height = 1;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable().move(Direction.UP);
        while (height < 32 && level != null && level.getBlockState(cursor).is(FluidModule.block(VesselKind.ABSORPTION_TOWER))) {
            height++;
            cursor.move(Direction.UP);
        }
        return height;
    }

    private void tower() {
        if (level.getBlockEntity(worldPosition.below()) instanceof VesselBlockEntity below
                && below.kind().role() == VesselKind.Role.TOWER) {
            // an upper segment: the spray trickles down
            if (!solution.isEmpty()) {
                drain(below.fill(peek(TRICKLE_MB)));
            }
            if (!gas.isEmpty()) {
                Mixture mine = gas;
                gas = Mixture.empty(Heat.AMBIENT_K);
                below.acceptGas(mine);
            }
            return;
        }
        double total = gas.totalMoles();
        if (total <= 1e-9) {
            return;
        }
        int height = towerHeight();
        Mixture batch = gas.scaled(Math.min(1, TOWER_GAS_MOL / total));
        for (var entry : batch.asMap().entrySet()) {
            gas = gas.plus(entry.getKey(), -entry.getValue());
        }
        Absorption.Pass pass = Absorption.pass(batch, solution, height, FluidReactions.AQUEOUS);
        boolean madeAcid = batch.amountOf(com.trtr.chem.FluidSubstances.SULFUR_TRIOXIDE) > 1e-6
                && pass.liquid().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID)
                > solution.solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID) + 1e-6;
        solution = pass.liquid();
        if (madeAcid) {
            com.trtr.integration.ProgressLinks.sulfuricAcidAbsorbed(level, worldPosition);
        }
        Mixture exhaust = pass.exhaust().plusAll(pass.escaped());
        // 水洗过的氯是湿的；浓硫酸塔反过来把水汽吃掉（Absorption.pass）。
        if (!solution.isEmpty() && !solution.isConcentratedSulfuric()) {
            Mixture moist = WetChlorine.moist(exhaust);
            solution = WetChlorine.after(solution, exhaust, moist);
            exhaust = moist;
        }
        if (!exhaust.isEmpty() && level instanceof ServerLevel server) {
            Atmosphere.release(server, worldPosition.above(height - 1), exhaust);
        }
    }

    /** 一分钟的腐蚀（docs/017）。每 60 步自动结算一次；测试可以直接调用。 */
    public void corrodeMinute() {
        if (solution.isEmpty()) {
            return;
        }
        if (plating != null) {
            if (coatHolds()) {
                return;
            }
            // 镀层挡不住的东西先把镀层吃掉，然后才轮到壁材。
            plating = null;
        }
        Corrosion.Result result = Corrosion.minute(wall(), solution, com.trtr.clay.Glazing.seepage(kind(), components()));
        solution = result.solution();
        vent(result.gas());
        com.trtr.clay.Glazing.Enamel enamel = components().get(com.trtr.clay.ClayModule.ENAMEL.get());
        if (result.integrityLoss() > 0 && enamel != null && enamel.sound()) { // the glass goes first; the shell under it is whole till then
            setComponents(net.minecraft.core.component.DataComponentMap.builder().addAll(components())
                    .set(com.trtr.clay.ClayModule.ENAMEL.get(), enamel.eaten(result.integrityLoss())).build());
        } else if (result.integrityLoss() > 0) {
            damage(result.integrityLoss());
            // 被吃着的容器看得见、听得着（docs/035：铅锅蚀穿前要有预警）：沿上冒刺鼻的烟，嘶嘶响。
            if (integrity > 0 && level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, worldPosition.getX() + 0.5,
                        worldPosition.getY() + 0.9, worldPosition.getZ() + 0.5, 3, 0.25, 0.05, 0.25, 0.01);
                server.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.3F, 1.6F);
            }
        }
        setChanged();
    }

    @Override
    public boolean drained() {
        return solution.isEmpty();
    }

    @Override
    public void mend(int points) {
        integrity = Math.min(Corrosion.FULL_INTEGRITY, integrity + points);
        setChanged();
    }

    private void damage(int points) {
        boolean wasSound = integrity > 0;
        integrity = Math.max(0, integrity - points);
        if (wasSound && integrity <= 0 && level != null) {
            level.playSound(null, worldPosition, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1.0F, 0.7F);
        }
    }

    private void vent(Mixture released) {
        vent(worldPosition, released);
    }

    private void vent(BlockPos at, Mixture released) {
        Mixture gases = released.filter(substance -> !substance.equals(TRTRSubstances.WATER));
        if (!gases.isEmpty() && level instanceof ServerLevel server) {
            Mixture moist = WetChlorine.moist(gases);
            solution = WetChlorine.after(solution, gases, moist);
            Atmosphere.release(server, at, moist);
        }
    }

    /** 往浓硫酸里加水：喷溅，烫伤 2 格内的人并损衣物耐久（docs/016 危险物）。 */
    private void spatter() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        server.playSound(null, worldPosition, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.4F);
        server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.1,
                worldPosition.getZ() + 0.5, 12, 0.3, 0.2, 0.3, 0.05);
        for (var settler : server.getEntitiesOfClass(com.trtr.settler.SettlerEntity.class, new AABB(worldPosition).inflate(2))) {
            settler.hurt(server.damageSources().hotFloor(), Math.min(4.0F, settler.getHealth() - 1));
        }
        for (Player player : server.getEntitiesOfClass(Player.class, new AABB(worldPosition).inflate(2))) {
            // 追加（docs/020 防护）：涂蜡帆布围裙挡酸溅。
            if (com.trtr.life.Protection.reduces(player, com.trtr.process.ProtectionRules.Hazard.ACID_SPLASH) >= 1) {
                com.trtr.life.Protection.wear(player, com.trtr.process.ProtectionRules.Hazard.ACID_SPLASH);
                continue;
            }
            player.hurt(server.damageSources().hotFloor(), 4.0F);
            for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack worn = player.getItemBySlot(slot);
                if (worn.isDamageableItem()) {
                    worn.hurtAndBreak(8, player, slot);
                }
            }
            player.displayClientMessage(Component.translatable("message.trtr.acid_spatter"), true);
        }
    }

    /** 右键时给玩家看的一行：液量、温度、主要溶质、沉淀。 */
    public Component status() {
        return status(java.util.Set.of(com.trtr.process.Instrument.BURETTE));
    }

    /** 同上；浓度读得多细看手边的仪器（docs/022：比重计一位小数、滴定管两位小数，都没有只有约数）。 */
    public Component status(java.util.Set<com.trtr.process.Instrument> instruments) {
        MutableComponent text = Component.translatable("message.trtr.vessel", Math.round(solution.volumeMb()),
                Math.round(capacityMb()), com.trtr.knowledge.Senses.heat(this, solution.temperatureK()));
        solution.solutes().asMap().entrySet().stream()
                .sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(3)
                .forEach(entry -> text.append(" · ").append(name(entry.getKey()))
                        .append(" " + com.trtr.knowledge.LabReadings.concentration(solution.concentration(entry.getKey()), instruments) + " mol/L"));
        if (!solution.suspended().isEmpty()) {
            text.append(" · ").append(Component.translatable("message.trtr.vessel_turbid"));
        }
        if (!sediment.isEmpty()) {
            text.append(" · ").append(Component.translatable("message.trtr.vessel_sediment",
                    String.format(java.util.Locale.ROOT, "%.2f", sediment.totalMoles())));
            if (com.trtr.life.Soapworks.oversalted(sediment)) {
                text.append(" · ").append(Component.translatable("message.trtr.vessel_oversalted_soap"));
            }
        }
        if (integrity <= 0) {
            text.append(" · ").append(Component.translatable("message.trtr.vessel_pierced"));
        } else {
            // docs/035 第 4 节：铅锅被吃穿前要有预警。被腐蚀着的容器把这件事说出来，快穿了换一句更响的。
            MaterialCompatibility.Rating rating = rating();
            if (rating == MaterialCompatibility.Rating.SLOW || rating == MaterialCompatibility.Rating.FAIL) {
                text.append(" · ").append(Component.translatable(
                        integrity <= Corrosion.FULL_INTEGRITY / 4 ? "message.trtr.vessel_nearly_eaten"
                                : "message.trtr.vessel_corroding", integrity));
            }
        }
        return text;
    }

    static Component name(Substance substance) {
        return Component.translatable("substance.trtr." + substance.id());
    }

    public static CompoundTag write(Solution solution) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("water", solution.waterMb());
        tag.putDouble("temperature", solution.temperatureK());
        tag.put("solutes", MixtureNbt.write(solution.solutes()));
        tag.put("suspended", MixtureNbt.write(solution.suspended()));
        return tag;
    }

    public static Solution read(CompoundTag tag) {
        return Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")),
                MixtureNbt.read(tag.getCompound("suspended")),
                tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("solution", write(solution));
        tag.put("sediment", MixtureNbt.write(sediment));
        tag.put("gas", MixtureNbt.write(gas));
        tag.putInt("integrity", integrity);
        tag.putInt("corrosion_clock", corrosionClock);
        tag.putInt("cloth", cloth);
        tag.putBoolean("crop_taken", cropTaken);
        if (plating != null) tag.putString("plating", plating);
        if (!glass.isEmpty()) tag.put("glass", MixtureNbt.write(glass));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        solution = tag.contains("solution") ? read(tag.getCompound("solution")) : Solution.EMPTY;
        sediment = MixtureNbt.read(tag.getCompound("sediment"));
        gas = MixtureNbt.read(tag.getCompound("gas"));
        integrity = tag.contains("integrity") ? tag.getInt("integrity") : Corrosion.FULL_INTEGRITY;
        corrosionClock = tag.getInt("corrosion_clock");
        cloth = tag.getInt("cloth");
        cropTaken = tag.getBoolean("crop_taken");
        plating = tag.contains("plating") ? tag.getString("plating") : null;
        glass = tag.contains("glass") ? MixtureNbt.read(tag.getCompound("glass")) : Mixture.empty(Heat.AMBIENT_K);
    }

    @Override
    protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        FluidContent content = input.get(FluidModule.FLUID.get());
        if (content != null) {
            solution = content.toSolution();
        }
        plating = input.get(com.trtr.electric.ElectricModule.PLATING.get());
        Composition comp = input.get(com.trtr.TRTRComponents.COMPOSITION.get());
        if (comp != null && kind() == VesselKind.RETORT) {
            Mixture mix = comp.toMixture();
            if (mix.weightPercent(com.trtr.chem.Element.SI) > 0) glass = mix;
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (kind().portable() && !solution.isEmpty()) {
            builder.set(FluidModule.FLUID.get(), FluidContent.of(solution));
            builder.set(DataComponents.MAX_STACK_SIZE, 1);
        }
        if (plating != null) {
            builder.set(com.trtr.electric.ElectricModule.PLATING.get(), plating);
        }
        if (!glass.isEmpty()) {
            builder.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(glass));
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("solution");
        tag.remove("plating");
        tag.remove("glass");
    }

    /** 沉淀换算成一件晶体物品；没有沉淀返回空。 */
    public ItemStack scrape() {
        return scrape(64);
    }

    /** 至多刮出 limit 件（漏斗一次一件：多给的会被它丢掉）。 */
    private ItemStack scrape(int limit) {
        Portions portions = portions(sediment, limit);
        if (!portions.stack().isEmpty()) {
            sediment = portions.left();
            if (level != null) com.trtr.life.Perishables.stamp(portions.stack(), level);
            setChanged();
            return portions.stack();
        }
        Mixture taken = takeSediment();
        return taken.isEmpty() ? ItemStack.EMPTY : FluidItems.crystals(taken);
    }

    /** 从一摊沉淀里刮出来的整件东西，和剩下的。 */
    public record Portions(ItemStack stack, Mixture left) {}

    /** 一摊沉淀里够整份的有名字的东西（石膏粉、石灰石粉、赤泥……），至多 limit 件；没有返回空。别的治水设备掏泥也用它。 */
    public static Portions portions(Mixture sediment, int limit) {
        for (SolidForm form : SOLID_FORMS) {
            int pieces = (int) Math.min(limit, Math.floor(sediment.amountOf(form.substance()) / form.molPerItem() + 1e-9));
            if (pieces > 0) {
                return new Portions(new ItemStack(form.item().get(), pieces), sediment.plus(form.substance(), -pieces * form.molPerItem()));
            }
        }
        MixedForm mixed = mixedForm(sediment);
        double total = sediment.totalMoles();
        int pieces = mixed == null ? 0 : (int) Math.min(limit, Math.floor(total / mixed.molPerItem() + 1e-9));
        if (pieces > 0) {
            Mixture each = sediment.scaled(mixed.molPerItem() / total);
            Mixture left = sediment.scaled(Math.max(0, 1 - pieces * mixed.molPerItem() / total));
            ItemStack stack = new ItemStack(mixed.item().get(), pieces);
            for (var part : mixed.standard().asMap().entrySet()) {
                if (Math.abs(each.amountOf(part.getKey()) - part.getValue()) > 0.02 * mixed.molPerItem()) {
                    stack.set(com.trtr.TRTRComponents.COMPOSITION.get(), Composition.of(each));
                    break;
                }
            }
            return new Portions(stack, left);
        }
        return new Portions(ItemStack.EMPTY, sediment);
    }

    static Composition composition(Mixture mixture) {
        return Composition.of(mixture);
    }

    // ---- 测点：液面、液温、比重、酸碱

    @Override
    public Solution measuredLiquor() {
        return solution;
    }

    @Override
    public double measuredCapacityMb() {
        return capacityMb();
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return solution.temperatureK();
    }

    @Override
    public void holdK(double kelvin) {
        solution = solution.atTemperature(kelvin);
    }

    @Override
    public double restK() {
        return solution.waterMb() > 0 ? com.trtr.fluid.Atmosphere.liquorK(level, worldPosition) : com.trtr.fluid.Atmosphere.ambientK(level, worldPosition);
    }
}
