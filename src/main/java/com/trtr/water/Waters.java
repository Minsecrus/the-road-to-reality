package com.trtr.water;

import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.compat.api.Climate;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Brines;
import com.trtr.process.Drainage;
import com.trtr.process.Drainage;
import com.trtr.process.Tides;
import com.trtr.process.WaterLedger;
import com.trtr.process.WaterQuality;
import com.trtr.process.WaterScale;
import com.trtr.water.Standing.Basin;
import com.trtr.water.Standing.Body;
import com.trtr.water.Standing.Kind;
import com.trtr.water.Standing.Where;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.FluidState;

/**
 * 开阔的水：河、湖、海、池、渠和矿坑里的水，都从这里取、往这里还（docs/057、058）。谁也不自己数水源格、自己判断咸淡和下游。
 * 取到的带着那里的成分和温度，还回去的也是。不够取就给得少，给多少用多少。
 *
 * <p>河和海是活水，取走多少下游少多少，方块不动。其余的是死水，有几格算几格：取满一格少一格，放满一格多一格。
 * 每秒都用水的设备报上自己是谁（who，方块坐标就行）：同一股水先来的先用，不会给出去两遍。
 */
public final class Waters {
    /** 收得下多少都行：河、海，或者淌到低处去了。 */
    public static final double UNBOUNDED = Double.MAX_VALUE;

    // ---- 取

    /** 从 pos 那格水里取 milliBuckets，返回真正取到的；没有水返回空。 */
    public static Solution draw(ServerLevel level, BlockPos pos, double milliBuckets) {
        return draw(level, pos, milliBuckets, pos);
    }

    /** 同上；who 是每秒都来取水的设备。 */
    public static Solution draw(ServerLevel level, BlockPos pos, double milliBuckets, BlockPos who) {
        if (milliBuckets <= 0) return Solution.EMPTY;
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return Solution.EMPTY;
        long now = level.getGameTime();
        double naturalK = Atmosphere.waterK(level, pos);
        if (body.kind == Kind.POND) {
            double volume = body.volumeMb();
            double taken = Standing.take(level, data, body, Math.min(milliBuckets, Standing.claim(level, data, body, milliBuckets, who.asLong())));
            if (taken <= 1e-6) return Solution.EMPTY;
            // What seeps in out of the ground is charged to the ground, and by it to the streams around.
            if (body.pond.springs > 0) data.ledger.use(Standing.pondKey(body.cell), body.cell, Math.min(body.pond.springs, taken), now);
            return season(level, data, body, pos, data.pools.drawStill(body.pond.key, taken, volume, body.depth(), naturalK, true, now));
        }
        Dams.Dam dam = data.dams.over(level, body.touched);
        double stored = dam == null ? 0 : Dams.take(dam, milliBuckets);
        double running = Math.min(milliBuckets - stored, data.ledger.flow(body.cell, who.asLong(), now));
        double taken = stored + running;
        if (taken <= 1e-6) return Solution.EMPTY;
        data.ledger.use(who.asLong(), body.cell, running, now);
        data.setDirty();
        Solution water = data.ledger.drawRunning(body.cell, taken, naturalK, true, now);
        return season(level, data, body, pos, water);
    }

    /**
     * 隔很久才结一次账的用水（浇地）：把过去 seconds 秒里用掉的一起取。河里有这么多秒的流量可取，不止一秒的；
     * 之后一天里河账上都记着平均每秒少这么多。who 是结账的那一处，各处要不一样。
     */
    public static Solution drawOver(ServerLevel level, BlockPos pos, double milliBuckets, double seconds, BlockPos who) {
        if (milliBuckets <= 0 || seconds <= 0) return Solution.EMPTY;
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return Solution.EMPTY;
        long now = level.getGameTime();
        double naturalK = Atmosphere.waterK(level, pos);
        data.setDirty();
        if (body.kind == Kind.POND) {
            double volume = Math.max(WaterScale.BLOCK_MB, body.volumeMb());
            double came = Standing.came(data, body, milliBuckets, seconds);
            double taken = came + Standing.take(level, data, body, milliBuckets - came);
            return taken <= 1e-6 ? Solution.EMPTY : season(level, data, body, pos, data.pools.drawStill(body.pond.key, taken, volume, body.depth(), naturalK, true, now));
        }
        long key = who.asLong() ^ 1L << 62; // nobody pumps from so far out: kept apart from whoever draws here by the second
        double taken = Math.min(milliBuckets, seconds * data.ledger.flow(body.cell, key, now));
        if (taken <= 1e-6) return Solution.EMPTY;
        data.ledger.use(key, body.cell, taken / seconds, DAY_TICKS, now);
        Solution water = data.ledger.drawRunning(body.cell, taken, naturalK, true, now);
        return season(level, data, body, pos, water);
    }

    private static final int DAY_TICKS = 24_000;

