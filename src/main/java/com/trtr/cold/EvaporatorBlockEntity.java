package com.trtr.cold;

import java.util.Locale;

import com.trtr.fluid.Atmosphere;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 蒸发器盘管（docs/051）：回路的冷端，也是冷到了什么的唯一出口。压缩机每秒把算好的冷量交给它，
 * 它按贴着什么办事——
 *
 * <ul>
 * <li>贴着制冰机：把水冻成冰。</li>
 * <li>贴着冷藏柜：把柜里的温度压下去。</li>
 * <li>贴着容器、碳化塔、漂白粉室（标签 {@code trtr:cold/jacketed}）：当盐水夹套用，那台设备向盘管的温度趋近。</li>
 * <li>什么都不贴，自己站在一间围起来的屋子里：这间屋子就是冷库，库温由制冷量和漏热的差额算出来。</li>
 * </ul>
 *
 * <p>贴着好几样时按上面的次序只认一样，状态行里说的就是它认的那一样。一间库里摆一台盘管；
 * 摆两台各算各的，不叠加。
 */
public class EvaporatorBlockEntity extends ColdBlockEntity implements com.trtr.measure.Heated {
    /** 一间库的轮廓十秒重扫一次就够了。 */
    private static final int SCAN_TICKS = 200;
    /** 超过两秒没来冷量就算停了。 */
    private static final int DRY_TICKS = 40;

    /** 这台盘管在冷什么。 */
    public enum Serves {
        NOTHING, ICE_PLANT, CABINET, JACKET, ROOM;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 盘管的温度；没有冷来时就是当地气温，不记。 */
    private double coldK = Double.NaN;
    private double pendingJoules;
    private double lastJoules;
    private long fedAt = Long.MIN_VALUE;
    /** 上一步是哪一刻。隔了很久就是区块停过。 */
    private long stepped = Long.MIN_VALUE;
    /** 库温；还没成库时是 NaN，成库那一刻从当地气温起步。 */
    private double roomK = Double.NaN;

    private ColdRooms.Room room;
    private long scanned = Long.MIN_VALUE;

    public EvaporatorBlockEntity(BlockPos pos, BlockState state) {
        super(ColdModule.EVAPORATOR_ENTITY.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) ColdRooms.join(server, worldPosition);
    }

    @Override
    public void setRemoved() {
        if (level instanceof ServerLevel server) ColdRooms.leave(server, worldPosition);
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level instanceof ServerLevel server) ColdRooms.leave(server, worldPosition);
        super.onChunkUnloaded();
    }

    /** 这一秒还有冷来。 */
    public boolean fed() {
        return level != null && fedAt != Long.MIN_VALUE && level.getGameTime() <= fedAt + DRY_TICKS;
    }

    /** 夹套贴着的设备能被冷到的温度。 */
    public double jacketK() {
        return coldK + Refrigeration.JACKET_APPROACH_K;
    }

    public double roomK() {
        return Double.isNaN(roomK) ? Atmosphere.naturalK(level, worldPosition) : roomK;
    }

    /** 这台盘管此刻在冷什么。六个邻居看一遍就知道，不缓存：拆一台、搭一台当场改口。 */
    public Serves serves() {
        return lookAround();
    }

    /** pos 在这台盘管管着的那间库里。 */
    public boolean holds(BlockPos pos) {
        return serves() == Serves.ROOM && room != null && room.holds(level, pos);
    }

