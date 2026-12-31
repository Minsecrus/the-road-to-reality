package com.trtr.petroleum;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.LiquidPort;
import com.trtr.fluid.WaterPails;
import com.trtr.petroleum.PetroleumBlocks.DerrickBlock;
import com.trtr.petroleum.PetroleumBlocks.WellPhase;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MechanicalPower;
import com.trtr.process.PetroleumRules;
import com.trtr.process.geo.GeoSubstances;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 旋转钻机与井口（docs/039）。一台机器走完一口井的一生：
 * 接钻杆装钻头、灌泥浆、钻进 → 钻开储层（泥浆压得住就成井，压不住就井喷，见火就烧）→
 * 自喷采油 → 压力衰竭 → 装磕头机抽 → 采空。数值在 {@link PetroleumRules}。
 */
public final class OilWellBlockEntity extends MechanicalBlockEntity implements LiquidPort {
    private static final int CAVERN_RADIUS = 6;

    private int depth;
    private double progress;
    private int pipes;
    private double bitBlocks;
    private double mudMb;
    private Mixture mudSolids = Mixture.empty(Heat.AMBIENT_K);
    private boolean struck;
    private boolean exhausted;
    private double reserveMol;
    private double extractedMol;
    private double producedBacklog;
    private double crudeMb;
    private double killMb;
    private final List<String> core = new ArrayList<>();

    public OilWellBlockEntity(BlockPos pos, BlockState state) {
        super(PetroleumModule.OIL_WELL_ENTITY.get(), pos, state);
    }

    public int depth() { return depth; }
    public boolean struck() { return struck; }
    public double crudeMb() { return crudeMb; }
    public double mudMb() { return mudMb; }
    public double extractedMol() { return extractedMol; }

    public WellPhase phase() {
        return getBlockState().getValue(DerrickBlock.WELL);
    }

    private void setPhase(WellPhase phase) {
        if (level != null && phase() != phase) {
            level.setBlock(worldPosition, getBlockState().setValue(DerrickBlock.WELL, phase), 3);
        }
    }

    /** 展览和测试用：一次装好钻杆、钻头和泥浆（玩家是逐件右键装的）。 */
    public void charge(int pipeJoints, double bitBlocksLeft, double mudMilliBuckets, Mixture solids) {
        pipes = pipeJoints;
        bitBlocks = bitBlocksLeft;
        mudMb = mudMilliBuckets;
        mudSolids = solids;
        setChanged();
    }

    /** 展览和测试用：立刻钻进 blocks 格（动力钻进走 work）。 */
    public void boreBlocks(int blocks) {
        for (int i = 0; i < blocks; i++) bore(1);
    }

    public PetroleumRules.Field field() {
        return PetroleumRules.field(level instanceof ServerLevel server ? server.getSeed() : 0,
                worldPosition.getX(), worldPosition.getZ());
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    // ---- 钻进

    private boolean isReservoir(BlockState state) {
        return state.is(PetroleumModule.OIL_SANDSTONE.get()) || state.is(PetroleumModule.GAS_SANDSTONE.get());
    }

    private boolean canSink() {
        if (struck || depth >= PetroleumRules.MAX_DEPTH || level == null || phase() != WellPhase.DRILLING) return false;
        if (bitBlocks <= 0 || pipes * PetroleumRules.BLOCKS_PER_PIPE < depth + 1) return false;
        if (depth >= PetroleumRules.DRY_HOLE_LIMIT && mudMb < PetroleumRules.MUD_MB_PER_BLOCK) return false;
        BlockPos next = worldPosition.below(depth + 1);
        return next.getY() > level.getMinBuildHeight() && level.isLoaded(next) && !level.getBlockState(next).is(Blocks.BEDROCK);
    }

    public double mudDensity() {
        return PetroleumRules.mudDensity(mudMb, mudSolids);
    }

    /** 钻进 amount 格（小数）。打穿一格记一格岩芯；钻进储层时和泥浆算账。 */
    private void bore(double amount) {
        if (!canSink()) return;
        progress += amount;
        if (progress < 1 - 1e-9) {
            setChanged();
            return;
        }
        progress -= 1;
        depth++;
        bitBlocks = Math.max(0, bitBlocks - 1);
        mudMb = Math.max(0, mudMb - PetroleumRules.MUD_MB_PER_BLOCK);
        BlockState passed = level.getBlockState(worldPosition.below(depth));
        core.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(passed.getBlock()).toString());
        level.playSound(null, worldPosition, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.6F, 0.8F);
        if (isReservoir(passed)) {
            strike();
        }
        setChanged();
    }

