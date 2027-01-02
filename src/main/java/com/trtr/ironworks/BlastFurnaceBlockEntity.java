package com.trtr.ironworks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.knowledge.Milestones;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.BlastFurnaceRules;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastFurnaceRules.Result;
import com.trtr.process.BlastFurnaceRules.State;
import com.trtr.process.BlastHearth;
import com.trtr.process.CastIron;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 鼓风炉的炉缸（docs/014 鼓风炉）：自由砌筑竖炉的核心，放在炉底正中，内膛在它上方。
 * 内膛 3×3，高 7～11，耐火砖（≥1850 K）砂浆砌筑；最下一层的炉壁里砌风口、出铁口、出渣口，炉口正中盖料钟。
 *
 * 炉料从料钟加入，一层一层码在炉身里，从下往上数第一层在炉缸前被吃掉，上面的依次下降。
 * 每秒按炉底那一层的配比求解一次（规则在 process.BlastFurnaceRules），铁水和渣积在炉缸里，等出铁、出渣。
 * 鼓风来自对着风口的活塞鼓风机；没有风就不出铁。
 */
public class BlastFurnaceBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation {
    public static final double LAYER_MOL = BlastHearth.LAYER_MOL, HEARTH_IRON_MOL = BlastHearth.IRON_MOL, HEARTH_SLAG_MOL = BlastHearth.SLAG_MOL;
    /** 一件炉渣物品的渣量，mol。 */
    public static final double SLAG_ITEM_MOL = 20;
    /** 风断了多少刻算停风。 */
    private static final int BLAST_HOLD_TICKS = 30;
    /** 出铁口敞着时还进得了炉膛的风。 */
    private static final double OPEN_HOLE_BLAST = 0.5;
    private static final int CHANNEL_LIMIT = 64;

    /** 料柱、铁水、渣、炉缸的冷热都在里面，每秒一步。 */
    private final BlastHearth inside = new BlastHearth();
    private double blastRatio;
    private double blastK = Heat.AMBIENT_K;
    private long blastTick = Long.MIN_VALUE / 2; // halved: a difference from it must not run over
    private long tapOpenTick = Long.MIN_VALUE / 2;
    private double stoveGas;
    private double stoveTaken;

    private final Set<BlockPos> tuyeres = new HashSet<>();
    private final Set<BlockPos> tapHoles = new HashSet<>();
    private final Set<BlockPos> notches = new HashSet<>();
    private BlockPos bell;
    private boolean shapeOk;