    private Serves lookAround() {
        if (level == null) {
            return Serves.NOTHING;
        }
        Serves found = Serves.NOTHING;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (!level.isLoaded(next)) {
                continue;
            }
            BlockState state = level.getBlockState(next);
            if (state.is(ColdModule.ICE_PLANT.get())) {
                return Serves.ICE_PLANT;
            }
            if (state.is(ColdModule.REFRIGERATOR.get())) {
                found = Serves.CABINET;
            } else if (found == Serves.NOTHING && state.is(ColdRooms.JACKETED)) {
                found = Serves.JACKET;
            }
        }
        if (found != Serves.NOTHING) {
            return found;
        }
        return level instanceof ServerLevel server && room(server) != null ? Serves.ROOM : Serves.NOTHING;
    }

    private ColdRooms.Room room(ServerLevel level) {
        if (room == null || level.getGameTime() >= scanned + SCAN_TICKS) {
            scanned = level.getGameTime();
            room = ColdRooms.scan(level, worldPosition);
        }
        return room;
    }

    private <T> T neighbour(Class<T> type) {
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level != null && level.isLoaded(next) && type.isInstance(level.getBlockEntity(next))) {
                return type.cast(level.getBlockEntity(next));
            }
        }
        return null;
    }

    /** 压缩机问：这一秒你用得了多少冷量 W。 */
    public double wantedWatts(double evaporatingK) {
        return switch (serves()) {
            case ICE_PLANT -> {
                IcePlantBlockEntity plant = neighbour(IcePlantBlockEntity.class);
                yield plant != null && plant.wantsCold() ? Refrigeration.ICE_PLANT_WATTS : 0;
            }
            case CABINET -> Refrigeration.CABINET_WATTS;
            case JACKET -> {
                // 稳态下夹套只要抵消那台设备向屋里漏的热；还烫着的时候才要满冷量。
                com.trtr.fluid.VesselBlockEntity vessel = neighbour(com.trtr.fluid.VesselBlockEntity.class);
                yield vessel == null || vessel.solution().isEmpty()
                        || vessel.solution().temperatureK() > jacketK() + 1
                        ? Refrigeration.JACKET_WATTS : Refrigeration.JACKET_WATTS * Refrigeration.HOLDING_SHARE;
            }
            case ROOM -> {
                ColdRooms.Room here = level instanceof ServerLevel server ? room(server) : null;
                if (here == null) {
                    yield 0;
                }
                double leak = Refrigeration.leakWatts(here.insulatedFaces(), here.plainFaces(), roomK(), here.outsideK(level));
                yield Math.max(0, leak) + (roomK() > evaporatingK + Refrigeration.APPROACH_K + 0.5
                        ? here.size() * Refrigeration.PULLDOWN_WATTS_PER_CELL : 0);
            }
            case NOTHING -> 0;
        };
    }

    /** 压缩机给冷：记下蒸发温度和这一秒的冷量，自己那一步里再用。 */
    public void accept(double evaporatingK, double joules) {
        coldK = evaporatingK;
        pendingJoules += joules;
        if (level != null) fedAt = level.getGameTime();
        setChanged();
    }

    @Override
    public void stepSecond() {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        ColdRooms.join(server, worldPosition); // onLoad may not have run yet (a coil placed this tick)
        double joules = pendingJoules;
        pendingJoules = 0;
        lastJoules = joules;
        long now = server.getGameTime();
        double away = stepped == Long.MIN_VALUE || now - stepped <= DRY_TICKS ? 0 : (now - stepped) / 20.0;
        boolean running = stepped != Long.MIN_VALUE && fedAt != Long.MIN_VALUE && stepped <= fedAt + DRY_TICKS;
        stepped = now;
        boolean fed = fed();
        if (!fed) {
            coldK = Double.NaN;
        }
        switch (serves()) {
            case ICE_PLANT -> {
                IcePlantBlockEntity plant = neighbour(IcePlantBlockEntity.class);
                if (plant != null) plant.addCold(joules);
            }
            case CABINET -> {
                RefrigeratorBlockEntity cabinet = neighbour(RefrigeratorBlockEntity.class);
                // 柜子靠空气，和冷库一样要留传热温差；夹套贴着液体才用更小的那个。
                if (cabinet != null && fed) cabinet.addCold(coldK + Refrigeration.APPROACH_K, joules);
            }
            case ROOM -> {
                ColdRooms.Room here = room(server);
                if (here == null) {
                    roomK = Double.NaN;
                    break;
                }
                double outside = here.outsideK(level);
                if (Double.isNaN(roomK)) roomK = outside;
                // 区块停过一阵：走的时候机器还在出冷，库温就还是那样；早停了机，就按漏进来的热回暖这么久。
                if (away > 0 && !running) {
                    roomK = Refrigeration.warmedK(roomK, outside, here.insulatedFaces(), here.plainFaces(),
                            here.size() * Refrigeration.ROOM_HEAT_CAPACITY, away);
                }
                double leak = Refrigeration.leakWatts(here.insulatedFaces(), here.plainFaces(), roomK, outside);
                roomK = Refrigeration.roomStep(roomK, joules, leak, here.size(), coldK + Refrigeration.APPROACH_K);
            }
            default -> {
                if (!fed) roomK = Double.NaN;
            }
        }
    }

    @Override
    protected boolean showsRunning() {
        return fed() && lastJoules > 0;
    }

    @Override
    public Component status() {
        Serves what = serves();
        Component served = Component.translatable("message.trtr.cold_serves." + what.key());
        if (what == Serves.ROOM) {
            ColdRooms.Room here = level instanceof ServerLevel server ? room(server) : null;
            return Component.translatable("message.trtr.cold_store_status", served, com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, roomK(), 200),
                    String.format(Locale.ROOT, "%.1f", Refrigeration.spoilageFactor(roomK())),
                    here == null ? 0 : here.size(), Math.round(here == null ? 0 : here.insulatedFaces()),
                    Math.round(here == null ? 0 : here.plainFaces()), String.format(Locale.ROOT, "%.1f", lastJoules / 1000));
        }
        return Component.translatable("message.trtr.evaporator_coil", served, com.trtr.knowledge.Senses.heat(this, fed() && !Double.isNaN(coldK) ? coldK : Atmosphere.naturalK(level, worldPosition)),
                String.format(Locale.ROOT, "%.1f", lastJoules / 1000));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!Double.isNaN(roomK)) tag.putDouble("room", roomK);
        if (!Double.isNaN(coldK)) tag.putDouble("cold", coldK);
        if (fedAt != Long.MIN_VALUE) tag.putLong("fed_at", fedAt);
        if (stepped != Long.MIN_VALUE) tag.putLong("stepped", stepped);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        roomK = tag.contains("room") ? tag.getDouble("room") : Double.NaN;
        coldK = tag.contains("cold") ? tag.getDouble("cold") : Double.NaN;
        fedAt = tag.contains("fed_at") ? tag.getLong("fed_at") : Long.MIN_VALUE;
        stepped = tag.contains("stepped") ? tag.getLong("stepped") : Long.MIN_VALUE;
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return Double.isNaN(roomK()) ? coldK : roomK();
    }

    /** 进出冷媒的两头摸着的是管子，别的面上是库里的空气。 */
    @Override
    public double measuredK(net.minecraft.core.Direction side) {
        boolean pipe = side != null && side.getAxis() == getBlockState().getValue(ColdBlock.FACING).getAxis();
        return pipe && fed() ? coldK : measuredK();
    }
}
