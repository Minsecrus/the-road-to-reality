package com.trtr.settler;

import java.util.List;
import java.util.function.Predicate;

import com.trtr.life.LifeBlocks.PenBlock;
import com.trtr.life.LifeModule;
import com.trtr.life.PenBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * 牧人（docs/021 职业表"畜栏：喂养、剪毛、挤奶、收粪"；docs/020 畜栏）。工位是一口粪槽（畜栏），管它周围
 * {@link PenBlock#RANGE} 格内的牲畜：
 *
 * <ul>
 * <li><b>添料</b>：槽里的草料不够圈里的牲口吃一天，就从仓库取干草和秸秆添上；粮食和种子不动。</li>
 * <li><b>收粪</b>：槽里攒下粪就起出来交仓库（他的"手"点粪槽，吃进去多少出多少，和玩家一样）。</li>
 * <li><b>剪毛</b>：长好毛的羊剪下来——不要剪刀，一只羊一份羊毛，和它身上的颜色一样。</li>
 * <li><b>喂养</b>：栏里的成年牲畜不到 {@value #HERD} 头时，从仓库取它们吃的东西，两头两头地喂到发情，让它们自己繁殖；
 * 到了数就不再喂，免得把粮仓喂空。</li>
 * <li><b>割草</b>：闲着的时候拿镰刀到圈外的草地上割草，攒够两季的干草为止。</li>
 * <li><b>挤奶</b>：栏里有成年奶牛时，每天从仓库取一只空桶挤一桶奶交回去。</li>
 * </ul>
 * "带徒弟"的凭据：主人背包里有过粪肥或羊毛。
 */
public final class HerderJob extends Profession {
    public static final int HERD = 8;
    private static final String FED = "fed";
    private static final String MILKED = "milked";
    private static final Predicate<ItemStack> FODDER = stack -> stack.is(Items.WHEAT);
    /** 往槽里添的只有草：干草捆和秸秆、割来的草。粮食和种子留给人。 */
    private static final Predicate<ItemStack> FORAGE = stack -> stack.is(Items.HAY_BLOCK) || stack.is(com.trtr.TRTRItems.PLANT_FIBER.get())
            || stack.is(LifeModule.HAY_BALE_ITEM.get());
    private static final Predicate<ItemStack> SICKLE = stack -> stack.getItem() instanceof com.trtr.life.LifeItems.SickleItem;
    /** 割草走这么远。 */
    private static final int MEADOW = 24;
    /** 仓库里的干草够圈里的牲口吃这么多天，就不再割：留着过草不长的那一季。 */
    private static final double RESERVE_DAYS = 2 * com.trtr.process.SoilRules.SEASON_DAYS;
    private static final int FORAGE_PER_TRIP = 32;
    private static final Predicate<ItemStack> PAIL = com.trtr.fluid.WaterPails::empty;

    HerderJob() {
        super("herder");
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(LifeModule.MANURE_PEN.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(LifeModule.MANURE.get()) || stack.is(net.minecraft.tags.ItemTags.WOOL);
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        PenBlockEntity pen = PenBlock.pen(level, station);
        if (pen == null) return null;
        List<Animal> herd = level.getEntitiesOfClass(Animal.class, new AABB(station).inflate(PenBlock.RANGE), Animal::isAlive);
        if (pen.dung() > 0) {
            return new Task(station, 20, () -> Hands.click(worker, level, station, null));
        }
        if (pen.shortOfFodder()) {
            if (worker.carried(FORAGE) > 0) {
                return new Task(station, 20, () -> {
                    for (ItemStack load = worker.takeCarried(FORAGE); !load.isEmpty(); load = worker.takeCarried(FORAGE)) {
                        ItemStack rest = pen.feed(load, false);
                        if (!rest.isEmpty()) {
                            worker.carry(rest);
                            break;
                        }
                    }
                });
            }
            Task forage = fetch(worker, level, FORAGE, FORAGE_PER_TRIP);
            if (forage != null) return forage;
        }
        for (Animal animal : herd) {
            if (animal instanceof Sheep sheep && sheep.readyForShearing()) {
                return new Task(sheep.blockPosition(), 20, () -> {
                    if (!sheep.readyForShearing()) return;
                    sheep.setSheared(true);
                    var wool = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                            net.minecraft.resources.ResourceLocation.withDefaultNamespace(sheep.getColor().getName() + "_wool"));
                    worker.carry(new ItemStack(wool == Items.AIR ? Blocks.WHITE_WOOL.asItem() : wool));
                });
            }
        }
        // 挤奶（docs/021 职业表）：栏里有成年奶牛、身上带着空桶（仓库里取的原版桶或木桶），一天一桶，交回仓库。
        long milkDay = Settlements.day(level);
        if (worker.jobData().getLong(MILKED) != milkDay + 1) {
            var cow = herd.stream().filter(animal -> animal instanceof net.minecraft.world.entity.animal.Cow && com.trtr.life.Husbandry.hasMilk(animal))
                    .findFirst().orElse(null);
            if (cow != null) {
                if (worker.carried(PAIL) < 1) {
                    Task pail = fetch(worker, level, PAIL, 1);
                    if (pail != null) return pail;
                } else {
                    return new Task(cow.blockPosition(), 20, () -> {
                        ItemStack pail = worker.takeCarried(PAIL);
                        if (pail.isEmpty()) return;
                        com.trtr.life.Husbandry.milked(cow);
                        worker.carry(com.trtr.life.MilkPails.milked(pail));
                        worker.jobData().putLong(MILKED, milkDay + 1);
                    });
                }
            }
        }
        if (worker.carried(FODDER.or(SICKLE).or(FORAGE).negate()) > 0) {
            Task deposit = deposit(worker, level, FODDER.or(SICKLE).or(FORAGE));
            if (deposit != null) return deposit;
        }
        // Breeding: a pair of grown animals that eat wheat and are ready for it, while the herd is small.
        long grown = herd.stream().filter(animal -> !animal.isBaby()).count();
        long day = Settlements.day(level);
        if (grown < HERD && worker.jobData().getLong(FED) != day + 1) {
            // Two of the same kind: a cow and a sheep both eat wheat, but nothing comes of feeding one of each.
            List<Animal> ready = herd.stream().filter(animal -> !animal.isBaby() && animal.canFallInLove()
                    && animal.isFood(new ItemStack(Items.WHEAT))).toList();
            List<Animal> pair = ready.stream().map(Animal::getType).distinct()
                    .map(type -> ready.stream().filter(animal -> animal.getType() == type).limit(2).toList())
                    .filter(same -> same.size() == 2).findFirst().orElse(List.of());
            if (pair.size() == 2) {
                if (worker.carried(FODDER) < 2) {
                    Task fodder = fetch(worker, level, FODDER, 2 - worker.carried(FODDER));
                    if (fodder != null) return fodder;
                } else {
                    return new Task(pair.get(0).blockPosition(), 20, () -> {
                        for (Animal animal : pair) {
                            if (!worker.takeCarried(FODDER).isEmpty()) animal.setInLove(null);
                        }
                        worker.jobData().putLong(FED, day + 1); // one pair a day
                    });
                }
            }
        }
        Task hay = mow(worker, level, station, pen);
        if (hay != null) return hay;
        return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
    }

    /** 闲下来就拿镰刀去外头割草，留着茬，一片一片地割，攒够过冬的为止。圈边上的草留给牲口自己啃。 */
    private static Task mow(SettlerEntity worker, ServerLevel level, BlockPos station, PenBlockEntity pen) {
        if (worker.carried(FORAGE) >= CARRY_LIMIT) return deposit(worker, level, SICKLE);
        if (pen.appetite() <= 0 || !available(worker, level, new Need(SICKLE, 1))) return null;
        double stored = worker.stores().stream().mapToDouble(store -> store.count(com.trtr.TRTRItems.PLANT_FIBER.get()) * kg("trtr:plant_fiber")
                + store.count(LifeModule.HAY_BALE_ITEM.get()) * kg("trtr:hay_bale") + store.count(Items.HAY_BLOCK) * kg("minecraft:hay_block")).sum();
        if (stored >= RESERVE_DAYS * pen.appetite()) return null;
        BlockPos sward = Work.nearest(level, station, MEADOW, 2, worker.blockPosition(), (pos, state) -> state.is(Blocks.GRASS_BLOCK)
                && !pos.closerThan(station, 2 * PenBlock.RANGE) && com.trtr.life.Pasture.worthMowing(level, pos));
        if (sward == null) return null;
        if (worker.carried(SICKLE) < 1) return fetch(worker, level, SICKLE, 1);
        return new Task(sward.above(), 20, () -> {
            ItemStack hay = com.trtr.life.Pasture.mow(level, sward, 1);
            if (!hay.isEmpty()) worker.carry(hay);
        });
    }

    private static double kg(String item) {
        return com.trtr.process.PlantMatter.of(item).dryKg();
    }
}