    /**
     * 没有一条河是蒸馏水：给取到的水配上它本来就有的——海里是盐，河里是钙和雨后的泥，地下水更硬，积的雨水几乎什么都没有
     * （{@link WaterQuality}）。这些不记在河账上：账上只有人排进去的。
     */
    private static Solution season(ServerLevel level, WaterData data, Body body, BlockPos pos, Solution water) {
        if (body.kind == Kind.SEA) return water.withSolutes(Brines.seaWater(water.waterMb()).solutes().plusAll(water.solutes()));
        if (body.kind == Kind.POND) return WaterQuality.season(water, body.pond.inflow > 0 ? WaterQuality.ground(data.ground.limestone(pos)) : WaterQuality.rain());
        Dams.Dam dam = data.dams.over(level, body.touched);
        WaterQuality.Raw raw = data.silt(body.cell, pos);
        if (dam != null) return WaterQuality.season(water, raw.settled(1 - dam.trapped()));
        water = WaterQuality.season(water, raw);
        double salt = tidal(level, data, body) ? Tides.salt(tide(level), Tides.high(level.getDayTime()), data.rivers.rise(body.cell), data.rivers.naturalMb(body.cell) / Math.max(1, data.rivers.meanMb(body.cell))) : 0;
        // The salt wedge at the mouth: part of what comes up is the sea.
        return salt < 0.002 ? water : water.withSolutes(Brines.seaWater(salt * water.waterMb()).solutes().plusAll(water.solutes()));
    }

    /** 此刻的潮位，比平均海面高几格。 */
    public static double tide(ServerLevel level) {
        return Tides.level(level.getDayTime());
    }

    /** 这段河连着海，潮顶得上来。人工划定的河（测试、展览）没有海。 */
    private static boolean tidal(ServerLevel level, WaterData data, Body body) {
        return body.kind == Kind.RIVER && !data.rivers.laidAt(body.touched) && data.rivers.rise(body.cell) < Tides.high(level.getDayTime());
    }

    /** 看一眼 pos 的水是什么样（一桶的成分和温度），不取。没有水返回空。 */
    public static Solution sample(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return Solution.EMPTY;
        double naturalK = Atmosphere.waterK(level, pos);
        long now = level.getGameTime();
        if (body.kind == Kind.POND) {
            return season(level, data, body, pos, data.pools.drawStill(body.pond.key, WaterScale.BLOCK_MB, Math.max(WaterScale.BLOCK_MB, body.volumeMb()), body.depth(), naturalK, false, now));
        }
        Solution water = data.ledger.drawRunning(body.cell, WaterScale.BLOCK_MB, naturalK, false, now);
        return season(level, data, body, pos, water);
    }

