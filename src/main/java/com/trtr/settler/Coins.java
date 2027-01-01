package com.trtr.settler;

import java.util.function.ToDoubleFunction;

import com.trtr.TRTR;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.haulage.Carried;
import com.trtr.process.Coinage;
import com.trtr.process.Economy;
import com.trtr.process.SettlerRules;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 铸币（docs/021 货币）：手持币范右键开着盖、化开了的坩埚炉的炉口，一次倒 10 mol 出十枚币，
 * 币的成分就是那一勺金属液。币值 = 金属含量的价值（{@link Coinage}）。
 *
 * <p>币发出去还是那些币：工钱发到居民手里（{@link Settlement#people}），他们在集市上买东西，币又回到仓库。
 *
 * <p>浇铸走的是玩家交互事件而不是坩埚炉方块自己的代码：炉子认范靠的是 {@code CastShape} 枚举，外面加不进去。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Coins {
    /** 配料单里币范的形状名。 */
    public static final String SHAPE = "coin";

    private static volatile ToDoubleFunction<ItemStack> touchstone = stack -> Coinage.fineness(Compositions.of(stack));

    /**
     * 试金石钩子：行商验币时用它读成色（0～1）。默认直接读成分，等于一块完美的试金石；
     * 仪器模块可以换成有误差、要玩家手里真有试金石才准的实现。
     */
    public static void setTouchstone(ToDoubleFunction<ItemStack> assay) {
        touchstone = assay;
    }

    public static double assay(ItemStack coin) {
        return touchstone.applyAsDouble(coin);
    }

    /** 一枚币在这个文明等级下的价值；成色不足的打折。 */
    public static double value(ItemStack coin, int civLevel) {
        return Coinage.value(Compositions.of(coin), metal -> {
            double ingot = Economy.global().baseValue(Coinage.ingotOf(metal), civLevel);
            if (Double.isFinite(ingot)) return ingot / metalIn(Coinage.ingotOf(metal), metal);
            // 银锭没有自己的价，按里面的银算（Prices.contentValue），一枚银币也一样。
            double pure = Prices.contentValue(Compositions.with(SettlerModule.COIN.get(), Mixture.of(com.trtr.chem.Heat.AMBIENT_K, metal, 1)), civLevel);
            return Double.isFinite(pure) ? pure : 0;
        }, assay(coin));
    }

    /** 没有记录的那种锭里有多少这种金属，mol。 */
    private static double metalIn(String ingot, com.trtr.chem.Substance metal) {
        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(ingot));
        double held = Compositions.of(new ItemStack(item)).amountOf(metal);
        return held > 0 ? held : Compositions.INGOT_MOL;
    }

    /** 从坩埚里舀一次铸币；不够、没化开返回空。调用方负责检查炉盖。 */
    public static ItemStack cast(CrucibleFurnaceBlockEntity furnace) {
        double mol = Coinage.COIN_MOL * Coinage.COINS_PER_CAST;
        if (!furnace.crucible().canPour(furnace.temperature(), mol)) {
            return ItemStack.EMPTY;
        }
        Mixture poured = furnace.crucible().pour(mol);
        furnace.setChanged();
        ItemStack coins = Compositions.with(SettlerModule.COIN.get(), poured.scaled(1.0 / Coinage.COINS_PER_CAST));
        coins.setCount(Coinage.COINS_PER_CAST);
        com.trtr.forge.Workpieces.hot(coins, Math.min(furnace.temperature(), com.trtr.chem.MaterialProperties.liquidus(poured)), furnace.getLevel(), furnace.getBlockPos());
        return coins;
    }

    @SubscribeEvent
    public static void onUseMold(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(SettlerModule.COIN_MOLD.get())
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof CrucibleFurnaceBlockEntity furnace)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getEntity();
        String problem = event.getFace() != Direction.UP || !level.getBlockState(event.getPos()).getValue(CrucibleFurnaceBlock.OPEN) ? "lid_closed"
                : !furnace.crucible().molten(furnace.temperature()) ? "not_molten" : null;
        ItemStack coins = problem == null ? cast(furnace) : ItemStack.EMPTY;
        if (coins.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr." + (problem == null ? "not_enough_metal" : problem)), true);
            return;
        }
        com.trtr.handwork.Sherds.wearMold(held, player, event.getHand());
        ChargeSheets.note(level, event.getPos(), player, com.trtr.process.ChargeSheetRules.Kind.CAST, SHAPE);
        Carried.give(player, coins);
        level.playSound(null, event.getPos(), SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.7F, 1.4F);
        player.displayClientMessage(furnace.status(), true);
    }

    /** 发一个居民一天的工钱：从仓库取币交到他们手里，凑够 {@link SettlerRules#DAILY_WAGE} 的价值，多给的下次少给。 */
    static boolean payWage(ServerLevel level, Settlement settlement, int civLevel) {
        double ahead = settlement.wagePool();
        while (ahead + 1e-9 < SettlerRules.DAILY_WAGE) {
            var coins = settlement.store(level).draw(stack -> stack.is(SettlerModule.COIN.get()) && value(stack, civLevel) > 0, 1);
            if (coins.isEmpty()) {
                settlement.setWagePool(ahead);
                return false;
            }
            settlement.people().put(coins.getFirst());
            ahead += value(coins.getFirst(), civLevel);
        }
        settlement.setWagePool(ahead - SettlerRules.DAILY_WAGE);
        return true;
    }

    /** 居民手里花得出去多少：预支的工钱要扣掉。 */
    static double savings(Settlement settlement, int civLevel) {
        return Math.max(0, settlement.people().value(civLevel) - settlement.wagePool());
    }

    /** 居民从仓库买走值 price 的东西：钱够就把币交回仓库，找不开的零头记着。钱不够返回 false，什么也没动。 */
    static boolean spend(ServerLevel level, Settlement settlement, double price, int civLevel) {
        if (savings(settlement, civLevel) + 1e-9 < price) return false;
        double ahead = settlement.wagePool() + price;
        for (ItemStack coin = settlement.people().draw(ahead, civLevel); !coin.isEmpty(); coin = settlement.people().draw(ahead, civLevel)) {
            double worth = value(coin, civLevel);
            if (!settlement.store(level).insert(coin.copy()).isEmpty()) { // no room in the store: they keep it till there is
                settlement.people().put(coin);
                break;
            }
            ahead -= worth;
        }
        settlement.setWagePool(ahead);
        return true;
    }

    private Coins() {}
}
