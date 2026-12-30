package com.trtr.mineworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.LiquidPort;
import com.trtr.geology.GeologyModule;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MechanicalPower;
import com.trtr.process.MineWater;
import com.trtr.process.geo.GeoSubstances;
import com.trtr.process.geo.OreType;
import com.trtr.process.geo.RockType;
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
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** 井巷后期装备的方块实体（docs/034）。数值在 process.MineWater。 */
public final class MineGearEntities {
    private static String number(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    // ---------------------------------------------------------------- 压缩空气

    /** 储气罐：只是一个数。按世界记着已加载的罐子，风钻取气时不用扫方块。 */
    public static final class AirReceiverBlockEntity extends BlockEntity {
        private static final Map<Level, Set<BlockPos>> LOADED = new WeakHashMap<>();
        private double air;

        public AirReceiverBlockEntity(BlockPos pos, BlockState state) {
            super(MineGearModule.AIR_RECEIVER_ENTITY.get(), pos, state);
        }

        public double air() {
            return air;
        }

        /** 打进 mol 的压缩空气，返回收下的量。 */
        public double charge(double mol) {
            double taken = Math.max(0, Math.min(mol, MineWater.AIR_RECEIVER_MOL - air));
            air += taken;
            if (taken > 0) setChanged();
            return taken;
        }

        /** 取 mol 的气；不够就不取。 */
        public boolean draw(double mol) {
            if (air + 1e-9 < mol) return false;
            air = Math.max(0, air - mol);
            setChanged();
            return true;
        }

        @Override
        public void onLoad() {
            super.onLoad();
            if (level != null && !level.isClientSide()) {
                LOADED.computeIfAbsent(level, key -> new java.util.HashSet<>()).add(worldPosition.immutable());
            }
        }

        @Override
        public void setRemoved() {
            if (level != null) LOADED.getOrDefault(level, Set.of()).remove(worldPosition);
            super.setRemoved();
        }

        /** 风钻的气源：玩家 16 格内任何一只有气的储气罐（风管够得着）。 */
        public static boolean drawNear(ServerLevel level, Player player, double mol) {
            for (BlockPos pos : LOADED.getOrDefault(level, Set.of())) {
                if (pos.closerToCenterThan(player.position(), MineWater.AIR_HOSE_BLOCKS)
                        && level.getBlockEntity(pos) instanceof AirReceiverBlockEntity receiver && receiver.draw(mol)) {
                    return true;
                }
            }
            return false;
        }

        /** 紧挨着 pos 的储气罐；没有返回 null。 */
        public static AirReceiverBlockEntity beside(Level level, BlockPos pos) {
            for (Direction side : Direction.values()) {
                if (level.getBlockEntity(pos.relative(side)) instanceof AirReceiverBlockEntity receiver) return receiver;
            }
            return null;
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putDouble("air", air);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            air = tag.getDouble("air");
        }
    }

    /** 空压机：4 kW 的机械负载（接蒸汽机或水轮），满速每秒往相邻的储气罐打 0.5 mol；罐满了不吃功率。 */
    public static final class AirCompressorBlockEntity extends MechanicalBlockEntity {
        public AirCompressorBlockEntity(BlockPos pos, BlockState state) {
            super(MineGearModule.AIR_COMPRESSOR_ENTITY.get(), pos, state);
        }

        private AirReceiverBlockEntity target() {
            AirReceiverBlockEntity receiver = level == null ? null : AirReceiverBlockEntity.beside(level, worldPosition);
            return receiver != null && receiver.air() < MineWater.AIR_RECEIVER_MOL - 1e-6 ? receiver : null;
        }

        @Override
        public double demandWatts() {
            return target() == null ? 0 : MineWater.AIR_COMPRESSOR_WATTS;
        }

        @Override
        protected void work(double ratio) {
            AirReceiverBlockEntity receiver = target();
            if (ratio > 0 && receiver != null) receiver.charge(MineWater.AIR_MOL_PER_SECOND * ratio);
        }

        @Override
        public void useEmpty(Player player) {
            AirReceiverBlockEntity receiver = level == null ? null : AirReceiverBlockEntity.beside(level, worldPosition);
            player.displayClientMessage(receiver == null ? Component.translatable("message.trtr.air_compressor_no_receiver")
                    : Component.translatable("message.trtr.air_receiver", number(receiver.air()), number(MineWater.AIR_RECEIVER_MOL))
                            .append(" · ").append(status()), true);
        }
    }

    // ---------------------------------------------------------------- 排水

    /**
     * 螺旋泵与活塞泵组（docs/019 排水）。螺旋泵一台只管一级（8 格），每秒 100 mB、200 W，要往上接力就一台台叠；
     * 活塞泵组的泵杆一路接到 128 格深，每秒 200 mB，每 8 格扬程 400 W——深井只有蒸汽机带得动。
     * 和链泵一样把井下的水源格整格搬到出水口（FACING 一侧）。
     */
    public static final class LiftPumpBlockEntity extends MechanicalBlockEntity {
        private double collected;

        public LiftPumpBlockEntity(BlockPos pos, BlockState state) {
            super(MineGearModule.LIFT_PUMP_ENTITY.get(), pos, state);
        }

        public boolean piston() {
            return getBlockState().is(MineGearModule.PISTON_PUMP.get());
        }

        @Override
        public boolean connects(Direction side, MechanicalBlockEntity other) {
            return super.connects(side, other) && !other.isReciprocating();
        }

        public BlockPos intake() {
            if (level == null) return null;
            int reach = piston() ? MineWater.PISTON_MAX_DEPTH : MineWater.SCREW_STAGE_BLOCKS;
            BlockPos.MutableBlockPos cursor = worldPosition.mutable();
            for (int depth = 1; depth <= reach; depth++) {
                cursor.move(0, -1, 0);
                if (!level.isLoaded(cursor)) return null;
                FluidState fluid = level.getFluidState(cursor);
                if (fluid.is(FluidTags.WATER)) return fluid.isSource() ? cursor.immutable() : null;
                if (!level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty()) return null;
            }
            return null;
        }

        public int head() {
            BlockPos intake = intake();
            return intake == null ? 0 : worldPosition.getY() - intake.getY();
        }

        private BlockPos outlet() {
            return worldPosition.relative(getBlockState().getValue(MachineBlock.FACING));
        }

        private boolean outletFree() {
            BlockPos outlet = outlet();
            if (!level.isLoaded(outlet)) return false;
            BlockState state = level.getBlockState(outlet);
            return !level.getFluidState(outlet).isSource() && (state.isAir() || state.canBeReplaced());
        }

        public double watts() {
            int head = head();
            return piston() ? MineWater.pistonWatts(head) : MechanicalPower.pump(head);
        }

        @Override
        public double demandWatts() {
            return level != null && outletFree() ? watts() : 0;
        }

        @Override
        protected void work(double ratio) {
            if (ratio <= 0) return;
            BlockPos intake = intake();
            if (intake == null || !outletFree()) return;
            collected += (piston() ? MineWater.PISTON_MB_PER_SECOND : MechanicalPower.PUMP_MB_PER_SECOND) * ratio;
            if (collected >= MineWater.BUCKET_MB) {
                collected -= MineWater.BUCKET_MB;
                level.setBlock(intake, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(outlet(), Blocks.WATER.defaultBlockState(), 3);
                level.playSound(null, worldPosition, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
            }
            setChanged();
        }

        @Override
        public void useEmpty(Player player) {
            int head = head();
            player.displayClientMessage(head == 0 ? Component.translatable("message.trtr.pump_no_water")
                    : Component.translatable("message.trtr.pump_status", head, number(watts()), status()), true);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putDouble("collected", collected);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            collected = tag.getDouble("collected");
        }
    }

    // ---------------------------------------------------------------- 斜井绞车、带式输送机

    /** 斜井绞车：把坡下（FACING 一侧，32 格内）最近的一辆矿车拉上来；每 10 格高差 300 W。有红石信号时松闸。 */
    public static final class InclineWinderBlockEntity extends MechanicalBlockEntity {
        public InclineWinderBlockEntity(BlockPos pos, BlockState state) {
            super(MineGearModule.INCLINE_WINDER_ENTITY.get(), pos, state);
        }

        @Override
        public boolean connects(Direction side, MechanicalBlockEntity other) {
            return super.connects(side, other) && !other.isReciprocating();
        }

        /** 要拉的车：坡下方向、离绞车两格以外最近的一辆。 */
        public AbstractMinecart cart() {
            if (level == null || level.hasNeighborSignal(worldPosition)) return null;
            Direction down = getBlockState().getValue(MachineBlock.FACING);
            BlockPos far = worldPosition.relative(down, MineWater.INCLINE_REACH).below(MineWater.INCLINE_REACH);
            AABB slope = AABB.encapsulatingFullBlocks(worldPosition, far).inflate(1.5);
            Vec3 here = Vec3.atCenterOf(worldPosition);
            AbstractMinecart best = null;
            for (AbstractMinecart cart : level.getEntitiesOfClass(AbstractMinecart.class, slope)) {
                double distance = cart.position().distanceTo(here);
                if (distance > 2.0 && (best == null || distance < best.position().distanceTo(here))) best = cart;
            }
            return best;
        }

        public int rise() {
            AbstractMinecart cart = cart();
            return cart == null ? 0 : Math.max(1, worldPosition.getY() - cart.blockPosition().getY());
        }

        @Override
        public double demandWatts() {
            return MechanicalPower.hoist(rise());
        }

        @Override
        protected void work(double ratio) {
            AbstractMinecart cart = ratio <= 0 ? null : cart();
            if (cart == null) return;
            Direction up = getBlockState().getValue(MachineBlock.FACING).getOpposite();
            cart.setDeltaMovement(up.getStepX() * MineWater.INCLINE_SPEED * ratio, cart.getDeltaMovement().y,
                    up.getStepZ() * MineWater.INCLINE_SPEED * ratio);
            cart.hurtMarked = true;
        }

        @Override
        public void useEmpty(Player player) {
            int rise = rise();
            player.displayClientMessage(rise == 0 ? Component.translatable("message.trtr.incline_no_cart")
                    : Component.translatable("message.trtr.incline_status", rise, number(MechanicalPower.hoist(rise)), status()), true);
        }
    }

    /** 带式输送机：每格 100 ÷ 16 W，每秒往 FACING 送一件；捡起落在带上的东西，尽头有容器就卸进去，没有就抛出。 */
    public static final class ConveyorBlockEntity extends MechanicalBlockEntity {
        public static final double WATTS = 100.0 / 16;
        private final ItemStackHandler buffer = new ItemStackHandler(1) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };

        public ConveyorBlockEntity(BlockPos pos, BlockState state) {
            super(MineGearModule.CONVEYOR_ENTITY.get(), pos, state);
        }

        public ItemStackHandler belt() {
            return buffer;
        }

        @Override
        public boolean connects(Direction side, MechanicalBlockEntity other) {
            return super.connects(side, other) && !other.isReciprocating();
        }

        private boolean loaded() {
            return !buffer.getStackInSlot(0).isEmpty()
                    || (level != null && !level.getEntitiesOfClass(ItemEntity.class, new AABB(worldPosition).move(0, 0.5, 0)).isEmpty());
        }

        @Override
        public double demandWatts() {
            return loaded() ? WATTS : 0;
        }

        @Override
        protected void work(double ratio) {
            if (ratio <= 0) return;
            if (buffer.getStackInSlot(0).isEmpty()) {
                for (ItemEntity entity : level.getEntitiesOfClass(ItemEntity.class, new AABB(worldPosition).move(0, 0.5, 0))) {
                    if (!entity.isAlive() || entity.getItem().isEmpty()) continue;
                    buffer.setStackInSlot(0, entity.getItem().split(1));
                    if (entity.getItem().isEmpty()) entity.discard();
                    return; // carried next second
                }
                return;
            }
            Direction facing = getBlockState().getValue(MachineBlock.FACING);
            BlockPos next = worldPosition.relative(facing);
            ItemStack moving = buffer.extractItem(0, 1, true);
            IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, next, facing.getOpposite());
            if (target != null) {
                if (ItemHandlerHelper.insertItemStacked(target, moving, true).isEmpty()) {
                    ItemHandlerHelper.insertItemStacked(target, buffer.extractItem(0, 1, false), false);
                }
                return;
            }
            if (!level.getBlockState(next).getCollisionShape(level, next).isEmpty()) return;
            ItemEntity dropped = new ItemEntity(level, next.getX() + 0.5, next.getY() + 0.6, next.getZ() + 0.5, buffer.extractItem(0, 1, false));
            dropped.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(dropped);
        }

        @Override
        public boolean wants(ItemStack held) {
            return !held.isEmpty();
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            ItemStack rest = buffer.insertItem(0, held.copyWithCount(1), false);
            if (rest.isEmpty()) held.consume(1, player);
        }

        @Override
        public void dropContents() {
            drop(buffer.getStackInSlot(0));
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.put("buffer", buffer.serializeNBT(registries));
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            buffer.deserializeNBT(registries, tag.getCompound("buffer"));
        }
    }

    // ---------------------------------------------------------------- 钻探、溶采、弗拉施法

    /**
     * 钻井（docs/015 找矿·钻探，docs/019 四）。三种方块共用：
     * <ul>
     * <li>冲击钻：空手一下下打（五下一格），或接 300 W 的动力每 5 秒一格；最深 64 格。不动世界里的方块，
     * 只记下每一格打穿的是什么——岩芯。潜行空手看整列岩芯。</li>
     * <li>卤水井：钻到岩盐为止。往井里灌水（水桶、管道），泵把饱和卤水抽上来（每桶水 6.16 mol 盐）；
     * 每溶走 28 mol 盐，井底附近少一块岩盐，留下溶腔。</li>
     * <li>弗拉施井：钻到自然硫为止。旁边要一口表压不低于 3 atm 的锅炉（过热水）和一只储气罐（压缩空气）；
     * 每 mol 硫用 400 mB 水、0.5 mol 气；硫从 FACING 一侧出来。</li>
     * </ul>
     */
    public static final class WellBlockEntity extends MechanicalBlockEntity implements LiquidPort {
        public enum Kind { CORE, BRINE, FRASCH }

        private static final int CAVERN_RADIUS = 6;
        private int depth;
        private double progress;
        private boolean struck;
        private boolean exhausted;
        private final List<String> core = new ArrayList<>();
        private double waterMb;
        private double brineMb;
        private double dissolved;
        private double melted;
        private double sulfurMol;

        public WellBlockEntity(BlockPos pos, BlockState state) {
            super(MineGearModule.WELL_ENTITY.get(), pos, state);
        }

        public Kind kind() {
            BlockState state = getBlockState();
            return state.is(MineGearModule.BRINE_WELL.get()) ? Kind.BRINE
                    : state.is(MineGearModule.FRASCH_WELL.get()) ? Kind.FRASCH : Kind.CORE;
        }

        public int depth() { return depth; }
        public boolean struck() { return struck; }
        public List<String> core() { return List.copyOf(core); }
        public double brineMb() { return brineMb; }
        public double sulfurMol() { return sulfurMol; }

        @Override
        public boolean connects(Direction side, MechanicalBlockEntity other) {
            return super.connects(side, other) && !other.isReciprocating();
        }

        private Block target() {
            return switch (kind()) {
                case BRINE -> GeologyModule.ROCKS.get(RockType.ROCK_SALT).get();
                case FRASCH -> GeologyModule.ORES.get(OreType.SULFUR).get();
                case CORE -> null;
            };
        }

        private boolean canSink() {
            if (struck || depth >= MineWater.WELL_MAX_DEPTH || level == null) return false;
            BlockPos next = worldPosition.below(depth + 1);
            return next.getY() > level.getMinBuildHeight() && level.isLoaded(next) && !level.getBlockState(next).is(Blocks.BEDROCK);
        }

        /** 钻进 amount 格（小数）。返回这一步新打穿的方块，没有打穿新的一格返回 null。 */
        public BlockState bore(double amount) {
            if (!canSink()) return null;
            progress += amount;
            if (progress < 1 - 1e-9) {
                setChanged();
                return null;
            }
            progress -= 1;
            depth++;
            BlockState passed = level.getBlockState(worldPosition.below(depth));
            core.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(passed.getBlock()).toString());
            Block target = target();
            if (target != null && passed.is(target)) struck = true;
            level.playSound(null, worldPosition, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.6F, 0.6F);
            setChanged();
            return passed;
        }

        /** 井底附近离井最近的一块目标矿（岩盐、自然硫）；采空了返回 null。 */
        private BlockPos nextBlock() {
            Block target = target();
            if (target == null || !struck) return null;
            BlockPos bottom = worldPosition.below(depth);
            BlockPos best = null;
            for (BlockPos pos : BlockPos.betweenClosed(bottom.offset(-CAVERN_RADIUS, -CAVERN_RADIUS, -CAVERN_RADIUS),
                    bottom.offset(CAVERN_RADIUS, CAVERN_RADIUS, CAVERN_RADIUS))) {
                if (level.isLoaded(pos) && level.getBlockState(pos).is(target)
                        && (best == null || pos.distSqr(bottom) < best.distSqr(bottom))) {
                    best = pos.immutable();
                }
            }
            return best;
        }

        private boolean mine(double molPerBlock, boolean brine) {
            double done = brine ? dissolved : melted;
            while (done >= molPerBlock) {
                BlockPos block = nextBlock();
                if (block == null) {
                    exhausted = true;
                    break;
                }
                level.setBlock(block, Blocks.AIR.defaultBlockState(), 3);
                done -= molPerBlock;
            }
            if (brine) dissolved = done; else melted = done;
            return !exhausted;
        }

        private BoilerBlockEntity boiler() {
            for (Direction side : Direction.values()) {
                if (level.getBlockEntity(worldPosition.relative(side)) instanceof BoilerBlockEntity boiler
                        && boiler.boiler().gaugeAtm() >= MineWater.FRASCH_GAUGE_ATM) {
                    return boiler;
                }
            }
            return null;
        }

        private boolean brineReady() {
            return kind() == Kind.BRINE && struck && !exhausted && waterMb > 1e-6 && brineMb < MineWater.WELL_TANK_MB - 1e-6;
        }

        @Override
        public double demandWatts() {
            if (level == null) return 0;
            if (canSink()) return MineWater.WELL_SINK_WATTS;
            return brineReady() ? MechanicalPower.pump(depth) : 0;
        }

        @Override
        protected void work(double ratio) {
            if (ratio > 0 && canSink()) {
                bore(ratio / MineWater.WELL_SINK_SECONDS);
            } else if (ratio > 0 && brineReady()) {
                if (nextBlock() == null) {
                    exhausted = true;
                } else {
                    double water = Math.min(Math.min(waterMb, MineWater.WELL_WATER_MB_PER_SECOND * ratio), MineWater.WELL_TANK_MB - brineMb);
                    waterMb -= water;
                    brineMb += water;
                    dissolved += water / 1000 * MineWater.BRINE_MOL_PER_BUCKET;
                    mine(MineWater.SALT_MOL_PER_BLOCK, true);
                }
                setChanged();
            }
            if (kind() == Kind.FRASCH && struck && !exhausted) frasch();
            if (kind() == Kind.BRINE && brineMb > 1e-6) FluidTransport.push(this);
        }

        /** 弗拉施法的一秒：不吃机械功率，靠锅炉的过热水和压缩空气。 */
        private void frasch() {
            BoilerBlockEntity boiler = boiler();
            AirReceiverBlockEntity air = AirReceiverBlockEntity.beside(level, worldPosition);
            if (boiler == null || air == null) return;
            if (nextBlock() == null) {
                exhausted = true;
                setChanged();
                return;
            }
            double mol = Math.min(MineWater.FRASCH_MOL_PER_SECOND, Math.min(air.air() / MineWater.FRASCH_AIR_PER_MOL,
                    boiler.boiler().waterMb() / MineWater.FRASCH_WATER_MB_PER_MOL));
            if (mol < 0.01) return;
            boiler.boiler().takeWater(mol * MineWater.FRASCH_WATER_MB_PER_MOL);
            boiler.setChanged();
            air.draw(mol * MineWater.FRASCH_AIR_PER_MOL);
            sulfurMol += mol;
            melted += mol;
            mine(MineWater.SULFUR_MOL_PER_BLOCK, false);
            Direction facing = getBlockState().getValue(MachineBlock.FACING);
            while (sulfurMol >= MineWater.SULFUR_ITEM_MOL) {
                sulfurMol -= MineWater.SULFUR_ITEM_MOL;
                ItemStack sulfur = new ItemStack(com.trtr.leadsilver.LeadSilverModule.SULFUR.get());
                IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, worldPosition.relative(facing), facing.getOpposite());
                if (target != null) sulfur = ItemHandlerHelper.insertItemStacked(target, sulfur, false);
                if (!sulfur.isEmpty()) Block.popResource(level, worldPosition.relative(facing), sulfur);
            }
            setChanged();
        }

