package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.trtr.TRTR;
import com.trtr.civ.CivModule;
import com.trtr.civ.Civilization;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * <p>污染一项还没有来源（污染系统未实现），吸引力和满意度里按 0 算。"带顶、有门、有床"的住所只检查顶和床。
 * 聚落所在区块没加载时不结算，重新加载后也不补算。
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
        Settlement settlement = SettlementData.get(level).create(center, owner, day(level));
        int radius = settlement.radius();
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -BED_HEIGHT, -radius), center.offset(radius, BED_HEIGHT, radius))) {
            if (level.isLoaded(pos) && level.getBlockState(pos).is(SettlerModule.STORAGE_FLAG.get())) {
                settlement.addStorage(pos);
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
        return beds(level, settlement.center(), settlement.radius()).size() - settlement.population();
    }

    /** 此刻的吸引力（docs/021 到来）。污染还没有来源，按 0。 */
    public static double attraction(ServerLevel level, Settlement settlement) {
        return SettlerRules.attraction(emptyBeds(level, settlement), Store.rationDays(level, settlement),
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
    public static void dailyUpdate(ServerLevel level, Settlement settlement) {
        int civ = civLevel(level, settlement);
        Facilities.Survey survey = Facilities.survey(level, settlement);
        int bedCount = survey.beds();
        List<SettlerEntity> present = residents(level, settlement);
        boolean infirmary = survey.infirmary() && civ >= SettlerRules.INFIRMARY_MIN_LEVEL;
        boolean market = Growth.market(level, settlement, survey, present.size());
        int foodKinds = Store.foodKinds(level, settlement);
        boolean clothing = Store.has(level, settlement, SettlerModule.CLOTHING);
        boolean pottery = Store.has(level, settlement, SettlerModule.POTTERY);
        // 污染（docs/021 需求表，−20）：聚落中心所在区块的污染量过了任何一项的起点（环境模块 Pollution.at）。
        boolean polluted = com.trtr.environment.Pollution.enabled(level)
                && !com.trtr.environment.Pollution.at(level, settlement.center()).clean();
        int index = 0;
        for (SettlerEntity resident : present) {
            boolean fed = Store.eatRation(level, settlement);
            boolean door = index < survey.homes();
            boolean housed = index++ < bedCount;
            boolean salt = civ < SettlerRules.SALT_MIN_LEVEL || takeSalt(level, settlement);
            boolean paid = civ < SettlerRules.WAGE_MIN_LEVEL || Coins.payWage(level, settlement, civ);
            SettlerRules.Needs needs = new SettlerRules.Needs(fed, housed, salt, foodKinds, clothing, pottery,
                    polluted || resident.poisonedToday(), resident.attackedToday(), door, survey.well(), survey.safe(), market);
            if (resident.endDay(civ, needs, settlement.moralePenalty(), paid, infirmary)) {
                leave(level, settlement, resident);
            }
        }
        Growth.daily(level, settlement);
        Neighbours.check(level, settlement);
        settlement.endDay();
    }

    /** 每 10 人·日一份盐：欠到一份时去仓库取，取不到就算缺盐。 */
    private static boolean takeSalt(ServerLevel level, Settlement settlement) {
        double debt = settlement.saltDebt() + SettlerRules.SALT_PER_PERSON_DAY;
        boolean enough = true;
        if (debt >= 1 - 1e-9) {
            if (Store.take(level, settlement, stack -> stack.is(SettlerModule.SALT), 1).isEmpty()) {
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
        String reason = resident.hungryDays() >= SettlerRules.STARVE_DAYS ? "settler_left_hungry" : "settler_left_unhappy";
        notify(level, settlement, Component.translatable("message.trtr." + reason, resident.getName()));
        settlement.removeResident(resident.getUUID());
        net.minecraft.world.Containers.dropContents(level, resident.blockPosition(), resident.inventory());
        if (!resident.sheet().isEmpty()) {
            resident.spawnAtLocation(resident.giveSheet(ItemStack.EMPTY));
        }
        resident.discard();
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
     * 一次移民判定：规则开着、文明等级 ≥ 1、营火广场完好、有空床位，按吸引力来 0～3 人。
     *
     * @return 来了几个
     */
    public static int arrivalCheck(ServerLevel level, Settlement settlement) {
        if (!enabled(level)) {
            return 0;
        }
        int count = SettlerRules.arrivals(civLevel(level, settlement), isPlaza(level, settlement.center()),
                emptyBeds(level, settlement), settlement.population(), attraction(level, settlement));
        // A school (level 5+): newcomers arrive with some practice already.
        boolean school = count > 0 && civLevel(level, settlement) >= SettlerRules.SCHOOL_MIN_LEVEL
                && Facilities.recent(level, settlement).school();
        for (int i = 0; i < count; i++) {
            SettlerEntity settler = spawnSettler(level, settlement, edge(level, settlement));
            if (school) settler.setWorkDays(SettlerRules.SCHOOL_START_DAYS);
        }
        if (count > 0) {
            notify(level, settlement, Component.translatable("message.trtr.settler_arrived", count));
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
        level.addFreshEntity(settler);
        settler.getNavigation().moveTo(settlement.center().getX() + 0.5, settlement.center().getY(),
                settlement.center().getZ() + 0.5, 1.0);
        return settler;
    }

    private static SettlerEntity create(ServerLevel level, Settlement settlement, BlockPos pos) {
        SettlerEntity settler = SettlerModule.SETTLER.get().create(level);
        settler.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.random.nextFloat() * 360F, 0);
        settler.join(settlement);
        return settler;
    }

    // ---- 行商

    /** 行商到访的条件：规则开着、人口 ≥ 12、距上次到访 ≥ 3 日。 */
    public static boolean traderDue(ServerLevel level, Settlement settlement, long day) {
        return enabled(level) && settlement.population() >= SettlerRules.TRADER_MIN_POPULATION
                && day - settlement.lastTraderDay() >= SettlerRules.TRADER_INTERVAL_DAYS;
    }

    /** 在 pos 生成一位行商，货物按聚落的文明等级。他待到第二天。 */
    public static SettlerEntity spawnTrader(ServerLevel level, Settlement settlement, BlockPos pos) {
        SettlerEntity trader = create(level, settlement, pos);
        List<SettlerEntity.Offer> offers = new ArrayList<>();
        for (TradeRules.Good good : TraderGoods.stock(civLevel(level, settlement))) {
            ResourceLocation id = ResourceLocation.tryParse(good.item());
            Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) continue;
            ItemStack stack = new ItemStack(item, good.count());
            if (!good.contents().isEmpty()) {
                com.trtr.chem.Mixture mixture = com.trtr.chem.Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
                for (var part : good.contents().entrySet()) {
                    com.trtr.chem.Substance substance = com.trtr.chem.TRTRSubstances.byId(part.getKey());
                    if (substance != null) mixture = mixture.plus(substance, part.getValue());
                }
                if (mixture.isEmpty()) continue; // the substance is not in this game: nothing to sell
                stack = com.trtr.component.Compositions.with(item, mixture);
                stack.setCount(good.count());
            }
            offers.add(new SettlerEntity.Offer(stack, good.freight()));
        }
        trader.becomeTrader(offers, day(level) + 1);
        level.addFreshEntity(trader);
        trader.getNavigation().moveTo(settlement.center().getX() + 0.5, settlement.center().getY(),
                settlement.center().getZ() + 0.5, 1.0);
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
        for (Settlement settlement : List.copyOf(data.all())) {
            Neighbours.materialiseNearPlayers(level, settlement);
            if (day <= settlement.lastDay() || !level.isLoaded(settlement.center())) continue;
            settlement.setLastDay(day);
            dailyUpdate(level, settlement);
            if (day - settlement.lastArrivalDay() >= SettlerRules.ARRIVAL_INTERVAL_DAYS) {
                settlement.setLastArrivalDay(day);
                arrivalCheck(level, settlement);
            }
            if (traderDue(level, settlement, day)) {
                settlement.setLastTraderDay(day);
                spawnTrader(level, settlement, edge(level, settlement));
                notify(level, settlement, Component.translatable("message.trtr.trader_arrived"));
            }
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
