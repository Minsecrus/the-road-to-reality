package com.trtr.life;

import com.trtr.TRTR;
import com.trtr.fluid.WaterPails;
import com.trtr.process.Freshness;
import com.trtr.process.Grazing;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import com.trtr.process.SoilRules.Dose;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.goat.Goat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 一头牲口身上的账（docs/020 养畜）：膘还有几成，攒着多少要长成肉、挤成奶的氮磷钾。
 *
 * <p>圈里的在槽边吃（{@link PenBlockEntity}），放出去的啃脚边的草（{@link Pasture}）。吃下去的留一点在身上，
 * 其余随粪还回脚下的地。没得吃就掉膘：不下奶、不发情、崽子不长，宰了也没多少肉；不会饿死，喂几天又养回来。
 * 这里下的崽，肉要一口一口吃出来：刚长成就宰，没有几块肉。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Husbandry {
    private static final String TAG = "trtrBody";
    /** 走着吃，一回能啃到身边这么远。隔很久才算一回时走得远一点。 */
    private static final int REACH = 2, ROAMS = 8;

    private static CompoundTag body(Animal animal) {
        return animal.getPersistentData().getCompound(TAG);
    }

    private static void write(Animal animal, CompoundTag body) {
        animal.getPersistentData().put(TAG, body);
    }

    /** 膘还有几成。没记过的（野的、刚买来的）是足的。 */
    public static double condition(Animal animal) {
        return body(animal).contains("condition") ? body(animal).getDouble("condition") : 1;
    }

    /** 瘦得不成样子了。 */
    public static boolean thin(Animal animal) {
        return condition(animal) < Grazing.THIN;
    }

    /** 身上的三份：肉里的、奶里的、肚子里还没落地的粪。 */
    private static final String FLESH = "flesh", UDDER = "milk", DUNG = "dung";

    private static Nutrients held(Animal animal, String part, Nutrients unknown) {
        CompoundTag body = body(animal);
        return body.contains(part + "_n") ? new Nutrients(body.getDouble(part + "_n"), body.getDouble(part + "_p"), body.getDouble(part + "_k")) : unknown;
    }

    private static void hold(Animal animal, String part, Nutrients amount) {
        CompoundTag body = body(animal);
        body.putDouble(part + "_n", amount.n());
        body.putDouble(part + "_p", amount.p());
        body.putDouble(part + "_k", amount.k());
        write(animal, body);
    }

    /** 长足了的肉里有多少：牛三块肉。野的、买来的已经长足，那是它在别处吃出来的；这里下的崽从零长起。 */
    private static Nutrients grown(Animal animal) {
        var size = animal.getType().getDimensions();
        return PlantFood.MEAT.times(3 * PlantMatter.feedPerDay(size.width() * size.width() * size.height()) / PlantMatter.COW_FEED_KG);
    }

    private static Nutrients flesh(Animal animal) {
        return held(animal, FLESH, grown(animal));
    }

    private static Nutrients udder(Animal animal) {
        return held(animal, UDDER, Grazing.MILK);
    }

    /** 身上带着的全部：肉、奶、还没落地的粪。 */
    public static Nutrients carries(Animal animal) {
        return flesh(animal).plus(udder(animal)).plus(held(animal, DUNG, Nutrients.NONE));
    }

    /** 测试、摆拍：这头牲口的膘是几成，从此刻算起。 */
    public static void setCondition(Animal animal, double condition) {
        CompoundTag body = body(animal);
        body.putDouble("condition", condition);
        body.putLong("at", animal.level().getDayTime());
        write(animal, body);
        animal.setData(LifeModule.FLESHINESS.get(), Math.round(condition * 10) / 10F);
    }

    /** 测试：把上次吃草的时刻往前拨。 */
    public static void backdate(Animal animal, long ticks) {
        CompoundTag body = body(animal);
        body.putLong("at", (body.contains("at") ? body.getLong("at") : animal.level().getDayTime()) - ticks);
        write(animal, body);
    }

    private static boolean milks(Animal animal) {
        return !animal.isBaby() && (animal instanceof Cow || animal instanceof Goat);
    }

    static double appetite(Animal animal) {
        return PlantMatter.feedPerDay(animal.getBbWidth() * animal.getBbWidth() * animal.getBbHeight());
    }

    /** 吃草的：牛、羊、马，别的模组里吃小麦的也算。 */
    static boolean grazes(Animal animal) {
        return animal.isFood(new ItemStack(Items.WHEAT));
    }

    /**
     * 过了 days 天，吃到了 kg 公斤、里面有 eaten。返回排出来的那一份：先下奶，再长肉，留够了就全排出来。
     */
    static Nutrients ate(Animal animal, double days, double kg, Nutrients eaten) {
        double wanted = appetite(animal) * days;
        double share = wanted <= 0 ? 1 : Math.min(1, kg / wanted);
        double was = condition(animal);
        CompoundTag body = body(animal);
        double now = was + Math.max(-days / Grazing.ENDURES_DAYS, Math.min(days / Grazing.RECOVERS_DAYS, share - was));
        body.putDouble("condition", now);
        write(animal, body);
        float seen = Math.round(now * 10) / 10F; // in tenths: nobody sees finer, and it is sent only when it changes
        if (animal.getData(LifeModule.FLESHINESS.get()) != seen) animal.setData(LifeModule.FLESHINESS.get(), seen);
        Nutrients keeps = Grazing.kept(eaten);
        String into = milks(animal) && udder(animal).n() < 2 * Grazing.MILK.n() ? UDDER : flesh(animal).n() < grown(animal).n() ? FLESH : null;
        if (into == null) return eaten;
        hold(animal, into, (into.equals(UDDER) ? udder(animal) : flesh(animal)).plus(keeps));
        return eaten.minus(keeps);
    }

    /** 隔这么多天才算的，是离开过：不能拿眼前的草去顶那么多天的口粮，草自己也长了那么多天。 */
    private static final double AWAY_DAYS = 0.1;

    /**
     * 十秒一回：离开槽子的牲口就近啃草，粪落在脚下。离开很久回来的，先看这片草一天长得出多少、这群牲口一天要吃多少：
     * 长得出的那几成一直有得吃；长不出的，就把剩下的草啃光。
     */
    public static void graze(ServerLevel level, Animal animal) {
        CompoundTag body = body(animal);
        long now = level.getDayTime();
        long last = body.contains("at") ? body.getLong("at") : now;
        body.putLong("at", now);
        write(animal, body);
        double days = (now - last) / (double) Freshness.TICKS_PER_DAY;
        if (days <= 0 || !grazes(animal) || atManger(level, animal)) return;
        double wanted = appetite(animal) * days;
        double grew = 0; // the share of what it wanted that grew again while nobody looked
        int reach = REACH;
        BlockPos feet = animal.blockPosition();
        if (days > AWAY_DAYS) {
            reach = ROAMS;
            double mouths = level.getEntitiesOfClass(Animal.class, animal.getBoundingBox().inflate(ROAMS), other -> other.isAlive() && grazes(other))
                    .stream().mapToDouble(Husbandry::appetite).sum();
            for (BlockPos near : BlockPos.betweenClosed(feet.offset(-ROAMS, -1, -ROAMS), feet.offset(ROAMS, 0, ROAMS))) {
                if (level.isLoaded(near)) grew += Pasture.mostPerDay(level, near);
            }
            grew = Math.min(1, grew / mouths);
        }
        double bite = grew >= 1 ? Math.min(wanted, appetite(animal)) : wanted * (1 - grew);
        double eaten = 0;
        // Good grass first, wherever it stands within reach; only when all of it is down to the stubble do they bite to the root.
        for (double leave : new double[] {Grazing.STUBBLE_KG, 0}) {
            for (int ring = 0; ring <= reach && eaten < bite - 1e-9; ring++) {
                for (BlockPos near : BlockPos.betweenClosed(feet.offset(-ring, -1, -ring), feet.offset(ring, 0, ring))) {
                    if (Math.max(Math.abs(near.getX() - feet.getX()), Math.abs(near.getZ() - feet.getZ())) != ring || !level.isLoaded(near)) continue;
                    eaten += Pasture.take(level, near.immutable(), bite - eaten, leave, Grazing.nutrients(1));
                    if (eaten >= bite - 1e-9) break;
                }
            }
        }
        // What grew and was eaten in the meantime went back to the same ground; only what stands there now changes hands.
        Nutrients dropped = ate(animal, days, eaten + grew * wanted, Grazing.nutrients(eaten));
        drop(level, animal, dropped);
        if (animal.isBaby() && thin(animal)) animal.setAge(animal.getAge() - (int) Math.min(Larder.ROUND, now - last)); // it does not grow on nothing
        if (thin(animal) && level.random.nextInt(10) == 0) animal.playAmbientSound(); // hungry beasts do not keep quiet
    }

    /** 粪一坨一坨地落，不是一路撒：攒够一坨才落在脚下那格地上。 */
    private static final double PAT_N = 0.3;

    private static void drop(ServerLevel level, Animal animal, Nutrients dung) {
        Nutrients pat = held(animal, DUNG, Nutrients.NONE).plus(dung);
        if (pat.n() >= PAT_N && Soils.enabled(level)) {
            Soils.add(level, animal.getOnPos(), new Dose(pat, 0, 0, 0));
            pat = Nutrients.NONE;
        }
        hold(animal, DUNG, pat);
    }

    /** 身边的粪槽里有料，它就在槽边吃，账在那边。 */
    private static boolean atManger(ServerLevel level, Animal animal) {
        int r = LifeBlocks.PenBlock.RANGE;
        BlockPos at = animal.blockPosition();
        for (int x = at.getX() - r >> 4; x <= at.getX() + r >> 4; x++) {
            for (int z = at.getZ() - r >> 4; z <= at.getZ() + r >> 4; z++) {
                var chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof PenBlockEntity pen && pen.hasFodder() && pen.reaches(animal)) return true;
                }
            }
        }
        return false;
    }

    // ---- 奶

    /** 挤得出一桶奶。 */
    public static boolean hasMilk(Animal animal) {
        return !animal.isBaby() && !thin(animal) && udder(animal).n() >= Grazing.MILK.n() - 1e-9;
    }

    /** 挤走一桶。 */
    public static void milked(Animal animal) {
        hold(animal, UDDER, udder(animal).minus(Grazing.MILK).positive());
    }

    /** 拿桶挤奶：瘦牛、刚挤过的牛没有奶。比原版的挤奶、木桶挤奶都先问。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onMilk(PlayerInteractEvent.EntityInteract event) {
        ItemStack held = event.getItemStack();
        boolean pail = held.is(Items.BUCKET) || WaterPails.isWooden(held) && WaterPails.empty(held);
        if (!pail || !(event.getTarget() instanceof Animal animal) || animal.isBaby() || !(animal instanceof Cow || animal instanceof Goat)) return;
        if (event.getLevel().isClientSide()) return;
        if (hasMilk(animal)) {
            milked(animal);
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        event.getEntity().displayClientMessage(Component.translatable(thin(animal) ? "message.trtr.udder_thin" : "message.trtr.udder_empty"), true);
    }

    // ---- 瘦牲口

    /** 瘦的不发情：喂到嘴边的先填肚子，和在槽边吃一样算，吃几顿饱的就养回来。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onHandFed(PlayerInteractEvent.EntityInteract event) {
        ItemStack held = event.getItemStack();
        if (!(event.getTarget() instanceof Animal animal) || animal.isBaby() || !animal.isFood(held) || !grazes(animal)) return;
        PlantMatter.Matter food = PlantFood.matter(held);
        if (!(event.getLevel() instanceof ServerLevel level) || food == null || !thin(animal)) return;
        drop(level, animal, ate(animal, food.dryKg() / appetite(animal), food.dryKg(), food.nutrients()));
        held.consume(1, event.getEntity());
        animal.playSound(animal.getEatingSound(held), 1, 1);
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        event.getEntity().displayClientMessage(Component.translatable("message.trtr.beast_thin"), true);
    }

    @SubscribeEvent
    public static void onMating(BabyEntitySpawnEvent event) {
        if (!(event.getParentA() instanceof Animal a) || !(event.getParentB() instanceof Animal b)) return;
        if (thin(a) || thin(b)) {
            event.setCanceled(true);
            a.resetLove();
            b.resetLove();
        } else if (event.getChild() instanceof Animal child && grazes(child)) {
            hold(child, FLESH, Nutrients.NONE); // what it will weigh it has yet to eat
            hold(child, UDDER, Nutrients.NONE);
        }
    }

    /** 宰了：肉里的氮是它吃出来的，长到几成就有几成的肉，瘦的再少一半；血、下水和没长成肉的落在地上。 */
    @SubscribeEvent
    public static void onSlaughter(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Animal animal) || !(animal.level() instanceof ServerLevel level) || animal.isBaby() || !grazes(animal)) return;
        double flesh = flesh(animal).n() / grown(animal).n() * (thin(animal) ? 0.5 : 1);
        Nutrients left = flesh(animal).plus(udder(animal)).plus(held(animal, DUNG, Nutrients.NONE));
        for (ItemEntity drop : java.util.List.copyOf(event.getDrops())) {
            ItemStack stack = drop.getItem();
            boolean meat = PlantFood.isMeat(stack);
            if (!meat && !stack.is(LifeModule.RAW_FAT.get())) continue;
            stack.setCount(com.trtr.process.SoilRules.scaledCount(stack.getCount(), Math.min(1, flesh), level.random.nextDouble()));
            if (meat) left = left.minus(PlantFood.MEAT.times(stack.getCount()));
            if (stack.isEmpty()) event.getDrops().remove(drop);
        }
        if (!left.positive().isEmpty() && Soils.enabled(level)) Soils.add(level, animal.getOnPos(), new Dose(left.positive(), 0, 0, 0));
    }

    /** 羊啃草不再把整块草皮啃成泥：草少了多少由 {@link Pasture} 记，啃过头才见土。 */
    @SubscribeEvent
    public static void onSheepEats(EntityMobGriefingEvent event) {
        if (event.getEntity() instanceof Sheep) event.setCanGrief(false);
    }

    private Husbandry() {}
}
