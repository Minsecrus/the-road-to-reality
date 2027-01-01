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

    private static Nutrients kept(Animal animal) {
        CompoundTag body = body(animal);
        return body.contains("n") ? new Nutrients(body.getDouble("n"), body.getDouble("p"), body.getDouble("k")) : Grazing.MILK;
    }

    private static void keep(Animal animal, Nutrients amount, double condition) {
        CompoundTag body = body(animal);
        body.putDouble("n", amount.n());
        body.putDouble("p", amount.p());
        body.putDouble("k", amount.k());
        body.putDouble("condition", Math.max(0, Math.min(1, condition)));
        write(animal, body);
    }

    static double appetite(Animal animal) {
        return PlantMatter.feedPerDay(animal.getBbWidth() * animal.getBbWidth() * animal.getBbHeight());
    }

    /** 吃草的：牛、羊、马，别的模组里吃小麦的也算。 */
    static boolean grazes(Animal animal) {
        return animal.isFood(new ItemStack(Items.WHEAT));
    }

    /**
     * 过了 days 天，吃到了 kg 公斤、里面有 eaten。返回排出来的那一份：长个的、下奶的留一点，留够了就全排出来。
     */
    static Nutrients ate(Animal animal, double days, double kg, Nutrients eaten) {
        double wanted = appetite(animal) * days;
        double share = wanted <= 0 ? 1 : Math.min(1, kg / wanted);
        double condition = condition(animal) + days * (share - (1 - share) * Grazing.RECOVERS_DAYS / Grazing.ENDURES_DAYS) / Grazing.RECOVERS_DAYS;
        Nutrients has = kept(animal);
        boolean room = animal.isBaby() || has.n() < Grazing.MILK.n() * (animal instanceof Cow || animal instanceof Goat ? 2 : 0);
        Nutrients keeps = room ? Grazing.kept(eaten) : Nutrients.NONE;
        keep(animal, has.plus(keeps), condition);
        return eaten.minus(keeps);
    }

    /** 十秒一回：离开槽子的牲口就近啃草，粪落在脚下。停了一阵才算的，照过去的天数一次补上，方圆几步里有多少草吃多少。 */
    static void graze(ServerLevel level, Animal animal) {
        CompoundTag body = body(animal);
        long now = level.getDayTime();
        long last = body.contains("at") ? body.getLong("at") : now;
        body.putLong("at", now);
        write(animal, body);
        double days = (now - last) / (double) Freshness.TICKS_PER_DAY;
        if (days <= 0 || !grazes(animal) || atManger(level, animal)) return;
        double wanted = appetite(animal) * days;
        double eaten = 0;
        int reach = days > 0.1 ? ROAMS : REACH;
        BlockPos feet = animal.blockPosition();
        // Good grass first, wherever it stands within reach; only when all of it is down to the stubble do they bite to the root.
        for (double leave : new double[] {Grazing.STUBBLE_KG, 0}) {
            for (int ring = 0; ring <= reach && eaten < wanted - 1e-9; ring++) {
                for (BlockPos near : BlockPos.betweenClosed(feet.offset(-ring, -1, -ring), feet.offset(ring, 0, ring))) {
                    if (Math.max(Math.abs(near.getX() - feet.getX()), Math.abs(near.getZ() - feet.getZ())) != ring || !level.isLoaded(near)) continue;
                    eaten += Pasture.take(level, near.immutable(), wanted - eaten, leave, Grazing.nutrients(1));
                    if (eaten >= wanted - 1e-9) break;
                }
            }
        }
        Nutrients dropped = ate(animal, days, eaten, Grazing.nutrients(eaten));
        drop(level, animal, dropped);
        if (animal.isBaby() && thin(animal)) animal.setAge(animal.getAge() - (int) Math.min(6000, now - last)); // it does not grow on nothing
        if (thin(animal) && level.random.nextInt(4) == 0) animal.playAmbientSound(); // hungry beasts do not keep quiet
    }

    /** 粪一坨一坨地落，不是一路撒：攒够一坨才落在脚下那格地上。 */
    private static final double PAT_N = 0.3;

    private static void drop(ServerLevel level, Animal animal, Nutrients dung) {
        CompoundTag body = body(animal);
        Nutrients held = new Nutrients(body.getDouble("dung_n"), body.getDouble("dung_p"), body.getDouble("dung_k")).plus(dung);
        if (held.n() >= PAT_N && Soils.enabled(level)) {
            Soils.add(level, animal.getOnPos(), new Dose(held, 0, 0, 0));
            held = Nutrients.NONE;
        }
        body.putDouble("dung_n", held.n());
        body.putDouble("dung_p", held.p());
        body.putDouble("dung_k", held.k());
        write(animal, body);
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
        return !animal.isBaby() && !thin(animal) && kept(animal).n() >= Grazing.MILK.n() - 1e-9;
    }

    /** 挤走一桶。 */
    public static void milked(Animal animal) {
        keep(animal, kept(animal).minus(Grazing.MILK).positive(), condition(animal));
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

    @SubscribeEvent
    public static void onMating(BabyEntitySpawnEvent event) {
        if (event.getParentA() instanceof Animal a && event.getParentB() instanceof Animal b && (thin(a) || thin(b))) {
            event.setCanceled(true);
            a.resetLove();
            b.resetLove();
        }
    }

    @SubscribeEvent
    public static void onSlaughter(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Animal animal) || !thin(animal)) return;
        event.getDrops().removeIf(drop -> meagre(animal, drop));
    }

    private static boolean meagre(Animal animal, ItemEntity drop) {
        ItemStack stack = drop.getItem();
        if (!stack.is(LifeModule.RAW_MEAT) && !stack.is(LifeModule.RAW_FAT.get())) return false;
        stack.setCount(stack.getCount() / 2);
        return stack.isEmpty();
    }

    /** 羊啃草不再把整块草皮啃成泥：草少了多少由 {@link Pasture} 记，啃过头才见土。 */
    @SubscribeEvent
    public static void onSheepEats(EntityMobGriefingEvent event) {
        if (event.getEntity() instanceof Sheep) event.setCanGrief(false);
    }

    private Husbandry() {}
}