    public BlastFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.BLAST_FURNACE_ENTITY.get(), pos, state);
    }

    // ---- structure

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.shaft().withMinRating(1850).withMortarRequired(true)
                .withLimits(BlastFurnaceRules.BORE, BlastFurnaceRules.MAX_HEIGHT);
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.build();
    }

    @Override
    protected List<BlockPos> seeds() {
        return List.of(worldPosition.above());
    }

    @Override
    protected void onRescan(MasonryScan scan) {
        tuyeres.clear();
        tapHoles.clear();
        notches.clear();
        bell = null;
        shapeOk = scan.valid() && scan.widthX() == BlastFurnaceRules.BORE && scan.widthZ() == BlastFurnaceRules.BORE
                && scan.height() >= BlastFurnaceRules.MIN_HEIGHT
                && scan.volume() == BlastFurnaceRules.BORE * BlastFurnaceRules.BORE * scan.height();
        if (!scan.valid() || level == null) {
            return;
        }
        int bottom = worldPosition.getY() + 1;
        for (MasonryScan.Pos cell : scan.interior()) {
            if (cell.y() != bottom) continue;
            BlockPos inside = new BlockPos(cell.x(), cell.y(), cell.z());
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos wall = inside.relative(side);
                if (level.getBlockState(wall).getBlock() instanceof FurnacePartBlock part) {
                    switch (part.part()) {
                        case TUYERE -> tuyeres.add(wall);
                        case TAP_HOLE -> tapHoles.add(wall);
                        case SLAG_NOTCH -> notches.add(wall);
                        default -> { }
                    }
                }
            }
        }
        BlockPos mouth = worldPosition.above(scan.height() + 1);
        if (level.getBlockState(mouth).getBlock() instanceof FurnacePartBlock part && part.part() == FurnacePartBlock.Part.BELL) {
            bell = mouth;
        }
    }

    public int height() {
        MasonryScan scan = scan();
        return scan != null && scan.valid() ? scan.height() : 0;
    }

    /** 结构完整，而且是 3×3、够高的竖井。 */
    public boolean ready() {
        return structureValid() && shapeOk;
    }

    @Override
    protected boolean canRun() {
        return ready();
    }

    public boolean owns(BlockPos pos) {
        scan();
        return tuyeres.contains(pos) || tapHoles.contains(pos) || notches.contains(pos) || pos.equals(bell);
    }

    public int tuyereCount() {
        scan();
        return tuyeres.size();
    }

    public boolean hasBell() {
        scan();
        return bell != null;
    }

    /** 这块部件属于哪座炉子；找不到返回 null。 */
    public static BlastFurnaceBlockEntity owning(Level level, BlockPos part) {
        for (BlockPos pos : BlockPos.betweenClosed(part.offset(-2, -BlastFurnaceRules.MAX_HEIGHT - 2, -2), part.offset(2, 0, 2))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof BlastFurnaceBlockEntity furnace && furnace.owns(part)) {
                return furnace;
            }
        }
        return null;
    }

    /**
     * 测点分在炉壁的几处部件上：风口量进炉的风温，出铁口和出渣口量炉缸，料钟量炉顶煤气。不是炉子的部件返回 NaN。
     * 炉身上下差着一千多度，热电偶插在哪里就说哪里的话。
     */
    static double measuredAt(Level level, BlockPos pos, com.trtr.measure.Quantity quantity) {
        if (quantity != com.trtr.measure.Quantity.TEMPERATURE || !(level.getBlockState(pos).getBlock() instanceof FurnacePartBlock part)) return Double.NaN;
        BlastFurnaceBlockEntity furnace = owning(level, pos);
        if (furnace == null) return Double.NaN;
        return switch (part.part()) {
            case TUYERE -> furnace.isLit() ? furnace.blastK : Atmosphere.ambientK(level, pos);
            case TAP_HOLE, SLAG_NOTCH -> furnace.temperature();
            case BELL -> furnace.isLit() ? BlastFurnaceRules.TOP_K : Atmosphere.ambientK(level, pos);
        };
    }

    // ---- charging

    public List<Burden> column() {
        return inside.column();
    }

    public double columnMol() {
        return inside.columnMol();
    }

    public double capacityMol() {
        return height() * LAYER_MOL;
    }

    /** 这件物品算哪一类炉料：0 矿，1 焦，2 熔剂；不能入炉返回 -1。 */
    public static int chargeKind(ItemStack stack) {
        if (IronworksModule.isCoke(stack) || stack.is(net.minecraft.world.item.Items.CHARCOAL) || stack.is(com.trtr.geology.GeologyModule.ANTHRACITE.get())) return 1;
        if (IronworksModule.isPig(stack) || stack.isEmpty()) return -1;
        Mixture mixture = Compositions.of(stack);
        if (BlastFurnaceRules.ironMol(mixture) > 0 || BlastFurnaceRules.manganeseMol(mixture) > 0) return 0;
        if (BlastFurnaceRules.baseMol(mixture) > 0) return 2;
        return -1;
    }

    /** 加一份炉料（成分是一件物品的）；装不下返回 false。 */
    public boolean charge(Mixture mixture, int kind) {
        if (!ready() || !inside.charge(mixture, kind, capacityMol())) return false;
        setChanged();
        return true;
    }

    /** 此刻收不收这一份（漏斗先问再给）；条件与 {@link #charge(Mixture, int)} 相同。 */
    public boolean wouldCharge(Mixture mixture, int kind) {
        double amount = mixture.totalMoles();
        return ready() && kind >= 0 && amount > 0 && columnMol() + amount <= capacityMol() + 1e-6;
    }

    /** 这座炉子现在烧不了这种燃料：返回提示的语言键，烧得了返回 null。 */
    @org.jetbrains.annotations.Nullable
    public String refusedFuel(ItemStack stack) {
        if (stack.is(net.minecraft.world.item.Items.CHARCOAL) && height() > BlastFurnaceRules.CHARCOAL_MAX_HEIGHT) return "charcoal_crushed";
        if (stack.is(com.trtr.geology.GeologyModule.ANTHRACITE.get()) && blastK < BlastFurnaceRules.ANTHRACITE_BLAST_K) return "anthracite_cold";
        return null;
    }

    /** 从料钟加料：手里这一摞能装多少装多少。返回装进去的件数。 */
    public int charge(ItemStack stack, Player player) {
        int kind = chargeKind(stack);
        if (kind < 0) {
            return 0;
        }
        String refused = refusedFuel(stack);
        if (refused != null) {
            if (player != null) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.blast_furnace." + refused), true);
            return 0;
        }
        Mixture each = Compositions.of(stack);
        int moved = 0;
        while (!stack.isEmpty() && charge(each, kind)) {
            stack.consume(1, player);
            moved++;
        }
        return moved;
    }

    // ---- blast and gas

    /** 鼓风机每秒调用一次：ratio 是转速比，blastK 是风温。 */
    public void blast(double ratio, double temperatureK) {
        blastRatio = ratio;
        blastK = temperatureK;
        blastTick = level == null ? 0 : level.getGameTime();
    }

    /** 炉壁上的风门关小了，鼓风机的风就只进来一部分：慢风，炉料下得慢，铁也出得慢。开到全开不会多出风来。 */
    private double currentBlast() {
        return level != null && level.getGameTime() - blastTick <= BLAST_HOLD_TICKS
                ? blastRatio * Math.min(1, air()) * (level.getGameTime() - tapOpenTick <= BLAST_HOLD_TICKS ? OPEN_HOLE_BLAST : 1) : 0;
    }

    /** 热风炉来取炉顶煤气：要 wanted mol CO，返回给到的比例。只有盖了料钟才收得到煤气。 */
    public double takeStoveGas(double wanted) {
        if (wanted <= 0 || bell == null) return 0;
        double given = Math.min(wanted, stoveGas);
        stoveGas -= given;
        stoveTaken += given;
        return given / wanted;
    }

    private boolean gasCollected() {
        if (bell == null) return false;
        for (Direction side : Direction.values()) {
            BlockState state = level.getBlockState(bell.relative(side));
            if (state.is(FluidModule.GAS_PIPE.get()) || state.is(FluidModule.FLUE.get()) || state.is(FluidModule.GAS_HOLDER.get())) {
                return true;
            }
        }
        return false;
    }

    // ---- running

    @Override
    public boolean addFuel(FurnaceFuel fuel) {
        return false; // coke is burden here: it goes in at the bell
    }

    @Override
    public boolean ignite() {
        if (!ready() || !inside.ignite()) {
            return false;
        }
        syncLit();
        setChanged();
        return true;
    }

    @Override
    public boolean isLit() {
        return inside.lit();
    }

    public boolean frozen() {
        return inside.frozen();
    }

    public boolean blownIn() {
        return inside.lit() && inside.blown();
    }

    @Override
    public double temperature() {
        return inside.hearthK();
    }

    public Result lastResult() {
        return inside.last();
    }

    /** 炉膛里的一切，抄出来的一份。 */
    public BlastHearth hearth() {
        return inside.copy();
    }

    /** 此刻进炉的风，1 是鼓风机满转；风门、敞着的出铁口都算在内。 */
    public double blastNow() {
        return currentBlast();
    }

    public double blastK() {
        return blastK;
    }

    /** 这一种部件砌在哪里；没砌是 null。 */
    public BlockPos part(FurnacePartBlock.Part part) {
        scan();
        return switch (part) {
            case BELL -> bell;
            case TUYERE -> tuyeres.isEmpty() ? null : tuyeres.iterator().next();
            case TAP_HOLE -> tapHoles.isEmpty() ? null : tapHoles.iterator().next();
            case SLAG_NOTCH -> notches.isEmpty() ? null : notches.iterator().next();
        };
    }

    /** 砌好的炉子，空手点炉缸打开界面；冻住的炉子点炉缸还是掏。 */
    @Override
    public boolean open(Player player) {
        return !(inside.frozen() && !inside.lit()) && com.trtr.scene.BlastMenu.open(player, this, worldPosition);
    }

    public Mixture hearthIron() {
        return inside.iron();
    }

    public Mixture hearthSlag() {
        return inside.slag();
    }

    public double hearthIronMol() {
        return inside.ironMol();
    }

    @Override
    protected void syncLit() {
        if (level != null && getBlockState().getValue(BlockStateProperties.LIT) != inside.lit()) {
            level.setBlock(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, inside.lit()), 3);
        }
        showParts();
    }

    /** 风口、出铁口、出渣口跟着炉缸亮灭；只在变化时写，只通知客户端。料钟的火另由煤气去向决定。 */
    private void showParts() {
        if (level == null || level.isClientSide()) {
            return;
        }
        for (Set<BlockPos> parts : List.of(tuyeres, tapHoles, notches)) {
            for (BlockPos part : parts) {
                BlockState state = level.getBlockState(part);
                if (state.getBlock() instanceof FurnacePartBlock && state.getValue(FurnacePartBlock.LIT) != inside.lit()) {
                    level.setBlock(part, state.setValue(FurnacePartBlock.LIT, inside.lit()), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** 炉缸封在炉壳里，架不了锅。 */
    @Override
    public com.trtr.process.Flame flame() {
        return null;
    }

    @Override
    protected void process() {
        if (level == null) return;
        if (inside.lit() && !ready()) {
            blowOut();
            return;
        }
        BlastHearth.Second now = inside.second(inside.lit() ? currentBlast() : 0, blastK, height(), params().bodyJoulesPerK(), ambientK());
        if (now.froze()) {
            blowOut();
            return;
        }
        if (now.topGas() != null) topGas(now.topGas()); else stoveGas = 0;
        if (now.made() == null) return;
        // 高炉的求解绕过 Reaction.solve：出铁水的那一步把炉里真的进行的几条自报（docs/035 笔记本记录）。
        Result result = now.made();
        com.trtr.chem.ReactionLog.record(com.trtr.chem.IronworksChemistry.DIRECT_REDUCTION);
        com.trtr.chem.ReactionLog.record(com.trtr.chem.TRTRReactions.SLAG_FORMATION);
        if (result.hotMetal().amountOf(com.trtr.chem.IronworksChemistry.SILICON) > 1e-9) {
            com.trtr.chem.ReactionLog.record(com.trtr.chem.IronworksChemistry.SILICA_REDUCTION);
        }
        if (result.hotMetal().amountOf(com.trtr.chem.IronworksChemistry.MANGANESE) > 1e-9) {
            com.trtr.chem.ReactionLog.record(com.trtr.chem.IronworksChemistry.MANGANOUS_REDUCTION);
        }
        if (result.hotMetal().amountOf(com.trtr.chem.IronworksChemistry.VANADIUM) > 1e-9) {
            com.trtr.chem.ReactionLog.record(com.trtr.chem.IronworksChemistry.VANADIUM_REDUCTION);
        }
        if (result.slag().amountOf(com.trtr.chem.TRTRSubstances.byId("calcium_sulfide")) > 1e-9) {
            com.trtr.chem.ReactionLog.record(com.trtr.chem.IronworksChemistry.SLAG_DESULFURIZATION);
        }
        if (hearthIronMol() > HEARTH_IRON_MOL) {
            burnTuyere();
        }
    }

    private void topGas(Mixture gas) {
        stoveGas = gas.amountOf(TRTRSubstances.CARBON_MONOXIDE);
        boolean collected = gasCollected();
        double taken = stoveTaken;
        stoveTaken = 0;
        if (bell != null) {
            BlockState state = level.getBlockState(bell);
            if (state.getBlock() instanceof FurnacePartBlock && state.getValue(FurnacePartBlock.LIT) == collected) {
                level.setBlock(bell, state.setValue(FurnacePartBlock.LIT, !collected), 3); // the flare burns when not collected
            }
        }
        if (collected && level instanceof ServerLevel server) {
            // what the stoves burnt since the last step is gone; the rest goes down the gas main
            double burnt = Math.min(taken, gas.amountOf(TRTRSubstances.CARBON_MONOXIDE));
            Atmosphere.release(server, IronworksModule.gasOutlet(server, bell), gas.plus(TRTRSubstances.CARBON_MONOXIDE, -burnt).atTemperature(Heat.AMBIENT_K));
        }
    }

    private void burnTuyere() {
        scan();
        if (tuyeres.isEmpty()) return;
        BlockPos burnt = tuyeres.iterator().next();
        level.destroyBlock(burnt, false);
        markStructureDirty();
    }

    /** 停炉：火灭了，要重新烘炉。 */
    public void blowOut() {
        inside.blowOut();
        if (level != null && bell != null && level.getBlockState(bell).getBlock() instanceof FurnacePartBlock) {
            level.setBlock(bell, level.getBlockState(bell).setValue(FurnacePartBlock.LIT, false), 3);
        }
        syncLit();
        setChanged();
    }

    // ---- tapping

    /** 砂沟：从出铁口外面那一格起，沿相连的铸床（平铺或逐级向下）依次流过去。 */
    private List<BlockEntity> channel(BlockPos tapHole) {
        List<BlockEntity> receivers = new ArrayList<>();
        BlockState hole = level.getBlockState(tapHole);
        if (!(hole.getBlock() instanceof FurnacePartBlock)) return receivers;
        BlockPos start = tapHole.relative(hole.getValue(FurnacePartBlock.FACING));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> seen = new HashSet<>();
        for (BlockPos first : new BlockPos[] {start, start.below()}) {
            if (seen.add(first)) queue.add(first);
        }
        while (!queue.isEmpty() && receivers.size() < CHANNEL_LIMIT) {
            BlockPos pos = queue.poll();
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity instanceof HotMetalReceiver) {
                receivers.add(entity);
                continue;
            }
            if (!(entity instanceof SandBedBlockEntity)) continue;
            receivers.add(entity);
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (BlockPos next : new BlockPos[] {pos.relative(side), pos.relative(side).below()}) {
                    if (seen.add(next)) queue.add(next);
                }
            }
        }
        return receivers;
    }

    /** 出铁：捅开出铁口，铁水沿砂沟流进锭模、砂型和转炉。返回给玩家看的话。 */
    public Component tap(BlockPos tapHole) {
        Component refusal = refusesTap(tapHole);
        if (refusal != null) {
            return refusal;
        }
        double poured = run(tapHole);
        return Component.translatable("message.trtr.blast_furnace.tapped",
                String.format(Locale.ROOT, "%.1f", poured / BlastFurnaceRules.INGOT_FE_MOL),
                String.format(Locale.ROOT, "%.1f", hearthIronMol() / BlastFurnaceRules.INGOT_FE_MOL));
    }

    /** 此刻捅开出铁口流不流得出铁：流不出就说为什么，流得出返回 null。 */
    public Component refusesTap(BlockPos tapHole) {
        if (inside.frozen()) {
            return Component.translatable("message.trtr.blast_furnace.frozen");
        }
        if (hearthIronMol() < BlastFurnaceRules.INGOT_FE_MOL) {
            return Component.translatable("message.trtr.blast_furnace.nothing_to_tap");
        }
        return channel(tapHole).isEmpty() ? Component.translatable("message.trtr.blast_furnace.no_channel") : null;
    }

    /** 出铁口敞着（泥炮捅开、还没堵上）：风从那里漏掉一半。泥炮每秒报一次。 */
    public void tapHoleOpen() {
        tapOpenTick = level == null ? tapOpenTick : level.getGameTime();
    }

    /** 炉缸里的铁沿砂沟流下去，接得住多少流多少。返回流走的铁，mol。 */
    public double run(BlockPos tapHole) {
        if (refusesTap(tapHole) != null) return 0;
        List<BlockEntity> receivers = channel(tapHole);
        long now = level.getGameTime();
        double poured = 0;
        // 一次出的铁是一个成分，取到档上；零头留在炉缸里跟下一次走。
        Mixture tapped = com.trtr.chem.Portions.graded(inside.iron(), com.trtr.chem.TRTRSubstances.IRON);
        for (BlockEntity receiver : receivers) {
            if (IronProperties.ironMol(tapped) < 1e-6) break;
            double taken = receiver instanceof SandBedBlockEntity bed ? bed.accept(tapped, inside.hearthK(), now)
                    : ((HotMetalReceiver) receiver).accept(tapped.atTemperature(inside.hearthK()));
            if (taken > 0) {
                Mixture gone = CastIron.portion(tapped, taken);
                tapped = tapped.minus(gone);
                inside.setIron(inside.iron().minus(gone));
                poured += taken;
            }
        }
        setChanged();
        if (poured > 0 && level instanceof ServerLevel server) {
            Milestones.awardNear(server, worldPosition, 16, "steam/continuous_iron");
        }
        return poured;
    }

    /** 出渣：渣从出渣口流出来，凝成渣块掉在口外。 */
    public Component tapSlag(BlockPos notch) {
        int pieces = slagPieces();
        if (pieces <= 0) {
            return Component.translatable("message.trtr.blast_furnace.no_slag");
        }
        BlockState state = level.getBlockState(notch);
        BlockPos out = state.getBlock() instanceof FurnacePartBlock ? notch.relative(state.getValue(FurnacePartBlock.FACING)) : notch;
        for (ItemStack stack = drawSlag(64); !stack.isEmpty(); stack = drawSlag(64)) {
            net.minecraft.world.Containers.dropItemStack(level, out.getX() + 0.5, out.getY() + 0.2, out.getZ() + 0.5, stack);
        }
        return Component.translatable("message.trtr.blast_furnace.slag_tapped", pieces);
    }

    /** 炉缸里的渣够凝成几块；冻住了一块也放不出来。 */
    public int slagPieces() {
        return inside.frozen() ? 0 : (int) Math.floor(inside.slag().totalMoles() / SLAG_ITEM_MOL + 1e-9);
    }

    /** 从出渣口放走至多 max 块渣，凝成的渣块作为返回值；没有渣返回空。 */
    public ItemStack drawSlag(int max) {
        int pieces = Math.min(max, slagPieces());
        if (pieces <= 0) return ItemStack.EMPTY;
        ItemStack stack = Compositions.with(IronworksModule.BLAST_FURNACE_SLAG.get(),
                inside.slag().scaled(SLAG_ITEM_MOL / inside.slag().totalMoles()).atTemperature(Heat.AMBIENT_K));
        stack.setCount(pieces);
        inside.setSlag(inside.slag().scaled(Math.max(0, 1 - pieces * SLAG_ITEM_MOL / inside.slag().totalMoles())));
        setChanged();
        return com.trtr.forge.Workpieces.hot(stack, inside.hearthK(), level, worldPosition);
    }

    // ---- station

    @Override
    public boolean accepts(ItemStack stack) {
        return false;
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        return false;
    }

    /** 空手：冻结的炉子凉透后把凝在炉缸里的铁和渣掏出来；其余只看状态。 */
    @Override
    public void useEmpty(Player player) {
        if (inside.frozen() && !inside.lit()) {
            spillHearth();
            setChanged();
        }
    }

    private void spillHearth() {
        IronworksModule.pigs(inside.iron()).forEach(this::drop);
        IronworksModule.slagPieces(inside.slag(), Heat.AMBIENT_K, level, worldPosition).forEach(this::drop);
        inside.dugOut();
    }

    public String stateKey() {
        if (!ready()) return "unbuilt";
        if (inside.frozen()) return "frozen";
        if (!inside.lit()) return "out";
        if (!inside.blown()) return "blowing_in";
        if (currentBlast() <= 0) return "no_blast";
        if (inside.slag().totalMoles() >= HEARTH_SLAG_MOL) return "slag_bound";
        return inside.last().state() == State.COLD ? "cold" : inside.last().state() == State.RUNNING ? "running" : "no_burden";
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        if (!shapeOk) {
            return Component.translatable("message.trtr.blast_furnace.bad_shape");
        }
        return Component.translatable("message.trtr.blast_furnace.status",
                Component.translatable("message.trtr.blast_furnace.state." + stateKey()), com.trtr.knowledge.Senses.heat(this, inside.hearthK()),
                String.format(Locale.ROOT, "%.1f", hearthIronMol() / BlastFurnaceRules.INGOT_FE_MOL),
                (int) inside.slag().totalMoles(), (int) Math.round(100 * columnMol() / Math.max(1, capacityMol())),
                Component.translatable("sense.trtr.slag." + slagLook()));
    }

    /**
     * 渣的样子。酸渣（碱度约 0.8 以下）粘，拉得出长丝，冷了像玻璃；碱渣（约 1.3 以上）丝短，冷了像石头，放几天自己散成粉
     * （硅酸二钙转变）；居中的流得顺。炉前工就是用铁钎挑渣丝调石灰的。要准数，扒一块渣去化验。
     */
    private String slagLook() {
        double basicity = inside.last().basicity();
        if (inside.slag().isEmpty() || Double.isNaN(basicity)) return "none";
        return basicity < 0.8 ? "glassy" : basicity <= 1.3 ? "runny" : "stony";
    }

    @Override
    protected void spill() {
        spillHearth();
    }

    @Override
    public void dropContents() {
        spillHearth();
        for (Burden layer : inside.column()) IronworksModule.burden(layer).forEach(this::drop);
        inside.clearColumn();
    }

    // ---- persistence

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        com.trtr.component.BlastNbt.write(inside, tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        com.trtr.component.BlastNbt.read(tag, inside);
    }
}
