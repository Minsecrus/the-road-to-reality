package com.trtr.settler;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.haulage.Carried;
import com.trtr.process.SettlerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 居民（docs/021 三）：要吃要住的劳动力。不会自然消失；每天从公共仓库吃一份口粮；
 * 断粮 3 日或满意度低于 20 持续 5 日离开（由 {@link Settlements#dailyUpdate} 判定）。
 * 被指派到工位后按 {@link Profession} 干活：平时由 {@link WorkGoal} 走过去再做，
 * 测试里直接调 {@link #workStep()}。行商是同一种实体，带货不带床位。
 *
 * <p>危害：居民是普通生物，火、爆炸、塌方落石、怪物、窒息、摔落对他们和对玩家一样。
 * 毒气、铅烟、缺氧见 {@link #hazardSecond}；光手拿热活见 {@link HotHands}。
 */
public class SettlerEntity extends PathfinderMob {
    private static final EntityDataAccessor<Integer> TINT = SynchedEntityData.defineId(SettlerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> TRADER = SynchedEntityData.defineId(SettlerEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<String> PROFESSION = SynchedEntityData.defineId(SettlerEntity.class, EntityDataSerializers.STRING);
    /** 手里拿着什么，只给人看：真东西在 {@link #inventory} 里。 */
    private static final EntityDataAccessor<Byte> PLIGHT = SynchedEntityData.defineId(SettlerEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<ItemStack> HELD = SynchedEntityData.defineId(SettlerEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final int[] TINTS = {0xc9a27a, 0x9a7b5c, 0x7f8f6a, 0x8a6f9a, 0x6f8fa8, 0xb07a5a, 0xa8a07a, 0x8c8c8c};
    public static final int TRADER_TINT = 0xb8433a;
    public static final int INVENTORY_SIZE = 9;
    /** 热活（锤打红铁、浇铸）每做这么多下溅一次火星。 */
    public static final int HOT_WORK_INTERVAL = 4;

    /** 行商的一种货：stack 的数量是还剩多少，carriage 是每件一路上花掉的运费。 */
    public static final class Offer {
        private final ItemStack stack;
        private final double carriage;

        public Offer(ItemStack stack, double carriage) {
            this.stack = stack;
            this.carriage = carriage;
        }

        public ItemStack stack() {
            return stack;
        }

        public double carriage() {
            return carriage;
        }
    }

    private final SimpleContainer inventory = new SimpleContainer(INVENTORY_SIZE);
    private final List<Offer> offers = new ArrayList<>();
    /** 行商的钱袋：找零用的小钱（盐、布、铜环），和别人付给他的铸币。 */
    private final SimpleContainer till = new SimpleContainer(9);
    private int settlementId;
    @Nullable
    private BlockPos workstation;
    private int workRadius;
    private ItemStack sheet = ItemStack.EMPTY;
    private CompoundTag jobData = new CompoundTag();
    private int hungryDays;
    private int unhappyDays;
    private int satisfaction = 60;
    private int workDays;
    private boolean workedToday;
    private boolean attackedToday;
    /** 今天吸过毒气或铅烟出了症状：当天的满意度按"污染"扣。 */
    private boolean poisonedToday;
    /** 铅的慢性负荷（process.ChronicLoad，与玩家同一套数）。 */
    private double leadLoad;
    /** 汞、砷的慢性负荷，按 ChronicLoad.Kind 的名字存。 */
    private CompoundTag otherLoads = new CompoundTag();
    /** 今天受了伤（塌方落石、烫伤、爆炸……不算怪物打的）：当晚起停工养伤。 */
    private boolean injuredToday;
    /** 还要停工几天（伤、病）。 */
    private int offWorkDays;
    /** 热活做了几下：每 {@link #HOT_WORK_INTERVAL} 下溅一次火星。 */
    private int hotWork;
    private boolean paid = true;
    /** 吃住工钱算到了哪一天：不管是跟着聚落算的还是值班时单独算的，一天只算一次。 */
    private long settledDay = UNSETTLED;
    private static final long UNSETTLED = Long.MIN_VALUE / 2;
    /** 上次算的时候有带顶的床。 */
    private boolean housed = true;
    /** 上回打肥皂洗手是第几天；没洗过的很久以前。和玩家走同一条菌数律（life.Soapworks.Hygiene）。 */
    private double washedDay = -1000;
    /** 活动范围眼下围着厂里，不是聚落；不存档。 */
    private boolean camping;
    private int selectedOffer;
    private long departDay = Long.MAX_VALUE;
    /** 坏空气散了以后还要等这么久才回工位（一分钟）。 */
    private static final int FUMES_WAIT_TICKS = 1200;
    /** 到这一刻之前躲着坏空气；不存档，重新进世界后一秒内会重新看。 */
    private long fumesUntil = -1;

    public SettlerEntity(EntityType<? extends SettlerEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        moveControl = new SettlerNavigation.Climber(this);
        if (getNavigation() instanceof GroundPathNavigation ground) {
            ground.setCanOpenDoors(true);
        }
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 48.0)
                .add(Attributes.WATER_MOVEMENT_EFFICIENCY, 0.5); // he can wade up a running ditch; without it a trickle carries him off
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(TINT, TINTS[0]);
        builder.define(TRADER, false);
        builder.define(PROFESSION, "");
        builder.define(HELD, ItemStack.EMPTY);
        builder.define(PLIGHT, (byte) Plight.NONE.ordinal());
    }

    // ---- 难处（{@link Plight}）

    /** 今天的水打了没有：打水是哪一天的事；渴着；昨夜屋里没火；没有灯。 */
    private long drankDay = UNSETTLED;
    private boolean thirsty, cold, dark;
    private int dryDays;

    /** 眼下最难的是什么；客户端也问得到。 */
    public Plight plight() {
        return Plight.values()[entityData.get(PLIGHT)];
    }

    private void showPlight() {
        Plight now = isTrader() ? Plight.NONE : offWorkDays > 0 ? Plight.SICK : thirsty ? Plight.THIRSTY : hungryDays > 0 ? Plight.HUNGRY : cold ? Plight.COLD : dark ? Plight.DARK : Plight.NONE;
        if (now != plight()) entityData.set(PLIGHT, (byte) now.ordinal());
    }

    /** 今天的水打过了。 */
    public boolean drankOn() {
        return level() instanceof ServerLevel server && drankOn(Settlements.day(server));
    }

    boolean drankOn(long day) {
        return drankDay >= day;
    }

    /** 喝过这里的水。 */
    boolean hasDrunk() {
        return drankDay != UNSETTLED;
    }

    void drink(long day) {
        drankDay = day;
        thirsty = false;
        showPlight();
    }

    boolean thirsty() {
        return thirsty;
    }

    void thirst(boolean now) {
        thirsty = now;
        showPlight();
    }

    /** 过了一夜：屋里有没有火，有没有灯，水够不够。返回是不是渴得要走了。 */
    boolean night(boolean cold, boolean dark, boolean dry) {
        this.cold = cold;
        this.dark = dark;
        dryDays = dry ? dryDays + 1 : 0;
        thirsty = dry;
        showPlight();
        return dryDays >= com.trtr.process.TownRules.DRY_DAYS;
    }

    /** 手里的东西画多久：下一步活还没接上就放下。 */
    private static final int HELD_TICKS = 100;
    private int heldUntil;

    /** 让人看见他手里拿着 stack，最多这么久。 */
    public void hold(ItemStack stack, int ticks) {
        if (!ItemStack.matches(entityData.get(HELD), stack)) entityData.set(HELD, stack.copyWithCount(Math.min(1, stack.getCount())));
        heldUntil = tickCount + ticks;
    }

    /** 看得见他手里拿着什么。 */
    public ItemStack held() {
        return entityData.get(HELD);
    }

    @Override
    public ItemStack getItemBySlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return slot == net.minecraft.world.entity.EquipmentSlot.MAINHAND && level().isClientSide() ? entityData.get(HELD) : super.getItemBySlot(slot);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new SettlerNavigation.Door(this));
        goalSelector.addGoal(1, new LeaveFumesGoal(this));
        goalSelector.addGoal(1, new Habits.FleeFlood(this));
        goalSelector.addGoal(1, new Habits.Douse(this));
        goalSelector.addGoal(2, new Habits.FetchWater(this));
        goalSelector.addGoal(2, new Habits.Rest(this));
        goalSelector.addGoal(2, new Habits.WarmUp(this));
        goalSelector.addGoal(1, new StandClearGoal(this));
        goalSelector.addGoal(2, new WorkGoal(this));
        goalSelector.addGoal(2, new ComeInGoal(this));
        goalSelector.addGoal(3, new MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
    }

    @Override
    protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
        return new SettlerNavigation(this, level);
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---- 身份

    /** 衣服的颜色（RGB），渲染时给贴图染色。 */
    public int tint() {
        return entityData.get(TINT);
    }

    public void setTint(int rgb) {
        entityData.set(TINT, rgb & 0xffffff);
    }

    public void randomiseTint() {
        setTint(TINTS[random.nextInt(TINTS.length)]);
    }

    public boolean isTrader() {
        return entityData.get(TRADER);
    }

    /** 加入一个聚落并把活动范围限制在它周围。 */
    public void join(Settlement settlement) {
        settlementId = settlement.id();
        restrictTo(settlement.center(), isTrader() ? TRADER_PITCH : Math.max(8, settlement.radius()));
    }

    /** 行商把货摊在篝火边上，不满镇子乱走，不然要买东西的人找不着他。 */
    private static final int TRADER_PITCH = 6;
    /** 刚到，还没走到篝火跟前。 */
    private boolean arriving;

    /** 从外头来，先走到篝火那里。 */
    void comeIn() {
        arriving = true;
    }

    /** 所属的聚落；聚落没了返回 null。 */
    @Nullable
    public Settlement settlement() {
        return level() instanceof ServerLevel server ? SettlementData.get(server).byId(settlementId) : null;
    }

    // ---- 需求

    public int satisfaction() {
        return satisfaction;
    }

    public int hungryDays() {
        return hungryDays;
    }

    public int unhappyDays() {
        return unhappyDays;
    }

    /** 干过活的天数，决定熟练度。 */
    public int workDays() {
        return workDays;
    }

    public void setWorkDays(int days) {
        workDays = Math.max(0, days);
    }

    /** 学堂里有讲他这一行的书（{@link ScribeBooks#taught}）：今天干的活多顶一天，直到熟练。每天结算前调用一次。 */
    void study() {
        if (workedToday && workDays < SettlerRules.SKILL_FULL_DAYS) workDays++;
    }

    /** 这个工人相对玩家的产出率（效率 × 操作速度 × 工资系数）。 */
    public double output() {
        return SettlerRules.output(satisfaction, workDays, paid);
    }

    boolean attackedToday() {
        return attackedToday;
    }

    public boolean poisonedToday() {
        return poisonedToday;
    }

    /**
     * 一秒的毒害（docs/021 污染；docs/016 危险物）：居民和玩家吸的是同一口气。
     * 毒气走 fluid.Atmosphere 的毒性结算（CO 发暗、掉血，SO₂、Cl₂ 同理），井下缺氧按 mineworks.MineAtmosphere 的含氧量；
     * 铅烟按 leadsilver.Fumes 的暴露量累积，过阈值就迟缓。各自受原来的游戏规则控制。测试直接调用。
     */
    public void hazardSecond(ServerLevel server) {
        if (com.trtr.radiation.Exposure.settlerSecond(server, this)) poisonedToday = true;
        if (server.getGameRules().getBoolean(com.trtr.fluid.FluidModule.RULE_GAS_HAZARDS)) {
            if (com.trtr.fluid.Atmosphere.hasGas(server) && com.trtr.fluid.Atmosphere.afflict(server, this) > 0) {
                poisonedToday = true;
            }
            breatheFumes(server, server.getGameTime());
            com.trtr.synthesis.SynthesisEvents.tickHf(this, server.getGameTime());
            double oxygen = com.trtr.mineworks.MineAtmosphere.oxygenAt(server, BlockPos.containing(getEyePosition()));
            if (oxygen < com.trtr.process.MineAir.OUT_OXYGEN) {
                hurt(server.damageSources().inWall(), 1.0F);
                poisonedToday = true;
            } else if (oxygen < com.trtr.process.MineAir.DIM_OXYGEN) {
                // 含氧低到火把发暗的程度：人发昏、走不快（玩家是同一条线）。
                addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 0, true, false));
            }
        }
        var rule = com.trtr.civ.CivModule.chronicPoisonRule();
        if (rule != null && !server.getGameRules().getBoolean(rule)) {
            leadLoad = 0;
            otherLoads = new CompoundTag();
            return;
        }
        var lead = com.trtr.process.ChronicLoad.Kind.LEAD;
        double exposure = com.trtr.leadsilver.Fumes.exposure(server, blockPosition(), lead);
        if (exposure > 0) leadLoad = com.trtr.process.ChronicLoad.add(lead, leadLoad, exposure);
        if (leadLoad > 0) {
            if (com.trtr.process.ChronicLoad.symptomatic(lead, leadLoad)) {
                addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 60, 0, true, false));
                poisonedToday = true;
            }
            leadLoad = com.trtr.process.ChronicLoad.decay(lead, leadLoad);
        }
        // 汞蒸气、砷烟：同一套慢性负荷（process.ChronicLoad），同一个暴露量来源（leadsilver.Fumes）。
        for (var kind : com.trtr.process.ChronicLoad.Kind.values()) {
            if (kind == lead) continue;
            String key = kind.name();
            double load = otherLoads.getDouble(key);
            double breathed = com.trtr.leadsilver.Fumes.exposure(server, blockPosition(), kind);
            if (breathed > 0) load = com.trtr.process.ChronicLoad.add(kind, load, breathed);
            if (load <= 0) continue;
            if (com.trtr.process.ChronicLoad.symptomatic(kind, load)) {
                addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 60, 0, true, false));
                poisonedToday = true;
            }
            otherLoads.putDouble(key, com.trtr.process.ChronicLoad.decay(kind, load));
        }
    }

    /**
     * 棕烟（二氧化氮）：和玩家同一笔迟发的账（latechem.HazardEvents.breathe）。发作时算今天中了毒，当晚起停工养病；
     * 躲开工位和发作各告诉主人一次。now 是游戏刻。
     */
    public void breatheFumes(ServerLevel server, long now) {
        var lungs = com.trtr.latechem.HazardEvents.lungs(this);
        boolean ill = lungs.active() > 0;
        com.trtr.latechem.HazardEvents.breathe(server, this, now);
        lungs = com.trtr.latechem.HazardEvents.lungs(this);
        if (lungs.active() > 0) {
            poisonedToday = true;
            if (!ill) tellOwner(server, "message.trtr.settler_lungs");
        }
        // The smoke comes and goes: he goes back once the air has been clean for a while, and tells his owner once per spell.
        String foul = com.trtr.latechem.HazardEvents.foulAir(server, BlockPos.containing(getEyePosition()));
        if (foul == null && workstation != null && server.isLoaded(workstation)) foul = stationFoul(server, workstation);
        if (foul != null) {
            if (fumesUntil < now) tellOwner(server, "message.trtr.settler_" + foul);
            fumesUntil = now + FUMES_WAIT_TICKS;
        }
    }

    /** 工位四周（工人站的地方）有没有坏空气。 */
    @Nullable
    private static String stationFoul(ServerLevel server, BlockPos station) {
        String foul = com.trtr.latechem.HazardEvents.foulAir(server, station.above());
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            if (foul == null) foul = com.trtr.latechem.HazardEvents.foulAir(server, station.relative(side));
        }
        return foul;
    }

    /** 正躲着工位的坏空气，不上工。 */
    public boolean avoidingFumes() {
        return level().getGameTime() <= fumesUntil;
    }

    private void tellOwner(ServerLevel server, String key) {
        Settlement settlement = settlement();
        if (settlement != null) Settlements.notify(server, settlement, Component.translatable(key, getName()));
    }

    /** 某种慢性毒物的负荷（铅、汞、砷）。 */
    public double chronicLoad(com.trtr.process.ChronicLoad.Kind kind) {
        return kind == com.trtr.process.ChronicLoad.Kind.LEAD ? leadLoad : otherLoads.getDouble(kind.name());
    }

    // ---- 伤病与防护（docs/021 危害；docs/020 防护）

    /** 身上穿戴的防护（生活模块的皮围裙、手套、厚底靴、草帽、口罩，矿帽）：看四个护甲栏，和玩家同一套判断。 */
    public java.util.Set<com.trtr.process.ProtectionRules.Gear> gear() {
        java.util.Set<com.trtr.process.ProtectionRules.Gear> worn =
                java.util.EnumSet.noneOf(com.trtr.process.ProtectionRules.Gear.class);
        for (ItemStack stack : getArmorSlots()) {
            com.trtr.process.ProtectionRules.Gear gear = Protective.gearOf(stack);
            if (gear != null) worn.add(gear);
            if (gear == com.trtr.process.ProtectionRules.Gear.FILTER_MASK) worn.add(com.trtr.process.ProtectionRules.Gear.MASK);
        }
        return worn;
    }

    /**
     * 做了一下热活（锤打红热的铁、从坩埚里浇铸）。每 {@link #HOT_WORK_INTERVAL} 下溅一次火星：
     * 没系皮围裙就烫伤（1 点 × 未挡住的份额），当晚起停工养伤。返回这一下有没有烫着。
     */
    public boolean hotWork() {
        if (++hotWork < HOT_WORK_INTERVAL) return false;
        hotWork = 0;
        double through = 1 - com.trtr.process.ProtectionRules.reduction(com.trtr.process.ProtectionRules.Hazard.SPARKS, gear());
        if (through <= 0.5) return false;
        return burn((float) through);
    }

    /**
     * 这么热的东西他的手拿不拿得了：光手到 330 K，戴皮手套到 600 K（{@code ProtectionRules.canHandle}，和玩家同一条线）。
     * 工人不会伸手去拿拿不了的东西——出窑的活要等窑凉到这个温度；用钳子夹的不问这里。
     */
    public boolean canHandle(double temperatureK) {
        return com.trtr.process.ProtectionRules.canHandle(temperatureK, gear());
    }

    /** 手被热工件烫了一下，记工伤。 */
    boolean scald(float amount) {
        return burn(amount);
    }

    private boolean burn(float amount) {
        if (!hurt(damageSources().onFire(), amount)) return false;
        injuredToday = true;
        return true;
    }

    public boolean injuredToday() {
        return injuredToday;
    }

    /** 还要停工几天；0 表示在岗。 */
    public int offWorkDays() {
        return offWorkDays;
    }

    public void setOffWorkDays(int days) {
        offWorkDays = Math.max(0, days);
        showPlight();
    }

    /** 过夜时别人替病人做的事（药品模块的医馆用仓库里的药治病）：返回替他好掉的天数。 */
    public interface NightCare {
        int treat(ServerLevel level, SettlerEntity settler, boolean infirmary);
    }

    private static final java.util.List<NightCare> NIGHT_CARE = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：登记一种过夜时的治疗，在养好、记新伤之后结算。 */
    public static void registerNightCare(NightCare care) {
        NIGHT_CARE.add(care);
    }

    /**
     * 喝了一天的井水（docs/021 水井）：foul 是这天轮到他喝脏水病倒；mercury 是水里的汞几档，按 {@link SettlerRules#DRINKS_PER_DAY}
     * 瓶记进慢性负荷，过了线也病倒。补算许多天时 elapsed 为真，先让负荷消退一天。返回今天有没有病倒。
     */
    boolean drinkWell(ServerLevel server, boolean foul, int mercury, boolean elapsed) {
        var kind = com.trtr.process.ChronicLoad.Kind.MERCURY;
        var rule = com.trtr.civ.CivModule.chronicPoisonRule();
        double load = otherLoads.getDouble(kind.name());
        if (elapsed) {
            load = Math.max(0, load - kind.decayPerSecond() * SettlerRules.SECONDS_PER_DAY);
            var lead = com.trtr.process.ChronicLoad.Kind.LEAD;
            leadLoad = Math.max(0, leadLoad - lead.decayPerSecond() * SettlerRules.SECONDS_PER_DAY);
        }
        boolean ill = foul;
        if (mercury > 0 && (rule == null || server.getGameRules().getBoolean(rule))) {
            load = com.trtr.process.ChronicLoad.add(kind, load,
                    mercury * com.trtr.process.ChronicLoad.MERCURY_PER_TAINT * SettlerRules.DRINKS_PER_DAY);
            ill |= com.trtr.process.ChronicLoad.symptomatic(kind, load);
        }
        otherLoads.putDouble(kind.name(), load);
        poisonedToday |= ill;
        return ill;
    }

    /** 吃住工钱算到了哪一天；还没算过的跟着聚落走，返回很早以前。 */
    long settledDay() {
        return settledDay;
    }

    boolean neverSettled() {
        return settledDay == UNSETTLED;
    }

    void settled(long day, boolean housed) {
        settledDay = day;
        this.housed = housed;
    }

    boolean housed() {
        return housed;
    }

    /** 今天吃上了饭，该发工钱的也发了。 */
    boolean kept() {
        return hungryDays == 0 && paid;
    }

    /** 早上没吃上、没领到的，仓库里又有了：补上，不用等到明天。 */
    void makeGood(ServerLevel server, Settlement settlement) {
        if (hungryDays > 0 && settlement.eatRation(server, Settlements.day(server))) hungryDays = 0;
        if (!paid && (!settlement.marketOpen() || Coins.payWage(server, settlement, Settlements.civLevel(server, settlement)))) paid = true;
    }

    /** 今天病倒了：当晚起停工养病。 */
    void fallIll() {
        poisonedToday = true;
    }

    /** 手上这会儿有多少菌（life.Soapworks.Hygiene，和玩家同一本账）。 */
    public double germs() {
        return com.trtr.life.Soapworks.Hygiene.germs(com.trtr.life.Soapworks.Hygiene.today(level()) - washedDay);
    }

    /** 打了肥皂洗手。 */
    public void wash(ServerLevel server) {
        washedDay = com.trtr.life.Soapworks.Hygiene.today(server);
    }

    /** 主人不在的日子里没人走：断粮、不满都停在离开的前一天，等他回来过一个黎明再说。返回本来是不是该走了。 */
    boolean holdOut() {
        boolean leaving = SettlerRules.leaves(hungryDays, unhappyDays);
        hungryDays = Math.min(hungryDays, SettlerRules.STARVE_DAYS - 1);
        unhappyDays = Math.min(unhappyDays, SettlerRules.UNHAPPY_DAYS - 1);
        return leaving;
    }

    /** 一天结束：记下吃没吃上、满意度，熟练度加一天。返回是否该离开了。 */
    boolean endDay(SettlerRules.Needs needs, int moralePenalty, boolean paid) {
        return endDay(needs, moralePenalty, paid, false);
    }

    /**
     * 一天结束。伤病（docs/021 需求表"生病停工"、危害"受伤、生病，停工数日"）：先按有没有医馆养好一些，
     * 再把今天新添的伤（{@link SettlerRules#INJURY_DAYS}）和病（{@link SettlerRules#SICK_DAYS}）记上。
     */
    boolean endDay(SettlerRules.Needs needs, int moralePenalty, boolean paid, boolean infirmary) {
        offWorkDays = SettlerRules.offWorkAfterNight(offWorkDays, infirmary, injuredToday, poisonedToday);
        injuredToday = false;
        // 医馆里有药就真的治（药品模块的 Clinic），没有就还是只能躺着养。
        if (offWorkDays > 0 && level() instanceof ServerLevel server) {
            for (NightCare care : NIGHT_CARE) care.treat(server, this, infirmary);
        }
        heal(infirmary ? 10 : 4); // a night's rest: the lungs and the burns mend slowly, faster under the infirmary sign
        this.paid = paid;
        hungryDays = needs.fed() ? 0 : hungryDays + 1;
        satisfaction = SettlerRules.satisfaction(needs, moralePenalty);
        unhappyDays = satisfaction < SettlerRules.UNHAPPY_LEVEL ? unhappyDays + 1 : 0;
        if (workedToday) workDays++;
        workedToday = false;
        attackedToday = false;
        poisonedToday = false;
        return SettlerRules.leaves(hungryDays, unhappyDays);
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        // 防护和玩家同一张表（生活模块 LifeEvents.hazardOf / ProtectionRules）：草帽挡落石，厚底靴挡热地面。
        com.trtr.process.ProtectionRules.Hazard hazard = com.trtr.life.LifeEvents.hazardOf(source);
        if (hazard != null) {
            double reduced = com.trtr.process.ProtectionRules.reduction(hazard, gear());
            if (reduced >= 1) return false;
            amount *= (float) (1 - reduced);
        }
        boolean hurt = super.hurt(source, amount);
        if (hurt && source.getEntity() instanceof Enemy) {
            attackedToday = true;
        } else if (hurt && amount >= SettlerRules.INJURY_DAMAGE && !isTrader()) {
            // 塌方落石、爆炸、摔落、烫伤：和玩家受的是同一份伤害，另外记一笔工伤。
            injuredToday = true;
        }
        return hurt;
    }

    /** 走了的人不占着床。 */
    @Override
    public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && isSleeping()) stopSleeping();
        super.remove(reason);
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (level() instanceof ServerLevel server) {
            Containers.dropContents(server, blockPosition(), inventory);
            if (!sheet.isEmpty()) {
                spawnAtLocation(sheet);
                sheet = ItemStack.EMPTY;
            }
            if (!isTrader()) {
                Settlements.onDeath(server, this);
            }
        }
    }

    // ---- 工作

    @Nullable
    public Profession profession() {
        return Professions.get(entityData.get(PROFESSION));
    }

    @Nullable
    public BlockPos workstation() {
        return workstation;
    }

    /** 指派到一个工位。门槛（等级、带徒弟、归属）由调用方检查，见 {@link WorkTagItem}。 */
    public void assign(Profession profession, BlockPos station) {
        unassign();
        entityData.set(PROFESSION, profession.id());
        workstation = station.immutable();
        arriving = false; // straight to work
    }

    public void unassign() {
        Profession old = profession();
        if (old != null) old.release(this);
        if (settlement() != null) settlement().stockroom().release(getUUID());
        entityData.set(PROFESSION, "");
        workstation = null;
        jobData = new CompoundTag();
    }

    /** 工作半径：0 表示用职业的默认值。 */
    public void setWorkRadius(int radius) {
        workRadius = Math.max(0, radius);
    }

    public int workRadius() {
        Profession profession = profession();
        return workRadius > 0 || profession == null ? workRadius : profession.defaultRadius();
    }

    /** 职业自己的小记忆（零头、重放进度），随存档保存，换工位时清空。 */
    public CompoundTag jobData() {
        return jobData;
    }

    /** 手里的配料单。 */
    public ItemStack sheet() {
        return sheet;
    }

    /** 交给他一张配料单，返回他原来那张。 */
    public ItemStack giveSheet(ItemStack newSheet) {
        ItemStack old = sheet;
        sheet = newSheet;
        return old;
    }

    @Nullable
    Profession.Task planTask() {
        Profession profession = profession();
        // Out of work: what he still has on him belongs to the store.
        if (profession == null && !isTrader() && offWorkDays == 0 && settlement() != null && carriedCount() > 0) {
            return Profession.deposit(this, (ServerLevel) level(), stack -> false);
        }
        if (profession == null || !fit() || !(level() instanceof ServerLevel server)) return null;
        if (!profession.isWorkstation(server, workstation, server.getBlockState(workstation))) {
            unassign();
            return null;
        }
        // 工棚（docs/021 设施表）：下雨时露天的工位歇工；设备上方有顶（canSeeSky 为假）照常干。
        if (server.isRaining() && !profession.roundTheClock() && server.canSeeSky(workstation.above())
                && server.getBiome(workstation).value().getPrecipitationAt(workstation) == net.minecraft.world.level.biome.Biome.Precipitation.RAIN) {
            return null;
        }
        Profession.Task task = profession.plan(this, server, workstation);
        return task == null || Awake.joined(server, blockPosition(), task.target()) ? task : null;
    }

    /** 有工位、上得了工：没病没伤，工位的空气也没坏。 */
    private boolean fit() {
        return !isTrader() && workstation != null && offWorkDays <= 0 && !avoidingFumes() && !com.trtr.radiation.Exposure.stoodDown(this)
                && settlement() != null && level().isLoaded(workstation);
    }

    /** 手上的活撂不下（{@link Profession#busy}）。 */
    boolean busy() {
        Profession profession = profession();
        return profession != null && fit() && level() instanceof ServerLevel server && profession.busy(this, server, workstation);
    }

    /**
     * 立刻做下一步工作，不走路、不等待。返回是否做了事。
     * 平时由 {@link WorkGoal} 先寻路走到目标再执行同一个动作；游戏测试用它推进工作循环。
     */
    public boolean workStep() {
        Profession.Task task = planTask();
        if (task == null) {
            return false;
        }
        task.action().run();
        workedToday = true;
        return true;
    }

    void markWorked() {
        workedToday = true;
    }

    // ---- 随身物品

    public SimpleContainer inventory() {
        return inventory;
    }

    /** 收下一件东西；装不下的掉在脚边。 */
    public void carry(ItemStack stack) {
        ItemStack rest = inventory.addItem(stack);
        if (!rest.isEmpty()) spawnAtLocation(rest);
    }

    public int carried(Predicate<ItemStack> filter) {
        int total = 0;
        for (ItemStack stack : inventory.getItems()) {
            if (!stack.isEmpty() && filter.test(stack)) total += stack.getCount();
        }
        return total;
    }

    public int carriedCount() {
        return carried(stack -> true);
    }

    /** 从身上拿出一件符合条件的（数量 1，保留组件）；没有返回空。 */
    public ItemStack takeCarried(Predicate<ItemStack> filter) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && filter.test(stack)) {
                return inventory.removeItem(slot, 1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** 同上，最多 count 件同一样的。 */
    public ItemStack takeCarried(Predicate<ItemStack> filter, int count) {
        ItemStack taken = takeCarried(filter);
        for (int slot = 0; slot < inventory.getContainerSize() && !taken.isEmpty() && taken.getCount() < Math.min(count, taken.getMaxStackSize()); slot++) {
            if (!ItemStack.isSameItemSameComponents(inventory.getItem(slot), taken)) continue;
            taken.grow(inventory.removeItem(slot, Math.min(count, taken.getMaxStackSize()) - taken.getCount()).getCount());
        }
        return taken;
    }

    /** 身上第一件符合条件的物品本身（不取出），用来就地磨损范之类。 */
    public ItemStack findCarried(Predicate<ItemStack> filter) {
        for (ItemStack stack : inventory.getItems()) {
            if (!stack.isEmpty() && filter.test(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    /** 他走得到的仓库，离他的工位近的在前。 */
    public List<Store> stores() {
        Settlement settlement = settlement();
        return settlement == null ? List.of() : settlement.stores((ServerLevel) level(), workstation == null ? blockPosition() : workstation, blockPosition())
                .stream().map(store -> store.as(getUUID())).toList();
    }

    /** 把不属于 keep 的东西交进仓库；满了的留在身上。 */
    void deposit(Store store, Predicate<ItemStack> keep) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty() || keep.test(stack)) continue;
            inventory.setItem(slot, store.insert(stack));
        }
    }

    // ---- 行商

    /** 变成行商：带上货，到 departDay 那天之后离开。 */
    public void becomeTrader(List<Offer> goods, long departDay) {
        entityData.set(TRADER, true);
        setTint(TRADER_TINT);
        setCustomName(Component.translatable("entity.trtr.settler.trader"));
        offers.clear();
        offers.addAll(goods);
        this.departDay = departDay;
        // Small change for the road (docs/021 money): salt, cloth and copper rings.
        till.setItem(0, new ItemStack(com.trtr.life.LifeModule.SALT.get(), 8));
        till.setItem(1, new ItemStack(com.trtr.life.LifeModule.CLOTH.get(), 8));
        till.setItem(2, new ItemStack(SettlerModule.COPPER_RING.get(), 32));
        if (settlement() != null) join(settlement());
    }

    public List<Offer> offers() {
        return offers;
    }

    /** 行商找零用的小钱。 */
    public SimpleContainer till() {
        return till;
    }

    public int selectedOffer() {
        return offers.isEmpty() ? -1 : Math.floorMod(selectedOffer, offers.size());
    }

    public void selectNextOffer() {
        selectedOffer = offers.isEmpty() ? 0 : Math.floorMod(selectedOffer + 1, offers.size());
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 20 == 0 && level() instanceof ServerLevel air && !isTrader()) {
            hazardSecond(air);
            HotHands.second(this, air);
        }
        // Hands that hold nothing else show an empty bowl while there is nothing to eat.
        if (tickCount > heldUntil) {
            if (plight() == Plight.HUNGRY && !isSleeping()) hold(new ItemStack(net.minecraft.world.item.Items.BOWL), HELD_TICKS);
            else if (!entityData.get(HELD).isEmpty()) entityData.set(HELD, ItemStack.EMPTY);
        }
        if (tickCount % 10 == 0 && level() instanceof ServerLevel road) {
            updateRoadSpeed(road);
        }
        if (tickCount % 100 != 0 || !(level() instanceof ServerLevel server)) return;
        showPlight();
        if (isTrader()) Livestock.tend(server, this);
        if (isTrader() && Settlements.day(server) > departDay) {
            Livestock.depart(server, this);
            discard();
        } else if (Village.stayHome(this)) {
            return; // a villager of the neighbouring settlement
        } else if (settlement() instanceof Settlement settlement) {
            BlockPos camp = Watches.camp(server, settlement, this);
            if (camp != null) {
                restrictTo(camp, Watches.BUNK_RANGE);
                camping = true;
            } else if (camping || !hasRestriction()) {
                // The home range is not saved with the entity: put it back after a reload.
                join(settlement);
                camping = false;
            }
        }
    }

    // ---- 道路

    private static final net.minecraft.resources.ResourceLocation ROAD_SPEED =
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("trtr", "settler_road");

    /**
     * 脚下是路面就走得快（docs/021 五"道路"）：按路的等级给移动速度一个临时乘数。平时每半秒看一次；测试直接调用。
     * 返回此刻的速度系数（1 = 野地）。
     */
    public double updateRoadSpeed(ServerLevel server) {
        double factor = Facilities.ground(server, blockPosition()).speed();
        var speed = getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(ROAD_SPEED);
            if (factor > 1) {
                speed.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(ROAD_SPEED, factor - 1,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            }
        }
        return factor;
    }

    // ---- 交互

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(level() instanceof ServerLevel server)) {
            return InteractionResult.SUCCESS;
        }
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResult.PASS;
        }
        ItemStack held = player.getItemInHand(hand);
        Settlement settlement = settlement();
        if (settlement == null || !settlement.canManage(player)) {
            say(player, Component.translatable("message.trtr.not_your_settler"));
            return InteractionResult.CONSUME;
        }
        if (isTrader()) {
            Trading.interact(server, settlement, this, player, held);
        } else if (held.is(SettlerModule.WORK_TAG.get())) {
            held.set(SettlerModule.SETTLER_REF.get(), getUUID());
            if (held.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
                setCustomName(held.getHoverName());
            }
            say(player, Component.translatable("message.trtr.tag_bound", getName()));
        } else if (Protective.gearOf(held) != null) {
            net.minecraft.world.entity.EquipmentSlot slot = getEquipmentSlotForItem(held);
            ItemStack old = getItemBySlot(slot);
            setItemSlot(slot, held.split(1));
            setDropChance(slot, 2.0F);
            if (!old.isEmpty()) Carried.give(player, old);
            say(player, Component.translatable("message.trtr.gear_given", getName()));
        } else if (held.is(SettlerModule.BLUEPRINT.get())) {
            if (!held.has(SettlerModule.WALL_PLAN.get())) {
                say(player, Component.translatable("message.trtr.blueprint_blank"));
            } else {
                ItemStack old = giveSheet(held.split(1));
                if (!old.isEmpty()) Carried.give(player, old);
                say(player, Component.translatable("message.trtr.blueprint_given", getName()));
            }
        } else if (held.is(SettlerModule.WORK_ORDER.get())) {
            if (WorkOrderItem.product(held).isEmpty()) {
                say(player, Component.translatable("message.trtr.order_blank"));
            } else {
                ItemStack old = giveSheet(held.split(1));
                if (!old.isEmpty()) Carried.give(player, old);
                say(player, Component.translatable("message.trtr.order_given", getName()));
            }
        } else if (held.is(SettlerModule.CHARGE_SHEET.get())) {
            if (!held.has(SettlerModule.SHEET.get())) {
                say(player, Component.translatable("message.trtr.sheet_blank"));
            } else {
                ItemStack old = giveSheet(held.split(1));
                if (!old.isEmpty()) Carried.give(player, old);
                say(player, Component.translatable("message.trtr.sheet_given", getName()));
            }
        } else {
            say(player, status());
        }
        return InteractionResult.CONSUME;
    }

    public Component status() {
        Profession profession = profession();
        Component status = Component.translatable("message.trtr.settler_status", getName(),
                profession == null ? Component.translatable("message.trtr.settler_idle") : profession.name(),
                satisfaction, hungryDays, workDays);
        if (level() instanceof ServerLevel server) status = Watches.status(server, this, status);
        if (plight() != Plight.NONE && plight() != Plight.SICK) status = Component.translatable("message.trtr.settler_plight", status, plight().text());
        if (offWorkDays <= 0 && avoidingFumes()) return Component.translatable("message.trtr.settler_avoiding", status);
        return offWorkDays <= 0 ? status
                : Component.translatable("message.trtr.settler_off_work", status, offWorkDays);
    }

    private static void say(Player player, Component message) {
        player.displayClientMessage(message, true);
    }

    // ---- 存档

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("settlement", settlementId);
        tag.putInt("tint", tint());
        tag.putBoolean("trader", isTrader());
        tag.putString("profession", entityData.get(PROFESSION));
        if (workstation != null) tag.put("workstation", NbtUtils.writeBlockPos(workstation));
        tag.putInt("work_radius", workRadius);
        tag.put("carried", inventory.createTag(registryAccess()));
        if (!sheet.isEmpty()) tag.put("sheet", sheet.save(registryAccess()));
        tag.put("job", jobData);
        tag.putInt("hungry_days", hungryDays);
        tag.putInt("unhappy_days", unhappyDays);
        tag.putInt("satisfaction", satisfaction);
        tag.putInt("work_days", workDays);
        tag.putBoolean("worked_today", workedToday);
        tag.putBoolean("attacked_today", attackedToday);
        tag.putBoolean("poisoned_today", poisonedToday);
        tag.putDouble("lead_load", leadLoad);
        tag.put("chronic_loads", otherLoads);
        tag.putBoolean("injured_today", injuredToday);
        tag.putInt("off_work_days", offWorkDays);
        tag.putInt("hot_work", hotWork);
        tag.putBoolean("paid", paid);
        tag.putLong("settled_day", settledDay);
        tag.putBoolean("housed", housed);
        tag.putBoolean("arriving", arriving);
        tag.putLong("drank_day", drankDay);
        tag.putInt("dry_days", dryDays);
        tag.putDouble("washed_day", washedDay);
        tag.putByte("plight", (byte) ((thirsty ? 1 : 0) | (cold ? 2 : 0) | (dark ? 4 : 0)));
        if (isTrader()) {
            ListTag goods = new ListTag();
            for (Offer offer : offers) {
                if (offer.stack().isEmpty()) continue;
                CompoundTag entry = new CompoundTag();
                entry.put("stack", offer.stack().save(registryAccess()));
                entry.putDouble("carriage", offer.carriage());
                goods.add(entry);
            }
            tag.put("offers", goods);
            tag.put("till", till.createTag(registryAccess()));
            tag.putLong("depart_day", departDay);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        settlementId = tag.getInt("settlement");
        if (tag.contains("tint")) setTint(tag.getInt("tint"));
        entityData.set(TRADER, tag.getBoolean("trader"));
        entityData.set(PROFESSION, tag.getString("profession"));
        workstation = NbtUtils.readBlockPos(tag, "workstation").orElse(null);
        workRadius = tag.getInt("work_radius");
        inventory.fromTag(tag.getList("carried", Tag.TAG_COMPOUND), registryAccess());
        sheet = tag.contains("sheet") ? ItemStack.parseOptional(registryAccess(), tag.getCompound("sheet")) : ItemStack.EMPTY;
        jobData = tag.getCompound("job").copy();
        hungryDays = tag.getInt("hungry_days");
        unhappyDays = tag.getInt("unhappy_days");
        satisfaction = tag.contains("satisfaction") ? tag.getInt("satisfaction") : 60;
        workDays = tag.getInt("work_days");
        workedToday = tag.getBoolean("worked_today");
        attackedToday = tag.getBoolean("attacked_today");
        poisonedToday = tag.getBoolean("poisoned_today");
        leadLoad = tag.getDouble("lead_load");
        otherLoads = tag.getCompound("chronic_loads").copy();
        injuredToday = tag.getBoolean("injured_today");
        offWorkDays = tag.getInt("off_work_days");
        hotWork = tag.getInt("hot_work");
        paid = !tag.contains("paid") || tag.getBoolean("paid");
        settledDay = tag.contains("settled_day") ? tag.getLong("settled_day") : UNSETTLED;
        housed = !tag.contains("housed") || tag.getBoolean("housed");
        arriving = tag.getBoolean("arriving");
        drankDay = tag.contains("drank_day") ? tag.getLong("drank_day") : UNSETTLED;
        dryDays = tag.getInt("dry_days");
        washedDay = tag.contains("washed_day") ? tag.getDouble("washed_day") : -1000;
        byte troubles = tag.getByte("plight");
        thirsty = (troubles & 1) != 0;
        cold = (troubles & 2) != 0;
        dark = (troubles & 4) != 0;
        offers.clear();
        ListTag goods = tag.getList("offers", Tag.TAG_COMPOUND);
        for (int i = 0; i < goods.size(); i++) {
            CompoundTag entry = goods.getCompound(i);
            ItemStack stack = ItemStack.parseOptional(registryAccess(), entry.getCompound("stack"));
            if (!stack.isEmpty()) offers.add(new Offer(stack, entry.getDouble("carriage")));
        }
        if (tag.contains("till")) till.fromTag(tag.getList("till", Tag.TAG_COMPOUND), registryAccess());
        departDay = tag.contains("depart_day") ? tag.getLong("depart_day") : Long.MAX_VALUE;
    }

    /**
     * 新来的人、行商一路走到篝火跟前：半路被别的事岔开了也接着走。从前只在落脚那一刻迈一次腿，一岔开就在边上转悠，再也不去。
     */
    static final class ComeInGoal extends Goal {
        private final SettlerEntity settler;
        private final Reach reach;
        private int restUntil;

        ComeInGoal(SettlerEntity settler) {
            this.settler = settler;
            reach = new Reach(settler);
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return settler.arriving && settler.tickCount >= restUntil && settler.settlement() != null;
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            reach.start(settler.settlement().center());
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (reach.arrived()) settler.arriving = false;
            else if (!reach.step()) {
                if (reach.hopeless()) settler.arriving = false; // no way through: he stays where he can
                restUntil = settler.tickCount + 100;
            }
        }

        @Override
        public void stop() {
            settler.getNavigation().stop();
        }
    }

    /** 有人喊放炮：离 danger 至少 range 格，到这一刻为止。 */
    @Nullable
    private BlockPos danger;
    private int dangerRange;
    private long dangerUntil;

    /** 听见喊声：ticks 刻里不进 from 的 range 格，已经在里头的走开。 */
    void standClear(BlockPos from, int range, int ticks) {
        danger = from.immutable();
        dangerRange = range;
        dangerUntil = level().getGameTime() + ticks;
    }

    /** pos 此刻去不得：那里要放炮。 */
    boolean inDanger(BlockPos pos) {
        return danger != null && level().getGameTime() < dangerUntil && pos.closerThan(danger, dangerRange);
    }

    /** 有人喊放炮就放下手里的走开，站在外头等炮响。 */
    static final class StandClearGoal extends Goal {
        private static final int FAR = 12;
        private final SettlerEntity settler;
        private int again;

        StandClearGoal(SettlerEntity settler) {
            this.settler = settler;
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        /** 人在里头，手上的活在里头，或者正要往里头走。 */
        @Override
        public boolean canUse() {
            return settler.inDanger(settler.blockPosition()) || settler.workstation != null && settler.inDanger(settler.workstation) || crossing(settler.getNavigation().getPath(), settler.dangerRange);
        }

        /** 这条路剩下的一段，有没有离炮眼不到 range 格的。 */
        private boolean crossing(@Nullable net.minecraft.world.level.pathfinder.Path path, double range) {
            if (settler.danger == null || path == null || settler.level().getGameTime() >= settler.dangerUntil) return false;
            for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) if (path.getNodePos(i).closerThan(settler.danger, range)) return true;
            return false;
        }

        /** 已经离得够远、只差一两步的，宁可站住，也不从炮眼边上绕出去：再近这么多就是矿工眼里的“还在里头”。 */
        private static final double EDGE = 1.5;
        private static final int TRIES = 8;

        /** 往外走的路里离炮眼最远的那条；没有一条好走的返回 null。 */
        @Nullable
        private net.minecraft.world.level.pathfinder.Path out() {
            net.minecraft.world.level.pathfinder.Path best = null;
            double now = Math.sqrt(settler.blockPosition().distSqr(settler.danger)), clear = now >= settler.dangerRange - EDGE ? now - 1 : 0;
            for (int i = 0; i < TRIES && (best == null || clear < now - 1); i++) {
                var away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(settler, FAR, 6, settler.danger.getCenter());
                var path = away == null ? null : settler.getNavigation().createPath(away.x, away.y, away.z, 0);
                if (path == null) continue;
                double near = now;
                for (int node = path.getNextNodeIndex(); node < path.getNodeCount(); node++) near = Math.min(near, Math.sqrt(path.getNodePos(node).distSqr(settler.danger)));
                if (near < clear) continue;
                clear = near;
                best = path;
            }
            return best;
        }

        @Override
        public void start() {
            again = 0;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (settler.danger == null) return;
            if (!settler.inDanger(settler.blockPosition())) {
                settler.getNavigation().stop();
                settler.getLookControl().setLookAt(settler.danger.getCenter());
            } else if (--again <= 0 || settler.getNavigation().isDone()) {
                again = 40;
                var path = out();
                if (path != null) settler.getNavigation().moveTo(path, 1.3);
                else settler.getNavigation().stop();
            }
        }

        @Override
        public void stop() {
            settler.getNavigation().stop();
        }
    }

    /** 头在棕烟里（矿工还看井下的坏空气）就跑：先往营火跑，营火也在烟里就随便找一处干净的地方。 */
    static final class LeaveFumesGoal extends Goal {
        private final SettlerEntity settler;

        LeaveFumesGoal(SettlerEntity settler) {
            this.settler = settler;
            setFlags(EnumSet.of(Goal.Flag.MOVE));
        }

        private static boolean foul(SettlerEntity settler, BlockPos pos) {
            return settler.level() instanceof ServerLevel server && (com.trtr.latechem.HazardEvents.foulAir(server, pos) != null
                    || settler.profession() instanceof MinerJob && MinerJob.badAir(server, pos));
        }

        @Override
        public boolean canUse() {
            return settler.tickCount % 10 == 0 && foul(settler, BlockPos.containing(settler.getEyePosition()));
        }

        @Override
        public boolean canContinueToUse() {
            return !settler.getNavigation().isDone();
        }

        @Override
        public void start() {
            Settlement settlement = settler.settlement();
            if (settlement != null && settler.level() instanceof ServerLevel server && Awake.joined(server, settler.blockPosition(), settlement.center())
                    && !foul(settler, settlement.center().above())
                    && settler.getNavigation().moveTo(settlement.center().getX() + 0.5, settlement.center().getY(), settlement.center().getZ() + 0.5, 1.3)) {
                return;
            }
            for (int tries = 0; tries < 10; tries++) {
                var spot = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(settler, 16, 6);
                if (spot != null && !foul(settler, BlockPos.containing(spot).above())
                        && settler.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.3)) {
                    return;
                }
            }
        }

        @Override
        public void stop() {
            settler.getNavigation().stop();
        }
    }

    /**
     * 平时的工作循环：问职业下一步做什么，寻路走到目标旁边（{@link Reach} 判断到没到），按工人的效率等够时间，再执行。
     * 夜里不干活（值班的除外）；走不到（{@link Reach#GIVE_UP_TICKS} 刻没靠近）就放弃这一步，过一会儿重新计划；同一处接连走不到就告诉主人。
     */
    static final class WorkGoal extends Goal {
        /** 守着火等，不动手。 */
        private static final Runnable STAND_BY = () -> {};
        private final SettlerEntity settler;
        private final Reach reach;
        @Nullable
        private Profession.Task task;
        /** 到这一刻（实体的刻数）再计划下一步。 */
        private int idleUntil;
        private int wait;

        WorkGoal(SettlerEntity settler) {
            this.settler = settler;
            reach = new Reach(settler);
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Override
        public boolean canUse() {
            boolean idle = settler.profession() == null;
            if (settler.isTrader() || idle && (settler.carriedCount() == 0 || settler.settlement() == null) || settler.tickCount < idleUntil
                    || !settler.level().isDay() && (idle || !settler.profession().roundTheClock() && !settler.busy())) {
                return false;
            }
            task = settler.planTask();
            if (task == null && settler.busy()) task = new Profession.Task(settler.workstation(), settler.profession().pause(), STAND_BY);
            if (task == null) {
                Profession profession = settler.profession();
                idleUntil = settler.tickCount + (profession == null ? 100 : profession.pause());
            }
            return task != null;
        }

        @Override
        public boolean canContinueToUse() {
            return task != null && !settler.avoidingFumes();
        }

        @Override
        public void start() {
            wait = SettlerRules.actionTicks(task.playerTicks(), settler.satisfaction, settler.workDays, settler.paid);
            reach.start(task.target());
            if (settler.profession() != null) settler.hold(settler.profession().inHand(settler), wait + LONGEST_HOLD);
        }

        /** 走过去的这一路上也拿着。 */
        private static final int LONGEST_HOLD = 600;

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void tick() {
            if (task == null) return;
            BlockPos target = task.target();
            settler.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5, target.getZ() + 0.5);
            if (!reach.arrived()) {
                if (settler.profession() instanceof CarterJob carter && carter.leading(settler, target)) return; // the ox is behind: he waits for it
                if (reach.step()) return;
                if (reach.hopeless() && settler.level() instanceof ServerLevel server && settler.settlement() != null) {
                    Settlements.notify(server, settler.settlement(), Component.translatable("message.trtr.settler_cannot_reach",
                            settler.getName(), target.getX(), target.getY(), target.getZ()));
                }
                task = null;
                idleUntil = settler.tickCount + 60;
                return;
            }
            settler.getNavigation().stop();
            if (task.due() > 0 ? settler.level().getGameTime() >= task.due() : --wait <= 0) {
                task.action().run();
                settler.markWorked();
                if (task.action() != STAND_BY) settler.swing(InteractionHand.MAIN_HAND);
                settler.heldUntil = settler.tickCount + HELD_TICKS;
                task = null;
            }
        }

        @Override
        public void stop() {
            task = null;
            settler.getNavigation().stop();
        }
    }
}
