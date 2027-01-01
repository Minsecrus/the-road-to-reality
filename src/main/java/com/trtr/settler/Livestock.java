package com.trtr.settler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import com.trtr.process.Economy;
import com.trtr.process.Freight;
import com.trtr.process.TradeRules;
import com.trtr.process.Way;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

/**
 * 行商牵来的牲畜（docs/021 行商货物"种子、牲畜"）。卖的是真牲口：行商每次来牵着 {@value #KINDS} 种，拴在他身后；
 * 货架上只摆一个代表它们的图标，买下一头，绳子就交到买主手里。没卖掉的跟他走。
 *
 * <p>哪几种、每次几头、从多远赶来在 {@code trader_goods/*.json} 的 {@code animals} 里，
 * 值多少在价值表里，键是 {@code entity:<实体 id>}。
 */
public final class Livestock {
    /** 一趟牵几种。 */
    public static final int KINDS = 2;
    private static final String HERD = "herd";
    /** 走散的牲口离他这么近还算他牵着的。 */
    private static final double NEAR = 24;

    /** 货架上这一件是哪种牲口；不是牲口返回 null。 */
    @Nullable
    public static EntityType<?> typeOf(ItemStack stack) {
        return stack.getItem() instanceof SpawnEggItem egg ? egg.getType(stack) : null;
    }

    /** 一头牲口的基准价值；价值表里没有返回 NaN。 */
    public static double value(EntityType<?> type, int civLevel) {
        return Economy.global().baseValue("entity:" + BuiltInRegistries.ENTITY_TYPE.getKey(type), civLevel);
    }

    /** 一个赶牲口的人一趟赶这么多头，一路的花费摊到每头上。 */
    private static final int DROVE = 20;

    /** 这一趟牵哪几种：随便挑 {@link #KINDS} 种，摆在货架最前面。牲口自己走路，花的只有赶牲口的人的工夫。 */
    static List<SettlerEntity.Offer> offers(ServerLevel level, Settlement settlement) {
        List<TradeRules.Good> kinds = new ArrayList<>(TraderGoods.animals());
        Collections.shuffle(kinds, new java.util.Random(level.random.nextLong()));
        List<SettlerEntity.Offer> offers = new ArrayList<>();
        for (TradeRules.Good good : kinds) {
            ResourceLocation id = ResourceLocation.tryParse(good.item());
            EntityType<?> type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
            SpawnEggItem icon = type == null ? null : SpawnEggItem.byId(type);
            if (icon == null || offers.size() >= KINDS) continue;
            ItemStack stack = new ItemStack(icon, good.count());
            stack.set(DataComponents.ITEM_NAME, type.getDescription());
            double way = Freight.drove(Way.untrodden(good.distance())) + Freight.drove(settlement.landWay());
            offers.add(new SettlerEntity.Offer(stack, way / DROVE));
        }
        return offers;
    }

    /** 行商进了世界以后，把货架上的牲口牵到他身后。 */
    static void bring(ServerLevel level, SettlerEntity trader) {
        List<UUID> herd = new ArrayList<>();
        for (SettlerEntity.Offer offer : trader.offers()) {
            EntityType<?> type = typeOf(offer.stack());
            for (int head = 0; type != null && head < offer.stack().getCount(); head++) {
                if (!(type.create(level) instanceof Mob animal)) continue;
                animal.moveTo(trader.getX() + level.random.nextDouble() - 0.5, trader.getY(), trader.getZ() + level.random.nextDouble() - 0.5,
                        level.random.nextFloat() * 360, 0);
                if (animal instanceof AbstractHorse horse) horse.setTamed(true);
                animal.setPersistenceRequired();
                level.addFreshEntity(animal);
                animal.setLeashedTo(trader, true);
                herd.add(animal.getUUID());
            }
        }
        remember(trader, herd);
    }

    private static List<UUID> herd(SettlerEntity trader) {
        List<UUID> herd = new ArrayList<>();
        for (Tag tag : trader.jobData().getList(HERD, Tag.TAG_INT_ARRAY)) herd.add(NbtUtils.loadUUID(tag));
        return herd;
    }

    private static void remember(SettlerEntity trader, List<UUID> herd) {
        ListTag list = new ListTag();
        herd.forEach(id -> list.add(NbtUtils.createUUID(id)));
        CompoundTag data = trader.jobData();
        data.put(HERD, list);
    }

    /** 他手里还活着、没走远、也没被别人牵走的牲口。 */
    private static List<Mob> present(ServerLevel level, SettlerEntity trader) {
        List<Mob> present = new ArrayList<>();
        for (UUID id : herd(trader)) {
            if (level.getEntity(id) instanceof Mob animal && animal.isAlive() && animal.distanceTo(trader) <= NEAR
                    && (!animal.isLeashed() || animal.getLeashHolder() == trader)) {
                present.add(animal);
            }
        }
        return present;
    }

    /** 隔一会儿点一遍数：死了的、被牵走的从货架上去掉，挣脱的叫回来。 */
    static void tend(ServerLevel level, SettlerEntity trader) {
        List<Mob> present = present(level, trader);
        for (Mob animal : present) {
            if (!animal.isLeashed()) animal.getNavigation().moveTo(trader, 1.0);
        }
        for (SettlerEntity.Offer offer : trader.offers()) {
            EntityType<?> type = typeOf(offer.stack());
            if (type != null) offer.stack().setCount((int) present.stream().filter(animal -> animal.getType() == type).count());
        }
    }

    /** 卖出一头：绳子交给买主。买主牵不了（离得远、不是真玩家）就留在原地，绳子落在地上。没有了返回 null。 */
    @Nullable
    static Mob hand(ServerLevel level, SettlerEntity trader, SettlerEntity.Offer offer, Player buyer) {
        EntityType<?> type = typeOf(offer.stack());
        Mob animal = present(level, trader).stream().filter(mob -> mob.getType() == type).findFirst().orElse(null);
        if (animal == null) return null;
        List<UUID> herd = herd(trader);
        herd.remove(animal.getUUID());
        remember(trader, herd);
        offer.stack().shrink(1);
        if (animal instanceof AbstractHorse horse) horse.setOwnerUUID(buyer.getUUID());
        if (buyer instanceof FakePlayer) {
            animal.dropLeash(true, true);
        } else {
            if (animal.distanceTo(buyer) > 6) animal.moveTo(trader.getX(), trader.getY(), trader.getZ());
            animal.setLeashedTo(buyer, true);
        }
        return animal;
    }

    /** 行商上路：没卖掉的一起走。 */
    static void depart(ServerLevel level, SettlerEntity trader) {
        for (Mob animal : present(level, trader)) {
            animal.dropLeash(true, false);
            animal.discard();
        }
    }

    private Livestock() {}
}