    /** 钻开储层：数一数够得着的油砂当储量；泥浆压不住地层压力就是井喷。 */
    private void strike() {
        struck = true;
        reserveMol = countReservoir() * PetroleumRules.OIL_MOL_PER_BLOCK;
        if (PetroleumRules.holdsBack(mudDensity(), depth, field())) {
            setPhase(WellPhase.FLOWING);
        } else {
            setPhase(WellPhase.BLOWING);
        }
        if (level instanceof ServerLevel server) {
            com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/oil_strike");
        }
    }

    private int countReservoir() {
        BlockPos bottom = worldPosition.below(depth);
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(bottom.offset(-CAVERN_RADIUS, -CAVERN_RADIUS, -CAVERN_RADIUS),
                bottom.offset(CAVERN_RADIUS, CAVERN_RADIUS, CAVERN_RADIUS))) {
            if (level.isLoaded(pos) && isReservoir(level.getBlockState(pos))) count++;
        }
        return count;
    }

    /** 井底附近最近的一块储层岩；采空了返回 null。 */
    private BlockPos nextBlock() {
        BlockPos bottom = worldPosition.below(depth);
        BlockPos best = null;
        for (BlockPos pos : BlockPos.betweenClosed(bottom.offset(-CAVERN_RADIUS, -CAVERN_RADIUS, -CAVERN_RADIUS),
                bottom.offset(CAVERN_RADIUS, CAVERN_RADIUS, CAVERN_RADIUS))) {
            if (level.isLoaded(pos) && isReservoir(level.getBlockState(pos))
                    && (best == null || pos.distSqr(bottom) < best.distSqr(bottom))) {
                best = pos.immutable();
            }
        }
        return best;
    }

    /** 每采走一块的量，把最近的储层岩换成普通砂岩（采空的岩石还在，油没了）。 */
    private void deplete() {
        while (extractedMol - depletedMol >= PetroleumRules.OIL_MOL_PER_BLOCK) {
            BlockPos block = nextBlock();
            if (block == null) {
                exhausted = true;
                break;
            }
            level.setBlock(block, Blocks.SANDSTONE.defaultBlockState(), 3);
            depletedMol += PetroleumRules.OIL_MOL_PER_BLOCK;
        }
    }

    private double depletedMol;

    // ---- 每秒

    @Override
    public double demandWatts() {
        if (level == null) return 0;
        if (canSink()) return PetroleumRules.DERRICK_WATTS;
        if (phase() == WellPhase.JACKED && !exhausted && crudeMb < PetroleumRules.CRUDE_TANK_MB - 1e-6) {
            return MechanicalPower.pump(depth);
        }
        return 0;
    }

    @Override
    protected void work(double ratio) {
        if (!(level instanceof ServerLevel server)) return;
        switch (phase()) {
            case DRILLING -> {
                if (ratio > 0 && canSink()) {
                    double speed = depth < PetroleumRules.DRY_HOLE_LIMIT && mudMb < PetroleumRules.MUD_MB_PER_BLOCK
                            ? PetroleumRules.DRY_FACTOR : 1;
                    bore(ratio * speed / PetroleumRules.SINK_SECONDS_PER_BLOCK);
                }
            }
            case FLOWING -> produce(server, PetroleumRules.flowMbPerSecond(extractedFraction()));
            case JACKED -> produce(server, ratio * PetroleumRules.PUMP_MB_PER_SECOND);
            case BLOWING -> blowout(server, false);
            case BURNING -> blowout(server, true);
            case DEAD -> {}
        }
        if (phase() == WellPhase.FLOWING && PetroleumRules.flowMbPerSecond(extractedFraction()) <= 0) {
            setPhase(WellPhase.DEAD); // 自喷到头：装磕头机接着抽
        }
        if (crudeMb > 1e-6) FluidTransport.push(this);
    }

    private double extractedFraction() {
        return reserveMol <= 0 ? 1 : Math.min(1, extractedMol / reserveMol);
    }

    /** 采出 mB 的液相：油进罐，伴生气当场从井口放出（接上气管就收得住，不接就飘走）。 */
    private void produce(ServerLevel server, double milliBuckets) {
        if (exhausted || milliBuckets <= 0) return;
        double taken = Math.min(milliBuckets, PetroleumRules.CRUDE_TANK_MB - crudeMb);
        if (taken <= 1e-6) return;
        PetroleumRules.Field field = field();
        crudeMb += taken;
        double oilMol = taken * (1 - field.brineFraction()) / PetroleumRules.crudeMbPerMol(field);
        extractedMol += oilMol;
        producedBacklog += oilMol;
        if (producedBacklog >= 1) {
            Atmosphere.release(server, worldPosition.above(), field.gas(producedBacklog, Heat.AMBIENT_K));
            producedBacklog = 0;
        }
        deplete();
        setChanged();
    }

    /** 井喷的一秒：喷掉四倍自喷量，油成了地上的污染，气散进空气；见明火就烧起来。 */
    private void blowout(ServerLevel server, boolean burning) {
        PetroleumRules.Field field = field();
        double spewed = Math.min(PetroleumRules.BLOWOUT_MB_PER_SECOND,
                Math.max(0, (1 - extractedFraction())) * PetroleumRules.BLOWOUT_MB_PER_SECOND * 2);
        double oilMol = spewed * (1 - field.brineFraction()) / PetroleumRules.crudeMbPerMol(field);
        extractedMol += oilMol;
        deplete();
        if (burning) {
            // 烧掉的油成烟灰和二氧化碳；热浪伤人由方块的 entityInside 管
            com.trtr.environment.Pollution.addAirborne(server, worldPosition, 0, oilMol * 0.5, 0, 0);
            com.trtr.environment.Pollution.emit(server, worldPosition.above(2),
                    Mixture.of(1200, com.trtr.chem.TRTRSubstances.CARBON_DIOXIDE, oilMol * 8));
        } else {
            com.trtr.environment.Pollution.spill(server, worldPosition,
                    com.trtr.chem.Oils.of(field.crude(oilMol, Heat.AMBIENT_K)));
            Atmosphere.release(server, worldPosition.above(), field.gas(oilMol, Heat.AMBIENT_K));
            if (nearOpenFlame(server)) {
                setPhase(WellPhase.BURNING);
            }
        }
        if (extractedFraction() >= 1 || exhausted) {
            setPhase(WellPhase.DEAD); // 喷完了自己停
        }
        setChanged();
    }

    private boolean nearOpenFlame(ServerLevel server) {
        int r = PetroleumRules.IGNITION_RADIUS;
        for (BlockPos pos : BlockPos.betweenClosed(worldPosition.offset(-r, -1, -r), worldPosition.offset(r, r, r))) {
            BlockState state = server.getBlockState(pos);
            if (state.is(com.trtr.mineworks.MineWorksModule.OPEN_FLAMES) || state.is(BlockTags.FIRE)
                    || state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)) {
                return true;
            }
        }
        return false;
    }

    /** 井喷压死了：泥浆重过地层压力、灌够井筒两倍的量。 */
    private void tryKill() {
        if (phase() != WellPhase.BLOWING) return;
        if (mudDensity() >= PetroleumRules.killDensity(field()) - 1e-9
                && killMb >= depth * PetroleumRules.KILL_MB_PER_BLOCK - 1e-9) {
            killMb = 0;
            mudMb = 0; // 压井的泥浆留在井筒里
            mudSolids = Mixture.empty(Heat.AMBIENT_K);
            setPhase(PetroleumRules.flowMbPerSecond(extractedFraction()) > 0 ? WellPhase.FLOWING : WellPhase.DEAD);
            if (level instanceof ServerLevel server) {
                com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/well_killed");
            }
        }
    }

    /** 着火的井：旁边放一炮，火焰缺了氧就灭（诺贝尔奖之外的灭火法，1913 年就在用）。 */
    public void snuff() {
        if (phase() == WellPhase.BURNING) {
            setPhase(WellPhase.BLOWING);
            setChanged();
        }
    }

    // ---- LiquidPort：泥浆进，原油出

    @Override
    public double freeMb() {
        return Math.max(0, PetroleumRules.MUD_TANK_MB - mudMb);
    }

    @Override
    public double fill(Solution incoming) {
        if (incoming.isEmpty() || !com.trtr.chem.Oils.layer(incoming).isEmpty()) return 0; // 泥浆池不收油
        double volume = incoming.volumeMb();
        double taken = Math.min(volume, freeMb());
        if (taken <= 0) return 0;
        double share = taken / volume;
        mudMb += incoming.waterMb() * share;
        mudSolids = mudSolids.plusAll(incoming.suspended().scaled(share));
        if (phase() == WellPhase.BLOWING) {
            killMb += taken;
            tryKill();
        }
        setChanged();
        return taken;
    }

    @Override
    public double outflowMb() {
        return crudeMb;
    }

    @Override
    public boolean feedsLevel() {
        return true; // 井口有压力（或泵）：同高的分离器接得到
    }

    @Override
    public Solution peek(double milliBuckets) {
        double amount = Math.min(milliBuckets, crudeMb);
        if (amount <= 0) return Solution.EMPTY;
        PetroleumRules.Field field = field();
        double brineMb = amount * field.brineFraction();
        double oilMol = (amount - brineMb) / PetroleumRules.crudeMbPerMol(field);
        Mixture solutes = field.crude(oilMol, Heat.AMBIENT_K)
                // 油田卤水比海水咸：约 2 mol/L
                .plus(GeoSubstances.get("sodium_chloride"), brineMb / 1000 * 2);
        return Solution.of(brineMb, solutes, Heat.AMBIENT_K);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution out = peek(milliBuckets);
        crudeMb = Math.max(0, crudeMb - Math.min(milliBuckets, crudeMb));
        setChanged();
        return out;
    }

    // ---- 交互

    @Override
    public boolean wants(ItemStack held) {
        return held.is(PetroleumModule.DRILL_PIPE.get()) || held.is(PetroleumModule.DRILL_BIT.get())
                || held.is(PetroleumModule.PUMP_JACK.get()) || held.is(Items.CLAY_BALL)
                || WaterPails.full(held) || weighting(held) > 0;
    }

    /** 这件东西能当加重剂的量：重晶石粉按成分认。 */
    private static double weighting(ItemStack held) {
        return Compositions.of(held).amountOf(com.trtr.chem.LateChemSubstances.BARITE);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        boolean took = false;
        if (held.is(PetroleumModule.DRILL_PIPE.get())) {
            pipes++;
            took = true;
        } else if (held.is(PetroleumModule.DRILL_BIT.get()) && bitBlocks < 1) {
            bitBlocks = PetroleumRules.BLOCKS_PER_BIT;
            took = true;
        } else if (held.is(PetroleumModule.PUMP_JACK.get()) && phase() == WellPhase.DEAD && struck && !exhausted) {
            setPhase(WellPhase.JACKED);
            took = true;
        } else if (held.is(Items.CLAY_BALL)) {
            // 一团黏土按 1/4 块计：约 108 g 高岭石
            mudSolids = mudSolids.plus(com.trtr.chem.TRTRSubstances.KAOLINITE, 0.42);
            took = true;
        } else if (weighting(held) > 0) {
            mudSolids = mudSolids.plusAll(Compositions.of(held));
            took = true;
        } else if (WaterPails.full(held) && freeMb() >= 1000) {
            mudMb += 1000;
            if (phase() == WellPhase.BLOWING) killMb += 1000;
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, WaterPails.emptied(held));
            level.playSound(null, worldPosition, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
            tryKill();
            setChanged();
            player.displayClientMessage(describe(), true);
            return;
        }
        if (took) {
            if (!player.hasInfiniteMaterials()) held.shrink(1);
            tryKill();
            setChanged();
        }
        player.displayClientMessage(describe(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown()) {
            player.displayClientMessage(coreLog(), false);
            return;
        }
        player.displayClientMessage(describe(), true);
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static Component blockName(String id) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.parse(id)).getName();
    }

    /** 整列岩芯：自上而下，相同的并成一段。 */
    public Component coreLog() {
        if (core.isEmpty()) return Component.translatable("message.trtr.well_core_empty");
        MutableComponent text = Component.empty();
        int from = 0;
        for (int index = 1; index <= core.size(); index++) {
            if (index < core.size() && core.get(index).equals(core.get(from))) continue;
            if (from > 0) text.append(Component.translatable("describe.trtr.separator"));
            text.append(Component.translatable("message.trtr.well_core_run", from + 1, index, blockName(core.get(from))));
            from = index;
        }
        return Component.translatable("message.trtr.well_core", text);
    }

    private Component describe() {
        return switch (phase()) {
            case DRILLING -> {
                if (bitBlocks <= 0) yield Component.translatable("message.trtr.derrick_no_bit", depth);
                if (pipes * PetroleumRules.BLOCKS_PER_PIPE < depth + 1) yield Component.translatable("message.trtr.derrick_no_pipe", depth, pipes);
                if (depth >= PetroleumRules.DRY_HOLE_LIMIT && mudMb < PetroleumRules.MUD_MB_PER_BLOCK) {
                    yield Component.translatable("message.trtr.derrick_no_mud", depth);
                }
                yield Component.translatable("message.trtr.derrick_drilling", depth, number(mudMb),
                        String.format(Locale.ROOT, "%.2f", mudDensity()));
            }
            case FLOWING -> Component.translatable("message.trtr.derrick_flowing", depth,
                    number(PetroleumRules.flowMbPerSecond(extractedFraction())), number(crudeMb));
            case DEAD -> Component.translatable(exhausted || extractedFraction() >= 1
                    ? "message.trtr.derrick_exhausted" : "message.trtr.derrick_dead", depth, number(crudeMb));
            case JACKED -> Component.translatable(exhausted ? "message.trtr.derrick_exhausted" : "message.trtr.derrick_jacked",
                    depth, number(crudeMb));
            case BLOWING -> Component.translatable("message.trtr.derrick_blowing",
                    String.format(Locale.ROOT, "%.2f", PetroleumRules.killDensity(field())),
                    number(depth * PetroleumRules.KILL_MB_PER_BLOCK), number(killMb));
            case BURNING -> Component.translatable("message.trtr.derrick_burning");
        };
    }

    @Override
    public void dropContents() {
        if (pipes > 0) drop(new ItemStack(PetroleumModule.DRILL_PIPE.get(), pipes));
        if (phase() == WellPhase.JACKED) drop(new ItemStack(PetroleumModule.PUMP_JACK.get()));
    }

    // ---- 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("depth", depth);
        tag.putDouble("progress", progress);
        tag.putInt("pipes", pipes);
        tag.putDouble("bit", bitBlocks);
        tag.putDouble("mud", mudMb);
        tag.put("mud_solids", com.trtr.component.MixtureNbt.write(mudSolids));
        tag.putBoolean("struck", struck);
        tag.putBoolean("exhausted", exhausted);
        tag.putDouble("reserve", reserveMol);
        tag.putDouble("extracted", extractedMol);
        tag.putDouble("depleted", depletedMol);
        tag.putDouble("backlog", producedBacklog);
        tag.putDouble("crude", crudeMb);
        tag.putDouble("kill", killMb);
        ListTag list = new ListTag();
        core.forEach(id -> list.add(StringTag.valueOf(id)));
        tag.put("core", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        depth = tag.getInt("depth");
        progress = tag.getDouble("progress");
        pipes = tag.getInt("pipes");
        bitBlocks = tag.getDouble("bit");
        mudMb = tag.getDouble("mud");
        mudSolids = com.trtr.component.MixtureNbt.read(tag.getCompound("mud_solids"));
        struck = tag.getBoolean("struck");
        exhausted = tag.getBoolean("exhausted");
        reserveMol = tag.getDouble("reserve");
        extractedMol = tag.getDouble("extracted");
        depletedMol = tag.getDouble("depleted");
        producedBacklog = tag.getDouble("backlog");
        crudeMb = tag.getDouble("crude");
        killMb = tag.getDouble("kill");
        core.clear();
        ListTag list = tag.getList("core", 8);
        for (int index = 0; index < list.size(); index++) core.add(list.getString(index));
    }
}