    /** who 这一秒最多能从 pos 取到多少（最多要 wanted），先给它留着；真的用掉多少再调 {@link #draw}。 */
    public static double reserve(ServerLevel level, BlockPos pos, double wanted, BlockPos who) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null || wanted <= 0) return 0;
        if (body.kind == Kind.POND) return Standing.claim(level, data, body, wanted, who.asLong());
        long now = level.getGameTime();
        // Behind a dam there is more to be had than the river brings: what it has stored goes first.
        Dams.Dam dam = data.dams.over(level, body.touched);
        double stored = dam == null ? 0 : Math.min(wanted, dam.volume);
        double running = Math.min(wanted - stored, data.ledger.flow(body.cell, who.asLong(), now));
        data.ledger.use(who.asLong(), body.cell, running, now);
        return stored + running;
    }

    /** who 这一秒最多能从 pos 取到多少。只看，不留也不取。 */
    public static double available(ServerLevel level, BlockPos pos, BlockPos who) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return 0;
        if (body.kind == Kind.POND) return Standing.free(level, data, body, who.asLong());
        Dams.Dam dam = data.dams.over(level, body.touched);
        return (dam == null ? 0 : dam.volume) + data.ledger.flow(body.cell, who.asLong(), level.getGameTime());
    }

    /** pos 那里有水、而且这一秒取得到一点。只看，不留也不取。 */
    public static boolean has(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        return body != null && (body.kind != Kind.POND || Standing.available(body, Standing.pond(level, data, body)) > 1e-6);
    }

    /** 设备六面里挨着的水，取得到的那一格；没有返回 null。 */
    public static BlockPos beside(Level level, BlockPos device) {
        if (level == null) return null;
        for (Direction side : Direction.values()) {
            BlockPos next = device.relative(side);
            if (level.isLoaded(next) && level.getFluidState(next).is(FluidTags.WATER)
                    && (!(level instanceof ServerLevel server) || has(server, next))) return next.immutable();
        }
        return null;
    }

    /** 拿容器舀：同 {@link #draw}，天然就有的那点钙和泥不记，冷热和当地的水差不到一度的记成标称温度，同样的两桶才叠得起来。 */
    public static Solution scoop(ServerLevel level, BlockPos pos, double milliBuckets) {
        Solution water = WaterQuality.plain(draw(level, pos, milliBuckets));
        return Math.abs(water.temperatureK() - Atmosphere.waterK(level, pos)) < 1 ? water.atTemperature(com.trtr.chem.Heat.AMBIENT_K) : water;
    }

    /** pos 的水喝得：不咸，也没有溶着别的东西。 */
    public static boolean fresh(ServerLevel level, BlockPos pos) {
        return WaterQuality.fresh(sample(level, pos));
    }

    // ---- 放

    /** 把一份液体倒在 pos。那里有水就进到水里，水、热和脏都留下；没有水就淌在地上，脏东西往低处渗，水干在地里。 */
    public static void discharge(ServerLevel level, BlockPos pos, Solution liquid) {
        if (liquid.isEmpty()) return;
        if (!Standing.isWater(level, pos)) {
            if (!Standing.isWater(level, pos.below())) {
                Solution left = WaterQuality.plain(liquid);
                foul(level, pos, left.solutes(), left.suspended(), 0);
                return;
            }
            pos = pos.below();
        }
        double water = liquid.waterMb();
        double given = release(level, pos, liquid, pos);
        if (given < water - 1e-6) {
            // Too full to hold it: the water runs over the edge, what was in it stays about.
            Solution rest = WaterQuality.plain(liquid.scaled(1 - given / water));
            foul(level, pos, rest.solutes(), rest.suspended(), 0);
        }
    }

    /**
     * 每秒都放水的设备（who）放一秒的水。pos 底下有坑先灌坑，灌满了漫出去；四面围死又满了就收得少。返回收下的 mB，
     * 收不下的由放的人留着；溶质和热按收下的比例进去。
     */
    public static double release(ServerLevel level, BlockPos pos, Solution liquid, BlockPos who) {
        if (liquid.isEmpty()) return 0;
        WaterData data = WaterData.get(level);
        long now = level.getGameTime();
        Basin basin = Standing.basin(level, data, pos);
        double water = liquid.waterMb();
        double heat = water * WaterScale.HEAT_J_PER_MB_K * (liquid.temperatureK() - Atmosphere.waterK(level, pos));
        data.setDirty();
        double held = basin.free().isEmpty() || water <= 0 ? 0 : Standing.give(level, data, basin, water);
        double part = water <= 0 ? 0 : held / water;
        if (part > 0) still(level, data, basin.landing(), WaterQuality.settled(liquid.scaled(part)), 0, heat * part, now);
        if (basin.over() == Where.CLOSED) return held;
        if (part < 1) {
            if (water > held) data.ledger.use(~who.asLong(), basin.reach(), held - water, now);
            data.ledger.put(basin.reach(), WaterQuality.plain(liquid.scaled(1 - part)), 0, heat * (1 - part), false, now);
        }
        return water;
    }

    /** 东西进了 pos 那潭死水；那里还没有水（刚开始放），先记在这块地上，等有了水再说。 */
    private static void still(ServerLevel level, WaterData data, BlockPos pos, Solution liquid, double nutrients, double heat, long now) {
        Body body = Standing.find(level, data, pos);
        if (body != null && body.kind == Kind.POND) data.pools.put(body.pond.key, liquid, nutrients, heat, true, now);
        else data.ledger.put(Standing.cellOf(pos), WaterQuality.plain(liquid), nutrients, heat, true, now);
    }

    /** pos 那里还放得下多少水，mB；放进河里、淌得走的地方是 {@link #UNBOUNDED}。pos 堵着是 0。 */
    public static double room(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Basin basin = Standing.basin(level, data, pos);
        return basin.over() == Where.CLOSED ? Standing.room(level, data, basin) : UNBOUNDED;
    }

    /** 尾水从 pos 走得掉：那里有水接着，或者一路淌得出去。关着门的屋里地面上不算，水轮不该把屋子淹了。 */
    public static boolean drains(ServerLevel level, BlockPos pos) {
        double room = room(level, pos);
        return room == UNBOUNDED || room > 1 && Standing.isWater(level, pos);
    }

    /** 往 pos 那片水里加热（冷凝器、乏汽）。没有水返回 false，热没处去。 */
    public static boolean heat(ServerLevel level, BlockPos pos, double joules) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return false;
        long now = level.getGameTime();
        data.setDirty();
        if (body.kind != Kind.POND) {
            data.ledger.put(body.cell, Solution.EMPTY, 0, joules, false, now);
        } else {
            data.pools.put(body.pond.key, Solution.EMPTY, 0, joules, true, now);
            double volume = Math.max(WaterScale.BLOCK_MB, body.volumeMb());
            double over = Atmosphere.waterK(level, pos) + data.pools.stillWarmer(body.pond.key, volume, now) - BOILING_K;
            if (over > 0) {
                // Too small a pool for that much heat: it boils, and every bucket of steam carries its latent heat away.
                double boiled = over * volume * WaterScale.HEAT_J_PER_MB_K;
                data.pools.put(body.pond.key, Solution.EMPTY, 0, -boiled, true, now);
                Standing.take(level, data, body, boiled / WaterScale.LATENT_J_PER_MB);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 6, 0.3, 0.2, 0.3, 0.02);
            }
        }
        return true;
    }

    private static final double BOILING_K = 373;

    /** pos 那片水此刻几度：天然水温，加上上游和本地排进来的热。 */
    public static double temperatureK(ServerLevel level, BlockPos pos) {
        double natural = Atmosphere.waterK(level, pos);
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return natural;
        long now = level.getGameTime();
        return natural + (body.kind == Kind.POND ? data.pools.stillWarmer(body.pond.key, Math.max(1000, body.volumeMb()), now)
                : data.ledger.read(body.cell, now).warmerK());
    }

    // ---- 河

    /** pos 是河水或海水（通着河的渠也算），不是死水。 */
    public static boolean living(ServerLevel level, BlockPos pos) {
        Body body = Standing.find(level, WaterData.get(level), pos);
        return body != null && body.kind != Kind.POND;
    }

    /** pos 那里的水在流：有流量的河，或者从高处淌下来的水。静水、堵死的水都不算。 */
    public static boolean running(ServerLevel level, BlockPos pos) {
        if (!Standing.isWater(level, pos)) return false;
        FluidState fluid = level.getFluidState(pos);
        if (!fluid.isSource() || fluid.getFlow(level, pos).lengthSqr() > 1.0E-4) return true;
        return speed(level, pos) > 0.1;
    }

    /** 离河这么多格以内的水跟着河走。 */
    private static final int BANK = 8;

    /** 河水在 pos 流得多快，m/s；死水和海是 0。 */
    public static double speed(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        // A ditch dug off the river is full to its level, but the stream goes past its mouth. Close to the bank it still pulls:
        // the edges of a river often lie in the biome next to it.
        if (body == null || body.kind != Kind.RIVER || body.touched.distManhattan(pos) > BANK || data.dams.over(level, body.touched) != null) return 0;
        return WaterScale.speed(data.rivers.meanMb(body.cell), data.ledger.flow(body.cell, WaterLedger.NOWHERE, level.getGameTime()));
    }

    /** 这一段河此刻的流量，泉和井是每秒涌出多少，mB/秒；没有来水的死水和海是 0。 */
    public static double flow(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null || body.kind == Kind.SEA) return 0;
        return body.kind == Kind.POND ? body.inflow : data.ledger.flow(body.cell, WaterLedger.NOWHERE, level.getGameTime());
    }

    /** pos 那片水里蓄着多少，mB：池子有几格算几格，坝后是抬起来的那些；没蓄着的河、海是 0。 */
    public static double stored(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return 0;
        if (body.kind == Kind.POND) return Math.max(0, body.volumeMb() + body.pond.extra - body.pond.debt);
        Dams.Dam dam = data.dams.over(level, body.touched);
        return dam == null ? 0 : dam.volume;
    }

    /** pos 那片水的水面在哪（方块坐标；池子最上面一层不满，按满了几成算），水面有几格大；河、海、水库取多少都不落，是无穷大。 */
    public static double[] gauge(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null || body.kind != Kind.POND || body.sources.isEmpty()) return new double[] {surface(level, pos) - datum(level, pos), Double.POSITIVE_INFINITY};
        double layer = body.sources.stream().filter(source -> source.getY() == body.top).count() + (body.pond.extra - body.pond.debt) / WaterScale.BLOCK_MB;
        return new double[] {body.top + Math.max(0, layer) / body.columns, body.columns};
    }

    /**
     * 淹在水里的出口（尾水管、管口）：出来的水把整片水面往上顶，不受出口高低的限制。返回那片水面上头的一格，放水就放在那里；
     * 到处都封着顶就是最高的那格水。pos 没有水就是它自己。
     */
    public static BlockPos over(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null || body.kind != Kind.POND || body.sources.isEmpty()) return pos;
        for (int i = body.sources.size() - 1; i >= 0; i--) {
            BlockPos above = body.sources.get(i).above();
            if (open(level, above)) return above;
        }
        return body.sources.getLast();
    }

    /** 水进得去的一格：空着、有水，或者只有草之类不挡路的东西。 */
    public static boolean open(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && Standing.passable(level, pos, level.getBlockState(pos));
    }

    /** 河槽里的水有满槽的几成深，%：过了一百就漫岸。不是河是 NaN。 */
    public static double brim(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        double mean = body == null || body.kind != Kind.RIVER ? 0 : data.rivers.meanMb(body.cell);
        return mean <= 0 ? Double.NaN : com.trtr.process.Floods.percent(data.ledger.flow(body.cell, WaterLedger.NOWHERE, level.getGameTime()) / mean);
    }

    /** 死水池还剩几成，按抽走以前算，%；活水没有这个数，是 NaN。 */
    public static double fullness(ServerLevel level, BlockPos pos) {
        Body body = Standing.find(level, WaterData.get(level), pos);
        if (body == null || body.kind != Kind.POND) return Double.NaN;
        double full = (body.sources.size() + body.pond.missing) * WaterScale.BLOCK_MB;
        return full <= 0 ? 0 : 100 * Math.max(0, body.volumeMb() - body.pond.debt) / full;
    }

    /**
     * 下击水轮：水从桨上扫过去，还在河里。who 占住这一段的 wanted，到下一段就还回来，所以同一段里的水只够摆这么多只轮子。
     * 返回占到的。
     */
    public static double skim(ServerLevel level, BlockPos pos, double wanted, BlockPos who) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null || body.kind != Kind.RIVER) return 0;
        double granted = reserve(level, pos, wanted, who);
        long below = data.rivers.next(body.cell);
        if (below != WaterLedger.NOWHERE) data.ledger.use(~who.asLong(), below, -granted, level.getGameTime());
        return granted;
    }

    /** pos 在闸口下面，水从闸里冲出来正从这里过：返回流速 m/s 和流量 mB/秒；没有返回 null。 */
    public static double[] race(ServerLevel level, BlockPos pos) {
        WaterData.Race race = WaterData.get(level).races.get(pos.asLong());
        return race == null || level.getGameTime() > race.until() ? null : new double[] {race.speed(), race.flow()};
    }

    /** 闸口里有水冲到 pos，落差 head 格。闸每秒报一次。 */
    static void jet(ServerLevel level, BlockPos pos, double head, double milliBuckets) {
        WaterData data = WaterData.get(level);
        long now = level.getGameTime();
        data.races.values().removeIf(race -> now > race.until());
        data.races.put(pos.asLong(), new WaterData.Race(JET * Math.sqrt(2 * 9.81 * Math.max(0, head)), milliBuckets, now + 30));
    }

    /** 闸口出来的水比自由落下来的慢一点（流速系数）。 */
    private static final double JET = 0.95;

    // ---- 洪水

    /**
     * pos 附近的河水比岸高几格，负数是离漫岸还差几格；海边说的是潮和风暴潮。附近没有河、海是 NaN。
     */
    public static double stage(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        FloodPlain.Sheet flood = data.floods.at(pos);
        long reach = flood != null ? flood.reach : data.rivers.maybeNear(pos.getX() >> 4, pos.getZ() >> 4) || data.rivers.laidAt(pos) ? data.rivers.reachAt(pos) : WaterLedger.NOWHERE;
        return reach == WaterLedger.NOWHERE || data.rivers.ground(reach) == Drainage.Ground.LAND ? Double.NaN : FloodPlain.stage(level, data, reach);
    }

    /** pos 这一格，或者站在它上面的脚下，此刻淹在漫岸的水里。 */
    public static boolean flooded(ServerLevel level, BlockPos pos) {
        FloodPlain floods = WaterData.get(level).floods;
        return floods.holds(pos) || floods.holds(pos.above());
    }

    /** 一个区块开始被淹（begun）、水退完各说一次：水最深几层，淹了多少秒。没有人在场的区块不铺水，也就不说。 */
    @FunctionalInterface
    public interface FloodListener {
        void flood(ServerLevel level, ChunkPos chunk, boolean begun, int deepest, long seconds);
    }

    private static final List<FloodListener> FLOOD_LISTENERS = new java.util.concurrent.CopyOnWriteArrayList<>();

    public static void registerFlood(FloodListener listener) {
        FLOOD_LISTENERS.add(listener);
    }

    static void tellFlood(ServerLevel level, ChunkPos chunk, boolean begun, int deepest, long seconds) {
        for (FloodListener listener : FLOOD_LISTENERS) listener.flood(level, chunk, begun, deepest, seconds);
    }

    /**
     * 照现在的雨看 pos 附近的河往后怎么走：stage 同 {@link #stage}；change 是每分钟涨几格；seconds 是多少秒以后漫岸，
     * 已经漫了是 0，往后半个钟头里漫不了是正无穷；highest 是这一路最高到哪里。附近没有河返回 null。
     */
    public record Outlook(double stage, double change, double seconds, double highest) {}

    public static Outlook outlook(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        double stage = stage(level, pos);
        if (Double.isNaN(stage)) return null;
        FloodPlain.Sheet flood = data.floods.at(pos);
        long reach = flood != null ? flood.reach : data.rivers.reachAt(pos);
        double mean = data.rivers.meanMb(reach), lag = com.trtr.process.Floods.lagSeconds(mean);
        boolean sea = data.rivers.ground(reach) == Drainage.Ground.SEA, laid = data.rivers.laidAt(pos);
        // What people upstream take out and let go is taken to go on as it does now.
        double taken = sea || laid ? 0 : data.rivers.naturalMb(reach) - data.ledger.flow(reach, WaterLedger.NOWHERE, level.getGameTime());
        double rain = WaterEvents.rain(level), highest = stage, next = stage, over = stage >= 0 ? 0 : Double.POSITIVE_INFINITY;
        com.trtr.process.Floods storm = data.rivers.storm;
        for (int ahead = 10; ahead <= LOOKS_AHEAD; ahead += 10) {
            storm = storm.ahead(rain, 10);
            double then = sea ? Tides.level(level.getDayTime() + ahead * 20L) + Tides.surge(storm.wet(0)) - Tides.SHORE
                    : laid ? stage : com.trtr.process.Floods.stage((mean * data.rivers.season * storm.times(lag) - taken) / mean);
            if (ahead == 60) next = then;
            if (over == Double.POSITIVE_INFINITY && then >= 0) over = ahead;
            highest = Math.max(highest, then);
        }
        return new Outlook(stage, next - stage, over, highest);
    }

    /** 照眼下的雨，pos 附近的水还有多少秒漫岸。已经漫了是 0；半个钟头里不会漫、附近没有河，是正无穷。 */
    public static double floodIn(ServerLevel level, BlockPos pos) {
        Outlook outlook = outlook(level, pos);
        return outlook == null ? Double.POSITIVE_INFINITY : outlook.seconds();
    }

    /** 往后看这么多秒。再往后，雨停不停谁也说不准。 */
    private static final int LOOKS_AHEAD = 1800;

    /** pos 处河水往哪边流（单位向量的 x、z，可以是斜的）；不是河返回 null。 */
    public static int[] direction(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        long next = body == null || body.kind != Kind.RIVER ? WaterLedger.NOWHERE : data.rivers.next(body.cell);
        return next == WaterLedger.NOWHERE ? null
                : new int[] {ChunkPos.getX(next) - ChunkPos.getX(body.cell), ChunkPos.getZ(next) - ChunkPos.getZ(body.cell)};
    }

    /** (x, z) 那里的水会不会流过 pos 旁边的河。还没勘察好时返回 false。上下游只有这一种说法。 */
    public static boolean upstream(ServerLevel level, int x, int z, BlockPos pos) {
        WaterData data = WaterData.get(level);
        long from = ChunkPos.asLong(x >> 4, z >> 4);
        long to = data.rivers.reach(Standing.cellOf(pos));
        data.rivers.survey(x >> 4, z >> 4);
        return data.ledger.upstream(from, to);
    }

    // ---- 地下水

    /**
     * 挖出来的坑道（mineworks.MineDrainage）：岩面渗出来多少水、放在哪里都由它管。这里的泵抽它渗出来的，抽走多少告诉它。
     */
    public interface Seep {
        /** 每秒渗进来多少，mB。 */
        double rate();

        /** 渗出来了、还没聚成一格的水，mB。 */
        double waiting();

        /** 刚被取走 total，其中 fromWaiting 是还没聚成格的。 */
        void taken(double fromWaiting, double total);
    }

    /** 谁管着 pos 那一格坑道；没有返回 null。 */
    @FunctionalInterface
    public interface Seeps {
        Seep at(ServerLevel level, BlockPos pos);
    }

    private static Seeps seeps = (level, pos) -> null;

    public static void registerSeeps(Seeps provider) {
        seeps = provider;
    }

    static Seep seepAt(ServerLevel level, BlockPos pos) {
        return seeps.at(level, pos);
    }

    /** pos 那里此刻的地下水面，方块坐标的高度；附近抽得多就比天然的低。没有地下水的维度是负无穷。 */
    public static double table(ServerLevel level, BlockPos pos) {
        return WaterData.get(level).ground.table(pos);
    }

    /** 没人抽水时的地下水面。 */
    public static double naturalTable(ServerLevel level, BlockPos pos) {
        return WaterData.get(level).ground.natural(pos);
    }

    /** 天然的土和石头：地下水渗得过来。 */
    public static boolean porous(net.minecraft.world.level.block.state.BlockState state) {
        return Groundwater.porous(state);
    }

    /** rock 那格土石的一面，坑里的水面每比地下水面低一米，每秒渗出来多少 mB；砌的、铺的、不透水的是 0。 */
    public static double seepage(ServerLevel level, BlockPos rock) {
        return WaterData.get(level).ground.face(rock, level.getBlockState(rock));
    }

    /** 从 pos 底下的地里抽走 milliBuckets（负数是渗回去）：那一带的地下水面降下去，雨和附近的河慢慢补它。 */
    public static void drain(ServerLevel level, BlockPos pos, double milliBuckets) {
        WaterData data = WaterData.get(level);
        data.ground.aquifer.take(Standing.cellOf(pos), milliBuckets);
        data.setDirty();
    }

    /**
     * 坑道里渗出来的水聚到 lowest 一带，一格一格往上涨，最高涨到 top 那一层；涨到能流出去的地方，多的就流走。
     * 返回正数是涨了这么多 mB（整格的），负数是流走了这么多，0 是满了，或者还不够一格。
     */
    public static double flood(ServerLevel level, BlockPos lowest, int top, double milliBuckets, double seconds) {
        WaterData data = WaterData.get(level);
        Basin pit = Standing.pit(level, data, lowest, top);
        if (pit.free().isEmpty()) {
            if (pit.over() == Where.CLOSED) return 0;
            data.ledger.use(~lowest.asLong(), pit.reach(), -milliBuckets / seconds, level.getGameTime());
            return -milliBuckets;
        }
        return milliBuckets - Standing.fill(level, pit, milliBuckets);
    }

    /** lowest 一带的坑道涨不起水来：水一路流得出去。 */
    public static boolean runsOut(ServerLevel level, BlockPos lowest, int top) {
        Basin pit = Standing.pit(level, WaterData.get(level), lowest, top);
        return pit.free().isEmpty() && pit.over() != Where.CLOSED;
    }

    /** 没人在场时照旧抽上来、流出去的水，每秒 rate mB，回到 pos 一带的河里。 */
    public static void giveBack(ServerLevel level, BlockPos pos, double rate) {
        WaterData.get(level).ledger.use(~pos.asLong(), Standing.cellOf(pos), -rate, level.getGameTime());
    }

    /** 井里的水被抽下去以后，涨回原来的高度要几秒；本来就满着是 0，涨不回去是无穷大，不靠地下水的是 NaN。 */
    public static double refillSeconds(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null || body.kind != Kind.POND || body.pond.yield <= 0) return Double.NaN;
        double table = table(level, pos);
        double high = body.top + 1 + Math.ceil(body.pond.missing / (double) Math.max(1, body.columns));
        return com.trtr.process.Aquifer.refillSeconds(body.pond.yield, body.columns, body.top + 1, Math.min(high, table - 0.1), table);
    }

    // ---- 水位和落差

    /**
     * pos 那片水的水面比海面高多少，格。原版把所有的河都画在海平面上，河一路往下降的那一份由水系补上，
     * 所以同样看着是 62 格高的两段河水，上游的那一段高一些：引水式水轮机要的就是这个差。
     */
    public static double surface(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return pos.getY() + datum(level, pos);
        if (body.kind != Kind.POND) {
            int sheet = data.rivers.laidAt(body.touched) ? data.rivers.laidSurface(body.touched) : level.getSeaLevel();
            if (data.dams.over(level, body.touched) != null) {
                // Behind a dam the water stands as high as it is seen to stand.
                BlockPos.MutableBlockPos top = body.touched.mutable();
                while (Standing.isWater(level, top)) top.move(Direction.UP);
                sheet = top.getY();
            }
            if (body.kind == Kind.SEA) return sheet + tide(level);
            double river = data.rivers.rise(body.cell);
            if (data.dams.over(level, body.touched) != null) return sheet + river;
            river += Math.max(0, FloodPlain.stage(level, data, body.cell));
            return sheet + (tidal(level, data, body) ? Math.max(river, tide(level)) : river);
        }
        return body.top + 1 + datum(level, pos);
    }

    /**
     * 从 pos 取水时，水平均在多高的地方离开（同 {@link #surface} 一样算海拔）。河和海取多少都是那个水面；池子的水一层一层少，
     * 取走的那一层平均比水面低半格。差这半格不算，就能把水在两个小池子之间倒来倒去，倒出功来。
     */
    public static double leaves(ServerLevel level, BlockPos pos) {
        return surface(level, pos) - (layered(level, pos) ? 0.5 : 0);
    }

    /** 往 pos 那片水里放水时，水平均落在多高的地方：池子是下一格要填的那一层的正中。 */
    public static double lands(ServerLevel level, BlockPos pos) {
        if (!layered(level, pos)) return surface(level, pos);
        WaterData data = WaterData.get(level);
        Basin basin = Standing.basin(level, data, over(level, pos));
        return basin.over() != Where.CLOSED || basin.free().isEmpty() ? surface(level, pos) + 0.5
                : basin.free().getLast().getY() + 0.5 + datum(level, pos);
    }

    /** pos 的水是一层一层涨落的：池子、水库。有泉水顶着的池子和河、海不落。 */
    private static boolean layered(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        Body body = Standing.find(level, data, pos);
        if (body == null) return false;
        return body.kind == Kind.POND ? body.pond.inflow <= 0 : data.dams.over(level, body.touched) != null;
    }

    /** 这一带的地面要加上多少才是真的海拔：附近那段河画在海平面上，真的却要高这么多。 */
    public static double datum(ServerLevel level, BlockPos pos) {
        WaterData data = WaterData.get(level);
        long cell = Standing.cellOf(pos);
        return data.rivers.rise(data.rivers.reach(cell));
    }

    /** 从 from 到 to 要提高几格（负数是往下）。泵按它要功率。 */
    public static double lift(Level level, BlockPos from, BlockPos to) {
        double visible = to.getY() - from.getY();
        return level instanceof ServerLevel server ? visible + datum(server, to) - datum(server, from) : visible;
    }

    // ---- 咸淡和冰

    /** 海和海滩的水是海水，别处是淡水。 */
    public static boolean salty(Level level, BlockPos pos) {
        var biome = level.getBiome(pos);
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
    }

    /** 敞着的水面封冻了：那里在结冰，头上又没有遮挡。井下和盖着的水不冻。 */
    public static boolean frozen(Level level, BlockPos water) {
        return Climate.isFreezing(level, water) && level.canSeeSky(water.above());
    }

    // ---- 水里有什么（污染、水质）

    /** 这一格（区块）的水里有什么，见 {@link WaterLedger.Reading}。 */
    public static WaterLedger.Reading read(ServerLevel level, ChunkPos chunk) {
        WaterData data = WaterData.get(level);
        if (data.ledger.cells().isEmpty() && data.pools.cells().isEmpty()) return CLEAN;
        long cell = chunk.toLong();
        long reach = data.rivers.reach(cell);
        long now = level.getGameTime();
        WaterLedger.Reading here = data.ledger.read(cell, now);
        for (long pool : pools(data, chunk)) {
            WaterLedger.Reading pond = data.pools.read(pool, now);
            here = new WaterLedger.Reading(here.dissolved().plusAll(pond.dissolved()), here.solids().plusAll(pond.solids()),
                    here.nutrients() + pond.nutrients(), Math.max(here.warmerK(), pond.warmerK()));
        }
        if (reach == cell) return here;
        // The bank and the main stream are the same water.
        WaterLedger.Reading stream = data.ledger.read(reach, now);
        return new WaterLedger.Reading(here.dissolved().plusAll(stream.dissolved()), here.solids().plusAll(stream.solids()),
                here.nutrients() + stream.nutrients(), here.warmerK() + stream.warmerK());
    }

    private static final WaterLedger.Reading CLEAN = new WaterLedger.Reading(Mixture.empty(com.trtr.chem.Heat.AMBIENT_K),
            Mixture.empty(com.trtr.chem.Heat.AMBIENT_K), 0, 0);

    /** 这个区块里记过东西的死水。 */
    private static long[] pools(WaterData data, ChunkPos chunk) {
        return data.pools.cells().keySet().stream().mapToLong(Long::longValue)
                .filter(key -> BlockPos.getX(key) >> 4 == chunk.x && BlockPos.getZ(key) >> 4 == chunk.z).toArray();
    }

    /** 倒进来的东西没有水（泥、渣、酸雨、肥分）：溶着的、不溶的分开给。 */
    public static void foul(ServerLevel level, BlockPos pos, Mixture dissolved, Mixture solids, double nutrients) {
        WaterData data = WaterData.get(level);
        long cell = Standing.cellOf(pos);
        Body body = Standing.find(level, data, pos);
        Solution what = Solution.of(0, dissolved, solids, Atmosphere.waterK(level, pos));
        if (body != null && body.kind == Kind.POND) data.pools.put(body.pond.key, what, nutrients, 0, true, level.getGameTime());
        else data.ledger.put(body == null ? cell : body.cell, what, nutrients, 0, false, level.getGameTime());
        data.setDirty();
    }

    /** 治理：见 {@link WaterLedger#remove}。 */
    public static double cleanse(ServerLevel level, ChunkPos chunk, java.util.function.Predicate<com.trtr.chem.Substance> which,
            java.util.function.ToDoubleBiFunction<Mixture, Mixture> units, double amount) {
        WaterData data = WaterData.get(level);
        long cell = chunk.toLong();
        long reach = data.rivers.reach(cell);
        long now = level.getGameTime();
        double removed = data.ledger.remove(cell, which, units, amount, now);
        for (long pool : pools(data, chunk)) {
            if (removed < amount) removed += data.pools.remove(pool, which, units, amount - removed, now);
        }
        if (reach != cell && removed < amount) removed += data.ledger.remove(reach, which, units, amount - removed, now);
        if (removed > 0) data.setDirty();
        return removed;
    }

    /** 忘掉一格里的脏东西；让它多过几天（命令、测试）。 */
    public static void clear(ServerLevel level, ChunkPos chunk) {
        WaterData data = WaterData.get(level);
        data.ledger.clear(chunk.toLong());
        for (long pool : pools(data, chunk)) data.pools.clear(pool);
        data.setDirty();
    }

    public static void age(ServerLevel level, ChunkPos chunk, double days) {
        WaterData data = WaterData.get(level);
        data.ledger.age(chunk.toLong(), (long) (days * 24000), level.getGameTime());
        for (long pool : pools(data, chunk)) data.pools.age(pool, (long) (days * 24000), level.getGameTime());
    }

    // ---- 布置（测试、展览馆）

    /** 改了水槽、不想等几秒：重新看各处的水。 */
    public static void recheck(Level level) {
        if (level instanceof ServerLevel server) Standing.recheck(server);
    }

    /** 在 source 那格水上登记一眼泉，每秒涌出 milliBuckets；0 是封掉。 */
    public static void openSpring(ServerLevel level, BlockPos source, double milliBuckets) {
        WaterData data = WaterData.get(level);
        if (milliBuckets > 0) data.springs.put(source.asLong(), milliBuckets); else data.springs.remove(source.asLong());
        data.ponds.remove(source.asLong());
        data.setDirty();
        Standing.recheck(level);
    }

    /** 把 box 里的水当作海（测试、展览）。不存盘。 */
    public static void laySea(ServerLevel level, BoundingBox box, ChunkPos at) {
        WaterData data = WaterData.get(level);
        data.rivers.laySea(box, at.toLong());
        grow(data);
        recheck(level);
    }

    /** 这个区块底下的地下水面定在 height（方块坐标）；NaN 是恢复天然的。不存盘。 */
    public static void layTable(ServerLevel level, ChunkPos chunk, double height) {
        WaterData.get(level).ground.lay(chunk, height);
        Standing.recheck(level);
    }

    /** box 里的水当作一段河，在 at 那一格；河从 cells 的第一格流到最后一格，每格低 drop 米，流量 flowMb。不存盘。 */
    public static void layRiver(ServerLevel level, BoundingBox box, ChunkPos at, List<ChunkPos> cells, double flowMb, double drop) {
        WaterData data = WaterData.get(level);
        data.rivers.lay(box, at.toLong(), cells.stream().map(ChunkPos::toLong).toList(), flowMb, drop);
        grow(data);
        Standing.recheck(level);
    }

    public static void unlayRiver(ServerLevel level, BoundingBox box) {
        WaterData data = WaterData.get(level);
        data.rivers.unlay(box);
        grow(data);
        Standing.recheck(level);
    }

    static void grow(WaterData data) {
        if (data.rivers.takeGrew()) data.ledger.networkGrew();
    }

    private Waters() {}
}
