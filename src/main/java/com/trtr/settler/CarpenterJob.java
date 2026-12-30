package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.power.PowerModule;
import com.trtr.power.WoodworkingBenchBlockEntity;
import com.trtr.power.WoodworkingRecipes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 木匠（docs/021 职业表"木工台：板、桶、齿轮、车"；docs/018 木工台）。工位是一张木工台。
 * 台上选好的样板就是他的订单：主人空手右键木工台换样板，木匠照那个样板一件件做下去——从仓库取齐一件的料，
 * 在台上做出来（{@code WoodworkingBenchBlockEntity.craft}，和玩家拿着料右键是同一个入口），成品交仓库，直到料用完。
 * "带徒弟"的凭据：主人背包里有过木工台做得出的任何一样东西。
 */
public final class CarpenterJob extends Profession {
    CarpenterJob() {
        super("carpenter", 4);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(PowerModule.WOODWORKING_BENCH.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        for (WoodworkingRecipes.Recipe recipe : WoodworkingRecipes.all()) {
            if (stack.is(recipe.output().get().getItem())) return true;
        }
        return false;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof WoodworkingBenchBlockEntity bench)) return null;
        WoodworkingRecipes.Recipe recipe = bench.recipe();
        Predicate<ItemStack> material = stack -> recipe.inputs().stream().anyMatch(input -> input.ingredient().test(stack));
        if (worker.carried(material.negate()) > 0) {
            Task deposit = deposit(worker, level, material);
            if (deposit != null) return deposit;
        }
        Settlement settlement = worker.settlement();
        if (settlement == null) return null;
        for (WoodworkingRecipes.Input input : recipe.inputs()) {
            // Not enough of something for one more piece: take home what he holds and wait.
            if (worker.carried(input.ingredient()) + Store.count(level, settlement, input.ingredient()) < input.count()) {
                return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
            }
        }
        for (WoodworkingRecipes.Input input : recipe.inputs()) {
            Predicate<ItemStack> part = input.ingredient();
            int missing = input.count() - worker.carried(part);
            if (missing > 0) return fetch(worker, level, part, missing);
        }
        return new Task(station, 60, () -> Hands.with(worker, level, hands -> {
            // The bench takes its materials from the inventory of whoever works at it.
            for (int slot = 0; slot < worker.inventory().getContainerSize(); slot++) {
                hands.getInventory().add(worker.inventory().removeItemNoUpdate(slot));
            }
            bench.craft(hands);
        }));
    }
}