        // ---- LiquidPort：卤水井进水、出卤水

        @Override
        public double freeMb() {
            return kind() == Kind.BRINE ? Math.max(0, MineWater.WELL_TANK_MB - waterMb) : 0;
        }

        @Override
        public double fill(Solution incoming) {
            if (kind() != Kind.BRINE || incoming.isEmpty()) return 0;
            double taken = Math.min(incoming.volumeMb(), freeMb());
            waterMb += taken;
            setChanged();
            return taken;
        }

        @Override
        public double outflowMb() {
            return kind() == Kind.BRINE ? brineMb : 0;
        }

        @Override
        public Solution peek(double milliBuckets) {
            double amount = Math.min(milliBuckets, brineMb);
            return Solution.of(amount, Mixture.of(Heat.AMBIENT_K, GeoSubstances.get("sodium_chloride"),
                    amount / 1000 * MineWater.BRINE_MOL_PER_BUCKET), Heat.AMBIENT_K);
        }

        @Override
        public Solution drain(double milliBuckets) {
            Solution out = peek(milliBuckets);
            brineMb = Math.max(0, brineMb - Math.min(milliBuckets, brineMb));
            setChanged();
            return out;
        }

        // ---- 交互

        @Override
        public boolean wants(ItemStack held) {
            return kind() == Kind.BRINE && held.is(Items.WATER_BUCKET);
        }

