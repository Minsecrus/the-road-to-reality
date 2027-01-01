package com.trtr.settler;

import java.util.function.ToDoubleFunction;

import com.trtr.TRTR;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Mixture;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.Coinage;
import com.trtr.process.Economy;
import com.trtr.process.SettlerRules;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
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
 * 铸币（docs/021 货币）：文明等级 4 起，手持币范右键开着盖、化开了的坩埚炉的炉口，一次倒 10 mol 出十枚币，
 * 币的成分就是那一勺金属液。币值 = 金属含量的价值（{@link Coinage}）。
 *
 * <p>浇铸走的是玩家交互事件而不是坩埚炉方块自己的代码：炉子认范靠的是 {@code CastShape} 枚举，外面加不进去。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Coins {
    /** 配料单里币范的形状名。 */
    public static final String SHAPE = "coin";
    public static final int MIN_LEVEL = Milestone.WROUGHT_IRON.level();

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
        int civ = player instanceof ServerPlayer server ? Civilization.level(server) : Civilization.level(level);
        String problem = civ < MIN_LEVEL ? "coin_level"
                : event.getFace() != Direction.UP || !level.getBlockState(event.getPos()).getValue(CrucibleFurnaceBlock.OPEN) ? "lid_closed"
                : !furnace.crucible().molten(furnace.temperature()) ? "not_molten" : null;
        ItemStack coins = problem == null ? cast(furnace) : ItemStack.EMPTY;
        if (coins.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr." + (problem == null ? "not_enough_metal" : problem)), true);
            return;
        }
        com.trtr.handwork.Sherds.wearMold(held, player, event.getHand());
        ChargeSheets.note(level, event.getPos(), player, com.trtr.process.ChargeSheetRules.Kind.CAST, SHAPE);
        KnappingMenu.give(player, coins);
        level.playSound(null, event.getPos(), SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.BLOCKS, 0.7F, 1.4F);
        player.displayClientMessage(furnace.status(), true);
    }

    /** 发一个居民一天的工资：从仓库取币，凑够 {@link SettlerRules#DAILY_WAGE} 的价值，多出的记在工资池里。 */
    static boolean payWage(ServerLevel level, Settlement settlement, int civLevel) {
        double pool = settlement.wagePool();
        while (pool + 1e-9 < SettlerRules.DAILY_WAGE) {
            var coins = settlement.store(level).take(stack -> stack.is(SettlerModule.COIN.get()) && value(stack, civLevel) > 0, 1);
            if (coins.isEmpty()) {
                settlement.setWagePool(pool);
                return false;
            }
            pool += value(coins.get(0), civLevel);
        }
        settlement.setWagePool(pool - SettlerRules.DAILY_WAGE);
        return true;
    }

    private Coins() {}
}
