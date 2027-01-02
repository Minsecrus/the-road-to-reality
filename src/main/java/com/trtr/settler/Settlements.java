package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.trtr.TRTR;
import com.trtr.civ.CivModule;
import com.trtr.civ.Civilization;
import com.trtr.process.SettlerRules;
import com.trtr.process.TownRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 聚落的运转（docs/021 三）：营火广场的识别、每日结算（口粮、需求、满意度、离开）、
 * 每 5 日一次的移民判定、行商到访。移民和行商都受规则 {@code trtrSettlers} 管。
 *
 * <p><b>没加载的日子</b>：聚落所在区块没加载时不结算；重新加载、居民也都进了世界以后，把落下的每一天补上
 * （{@link #catchUp}，最多 {@link SettlerRules#MAX_CATCH_UP_DAYS} 天）。没人能干活，所以什么也不产出，仓库照吃照用；
 * 东西用完了大家只是过得差，没有人在主人不在时离开。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Settlements {
    private static final int CHECK_INTERVAL = 100;
    /** 两个聚落的中心至少隔这么远。 */
    public static final int MIN_SPACING = 2 * Settlement.DEFAULT_RADIUS;
    private static final int BED_HEIGHT = 8;

    public static boolean enabled(ServerLevel level) {
        return CivModule.settlersRule() == null || level.getGameRules().getBoolean(CivModule.settlersRule());
    }

    public static long day(ServerLevel level) {
        return level.getDayTime() / 24000L;
    }

    /** 聚落适用的文明等级：主人在线时按他所在的范围，否则按全服。 */
    public static int civLevel(ServerLevel level, Settlement settlement) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(settlement.owner());
        return owner != null ? Civilization.level(owner) : Civilization.level(level);
    }

    /** 中心周围 radius 格内带顶的床位（床头）。带顶 = 床的正上方有挡住雨的方块。 */
    public static List<BlockPos> beds(ServerLevel level, BlockPos center, int radius) {
        List<BlockPos> beds = new ArrayList<>();
        int height = Math.min(radius, BED_HEIGHT);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD
                    && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 1) {
                beds.add(pos.immutable());
            }
        }
        return beds;
    }

    public static boolean isLitCampfire(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.is(BlockTags.CAMPFIRES) && state.getValue(CampfireBlock.LIT);
    }

    /** 营火广场：一个燃着的篝火，周围 8 格内有 ≥ 3 个带顶的床位。 */
    public static boolean isPlaza(ServerLevel level, BlockPos center) {
        return isLitCampfire(level, center)
                && beds(level, center, SettlerRules.PLAZA_RADIUS).size() >= SettlerRules.PLAZA_MIN_BEDS;
    }

    /** 以这个篝火为中心建立聚落，并把范围内已有的仓库旗挂上。 */
    public static Settlement found(ServerLevel level, BlockPos center, UUID owner) {
        SettlementData data = SettlementData.get(level);
        Settlement settlement = data.create(center, owner, day(level));
        int radius = settlement.radius();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -BED_HEIGHT, -radius), center.offset(radius, BED_HEIGHT, radius))) {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(SettlerModule.STORAGE_FLAG.get())) {
                data.claimStorage(pos, data.at(pos)); // a site store of somebody else may have stood here
            }
        }
        return settlement;
    }

    /** 已加载的居民。 */
    public static List<SettlerEntity> residents(ServerLevel level, Settlement settlement) {
        List<SettlerEntity> residents = new ArrayList<>();
        for (UUID id : settlement.residents()) {
            if (level.getEntity(id) instanceof SettlerEntity settler && settler.isAlive()) residents.add(settler);
        }
        return residents;
    }

    public static double meanSatisfaction(ServerLevel level, Settlement settlement) {
        List<SettlerEntity> residents = residents(level, settlement);
        return residents.isEmpty() ? SettlerRules.NEUTRAL_SATISFACTION
                : residents.stream().mapToInt(SettlerEntity::satisfaction).average().orElse(SettlerRules.NEUTRAL_SATISFACTION);
    }

    public static int emptyBeds(ServerLevel level, Settlement settlement) {
        return beds(level, settlement.center(), settlement.radius()).size() - settlement.population() + Watches.bunkedOut(settlement);
    }

    /** 此刻的吸引力（docs/021 到来）。 */
    public static double attraction(ServerLevel level, Settlement settlement) {
        return SettlerRules.attraction(emptyBeds(level, settlement), settlement.rationDays(level),
                meanSatisfaction(level, settlement), pollutionIndex(level, settlement));
    }

    /** 吸引力公式里的"污染"：聚落中心所在区块最重的一项污染的严重度，0～100（环境模块 PollutionRules 的四项严重度）。 */
    public static double pollutionIndex(ServerLevel level, Settlement settlement) {
        if (!com.trtr.environment.Pollution.enabled(level)) return 0;
        var load = com.trtr.environment.Pollution.at(level, settlement.center());
        double worst = Math.max(Math.max(com.trtr.process.PollutionRules.acidSeverity(load), com.trtr.process.PollutionRules.dustSeverity(load)),
                Math.max(com.trtr.process.PollutionRules.waterSeverity(load), com.trtr.process.PollutionRules.algaeSeverity(load)));
        return 100 * Math.max(0, Math.min(1, worst));
    }

    // ---- 每日

    /**
     * 一天的结算：每个（已加载的）居民吃一份口粮，按需求表算满意度，该走的走。
     */
    private static void dailyUpdate(ServerLevel level, Settlement settlement, long day) {
        settleResidents(level, settlement, Facilities.survey(level, settlement), day, null);
        settlement.setApart(0, 0); // the owner is about, or the place runs without him: nothing to report on his return
        Growth.daily(level, settlement);
        Towns.link(level, settlement);
        settlement.endDay();
    }

    /** 主人不在的那些天里发生的事，回来时用一条消息告诉他。 */
    private static final class Absence {
        int rations;
        int hungryDays;
        int unsaltedDays;
        int wages;
        int arrived;
        int ill;
        boolean wouldLeave;
        boolean trader;
    }

    /**
     * 居民过的一天。away 不为空是在补主人不在的一天：没有人离开，事情记进 away，不一件件说。
     * 这一天已经单独算过的（{@link #settleAlone}）跳过。
     */
    private static void settleResidents(ServerLevel level, Settlement settlement, Facilities.Survey survey, long day,
            @org.jetbrains.annotations.Nullable Absence away) {
        int civ = civLevel(level, settlement);
        int bedCount = survey.beds();
        List<SettlerEntity> present = residents(level, settlement);
        boolean infirmary = survey.infirmary();
        Growth.Household household = Growth.household(level, settlement, survey, present.size());
        boolean waged = settlement.marketOpen();
        Store store = settlement.store(level);
        boolean meat = meatShare(level, store) >= SettlerRules.MEAT_SHARE;
        int foodKinds = settlement.foodKinds(level);
        boolean clothing = store.has(stack -> stack.is(SettlerModule.CLOTHING));
        boolean pottery = store.has(stack -> stack.is(SettlerModule.POTTERY));
        // 污染（docs/021 需求表，−20）：聚落中心所在区块的污染量过了任何一项的起点（环境模块 Pollution.at）。
        boolean polluted = com.trtr.environment.Pollution.enabled(level)
                && !com.trtr.environment.Pollution.at(level, settlement.center()).clean();
        int index = 0;
        int ill = 0;
        int hungry = 0;
        int settled = 0;
        boolean unsalted = false;
        boolean attended = attended(level, settlement);
        // Water by the pail (Amenities): who has not been to the well gets his from what the others bring; the well may have less than that.
        Amenities places = Amenities.of(level, settlement);
        boolean springs = !places.water().isEmpty();
        int waiting = springs ? (int) present.stream().filter(resident -> resident.settledDay() < day && !resident.drankOn(day - 1)).count() : 0;
        int served = waiting == 0 ? 0 : (int) Math.round(places.fetch(level, waiting * TownRules.WATER_MB) / TownRules.WATER_MB);
        boolean freezing = !household.warm() && com.trtr.fluid.Atmosphere.meanK(level, settlement.center()) < TownRules.COLD_SICK_K;
        boolean soapDay = Growth.wash(level, settlement, present.size(), survey.water() || springs);
        int parched = 0;
        // A candle out of the store, or a lamp by the beds.
        boolean lit = household.lit() || survey.beds() > 0 && 2 * survey.litBeds() >= survey.beds();
        // Books are read in the evening: by no light, not at all.
        java.util.Set<String> taught = away == null && survey.school() && lit
                ? ScribeBooks.taught(level, settlement) : java.util.Set.of();
        if (away != null) away.wouldLeave = false; // only how things stand on the last day counts
        for (SettlerEntity resident : present) {
            boolean out = Watches.bunkedOut(settlement, resident);
            if (resident.settledDay() >= day) {
                if (!out) index++;
                continue;
            }
            settled++;
            // 井水（docs/021 水井）：脏水每天放倒一部分人，汞一天天攒着。打肥皂洗手（life.Soapworks.Hygiene）让水媒传病减半。
            if (soapDay) resident.wash(level);
            int foulShare = com.trtr.life.Soapworks.Hygiene.clean(resident.germs())
                    ? 2 * SettlerRules.FOUL_WATER_SHARE : SettlerRules.FOUL_WATER_SHARE;
            boolean sick = resident.drinkWell(level, survey.foulWater() && (index + day) % foulShare == 0,
                    survey.mercury(), away != null);
            // 脏了的地方也一样：烟尘、酸雨每天放倒一部分人，不是所有人一起倒下。
            if (polluted && !sick && (index + day) % SettlerRules.FOUL_AIR_SHARE == 0) resident.fallIll();
            boolean brought = springs && !resident.drankOn(day - 1) && served-- > 0;
            if (brought) resident.drink(day - 1);
            // Who never had water of this place gets it from somewhere outside, as ever: it is the well giving out that leaves people dry.
            boolean dry = springs && resident.hasDrunk() && !resident.drankOn(day - 1);
            if (dry) parched++;
            if (!sick && (dry && (index + day) % TownRules.DRY_SICK_SHARE == 0 || freezing && (index + day) % TownRules.COLD_SICK_SHARE == 0)) {
                resident.fallIll();
                sick = true;
            }
            if (sick) ill++;
            boolean fed = settlement.eatRation(level, day);
            if (!fed) hungry++;
            boolean door = out || index < survey.homes();
            boolean housed = out || index++ < bedCount;
            boolean salt = meat || takeSalt(level, settlement);
            boolean paid = !waged || Coins.payWage(level, settlement, civ);
            SettlerRules.Needs needs = new SettlerRules.Needs(fed, housed, salt, foodKinds, clothing, pottery,
                    polluted || resident.poisonedToday(), resident.attackedToday(), door, survey.water(),
                    survey.safe(), household.market(), household.choice(), household.warm());
            if (resident.profession() != null && taught.contains(resident.profession().id())) resident.study();
            int hardship = (lit ? 0 : TownRules.DARK_PENALTY) + (dry ? TownRules.DRY_PENALTY : 0);
            boolean leaving = resident.endDay(needs, settlement.moralePenalty() + hardship, paid, infirmary);
            leaving |= resident.night(!household.warm(), !lit, dry) && away == null;
            resident.settled(day, housed);
            if (away != null) {
                away.wouldLeave |= resident.holdOut();
                unsalted |= !salt;
                if (paid && waged) away.wages++;
            } else if (leaving) {
                if (attended) leave(level, settlement, resident);
                else resident.holdOut();
            }
        }
        // Somebody lay ill this night and the infirmary did not count: say what it wants, or nobody will know why he mends so slowly.
        if (away == null && !infirmary && present.stream().anyMatch(resident -> resident.offWorkDays() > 0)) {
            survey.idle().stream().filter(sign -> level.getBlockState(sign).is(SettlerModule.INFIRMARY_SIGN.get())).findFirst()
                    .ifPresent(sign -> notify(level, settlement, Facilities.explain(level, sign)));
        }
        if (away != null) {
            away.rations += settled - hungry;
            away.ill += ill;
            if (hungry > 0) away.hungryDays++;
            if (unsalted) away.unsaltedDays++;
        } else if (parched > 0 && day - settlement.waterWarnedDay >= SettlerRules.WATER_WARNING_DAYS) {
            settlement.waterWarnedDay = day;
            notify(level, settlement, Component.translatable("message.trtr.water_short", parched));
        } else if (survey.badWell() != null && ill > 0 && day - settlement.waterWarnedDay >= SettlerRules.WATER_WARNING_DAYS) {
            settlement.waterWarnedDay = day;
            BlockPos well = survey.badWell();
            notify(level, settlement, Component.translatable(level.getBlockEntity(well) instanceof com.trtr.town.StandpipeBlockEntity ? "message.trtr.water_foul_tap" : survey.foulWater() ? "message.trtr.water_foul" : "message.trtr.water_mercury",
                    well.getX(), well.getZ(), ill));
        }
    }

    /** 有人在这里：玩家在近旁，或者这里被强制加载。没有人的时候（值班让聚落照常过日子）谁也不走，主人来不及应对。 */
    private static boolean attended(ServerLevel level, Settlement settlement) {
        ChunkPos at = new ChunkPos(settlement.center());
        if (level.getForcedChunks().contains(at.toLong())) return true;
        int near = Math.max(2, level.getServer().getPlayerList().getSimulationDistance());
        return level.players().stream().anyMatch(player -> !player.isSpectator() && player.chunkPosition().getChessboardDistance(at) <= near);
    }

    /**
     * 聚落停着、他却醒着（值班的，守在厂里干活的）：他自己的日子单独算到 day，一天一份口粮、一份盐、一份工钱，照样从仓库出，
     * 要等仓库加载好了再调用。聚落以后补算时跳过他算过的日子。和补算一样，没人离开。
     * 今天算过了、只是没吃上饭或没领到钱的，再试一次。
     */
    static void settleAlone(ServerLevel level, Settlement settlement, SettlerEntity settler, long day) {
        int civ = civLevel(level, settlement);
        try (var once = settlement.openStore(level)) {
            if (settler.settledDay() >= day) {
                settler.makeGood(level, settlement);
                return;
            }
            boolean housed = Watches.bunkedOut(settlement, settler) || settler.housed();
            boolean waged = settlement.marketOpen();
            long last = settler.neverSettled() ? settlement.lastDay() : settler.settledDay();
            for (long at = Math.max(last, day - SettlerRules.MAX_CATCH_UP_DAYS) + 1; at <= day; at++) {
                boolean fed = settlement.eatRation(level, at);
                Store store = settlement.store(level);
                boolean salt = meatShare(level, store) >= SettlerRules.MEAT_SHARE || takeSalt(level, settlement);
                boolean paid = !waged || Coins.payWage(level, settlement, civ);
                // Out here nobody asks about the market or the lamps at home; what he eats, wears and breathes counts as ever.
                // He keeps warm by the fire he works at.
                settler.endDay(new SettlerRules.Needs(fed, housed, salt, settlement.foodKinds(level),
                        store.has(stack -> stack.is(SettlerModule.CLOTHING)), store.has(stack -> stack.is(SettlerModule.POTTERY)),
                        settler.poisonedToday(), settler.attackedToday(), true, true, false, false, false, true), settlement.moralePenalty(), paid);
                settler.holdOut();
                settlement.setApart(settlement.rationsApart() + (fed ? 1 : 0),
                        settlement.wagesApart() + (paid && waged ? 1 : 0));
            }
            settler.settled(day, housed);
        }
    }

    // ---- 补上没加载的日子

    /**
     * 聚落的地面、仓库和住在上面的人都在走动了没有：有玩家在，或者整个在一处值班管的那一片里。居民是实体，比篝火那个区块晚到；
     * 只有一角在走动就结算，粮仓会当成空的，停着的人也不会饿。没到齐就先欠着，等有人真的走进来再一起补。
     */
    public static boolean running(ServerLevel level, Settlement settlement) {
        BlockPos center = settlement.center();
        int radius = settlement.radius();
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                if (!level.isPositionEntityTicking(new BlockPos(x << 4, 0, z << 4))) return false;
            }
        }
        return true;
    }

    /**
     * 到了新的一天（day）：平常结算一天；落下好几天（区块没加载，或一次跳过了几天）就都补上。平时由 {@link #onLevelTick} 调用。
     */
    public static void newDay(ServerLevel level, Settlement settlement, long day) {
        long missed = day - settlement.lastDay();
        if (missed <= 0) return;
        if (missed > 1) {
            catchUp(level, settlement, day);
            return;
        }
        settlement.setLastDay(day);
        dailyUpdate(level, settlement, day);
        if (day - settlement.lastArrivalDay() >= SettlerRules.ARRIVAL_INTERVAL_DAYS) {
            settlement.setLastArrivalDay(day);
            arrivalCheck(level, settlement);
        }
        if (traderCalls(level, settlement, day)) {
            notify(level, settlement, Component.translatable("message.trtr.trader_arrived"));
        }
    }

    private static boolean traderCalls(ServerLevel level, Settlement settlement, long day) {
        if (!traderDue(level, settlement, day)) return false;
        settlement.setLastTraderDay(day);
        Town by = settlement.neighbour(); // he comes by way of the town, and has heard there of one more beyond it
        if (by != null) {
            boolean first = settlement.news(by).isEmpty();
            Towns.bringNews(level, settlement, by);
            if (first) Towns.tell(level, settlement, by).forEach(line -> notify(level, settlement, line));
            else Towns.hear(level, settlement, by, 1);
        }
        spawnTrader(level, settlement, edge(level, settlement));
        return true;
    }

    /**
     * 一天一天补上：吃口粮、用盐、发工钱、集市买卖、养伤、满意度，每 {@link SettlerRules#ARRIVAL_INTERVAL_DAYS} 天看一次有没有人来
     * （前一天有人饿着就没人来）；行商只留最近的一位。没有产出：田里、窑里那些天都没走，白给东西不公道；
     * 反过来断粮也不是居民的错，所以谁也不走，只停在差一天离开的地方，主人回来还有一个白天可以补救。
     * 超过 {@link SettlerRules#MAX_CATCH_UP_DAYS} 天的不补。最后用一条消息告诉主人。
     */
    private static void catchUp(ServerLevel level, Settlement settlement, long day) {
        long missed = day - settlement.lastDay();
        int days = (int) Math.min(missed, SettlerRules.MAX_CATCH_UP_DAYS);
        Absence away = new Absence();
        away.rations = settlement.rationsApart();
        away.wages = settlement.wagesApart();
        settlement.setApart(0, 0);
        boolean anyone = settlement.population() > 0;
        Facilities.Survey survey = Facilities.survey(level, settlement); // nothing was built while nobody was there
        try (var once = settlement.openStore(level)) {
            for (long at = day - days + 1; at <= day; at++) {
                settlement.setLastDay(at);
                int hungryBefore = away.hungryDays;
                settleResidents(level, settlement, survey, at, away);
                settlement.endDay();
                if (at - settlement.lastArrivalDay() >= SettlerRules.ARRIVAL_INTERVAL_DAYS) {
                    settlement.setLastArrivalDay(at);
                    if (away.hungryDays == hungryBefore) away.arrived += arrive(level, settlement);
                }
            }
        }
        Growth.daily(level, settlement);
        Towns.link(level, settlement);
        away.trader = traderCalls(level, settlement, day);
        if (anyone || away.arrived > 0) notify(level, settlement, report(missed, days, away));
    }

    private static Component report(long missed, int days, Absence away) {
        var text = Component.translatable("message.trtr.away", missed, away.rations);
        if (missed > days) text.append(Component.translatable("message.trtr.away.capped", days));
        if (away.wages > 0) text.append(Component.translatable("message.trtr.away.paid", away.wages));
        if (away.arrived > 0) text.append(Component.translatable("message.trtr.away.arrived", away.arrived));
        if (away.ill > 0) text.append(Component.translatable("message.trtr.away.ill", away.ill));
        if (away.unsaltedDays > 0) text.append(Component.translatable("message.trtr.away.unsalted", away.unsaltedDays));
        if (away.hungryDays > 0) text.append(Component.translatable("message.trtr.away.hungry", away.hungryDays));
        if (away.wouldLeave) text.append(Component.translatable("message.trtr.away.leaving"));
        if (away.trader) text.append(Component.translatable("message.trtr.away.trader"));
        return text;
    }

    /** 粮仓里的饱食度有几成来自肉、鱼、奶、蛋；没有吃的是 0。 */
    private static double meatShare(ServerLevel level, Store store) {
        double all = 0, meat = 0;
        for (ItemStack stack : store.stacks().toList()) {
            double food = com.trtr.life.Perishables.spoiled(stack, level) ? 0 : Store.nutrition(stack) * stack.getCount();
            all += food;
            if (stack.is(MEAT)) meat += food;
        }
        return all <= 0 ? 0 : meat / all;
    }

    private static final net.minecraft.tags.TagKey<Item> MEAT = Uses.tag("settler/meat");

    /** 每 10 人·日一份盐：欠到一份时去仓库取，取不到就算缺盐。 */
    private static boolean takeSalt(ServerLevel level, Settlement settlement) {
        double debt = settlement.saltDebt() + SettlerRules.SALT_PER_PERSON_DAY;
        boolean enough = true;
        if (debt >= 1 - 1e-9) {
            if (settlement.store(level).take(stack -> stack.is(SettlerModule.SALT), 1).isEmpty()) {
                enough = false;
                debt = 1;
            } else {
                debt -= 1;
            }
        }
        settlement.setSaltDebt(debt);
        return enough;
    }

    private static void leave(ServerLevel level, Settlement settlement, SettlerEntity resident) {
        String reason = resident.hungryDays() >= SettlerRules.STARVE_DAYS ? "settler_left_hungry" : resident.thirsty() ? "settler_left_thirsty" : "settler_left_unhappy";
        notify(level, settlement, Component.translatable("message.trtr." + reason, resident.getName()));
        takeShare(level, settlement);
        settlement.removeResident(resident.getUUID());
        net.minecraft.world.Containers.dropContents(level, resident.blockPosition(), resident.inventory());
        if (!resident.sheet().isEmpty()) {
            resident.spawnAtLocation(resident.giveSheet(ItemStack.EMPTY));
        }
        resident.discard();
    }

    /** 走的人带上自己那一份钱，去了邻镇。 */
    private static void takeShare(ServerLevel level, Settlement settlement) {
        if (settlement.neighbour() == null || settlement.population() == 0) return;
        int civ = civLevel(level, settlement);
        double share = Coins.savings(settlement, civ) / settlement.population();
        for (ItemStack coin = settlement.people().draw(share, civ); !coin.isEmpty(); coin = settlement.people().draw(share, civ)) {
            share -= Coins.value(coin, civ);
            settlement.neighbour().purse().put(coin);
        }
    }

    static void onDeath(ServerLevel level, SettlerEntity resident) {
        Settlement settlement = resident.settlement();
        if (settlement != null && settlement.residents().contains(resident.getUUID())) {
            settlement.removeResident(resident.getUUID());
            settlement.mourn();
            notify(level, settlement, Component.translatable("message.trtr.settler_died", resident.getName()));
        }
    }

    // ---- 到来

    /**
     * 一次移民判定：规则开着、营火广场完好、有空床位、粮食够吃，按吸引力来 0～3 人。
     *
     * @return 来了几个
     */
    public static int arrivalCheck(ServerLevel level, Settlement settlement) {
        int count = arrive(level, settlement);
        if (count > 0) {
            notify(level, settlement, Component.translatable("message.trtr.settler_arrived", count));
        }
        return count;
    }

    private static int arrive(ServerLevel level, Settlement settlement) {
        if (!enabled(level)) {
            return 0;
        }
        int count = SettlerRules.arrivals(isPlaza(level, settlement.center()), emptyBeds(level, settlement), settlement.population(),
                settlement.rationDays(level), attraction(level, settlement));
        // A school: newcomers arrive with some practice already.
        boolean school = count > 0 && Facilities.recent(level, settlement).school();
        for (int i = 0; i < count; i++) {
            SettlerEntity settler = spawnSettler(level, settlement, edge(level, settlement));
            if (school) settler.setWorkDays(SettlerRules.SCHOOL_START_DAYS);
        }
        return count;
    }

    /** 聚落边上的一个落脚点：游民和行商从这里走向篝火。 */
    private static BlockPos edge(ServerLevel level, Settlement settlement) {
        double angle = level.random.nextDouble() * Math.PI * 2;
        int distance = Math.min(28, settlement.radius());
        BlockPos center = settlement.center();
        int x = center.getX() + (int) Math.round(Math.cos(angle) * distance);
        int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance);
        if (!level.isLoaded(new BlockPos(x, center.getY(), z))) {
            return center.above();
        }
        return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
    }

    /** 在 pos 生成一个居民并登记到聚落。 */
    public static SettlerEntity spawnSettler(ServerLevel level, Settlement settlement, BlockPos pos) {
        SettlerEntity settler = create(level, settlement, pos);
        settler.randomiseTint();
        settlement.addResident(settler.getUUID());
        settler.comeIn();
        level.addFreshEntity(settler);
        return settler;
    }

    private static SettlerEntity create(ServerLevel level, Settlement settlement, BlockPos pos) {
        SettlerEntity settler = SettlerModule.SETTLER.get().create(level);
        settler.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360F, 0);
        settler.join(settlement);
        return settler;
    }

    // ---- 行商

    /** 行商到访的条件：规则开着，有人住，他走完了一圈，而且这里的买卖值得跑一趟（{@link Trading#worthCalling}）。 */
    public static boolean traderDue(ServerLevel level, Settlement settlement, long day) {
        return enabled(level) && settlement.population() > 0 && day - settlement.lastTraderDay() >= SettlerRules.TRADER_INTERVAL_DAYS
                && Trading.worthCalling(level, settlement);
    }

    /** 在 pos 生成一位行商，带什么货看 {@link Trading#pack}。他待到第二天。 */
    public static SettlerEntity spawnTrader(ServerLevel level, Settlement settlement, BlockPos pos) {
        SettlerEntity trader = create(level, settlement, pos);
        List<SettlerEntity.Offer> offers = new ArrayList<>(Livestock.offers(level, settlement));
        offers.addAll(Trading.pack(level, settlement));
        trader.becomeTrader(offers, day(level) + 1);
        trader.comeIn();
        level.addFreshEntity(trader);
        Livestock.bring(level, trader);
        return trader;
    }

    static void notify(ServerLevel level, Settlement settlement, Component message) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(settlement.owner());
        if (owner != null) owner.sendSystemMessage(message);
    }

    // ---- 每刻

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % CHECK_INTERVAL != 0) return;
        SettlementData data = SettlementData.get(level);
        if (level.getGameTime() % (2 * CHECK_INTERVAL) == 0 && enabled(level)) {
            for (ServerPlayer player : level.players()) {
                detectPlaza(level, data, player);
            }
        }
        long day = day(level);
        for (Town town : List.copyOf(data.towns())) {
            Towns.settle(level, town, day);
            Towns.tend(level, town);
        }
        for (Settlement settlement : List.copyOf(data.all())) {
            if (day > settlement.lastDay() && running(level, settlement)) newDay(level, settlement, day);
        }
    }

    /** 玩家身边有没有刚建成的营火广场：看他周围九个区块里的篝火。建立者就是他。 */
    private static void detectPlaza(ServerLevel level, SettlementData data, ServerPlayer player) {
        ChunkPos here = player.chunkPosition();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (!level.hasChunk(here.x + dx, here.z + dz)) continue;
                for (BlockEntity entity : List.copyOf(level.getChunk(here.x + dx, here.z + dz).getBlockEntities().values())) {
                    BlockPos pos = entity.getBlockPos();
                    if (entity instanceof CampfireBlockEntity && data.nearest(pos, MIN_SPACING) == null && isPlaza(level, pos)) {
                        found(level, pos, player.getUUID());
                        player.sendSystemMessage(Component.translatable("message.trtr.settlement_founded"));
                    }
                }
            }
        }
    }

    private Settlements() {}
}
