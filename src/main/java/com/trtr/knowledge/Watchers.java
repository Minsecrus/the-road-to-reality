package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.Workpieces;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.SourceBlockEntity;
import com.trtr.process.BronzeSmelting;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Crucible;
import com.trtr.process.NotebookData;
import com.trtr.process.SensoryCues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 观察者：不改各设备的代码，每秒看一眼玩家身边的方块实体和玩家的背包，
 * 据此发进度、记笔记本、放感官提示（docs/022）。别的模块可以用 {@link #register} 加自己的观察者。
 */
public final class Watchers {
    /** 设备离玩家多近才算"玩家在看着它"。 */
    public static final int RANGE = 8;
    private static final double EPSILON = 1e-6;
    /** 金属液一次少掉这么多，就当作浇了一件。 */
    private static final double POUR_MOL = 5;

    public interface Observer {
        /** 每秒一次；near 是 8 格内的玩家，至少一人。 */
        void observe(ServerLevel level, BlockEntity entity, List<ServerPlayer> near);
    }

    private static final List<Observer> OBSERVERS = new CopyOnWriteArrayList<>();

    private record OreSite(Predicate<BlockState> test) {}

    private static final List<OreSite> ORE_SITES = new CopyOnWriteArrayList<>();

    /** 扩展点：加一个每秒观察附近方块实体的回调。 */
    public static void register(Observer observer) {
        OBSERVERS.add(observer);
    }

    /** 扩展点：这种方块是矿床露头或转石，被玩家挖到时记进笔记本的"矿点"。 */
    public static void registerOreSite(Predicate<BlockState> test) {
        ORE_SITES.add(new OreSite(test));
    }

    static void bootstrap() {
        register(Watchers::crucibleFurnace);
        register(Watchers::kiln);
        register(Watchers::heap);
        register(Watchers::waterWheel);
        registerOreSite(state -> state.is(TRTRBlocks.MALACHITE_ORE.get()) || state.is(TRTRBlocks.MALACHITE_FLOAT.get())
                || state.is(BronzeModule.TENNANTITE_ORE.get()));
    }

    // ---- 每秒扫描

    static void tickSecond(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            if (level.players().isEmpty()) continue;
            scan(level);
            for (ServerPlayer player : level.players()) {
                if (!player.isSpectator()) scanInventory(player);
            }
        }
    }

    private static void scan(ServerLevel level) {
        Map<BlockEntity, List<ServerPlayer>> seen = new IdentityHashMap<>();
        for (ServerPlayer player : level.players()) {
            if (player.isSpectator()) continue;
            BlockPos center = player.blockPosition();
            for (int chunkX = (center.getX() - RANGE) >> 4; chunkX <= (center.getX() + RANGE) >> 4; chunkX++) {
                for (int chunkZ = (center.getZ() - RANGE) >> 4; chunkZ <= (center.getZ() + RANGE) >> 4; chunkZ++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                    if (chunk == null) continue;
                    for (BlockEntity entity : chunk.getBlockEntities().values()) {
                        if (!entity.isRemoved() && entity.getBlockPos().distSqr(center) <= RANGE * RANGE) {
                            seen.computeIfAbsent(entity, key -> new ArrayList<>()).add(player);
                        }
                    }
                }
            }
        }
        seen.forEach((entity, players) -> observe(level, entity, players));
    }

    /** 让全部观察者看一眼这个方块实体。每秒扫描调用它；测试也直接调用。 */
    public static void observe(ServerLevel level, BlockEntity entity, List<ServerPlayer> near) {
        if (near.isEmpty()) return;
        for (Observer observer : OBSERVERS) {
            observer.observe(level, entity, near);
        }
    }

    // ---- 反应的识别

    /**
     * 两次观察之间这个反应有没有发生：温度在窗口内，上一次各凝聚态反应物都在，这一次各凝聚态产物都变多了
     * （产物全是气体时改看反应物都变少了）。稳态下反应物齐全即会反应，所以这个判断没有误报。
     */
    static boolean occurred(Reaction reaction, Mixture before, Mixture after, double temperatureK) {
        if (temperatureK < reaction.condition().minTempK() || temperatureK > reaction.condition().maxTempK()) {
            return false;
        }
        for (Substance reactant : reaction.reactants().keySet()) {
            if (condensed(reactant, temperatureK) && before.amountOf(reactant) <= EPSILON) return false;
        }
        boolean anyProduct = false;
        for (Substance product : reaction.products().keySet()) {
            if (!condensed(product, temperatureK)) continue;
            anyProduct = true;
            if (after.amountOf(product) <= before.amountOf(product) + EPSILON) return false;
        }
        if (anyProduct) return true;
        boolean anyReactant = false;
        for (Substance reactant : reaction.reactants().keySet()) {
            if (!condensed(reactant, temperatureK)) continue;
            anyReactant = true;
            if (after.amountOf(reactant) >= before.amountOf(reactant) - EPSILON) return false;
        }
        return anyReactant;
    }

    private static boolean condensed(Substance substance, double temperatureK) {
        return substance.phaseAt(temperatureK) != Substance.Phase.GAS;
    }

    /** 把一份料装进这只坩埚会引发哪些反应：照坩埚自己的规则预演一遍。 */
    static List<Reaction> wouldReact(Crucible crucible, Mixture charge, double temperatureK, boolean lidOpen) {
        Mixture hot = crucible.contents().plusAll(charge).atTemperature(temperatureK);
        if (lidOpen) {
            hot = hot.plus(TRTRSubstances.OXYGEN, Crucible.AIR_PER_STEP_MOL);
        }
        List<Reaction> reactions = new ArrayList<>();
        for (int step = 0; step < 32; step++) {
            Optional<Reaction.Result> result = Crucible.reactions().tick(hot);
            if (result.isEmpty()) break;
            if (!reactions.contains(result.get().reaction())) reactions.add(result.get().reaction());
            hot = result.get().output();
        }
        return reactions;
    }

    /** 玩家往坩埚里装了一件料（由交互事件在装料之前调用）。 */
    static void charging(ServerPlayer player, CrucibleFurnaceBlockEntity furnace, ItemStack stack) {
        Mixture charge = CrucibleFurnaceBlockEntity.chargeOf(stack);
        if (charge.isEmpty() || !furnace.crucible().fits(charge)) return;
        Notebook.sawSubstances(player, charge);
        FurnaceWatch watch = FURNACES.computeIfAbsent(furnace, key -> new FurnaceWatch());
        if (!watch.active && watch.charge.isEmpty()) {
            furnace.crucible().contents().asMap().forEach((substance, amount) -> watch.charge.merge(substance.id(), amount, Double::sum));
        }
        charge.asMap().forEach((substance, amount) -> watch.charge.merge(substance.id(), amount, Double::sum));
        for (Reaction reaction : wouldReact(furnace.crucible(), charge, furnace.temperature(), true)) {
            Notebook.causedReaction(player, reaction);
        }
        if (TRTRItems.CastShape.ofTool(stack) != null && stack.getDamageValue() > 0) {
            Milestones.award(player, Milestones.RECYCLE);
        }
    }

    // ---- 坩埚炉：进度、反应、炉次记录

    private static final class FurnaceWatch {
        boolean active;
        Mixture previous = Mixture.empty(Heat.AMBIENT_K);
        Mixture previousMetal = Mixture.empty(Heat.AMBIENT_K);
        boolean wasMolten;
        final Map<String, Double> charge = new LinkedHashMap<>();
        double peakK;
        int seconds;
        boolean blown;
        boolean highIron;
        String product = "none";
        double purity;
    }

    private static final Map<BlockEntity, FurnaceWatch> FURNACES = new WeakHashMap<>();

    private static void crucibleFurnace(ServerLevel level, BlockEntity entity, List<ServerPlayer> near) {
        if (!(entity instanceof CrucibleFurnaceBlockEntity furnace)) return;
        FurnaceWatch watch = FURNACES.computeIfAbsent(entity, key -> new FurnaceWatch());
        Crucible crucible = furnace.crucible();
        Mixture now = crucible.contents();
        double temperature = furnace.temperature();
        Mixture metal = crucible.metal();
        if (watch.wasMolten && watch.previousMetal.totalMoles() - metal.totalMoles() >= POUR_MOL) {
            watch.product = CopperAlloy.appearance(watch.previousMetal);
            watch.purity = Math.max(MaterialProperties.atomPercent(watch.previousMetal, Element.CU),
                    MaterialProperties.atomPercent(watch.previousMetal, Element.SN));
        }
        if (now.isEmpty()) {
            if (watch.active && !watch.charge.isEmpty() && watch.peakK >= SensoryCues.Glow.DARK_RED.fromK()) {
                NotebookData.Charge record = new NotebookData.Charge("crucible_furnace", watch.charge,
                        SensoryCues.Glow.of(watch.peakK).key(), watch.seconds, watch.product, watch.purity);
                near.forEach(player -> Notebook.logCharge(player, record));
            }
            FURNACES.remove(entity);
            return;
        }
        if (!watch.active && watch.charge.isEmpty()) {
            // Found already charged (nobody was seen charging it): what is in it now is the charge.
            now.asMap().forEach((substance, amount) -> watch.charge.merge(substance.id(), amount, Double::sum));
        }
        watch.active = true;
        for (Reaction reaction : Crucible.reactions().all()) {
            if (occurred(reaction, watch.previous, now, temperature)) {
                near.forEach(player -> Notebook.causedReaction(player, reaction));
            }
        }
        watch.wasMolten = crucible.molten(temperature);
        watch.previousMetal = metal;
        if (watch.wasMolten) {
            if (metal.amountOf(TRTRSubstances.COPPER) > EPSILON) {
                near.forEach(player -> Milestones.award(player, Milestones.RED_METAL));
            }
            if (furnace.lidOpen()) watch.blown = true;
            double iron = MaterialProperties.atomPercent(metal, Element.FE);
            if (iron > 3.0) watch.highIron = true;
            if (watch.highIron && watch.blown && iron < 1.0) {
                near.forEach(player -> Milestones.award(player, Milestones.BLOWING));
            }
            if (!watch.blown && crucible.pourable() >= Compositions.INGOT_MOL
                    && MaterialProperties.atomPercent(metal, Element.CU) >= 99.5) {
                near.forEach(player -> Milestones.award(player, Milestones.ZERO_SLAG_COPPER));
            }
        }
        watch.peakK = Math.max(watch.peakK, temperature);
        watch.seconds++;
        watch.previous = now;
    }

    // ---- 陶窑

    private static final Map<BlockEntity, Mixture> KILNS = new WeakHashMap<>();
    private static final List<Reaction> KILN_REACTIONS = TRTRReactions.kilnRegistry().all();

    private static void kiln(ServerLevel level, BlockEntity entity, List<ServerPlayer> near) {
        if (!(entity instanceof KilnBlockEntity kiln)) return;
        Mixture now = Mixture.empty(Heat.AMBIENT_K);
        boolean arsenic = false;
        for (int slot = 0; slot < KilnBlockEntity.SLOTS; slot++) {
            ItemStack stack = kiln.getItem(slot);
            if (stack.isEmpty()) continue;
            Mixture one = Compositions.of(stack);
            if (one.isEmpty()) continue;
            now = now.plusAll(one.scaled(stack.getCount()));
            arsenic |= kiln.isLit() && BronzeSmelting.arsenicFume(one, kiln.temperature()) > 0;
        }
        if (kiln.isLit()) {
            near.forEach(player -> Milestones.award(player, Milestones.KILN));
            if (kiln.chimneyHeight() >= Heat.MAX_CHIMNEY) {
                near.forEach(player -> Milestones.award(player, Milestones.CHIMNEY));
            }
        }
        if (arsenic) {
            near.forEach(player -> Milestones.award(player, Milestones.GARLIC_SMELL));
            Cues.smoke(level, kiln.getBlockPos(), SensoryCues.Smoke.WHITE_HEAVY);
        }
        Mixture previous = KILNS.get(entity);
        if (previous != null) {
            for (Reaction reaction : KILN_REACTIONS) {
                if (occurred(reaction, previous, now, kiln.temperature())) {
                    near.forEach(player -> Notebook.causedReaction(player, reaction));
                }
            }
        }
        KILNS.put(entity, now);
    }

    // ---- 柴堆：看烟知火候

    private static void heap(ServerLevel level, BlockEntity entity, List<ServerPlayer> near) {
        if (!(entity instanceof FirewoodStackBlockEntity stack)
                || !entity.getBlockState().hasProperty(BlockStateProperties.LIT)
                || !entity.getBlockState().getValue(BlockStateProperties.LIT)) {
            return;
        }
        SensoryCues.Smoke smoke = SensoryCues.heapSmoke(stack.steps(), CharcoalHeap.STEPS);
        Cues.smoke(level, entity.getBlockPos(), smoke);
        SensoryCues.Sound sound = SensoryCues.heapSound(stack.steps(), CharcoalHeap.STEPS);
        if (sound != null && level.getRandom().nextInt(4) == 0) {
            Cues.sound(level, entity.getBlockPos(), sound);
        }
        if (stack.steps() >= 1) {
            near.forEach(player -> {
                Notebook.causedReaction(player, TRTRReactions.WOOD_COMBUSTION);
                Notebook.causedReaction(player, TRTRReactions.WOOD_PYROLYSIS);
            });
        }
    }

    /** 这堆柴此刻该冒什么烟（测试用）。 */
    public static SensoryCues.Smoke heapSmoke(FirewoodStackBlockEntity stack) {
        return SensoryCues.heapSmoke(stack.steps(), CharcoalHeap.STEPS);
    }

    // ---- 水轮

    private static Set<Block> loads() {
        return Set.of(PowerModule.POWERED_BELLOWS.get(), PowerModule.TRIP_HAMMER.get(), PowerModule.STAMP_MILL.get(),
                PowerModule.MILLSTONE.get(), PowerModule.SAW.get(), PowerModule.CHAIN_PUMP.get(), PowerModule.WINCH.get());
    }

    private static void waterWheel(ServerLevel level, BlockEntity entity, List<ServerPlayer> near) {
        if (!(entity instanceof SourceBlockEntity source)) return;
        var result = source.lastResult();
        if (result.ratio() <= 0 || result.supply() <= 0 || result.ratedDemand() <= 0) return;
        if (source.kind() == SourceBlockEntity.Kind.UNDERSHOT || source.kind() == SourceBlockEntity.Kind.OVERSHOT) {
            near.forEach(player -> Milestones.award(player, Milestones.RIVER_POWER));
        }
        if (level.getGameTime() % 100 >= 20) return;
        var component = source.networkComponent();
        if (component == null || component.size() < 7) return;
        Set<Block> loads = loads();
        Set<Block> running = new HashSet<>();
        for (BlockPos pos : component.nodes()) {
            if (!level.isLoaded(pos)) continue;
            Block block = level.getBlockState(pos).getBlock();
            if (loads.contains(block) && level.getBlockEntity(pos) instanceof MechanicalBlockEntity machine
                    && machine.ratio() > 0) {
                running.add(block);
            }
        }
        if (running.size() >= 6) {
            near.forEach(player -> Milestones.award(player, Milestones.ONE_RIVER_FACTORY));
        }
    }

    // ---- 背包

    /** 看一遍玩家的背包：见过的物质记进笔记本，凭物品状态能判断的进度在这里发。 */
    public static void scanInventory(ServerPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty()) inspect(player, stack);
        }
    }

    static void inspect(ServerPlayer player, ItemStack stack) {
        if (!BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("trtr")
                && !stack.is(Items.COPPER_INGOT) && !stack.is(Items.CHARCOAL) && !stack.is(Items.RAW_COPPER)) {
            return;
        }
        Mixture mixture = Compositions.of(stack);
        if (!mixture.isEmpty()) {
            Notebook.sawSubstances(player, mixture);
        }
        boolean head = TRTRItems.CastShape.ofHead(stack) != null;
        if (head) {
            int limit = CopperAlloy.workLimit(mixture);
            if (limit > 0 && Compositions.workHardening(stack) >= limit) {
                Milestones.award(player, Milestones.WORK_HARDENED);
            }
        }
        if (head || TRTRItems.CastShape.ofTool(stack) != null || stack.is(BronzeModule.BRONZE_INGOT.get())) {
            double tin = CopperAlloy.tin(mixture);
            if (CopperAlloy.isBronze(mixture) && tin >= 8.0 && tin <= 12.0) {
                Milestones.award(player, Milestones.PROPORTION);
            }
        }
        if (stack.is(TRTRItems.CRUDE_COPPER.get()) && CopperAlloy.tin(mixture) > 15.0) {
            Milestones.award(player, Milestones.TOO_MUCH);
        }
        if (stack.has(ForgeComponents.CARBON.get())
                && Workpieces.carbon(stack).surface() >= Workpieces.WROUGHT_CARBON_PERCENT + 0.1) {
            Milestones.award(player, Milestones.CARBON_DEPTH);
        }
        if (stack.has(ForgeComponents.TREATMENT.get())) {
            IronProperties.Treatment treatment = Workpieces.treatment(stack);
            if (treatment.quench() == IronProperties.Quench.WATER || treatment.quench() == IronProperties.Quench.BRINE) {
                Milestones.award(player, Milestones.QUENCH);
            }
            if (treatment.hardened() && treatment.temper() != IronProperties.Temper.NONE) {
                Milestones.award(player, Milestones.TEMPER_COLOUR);
            }
        }
    }

    // ---- 方块被挖

    /** 玩家挖掉一个方块之前调用：矿点、满堆。 */
    static void breaking(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        for (OreSite site : ORE_SITES) {
            if (site.test().test(state)) {
                Notebook.markSite(player, BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), pos);
                break;
            }
        }
        if (isFullHeap(state) && fullHeaps(level, pos) >= 5) {
            Milestones.award(player, Milestones.FULL_HEAP);
        }
    }

    private static boolean isFullHeap(BlockState state) {
        return state.is(TRTRBlocks.CHARCOAL_HEAP.get()) && state.getValue(CharcoalHeapBlock.COUNT) == 3;
    }

    /** 与 start 相连的、各有三块炭的炭堆数（连同 start 自己）。 */
    static int fullHeaps(ServerLevel level, BlockPos start) {
        Set<BlockPos> visited = new HashSet<>();
        List<BlockPos> queue = new ArrayList<>(List.of(start.immutable()));
        visited.add(start.immutable());
        for (int index = 0; index < queue.size() && visited.size() < 32; index++) {
            for (Direction side : Direction.values()) {
                BlockPos next = queue.get(index).relative(side);
                if (!visited.contains(next) && isFullHeap(level.getBlockState(next))) {
                    visited.add(next);
                    queue.add(next);
                }
            }
        }
        return visited.size();
    }

    private Watchers() {}
}