        @Override
        public void use(Player player, InteractionHand hand, ItemStack held) {
            if (freeMb() >= 1000) {
                waterMb += 1000;
                if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                level.playSound(null, worldPosition, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
                setChanged();
            }
            player.displayClientMessage(describe(), true);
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
            return switch (kind()) {
                case CORE -> Component.translatable("message.trtr.well_depth", depth,
                        core.isEmpty() ? Component.literal("-") : blockName(core.getLast()));
                case BRINE -> !struck ? Component.translatable("message.trtr.well_sinking", depth)
                        : Component.translatable(exhausted ? "message.trtr.well_exhausted" : "message.trtr.brine_well", depth,
                                number(waterMb), number(brineMb));
                case FRASCH -> !struck ? Component.translatable("message.trtr.well_sinking", depth)
                        : Component.translatable(exhausted ? "message.trtr.well_exhausted" : boiler() == null ? "message.trtr.frasch_no_steam"
                                : AirReceiverBlockEntity.beside(level, worldPosition) == null ? "message.trtr.frasch_no_air"
                                : "message.trtr.frasch_well", depth, number(melted + sulfurMol), "");
            };
        }

        @Override
        public void useEmpty(Player player) {
            if (kind() == Kind.CORE && player.isShiftKeyDown()) {
                player.displayClientMessage(coreLog(), false);
                return;
            }
            if (kind() == Kind.CORE && canSink()) {
                // 手打：钢钎 + 绳 + 三脚架，五下一格
                bore(MineWater.HAND_BORE_PER_STRIKE);
                player.causeFoodExhaustion(0.3F);
            }
            player.displayClientMessage(describe(), true);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putInt("depth", depth);
            tag.putDouble("progress", progress);
            tag.putBoolean("struck", struck);
            tag.putBoolean("exhausted", exhausted);
            tag.putDouble("water", waterMb);
            tag.putDouble("brine", brineMb);
            tag.putDouble("dissolved", dissolved);
            tag.putDouble("melted", melted);
            tag.putDouble("sulfur", sulfurMol);
            ListTag list = new ListTag();
            core.forEach(id -> list.add(StringTag.valueOf(id)));
            tag.put("core", list);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            depth = tag.getInt("depth");
            progress = tag.getDouble("progress");
            struck = tag.getBoolean("struck");
            exhausted = tag.getBoolean("exhausted");
            waterMb = tag.getDouble("water");
            brineMb = tag.getDouble("brine");
            dissolved = tag.getDouble("dissolved");
            melted = tag.getDouble("melted");
            sulfurMol = tag.getDouble("sulfur");
            core.clear();
            ListTag list = tag.getList("core", 8);
            for (int index = 0; index < list.size(); index++) core.add(list.getString(index));
        }
    }

    private MineGearEntities() {}
}
